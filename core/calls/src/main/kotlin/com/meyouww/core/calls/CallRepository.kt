package com.meyouww.core.calls

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.di.SupabaseProvider
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import org.webrtc.PeerConnection
import java.util.UUID
import javax.inject.Inject

internal fun JsonObject.str(k:String) = get(k)?.jsonPrimitive?.contentOrNull.orEmpty()
internal fun JsonObject.rows(k:String) = (get(k) as? JsonArray)?.map { it.jsonObject }.orEmpty()
internal val JsonObject.state get() = str("state")

internal class CallRepository @Inject constructor(private val backend: SupabaseProvider, val auth: AuthRepository) {
    suspend fun rpc(op:String, id:String?=null, peer:String?=null, arg:JsonObject=buildJsonObject {}) =
        withTimeout(7500) {
            val reply = backend.client().postgrest.rpc("call_command",buildJsonObject {
                put("op",op)
                if(id!=null) put("room_id",id)
                if(peer!=null) put("peer",peer)
                put("arg",arg)
            })
            Json.parseToJsonElement(reply.data).jsonObject
        }

    /** How long I have talked with this person or group. */
    suspend fun times(peer:String,group:Boolean):CallTimes = withTimeout(7500) {
        val reply=Json.parseToJsonElement(backend.client().postgrest.rpc("call_times",buildJsonObject {
            put("p_peer",peer);put("p_group",group);put("p_zone",java.time.ZoneId.systemDefault().id)
        }).data).jsonObject
        check(reply.str("status")=="ok")
        fun number(key:String)=reply.str(key).toDoubleOrNull()?.toLong()?:0
        CallTimes(number("seconds"),number("longest"),number("voice").toInt(),number("video").toInt(),reply["months"]?.jsonArray.orEmpty().map { it.jsonArray }.map { it[0].jsonPrimitive.content to (it[1].jsonPrimitive.content.toDoubleOrNull()?.toLong()?:0) })
    }

    suspend fun post(id:String,to:String,body:JsonObject) {
        val packet = buildJsonObject {
            put("to",to)
            put("nonce",UUID.randomUUID().toString())
            put("body",body)
        }
        repeat(3) { attempt ->
            try {
                if (rpc("send",id,arg=packet).state=="ok") return
            } catch (_: Exception) { currentCoroutineContext().ensureActive() }
            delay(250L shl attempt)
        }
        error("Signal unavailable")
    }

    val direct by lazy { listOf(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()) }
    suspend fun servers(id:String):List<PeerConnection.IceServer> {
        val relay = runCatching {
            withTimeout(6000) {
                val response = backend.client().functions.invoke("call-gateway",body=buildJsonObject { put("id",id) })
                Json.parseToJsonElement(response.bodyAsText()).jsonObject.rows("iceServers").flatMap { server ->
                    (server["urls"] as? JsonArray).orEmpty().mapNotNull { raw ->
                        val url=raw.jsonPrimitive.content
                        if (!url.matches(Regex("turns?:turn\\.cloudflare\\.com:(3478|5349|443|80)\\?transport=(udp|tcp)"))) null
                        else PeerConnection.IceServer.builder(url).setUsername(server.str("username"))
                            .setPassword(server.str("credential")).createIceServer()
                    }
                }
            }
        }.getOrDefault(emptyList())
        return direct+relay
    }
}

internal val Context.callStore by preferencesDataStore(name="call_settings")
internal enum class Quality(val label:String,val width:Int) {
    Saver("Data saver",426), Low("360p",640), Medium("480p",854), Balanced("Balanced",1280), HD("Full HD",1920);
    val height get()=if(this==Saver) 240 else width*9/16
}
/** How the camera's colours look. The amount goes to the picture itself, so both sides see it. */
internal enum class Look(val label:String,val amount:Float) {
    Natural("Natural",0f), Warm("Warm",0.65f), Golden("Golden",1.2f);
}
internal data class Options(val prefs:Preferences=emptyPreferences()) {
    fun enabled(key:String,default:Boolean=true)=prefs[booleanPreferencesKey(key)]?:default
    val quality get()=prefs[stringPreferencesKey("quality")]?:"Auto"
    val look get()=Look.entries.find { it.label==prefs[stringPreferencesKey("look")] }?:Look.Warm
    val ringtone get()=prefs[stringPreferencesKey("ringtone")]
}
internal fun Context.options()=callStore.data.map { Options(it) }
internal fun duration(seconds:Long) = "%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60)

