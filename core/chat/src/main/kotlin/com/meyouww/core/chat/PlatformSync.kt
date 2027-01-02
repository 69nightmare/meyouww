package com.meyouww.core.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import com.meyouww.core.data.di.SupabaseProvider
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

/** Routes browser traffic into the existing Android conversations, never a second chat list. */
internal class PlatformSync(
    private val db: ChatDatabase,
    private val api: SupabaseProvider,
    private val keys: KeyManager,
    private val media: ChatMediaFiles,
    /** Whether this person lets others see what they have read. */
    private val readReceipts: suspend () -> Boolean,
) {
    private val dao = db.messages()
    private val lock = Mutex()
    private var active: Pair<String, PlatformEnvelope>? = null
    private var registeredAt = 0L
    private val JsonElement.obj get() = jsonObject
    private fun JsonObject.s(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.flag(key: String) = s(key) == "true"
    private fun JsonObject.millis(key: String) = runCatching { Instant.parse(s(key)).toEpochMilli() }.getOrNull()
    private fun uuid(id: String) = UUID.fromString(id).toString().also { require(it == id) }

    private suspend fun command(op: String, peer: String?, group: Boolean, arg: JsonObject = buildJsonObject {}) =
        api.call("web_chat", buildJsonObject {
            put("op", op)
            put("peer", peer)
            put("is_group", group)
            put("arg", arg)
        })

    private suspend fun device(owner: String, installation: String): PlatformEnvelope = lock.withLock {
        check(keys.ownerId() == owner)
        val name = "platform-v1:" + owner + ":" + installation
        val existing = active?.takeIf { it.first == name }?.second
        if (existing != null && System.currentTimeMillis() - registeredAt in 0L..900_000L) return@withLock existing
        val key = existing ?: db.crypto().kv(name)?.let { PlatformEnvelope.read(it) } ?: PlatformEnvelope.create().also {
            db.crypto().putKv(KvRow(name, it.save()))
        }
        command("android", owner, false, buildJsonObject {
            put("device", key.device)
            put("pub", key.pub)
            put("installation", installation)
        })
        runCatching { receipts(owner, readReceipts()) }
        active = name to key
        registeredAt = System.currentTimeMillis()
        key
    }

    private fun content(p: ChatPayload, reply: MessageRow?, localFile: String?): JsonObject = buildJsonObject {
        p.replyTo?.let { put("replyId", it) }
        reply?.text?.let { put("reply", it.take(120)) }
        val drawing = p.layeredDrawing ?: p.drawing ?: p.art?.let { ChatDrawing(listOf(it)) }
        when {
            drawing != null -> {
                put("drawing", ChatJson.parseToJsonElement(drawing.encode()))
                drawing.marks.firstOrNull()?.anchor?.let { put("anchor", it) }
            }
            p.kind == ChatPayload.KIND_STICKER -> put("sticker", p.sticker.orEmpty().removePrefix("whity:").removePrefix("whity_"))
            p.kind == ChatPayload.KIND_POLL -> {
                put("poll", p.text.orEmpty())
                put("options", JsonArray(p.options.orEmpty().map { JsonPrimitive(it) }))
            }
            p.file != null -> {
                val file = localFile?.let { media.media(it) }
                val type = p.file.mime
                val fit = if (file != null && file.isFile && type in TRAVELS) fitting(file, type) else null
                if (fit != null) {
                    put(if (type.startsWith("image/")) "photo" else "audio", "data:" + fit.first + ";base64," + Base64.getEncoder().encodeToString(fit.second))
                } else if (!p.file.thumb.isNullOrBlank()) {
                    put("photo", "data:image/jpeg;base64," + p.file.thumb)
                    put("text", p.file.name + " · preview")
                } else put("text", p.file.name + " · attachment on Android")
            }
            else -> put("text", p.text.orEmpty())
        }
    }

    suspend fun pin(chat: ConversationRow, id: String, on: Boolean) {
        command("pin", chat.peerId, chat.isGroup, buildJsonObject { put("id", id); put("on", on) })
    }

    /**
     * What is pinned at the top of this chat for everyone in it, the newest first. With [message], pins it or takes it
     * down. The server knows only which messages they are, never what they say.
     */
    suspend fun pins(chat: ConversationRow, message: String? = null, on: Boolean = false): List<String> =
        api.call("message_pins", buildJsonObject {
            put("p_peer", chat.peerId)
            put("p_group", chat.isGroup)
            if (message != null) {
                put("p_message", message)
                put("p_on", on)
            }
        }).jsonArray.map { it.obj.s("id") }

    /** One setting for all of a person's devices. */
    suspend fun receipts(owner: String, on: Boolean) {
        command("receipts", owner, false, buildJsonObject { put("on", on) })
    }

    /** Tells the other side's browsers that their messages arrived here, or were read. Best effort. */
    suspend fun mark(chat: ConversationRow, read: Boolean, seen: Boolean = read) {
        try {
            command("mark", chat.peerId, chat.isGroup, buildJsonObject { put("read", read); put("seen", seen) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { /* The next message says it again. */ }
    }

    /** One friend: how far my messages have come, and when I last read theirs on any device. */
    data class Reached(val peerId: String, val delivered: Long?, val read: Long?, val seen: Long?)

    /** The same for every friend at once, for the list. */
    suspend fun reached(): List<Reached> = try {
        command("marks", null, false).jsonArray.map { it.obj }.map { Reached(it.s("by"), it.millis("delivered"), it.millis("read"), it.millis("seen")) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** How far a friend's browsers have received and read this chat: delivered, then read (null: not yet). */
    suspend fun marks(chat: ConversationRow): Pair<Long?, Long?>? = try {
        command("marks", chat.peerId, chat.isGroup).jsonArray.firstOrNull()?.obj?.let { it.millis("delivered") to it.millis("read") }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** What became of something meant for a friend's browsers. */
    sealed interface Copy {
        data class Sent(val seq: Long) : Copy
        /** Browsers have no use for it (a "read" tick, say): it is done. */
        data object Unneeded : Copy
        /** This one can't go to a browser, but the next one can. */
        data object TooMuch : Copy
        /** They have no browser either. */
        data object NoBrowser : Copy
        /** Not now: try again. */
        data object Later : Copy
    }

    /** Normal Android delivery keeps Signal. A web-only friend can receive a shared envelope directly. */
    suspend fun send(row: OutboxRow, installation: String, signalDelivered: Boolean): Copy {
        val p = ChatPayload.decode(row.payload) ?: return Copy.Unneeded
        val op = webOp(p, signalDelivered) ?: return Copy.Unneeded
        return try {
            deliver(row, p, op, installation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A change to a message the browsers no longer have will never arrive.
            if (!p.visible && refusedForGood(e.message)) Copy.Unneeded else Copy.Later
        }
    }

    private suspend fun deliver(row: OutboxRow, p: ChatPayload, op: String, installation: String): Copy {
        val chat = dao.conversation(row.conversationId) ?: return Copy.Unneeded
        val owner = keys.ownerId() ?: return Copy.Later
        val id = if (p.visible) p.id else p.target ?: return Copy.Unneeded
        val self = device(owner, installation)
        val reply = p.replyTo?.let { dao.message(it) }?.takeIf { it.conversationId == chat.id }
        val local = if (p.file != null) StoredAttachment.decode(dao.message(id)?.attachment)?.local else null
        val arg = buildJsonObject {
            put("id", id)
            when (op) {
                "react" -> put("emoji", p.emoji.orEmpty())
                "vote" -> put("choice", p.choices?.firstOrNull() ?: return Copy.Unneeded)
                "pin" -> put("on", p.saved == true)
                "delete" -> Unit
                else -> {
                    val targets = command("keys", chat.peerId, chat.isGroup).jsonArray.map { it.obj }
                    // A copy is for browsers, and for the person's own other phones: friends' phones got theirs with Signal.
                    if (op == "copy" && targets.none { !it.flag("android") || it.s("owner") == owner && it.s("device") != self.device }) return Copy.Unneeded
                    if (op == "send" && targets.none { it.s("owner") != owner }) return Copy.NoBrowser
                    if (op == "send" && local != null && media.media(local).length() > LARGEST && !p.file?.mime.orEmpty().startsWith("image/")) return Copy.TooMuch
                    val recipients = targets.associate { it.s("device") to it.s("pub") }
                    check(self.device in recipients && owner == keys.ownerId())
                    put("device", self.device)
                    put("payload", self.seal(content(p, reply, local), id, owner, recipients))
                }
            }
        }
        val result = command(op, chat.peerId, chat.isGroup, arg).obj
        return (result.s("seq").toLongOrNull() ?: if (result.flag("ok")) 0L else null)?.let(Copy::Sent) ?: Copy.Later
    }

    suspend fun receive(installation: String, notices: MutableList<IncomingNotice>, resolve: suspend (String, String, Boolean) -> ConversationRow) {
        val owner = keys.ownerId() ?: return
        val key = device(owner, installation)
        val rooms = command("index", owner, false, buildJsonObject { put("device", key.device); put("own", true) }).jsonArray
        for (entry in rooms) {
            val room = entry.obj
            val chatId = uuid(room.s("chat"))
            val cursor = "platform-index:" + key.device + ":" + chatId
            val revision = room.s("stamp")
            if (db.crypto().kv(cursor)?.toString(Charsets.UTF_8) == revision) continue
            try {
                val peer = uuid(room.s("peer"))
                val group = room.flag("group")
                val result = command("read", peer, group, buildJsonObject { put("device", key.device); put("own", true) }).obj
                check(keys.ownerId() == owner)
                val chat = resolve(peer, chatId, group)
                check(chat.id == chatId && chat.peerId == peer && chat.isGroup == group)
                var arrived = false
                for (raw in result.getValue("rows").jsonArray) {
                    val r = raw.obj
                    try {
                        val id = uuid(r.s("id"))
                        val previous = dao.message(id)
                        val known = "platform-item:" + key.device + ":" + id
                        if (previous == null && db.crypto().kv(known) != null) continue
                        // Sent from one of my phones with Signal: this one already has it, unless it was another phone.
                        // Reactions and ticks come with Signal too, so only a changed text matters here.
                        if (r.flag("native") && previous != null && previous.editedAt == r.millis("edited")) continue
                        if (previous != null && (previous.conversationId != chat.id || previous.senderId != r.s("by") || previous.deleted)) continue
                        val msg = understood { parse(chat, owner, r, key.open(r), previous) } ?: continue
                        check(keys.ownerId() == owner)
                        db.withTransaction {
                            val now = dao.message(msg.id)
                            if (now != previous) return@withTransaction
                            dao.putMessage(msg)
                            if (previous == null) {
                                db.crypto().putKv(KvRow(known, byteArrayOf(1)))
                                val incoming = !msg.fromMe
                                // A browser sends no "read" ticks. Someone who answers has seen what came before; their
                                // phone, if they have one, says so itself (or keeps it private).
                                if (incoming && !chat.isGroup && db.crypto().peerDevices(chat.peerId).isEmpty()) dao.readUpTo(chat.id, msg.sentAt)
                                val recent = msg.sentAt >= chat.lastAt || chat.lastKind == null
                                if (recent || incoming) dao.touch(chat.id, if (recent) msg.text else chat.lastText,
                                    if (recent) msg.kind else chat.lastKind.orEmpty(), if (recent) msg.fromMe else chat.lastFromMe,
                                    if (recent) msg.sentAt else chat.lastAt, if (incoming) 1 else 0)
                                if (incoming) arrived = true
                                if (incoming) notices += IncomingNotice(chat.id, msg.senderId, chat.peerName, msg.id, msg.text, msg.sticker, chat.muted)
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                      catch (_: IllegalArgumentException) { /* Ignore an unsupported message. */ }
                      catch (_: java.security.GeneralSecurityException) { /* Never render a failed envelope. */ }
                }
                for (raw in (result["removed"] as? JsonArray).orEmpty()) {
                    val target = dao.message(raw.obj.s("id")) ?: continue
                    if (target.conversationId == chat.id && target.senderId == raw.obj.s("by") && !target.deleted) {
                        dao.putMessage(target.copy(deleted=true, text=null, sticker=null, extra=null, attachment=null, mentions=null))
                        if (dao.newest(chat.id)?.id == target.id) dao.setPreview(chat.id, null, "deleted", target.fromMe)
                    }
                }
                db.crypto().putKv(KvRow(cursor, revision.toByteArray()))
                if (arrived) mark(chat, read = false)
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { /* Leave this room's cursor intact and retry independently. */ }
        }
    }

    private fun parse(chat: ConversationRow, owner: String, r: JsonObject, body: JsonObject, prior: MessageRow?): MessageRow? {
        val id = uuid(r.s("id"))
        val sender = uuid(r.s("by"))
        val mine = sender == owner
        if (!chat.isGroup && !mine && sender != chat.peerId) return null
        val at = (r.millis("at") ?: return null).coerceAtMost(System.currentTimeMillis())
        val sticker = body.s("sticker").takeIf { it.matches(Regex("[A-Za-z0-9_]{1,56}")) }?.let { "whity:" + it }
        val drawing = ChatDrawing.decode(body["drawing"]?.toString())
        val poll = ChatRepository.cleanOptions((body["options"] as? JsonArray)?.map { it.jsonPrimitive.content })
        val file = prior?.attachment ?: attachment(chat.id, id, sender, body)
        val kind = when {
            drawing != null -> ChatRepository.KIND_ART
            sticker != null -> ChatPayload.KIND_STICKER
            file != null -> ChatPayload.KIND_FILE
            poll != null -> ChatPayload.KIND_POLL
            else -> ChatPayload.KIND_TEXT
        }
        val text = body.s(if (poll == null) "text" else "poll").take(ChatPayload.MAX_TEXT).takeIf { it.isNotBlank() }
        if (kind == ChatPayload.KIND_TEXT && text == null) return null
        val reactions = (r["reactions"] as? JsonObject).orEmpty().entries.groupBy({ it.value.jsonPrimitive.content }, { it.key })
        val extra = drawing?.encode() ?: poll?.let { options ->
            val votes = (r["votes"] as? JsonObject).orEmpty().mapNotNull { (user, value) ->
                value.jsonPrimitive.content.toIntOrNull()?.takeIf { it in options.indices }?.let { user to listOf(it) }
            }.toMap()
            PollState(options, false, votes = votes).encode()
        }
        return MessageRow(id, chat.id, mine, sender, kind, text, sticker, body.s("replyId").takeIf { it.length == 36 },
            prior?.status ?: if (mine) ChatRepository.STATUS_SENT else ChatRepository.STATUS_RECEIVED,
            r.s("seq").toLongOrNull() ?: prior?.seq ?: 0L, at, r.millis("edited"), false, if (prior != null && r.flag("native")) prior.reactions else ChatRepository.encodeReactions(reactions),
            saved = prior?.saved ?: false, starred = r.flag("pinned"), attachment = file, extra = extra)
    }

    private fun attachment(chat: String, id: String, sender: String, body: JsonObject): String? {
        val url = listOf("photo", "art", "audio").map { body.s(it) }.firstOrNull { it.startsWith("data:") } ?: return null
        val mime = url.substringAfter("data:").substringBefore(';')
        if (mime !in setOf("image/jpeg","image/png","image/webp","audio/webm","audio/ogg","audio/mp4")) return null
        val bytes = Base64.getDecoder().decode(url.substringAfter("base64,",""))
        if (bytes.size !in 1..840000) return null
        val name = "shared-" + id + "." + mime.substringAfter('/')
        val file = media.media(name)
        file.writeBytes(bytes)
        val meta = Attachment(sender + "/" + chat + "/" + id, "", "", mime, name, bytes.size.toLong())
        return StoredAttachment(meta, name).encode()
    }
}

/**
 * What [read] makes of a message, or null when it can't be understood. What is inside was written by someone else's
 * browser, perhaps a broken or a spiteful one: thousands of brackets inside each other use up the stack, which is no
 * Exception, and would close the app at every look. No room on the phone, or a key that won't work, is not its fault.
 */
internal inline fun <T : Any> understood(read: () -> T?): T? = try {
    read()
} catch (_: StackOverflowError) {
    null
} catch (_: NoSuchElementException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private const val LARGEST = 815_000L
private val TRAVELS = listOf("image/jpeg", "image/webp", "image/png", "audio/mp4", "audio/webm", "audio/ogg")

/** The file as it is when it fits, a photo a little smaller when it doesn't, and nothing for a long recording. */
private fun fitting(file: java.io.File, type: String): Pair<String, ByteArray>? {
    if (file.length() in 1L..LARGEST) return type to file.readBytes()
    if (!type.startsWith("image/")) return null
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, size)
    val longest = maxOf(size.outWidth, size.outHeight)
    if (longest <= 0) return null
    val whole = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((longest / 1600).coerceAtLeast(1)) }) ?: return null
    val scale = minOf(1f, 1600f / maxOf(whole.width, whole.height))
    val small = if (scale < 1f) Bitmap.createScaledBitmap(whole, (whole.width * scale).toInt().coerceAtLeast(1), (whole.height * scale).toInt().coerceAtLeast(1), true) else whole
    for (quality in listOf(85, 75, 62, 50)) {
        val out = java.io.ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= LARGEST) return "image/jpeg" to out.toByteArray()
    }
    return null
}

/** How a browser is told about [p], or null when there is nothing a browser could do with it. */
internal fun webOp(p: ChatPayload, signalDelivered: Boolean): String? = when (p.kind) {
    ChatPayload.KIND_DELETE -> "delete"
    ChatPayload.KIND_REACTION -> "react"
    ChatPayload.KIND_VOTE -> "vote"
    ChatPayload.KIND_EDIT -> "edit"
    ChatPayload.KIND_SAVE -> "pin"
    else -> if (!p.visible) null else if (signalDelivered) "copy" else "send"
}

/** The server's answers (web_rooms.command) that stay the same however often it is asked. */
internal fun refusedForGood(message: String?): Boolean =
    listOf("Message unavailable", "Operation not allowed", "Cannot expand access", "Message removed").any { message.orEmpty().contains(it) }
