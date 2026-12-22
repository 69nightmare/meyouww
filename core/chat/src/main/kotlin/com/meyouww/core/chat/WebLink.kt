package com.meyouww.core.chat

import android.os.SystemClock
import com.meyouww.core.data.di.SupabaseProvider
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.meyouww.core.data.BackendConfig
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.auth.SessionState
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.prefs.AppPreferences
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

sealed interface WebState {
    data object Idle : WebState
    data object Connecting : WebState
    data class Confirm(val code: String, val full: Boolean) : WebState
    data object SigningIn : WebState
    data object SignedIn : WebState
    data object Active : WebState
    data object Failed : WebState
}

enum class BrowserSignOut { Done, WithinTheHour, Failed }

/** A web2 approval signs in a separate device. The web1 companion still ends on disconnect. */
@Singleton
class WebLink @Inject constructor(
    private val supabase: SupabaseProvider,
    private val dao: MessageDao,
    private val chat: ChatRepository,
    private val auth: AuthRepository,
    private val keys: KeyManager,
    private val prefs: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val status = MutableStateFlow<WebState>(WebState.Idle)
    val state = status.asStateFlow()
    private val client by lazy { OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build() }
    private var job: Job? = null
    private var decision: CompletableDeferred<Boolean>? = null

    @Synchronized
    fun start(qr: String) {
        if (job?.isActive == true) return
        val approval = CompletableDeferred<Boolean>()
        decision = approval
        status.value = WebState.Connecting
        job = scope.launch {
            val result = try {
                val owner = checkNotNull(auth.currentUserId())
                check(keys.ownerId() == owner)
                val pairing = WebPairing(qr)
                withTimeout(60 * 60_000L) { session(owner, pairing, approval) }
                if (pairing.full) WebState.SignedIn else WebState.Idle
            } catch (_: Exception) {
                WebState.Failed
            }
            synchronized(this@WebLink) {
                if (decision === approval) {
                    decision = null
                    status.value = result
                }
            }
        }
    }

    @Synchronized
    fun approve() {
        if (status.value is WebState.Confirm) decision?.complete(true)
    }

    @Synchronized
    fun disconnect() {
        decision = null
        job?.cancel()
        status.value = WebState.Idle
    }

    /** Ends every browser's sign-in. This phone, the account's only one, stays signed in. */
    suspend fun signOutBrowsers(): BrowserSignOut {
        disconnect()
        // The server drops their keys and refuses their open sessions straight away.
        val atOnce = try {
            supabase.call("web_chat", buildJsonObject {
                put("op", "signout")
                put("arg", buildJsonObject { put("installation", prefs.installationId()) })
            }).jsonObject["ok"]?.jsonPrimitive?.booleanOrNull == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        val refreshEnded = auth.signOutOthers() is Outcome.Success
        return when {
            atOnce -> BrowserSignOut.Done
            refreshEnded -> BrowserSignOut.WithinTheHour
            else -> BrowserSignOut.Failed
        }
    }

    private suspend fun session(owner: String, pair: WebPairing, approval: CompletableDeferred<Boolean>) = coroutineScope {
        val inbox = Channel<String>(64)
        val socket = client.newWebSocket(
            Request.Builder().url(BackendConfig.supabaseUrl.trimEnd('/') +
                "/realtime/v1/websocket?vsn=1.0.0&apikey=" + BackendConfig.supabasePublishableKey).build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.length > 64_000 || inbox.trySend(text).isFailure) inbox.close()
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { inbox.close() }
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { inbox.close() }
            },
        )
        val pipe = WebPipe(socket, pair)
        val guard = launch {
            auth.sessionState.first { it !is SessionState.SignedIn || it.userId != owner }
            error("Account changed")
        }
        var listing: Job? = null
        var window: Job? = null
        var selected = ""
        val visible = AtomicReference<Set<String>>(emptySet())
        val lastContact = AtomicLong(SystemClock.elapsedRealtime())
        val watchdog = launch {
            while (isActive) {
                delay(10_000)
                if (approval.isCompleted) check(SystemClock.elapsedRealtime() - lastContact.get() < 40_000)
                check(auth.currentUserId() == owner && keys.ownerId() == owner)
                pipe.heartbeat()
            }
        }
        try {
            val hello = withTimeout(12_000) {
                pipe.join()
                val reply = JSONObject(inbox.receive())
                check(reply.optString("event") == "phx_reply" && reply.getJSONObject("payload").getString("status") == "ok")
                pipe.send(packet("pair").put("code", pair.code))
                pipe.receive(inbox).also { check(it.getString("type") == "seen") }
            }
            val proof = hello.optString("challenge")
            if (pair.full) check(proof.matches(Regex("[a-f0-9]{64}")))
            synchronized(this@WebLink) {
                check(decision === approval)
                status.value = WebState.Confirm(pair.code, pair.full)
            }
            withTimeout(pair.expires - System.currentTimeMillis()) { approval.await() }
            check(System.currentTimeMillis() < pair.expires)
            check(auth.currentUserId() == owner && keys.ownerId() == owner)
            synchronized(this@WebLink) {
                check(decision === approval)
                status.value = if (pair.full) WebState.SigningIn else WebState.Active
            }
            if (pair.full) {
                // The browser alone has the proof. No phone credential crosses the relay.
                check(auth.ensureFreshSession() && auth.currentUserId() == owner)
                val approvalId = supabase.call("approve_web_login", buildJsonObject {
                    put("p_challenge", proof)
                    put("p_owner", owner)
                }).jsonObject.getValue("ticket").jsonPrimitive.content
                check(auth.currentUserId() == owner && keys.ownerId() == owner)
                pipe.send(packet("linked").put("ticket", approvalId).put("owner", owner))
                withTimeout(60_000) {
                    while (true) {
                        val response = pipe.receive(inbox)
                        when (response.getString("type")) {
                            "ping" -> pipe.send(packet("pong"))
                            "accepted" -> break
                            else -> error("Sign in cancelled")
                        }
                    }
                }
                // Only the approved browser can now request its own recent, bounded history.
                val chats = dao.allConversations()
                pipe.batch("chats", "", chats.map {
                    JSONObject().put("id", it.id).put("peer", it.peerId).put("group", it.isGroup)
                })
                withTimeout(180_000) {
                    val remaining = chats.associateBy { it.id }.toMutableMap()
                    while (true) {
                        val request = pipe.receive(inbox)
                        lastContact.set(SystemClock.elapsedRealtime())
                        check(auth.currentUserId() == owner && keys.ownerId() == owner)
                        when (request.getString("type")) {
                            "ping" -> pipe.send(packet("pong"))
                            "bye" -> break
                            "open" -> {
                                val id = request.getString("id")
                                val conv = checkNotNull(remaining.remove(id))
                                val rows = dao.observeWebWindow(id).first()
                                pipe.batch("messages", id, rows.map { row ->
                                    JSONObject().put("id", row.id).put("by", if (row.fromMe) owner else row.senderId)
                                        .put("at", row.sentAt).put("saved", row.saved).put("starred", row.starred)
                                        .put("kind", row.kind).put("text", row.text.orEmpty().take(4000))
                                        .put("sticker", row.sticker.orEmpty().take(80))
                                        .apply {
                                            val ink = ChatDrawing.decode(row.ink)?.encode()
                                            if (ink != null && ink.length <= MAX_INK) put("drawing", JSONObject(ink))
                                        }
                                }, rows.map { it.id })
                                check(conv.id == id)
                            }
                            else -> error("Unsupported request")
                        }
                    }
                }
                return@coroutineScope
            }
            lastContact.set(SystemClock.elapsedRealtime())
            pipe.send(packet("linked"))
            listing = launch {
                chat.conversations().distinctUntilChanged().collect { chats ->
                    check(auth.currentUserId() == owner && keys.ownerId() == owner)
                    val rows = chats.map {
                        JSONObject().put("id", it.id).put("name", it.peerName.take(100))
                            .put("group", it.isGroup).put("pinned", it.pinned)
                            .put("unread", it.unread).put("at", it.lastAt)
                            .put("kind", it.lastKind.orEmpty())
                    }
                    pipe.batch("chats", "", rows)
                }
            }
            while (true) {
                val msg = pipe.receive(inbox)
                lastContact.set(SystemClock.elapsedRealtime())
                check(auth.currentUserId() == owner && keys.ownerId() == owner)
                val id = msg.optString("id")
                when (msg.getString("type")) {
                    "bye" -> break
                    "ping" -> pipe.send(packet("pong"))
                    "open" -> {
                        window?.cancelAndJoin()
                        visible.set(emptySet())
                        selected = ""
                        val conversation = dao.conversation(id)
                        if (conversation == null) {
                            pipe.send(packet("unavailable").put("id", id))
                            continue
                        }
                        selected = id
                        window = launch {
                            var previous = emptyMap<String, WebMessage>()
                            dao.observeWebWindow(id).distinctUntilChanged().collect { rows ->
                                check(auth.currentUserId() == owner && keys.ownerId() == owner)
                                val names = if (conversation.isGroup) chat.memberNames(id) else emptyMap()
                                val changed = rows.filter { previous[it.id] != it }.map { row ->
                                    JSONObject().put("id", row.id).put("mine", row.fromMe)
                                        .put("kind", row.kind).put("text", row.text.orEmpty().take(4000))
                                        .put("at", row.sentAt).put("status", row.status)
                                        .put("saved", row.saved).put("starred", row.starred)
                                        .put("edited", row.editedAt != null)
                                        .put("sticker", row.sticker.orEmpty().take(80))
                                        .put("author", names[row.senderId].orEmpty().take(100))
                                }
                                previous = rows.associateBy { it.id }
                                visible.set(previous.keys)
                                pipe.batch("messages", id, changed, previous.keys.toList())
                            }
                        }
                    }
                    "close" -> {
                        window?.cancelAndJoin()
                        selected = ""
                        visible.set(emptySet())
                    }
                    "send" -> {
                        val text = msg.optString("text")
                        val ok = id.isNotEmpty() && id == selected && text.isNotBlank() &&
                            text.length <= 4000 && chat.sendText(id, text) != null
                        pipe.send(packet("sent").put("ok", ok).put("id", id))
                    }
                    "star" -> {
                        val target = msg.getString("target")
                        if (selected == id && target in visible.get()) chat.setStarred(id, target, msg.getBoolean("starred"))
                    }
                    else -> error("Unsupported request")
                }
            }
        } finally {
            guard.cancel()
            watchdog.cancel()
            listing?.cancel()
            window?.cancel()
            runCatching { pipe.send(packet("bye")) }
            socket.close(1000, null)
            inbox.cancel()
        }
    }
}