// WebRTC measures the line all the time and fits the picture to it by itself, many times a second. The rules here say
// how big a picture to make and how much a call may use at most. The most must never follow the measured speed: WebRTC
// can't measure more than it is allowed to send, so a limit set after one short dip kept the picture at 240p and 8 fps,
// and "Weak signal" on, for the rest of the call on any line. (web/callpolicy.mjs has the same rules.)

/** How big a picture: what the person chose, how many are in the call, how warm the phone is, and what the line can fill smoothly. */
internal fun chooseQuality(setting:String,peers:Int,bps:Double,warmth:Int=0):Quality {
    val limit=Quality.entries.find { it.label==setting }?:Quality.Balanced
    val room=when { peers>=5 -> Quality.Low;peers>=3 -> Quality.Medium;else -> Quality.HD }
    // A warm phone makes a smaller picture, not a choppy one.
    val cool=when { warmth>=3 -> Quality.Low;warmth==2 -> Quality.Medium;else -> Quality.HD }
    val fits=when {
        bps<=0 -> Quality.Balanced
        bps<260000 -> Quality.Saver
        bps<600000 -> Quality.Low
        bps<1100000 -> Quality.Medium
        bps<3500000 -> Quality.Balanced
        else -> Quality.HD
    }
    return minOf(minOf(limit,room),minOf(cool,fits))
}
/** The most this call may send for the picture to one person, in kbit/s. Not a target: WebRTC stays under what the line carries. */
internal fun ceiling(setting:String,peers:Int)=minOf(
    when(Quality.entries.find { it.label==setting }) { Quality.Saver->400;Quality.Low->900;Quality.Medium->1500;Quality.HD->6000;else->3500 },
    when { peers>=5 -> 500;peers>=3 -> 1000;else -> 6000 })
/** Voice, in kbit/s. On a very slow line 64 would leave nothing for the picture. */
internal fun voiceBudget(bps:Double)=when { bps in 1.0..200000.0 -> 24;bps in 1.0..450000.0 -> 32;else -> 64 }

// Target a supported camera format, never interpolate or duplicate frames.
internal data class CameraTarget(val quality:Quality,val fps:Int) {
    /** For comparing: which of two asks more of the line and the phone. */
    val load get()=quality.ordinal*100+fps
}
internal fun cameraTarget(q:Quality,fast:Set<Quality>,smooth:Boolean,peers:Int,bps:Double,warmth:Int,previous:CameraTarget):CameraTarget {
    val sixty=smooth && peers<=1 && warmth<2 && q>=Quality.Balanced && q in fast && bps>=if(previous.fps==60) 3000000 else 3800000
    return CameraTarget(q,when { sixty -> 60;peers>=5 -> 20;else -> 30 })
}

/** One reading that something is really wrong: packets get lost, arrive late, or the picture has almost no room. */
internal fun poor(s:LinkStats)=s.loss>0.1||s.rtt>0.8||(s.held=="bandwidth" && s.bps in 1.0..250000.0)
/** "Weak signal" shows after three bad readings in a row, and goes after two good ones. */
internal class Patience {
    private var bad=0
    private var good=0
    private var weak=false
    fun next(now:Boolean):Boolean {
        if(now) { good=0;if(++bad>=3) weak=true } else { bad=0;if(++good>=2) weak=false }
        return weak
    }
}
/** Of the camera's frame rate ranges, the one that stays smooth in a dim room. Null: WebRTC's own choice is fine. */
internal fun steadyRange(ranges:List<Pair<Int,Int>>,fps:Int):Pair<Int,Int>? {
    if(fps<24) return null
    val same=ranges.filter { it.second==fps }
    // WebRTC takes the widest, such as 7 to 30, and the camera then drops to 7 frames a second to catch more light.
    val floor=fps*2/3
    return same.filter { it.first>=floor }.minByOrNull { it.first }?:same.filter { it.first>=fps/2 }.maxByOrNull { it.first }
}
// Seconds of patience match the 65-second seat the server keeps for a silent phone.
internal val retryDelays=listOf(1200L,2500L,4000L,6000L,8000L,8000L,8000L,8000L)
internal const val OFFLINE_LIMIT=55000L
