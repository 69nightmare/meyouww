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
internal enum class Quality(val label:String,val width:Int,val kbps:Int) {
    Saver("Data saver",426,250), Low("360p",640,480), Medium("480p",854,750),
    Balanced("Balanced",1280,1550), HD("Full HD",1920,3000);
    val height get()=if(this==Saver) 240 else width*9/16
}
internal data class Options(val prefs:Preferences=emptyPreferences()) {
    fun enabled(key:String,default:Boolean=true)=prefs[booleanPreferencesKey(key)]?:default
    val quality get()=prefs[stringPreferencesKey("quality")]?:"Auto"
    val ringtone get()=prefs[stringPreferencesKey("ringtone")]
}
internal fun Context.options()=callStore.data.map { Options(it) }
internal fun duration(seconds:Long) = "%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60)

internal fun chooseQuality(setting:String, peers:Int, bps:Double, loss:Double, hot:Boolean, rtt:Double=0.0):Quality {
    val limit=Quality.entries.find { it.label==setting }?:Quality.HD
    val adaptive=when {
        hot || loss>0.12 || rtt>1.2 || peers>=5 || bps in 1.0..440000.0 -> Quality.Saver
        loss>0.07 || rtt>0.7 || peers>=3 || bps in 1.0..710000.0 -> Quality.Low
        loss>0.04 || peers>=2 || bps in 1.0..1450000.0 -> Quality.Medium
        bps>3500000 && loss<0.01 -> Quality.HD
        else -> Quality.Balanced
    }
    return minOf(limit,adaptive)
}

// Target a supported camera format, never interpolate or duplicate frames.
// Prefer smooth 720p to 1080p30 if only the smaller format can deliver 60.
internal data class CameraTarget(val quality:Quality,val fps:Int) {
    val kbps get()=when {
        quality==Quality.Saver && fps<=10 -> 100
        fps<60 -> quality.kbps
        quality==Quality.HD -> 5500
        else -> 3200
    }
}
// WebRTC only looks for spare capacity up to about twice what it may send. A ceiling at the current
// tier would keep a recovered link looking weak, so leave the lowest tiers room to climb out.
internal fun ceiling(t:CameraTarget)=if(t.quality<=Quality.Low) t.kbps*2 else t.kbps*5/4
internal fun voiceBudget(t:CameraTarget)=if(t.quality==Quality.Saver && t.fps<=10) 24 else if(t.quality==Quality.Saver) 32 else 64
// Seconds of patience match the 65-second seat the server keeps for a silent phone.
internal val retryDelays=listOf(1200L,2500L,4000L,6000L,8000L,8000L,8000L,8000L)
internal const val OFFLINE_LIMIT=55000L
internal fun cameraTarget(q:Quality, fast:Set<Quality>, smooth:Boolean, peers:Int, bps:Double,
                          loss:Double, hot:Boolean, previous:CameraTarget):CameraTarget {
    if(q==Quality.Saver && (loss>0.28 || bps in 1.0..190000.0)) return CameraTarget(q,8)
    val normal=CameraTarget(q,if(q<=Quality.Low) 15 else 30)
    if(!smooth || peers!=1 || hot || q<Quality.Balanced || loss>=0.025) return normal
    val threshold=if(previous.fps==60) 3100000 else 3800000
    if(bps<threshold) return normal
    val fullThreshold=if(previous.fps==60 && previous.quality==Quality.HD) 5400000 else 6400000
    return when {
        q==Quality.HD && Quality.HD in fast && bps>=fullThreshold -> CameraTarget(Quality.HD,60)
        Quality.Balanced in fast -> CameraTarget(Quality.Balanced,60)
        else -> normal
    }
}