/** A drawing larger than this would not fit in one relay frame. A Drive restore still brings it. */
private const val MAX_INK = 36_000
private const val MAX_FRAME = 40_000

private fun packet(type: String) = JSONObject().put("type", type)

/** Realtime v1 broadcast, with ordering and authentication above the transport. */
private class WebPipe(private val socket: WebSocket, private val pair: WebPairing) {
    private var ref = 0

    @Synchronized
    private fun push(event: String, data: JSONObject, topic: String = pair.topic) {
        val wire = JSONObject().put("topic", topic).put("event", event).put("ref", (++ref).toString())
            .put("join_ref", "1").put("payload", data)
        check(socket.send(wire.toString()))
    }

    fun join() {
        val config = JSONObject().put("broadcast", JSONObject().put("self", false).put("ack", false))
            .put("presence", JSONObject().put("enabled", false)).put("private", false)
        push("phx_join", JSONObject().put("config", config))
    }

    fun heartbeat() = push("heartbeat", JSONObject(), "phoenix")

    @Synchronized
    fun send(message: JSONObject) {
        val frame = pair.seal(message.toString())
        val data = JSONObject().put("n", frame.number).put("iv", frame.iv).put("body", frame.ciphertext)
        if (frame.number == 1L) data.put("key", pair.publicKey)
        push("broadcast", JSONObject().put("type", "broadcast").put("event", "phone").put("payload", data))
    }

    // Stream only changed rows. The ordered ID list evicts anything no longer in the window.
    suspend fun batch(type: String, id: String, rows: List<JSONObject>, order: List<String>? = null) {
        val part = mutableListOf<JSONObject>()
        var size = 0
        suspend fun flush() {
            if (part.isEmpty()) return
            send(packet(type).put("id", id).put("rows", JSONArray(part)))
            part.clear()
            size = 0
            if (rows.size > 80) delay(20)
        }
        for (row in rows) {
            val length = row.toString().length
            if (part.size == 8 || size + length > MAX_FRAME) flush()
            part += row
            size += length
        }
        flush()
        if (order != null) for (ids in order.chunked(500)) {
            send(packet(type).put("id", id).put("order", JSONArray(ids)))
        }
        send(packet(type).put("id", id).put("end", true))
    }

    suspend fun receive(inbox: Channel<String>): JSONObject {
        while (true) {
            val wire = JSONObject(inbox.receive())
            if (wire.optString("event") == "phx_reply") continue
            check(wire.optString("topic") == pair.topic && wire.getString("event") == "broadcast")
            val payload = wire.getJSONObject("payload")
            check(payload.getString("event") == "web")
            val data = payload.getJSONObject("payload")
            val frame = WebPairing.Frame(data.getLong("n"), data.getString("iv"), data.getString("body"))
            return JSONObject(pair.open(frame))
        }
    }
}
