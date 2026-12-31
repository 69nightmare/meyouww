package com.meyouww.core.calls

import android.content.Context
import android.net.*
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock.elapsedRealtime
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.*
import org.webrtc.PeerConnection

internal data class Member(
    val id:String, val name:String, val feed:Feed=Feed(), val live:Boolean=false,
    val video:Boolean=false, val shared:Boolean=false, val muted:Boolean=false,
    val stats:LinkStats?=null
)
internal val reactions=listOf("❤️","🥺","😘","🫂","😂","🌙","💗","whity")
internal class CallMesh(
    private val context:Context,private val scope:CoroutineScope,private val repo:CallRepository,
    private val me:String,private val room:String,private val media:CallMedia,
    private val ui:()->CallUi,private val change:((CallUi)->CallUi)->Unit,
    private val ended:(String)->Unit,
    /** Something about filters or the photo booth, said by the other side. */
    private val aside:(String)->Unit={},
    private val tooWarm:()->Unit={},
) {
    private var servers=listOf<PeerConnection.IceServer>()
    private val members=linkedMapOf<String,Member>()
    private val links=mutableMapOf<String,PeerLink>()
    private val retries=mutableMapOf<String,Job>()
    private val waiting=mutableMapOf<String,Long>()
    private val network=context.getSystemService(ConnectivityManager::class.java)!!
    private val power=context.getSystemService(PowerManager::class.java)!!
    private val wake=Channel<Unit>(Channel.CONFLATED)
    private var connectedOnce=false
    private var health=true
    private var lastTarget=CameraTarget(Quality.Balanced,30)
    private var goodSamples=0
    private val patience=Patience()
    private val callback=object:ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network:Network) { wake.trySend(Unit) }
        override fun onLost(network:Network) { wake.trySend(Unit) }
    }
    private fun publish() {
        val live=members.values.any { it.live }
        if(live && !connectedOnce) {
            connectedOnce=true
            runCatching { CallBuzz.Connected.on(context) }
            scope.launch { runCatching { repo.rpc("connected",room) } }
        }
        change { s->s.copy(members=members.values.toList(),since=if(live && s.since==0L) elapsedRealtime() else s.since,
            status=when { live->"Connected";connectedOnce->"Reconnecting…";else->"Connecting…" }) }
    }
    fun broadcast(text:String) { links.values.forEach { it.send(text) } }
    fun flags() {
        val s=ui()
        broadcast("flags:"+listOf(s.muted||s.interrupted,(s.camera&&!s.away)||s.sharing,s.sharing).joinToString(","))
    }
    private fun receive(id:String,text:String) {
        val m=members[id]?:return
        when {
            text.startsWith("flags:")->{
                val parts=text.substringAfter(':').split(',')
                if(parts.size!=3)return
                members[id]=m.copy(muted=parts[0]=="true",video=parts[1]=="true",shared=parts[2]=="true")
                publish()
            }
            text.startsWith("fx:") && !ui().group -> aside(text.drop(3))
            text in reactions && ui().options.enabled("reactions")->change { it.reacted(text) }
            text=="video?" && !ui().group && !ui().video->change { it.copy(request=true) }
            text=="video+" && ui().asking -> change { it.copy(video=true,asking=false,note="Video approved. Tap camera to turn it on.") }
            text=="video-" -> change { it.copy(asking=false,note="Staying on voice") }
            text=="bye" -> { if(ui().group) wake.trySend(Unit) else ended("ended") }
        }
    }
    private fun recover(id:String) {
        if(id in retries)return
        waiting[id]=elapsedRealtime()
        // The other phone may already have sent its side of the repair. Read it now.
        wake.trySend(Unit)
        retries[id]=scope.launch {
            for(delayMs in retryDelays) {
                delay(delayMs)
                links[id]?.restart()
                wake.trySend(Unit)
            }
            delay(4000)
            if(members.values.none { it.live }) ended("failed")
            else change { it.copy(note="A participant could not reconnect") }
            retries.remove(id)
        }
    }
    private fun add(id:String,name:String) {
        val m=Member(id,name)
        members[id]=m
        links[id]=PeerLink(media.factory,servers,me<id,media.audio,media.video,scope,
            emit={ packet->scope.launch { runCatching { repo.post(room,id,packet) }.onFailure { if(isActive) recover(id) } } },
            state={ live->
                members[id]?.let { members[id]=it.copy(live=live) }
                if(live) { retries.remove(id)?.cancel();waiting.remove(id);flags() } else recover(id)
                publish()
            },
            remote={ it.addSink(m.feed) },message={ receive(id,it) },ready={ flags() },failure={ recover(id) })
        recover(id)
    }
    private fun remove(id:String) {
        members.remove(id)
        retries.remove(id)?.cancel()
        waiting.remove(id)
        links.remove(id)?.close()
    }
    private fun adjust() {
        val stats=members.values.filter { it.live }.mapNotNull { it.stats }
        val s=ui()
        // The first estimate is only WebRTC's opening guess. Judging it would start every call blurry.
        val warm=s.since>0 && elapsedRealtime()-s.since>5000
        val bps=if(warm) stats.map { it.bps }.filter { it>0 }.minOrNull()?:0.0 else 0.0
        val warmth=if(Build.VERSION.SDK_INT>=29) power.currentThermalStatus else 0
        val q=chooseQuality(s.options.quality,links.size,bps,warmth)
        val desired=cameraTarget(q,media.fastFormats,s.options.enabled("smooth",false) && s.camera && !s.sharing,links.size,bps,warmth,lastTarget)
        // A smaller picture at once, before it stutters. A bigger one when it has fitted twice in a row.
        if(desired.load<=lastTarget.load) goodSamples=0
        if(desired.load<=lastTarget.load || ++goodSamples>=2) {
            goodSamples=0
            if(desired!=lastTarget) {
                lastTarget=desired
                media.resize(desired,warmth>=3)
            }
        }
        if(warmth>=3 && (s.filter!=Filter.None || s.snow)) tooWarm()
        // Only explicit camera/share controls change the remote video flag.
        val most=ceiling(s.options.quality,links.size)
        links.values.forEach { it.tune(lastTarget,most,voiceBudget(bps),s.sharing) }
        val weak=patience.next(warm && stats.any(::poor))
        change { it.copy(quality=lastTarget.quality,poor=weak) }
    }
    suspend fun run(initial:JsonObject) {
        // Try a direct connection straight away. The relay lookup can take seconds on a slow network.
        val lookup=scope.async { repo.servers(room) }
        servers=withTimeoutOrNull(700) { lookup.await() }?:repo.direct
        change { it.copy(relayReady=servers.size>1) }
        if(servers.size<=1) scope.launch {
            val full=lookup.await()
            if(full.size<=1)return@launch
            servers=full
            change { it.copy(relayReady=true) }
            links.toMap().forEach { (id,link)->
                link.update(full)
                if(members[id]?.live!=true) link.restart()
            }
        }
        network.registerDefaultNetworkCallback(callback)
        scope.launch {
            while(isActive) {
                delay(3000000)
                val fresh=repo.servers(room)
                if(fresh.size>1) {
                    servers=fresh
                    links.values.forEach { it.update(fresh);it.restart() }
                }
            }
        }
        scope.launch {
            while(isActive) {
                delay(1100)
                links.toMap().forEach { (id,link)->link.sample { stats->
                    members[id]?.let { members[id]=it.copy(stats=stats) }
                    change { it.copy(members=members.values.toList()) }
                } }
                adjust()
            }
        }
        var reply=initial
        var cursor=0L
        var lastSync=elapsedRealtime()
        while(currentCoroutineContext().isActive) {
            if(reply.state!="accepted") { ended(reply.state);return }
            val roster=reply.rows("peers").associate { it.str("id") to it.str("name") }
            (links.keys-roster.keys).forEach(::remove)
            roster.forEach { (id,name)-> if(id !in links) add(id,name) }
            reply.rows("signals").forEach { row->
                val seq=row.str("seq").toLong()
                if(seq>cursor) {
                    links[row.str("from")]?.receive(row.getValue("body").jsonObject)
                    cursor=seq
                }
            }
            publish()
            val interval=when { links.isEmpty()||members.values.any { !it.live }->350L
                ui().group && elapsedRealtime()-ui().since<48000->1800L
                ui().group->5000L
                // Close enough together to answer a repair offer before the picture is gone for long.
                else->2500L }
            withTimeoutOrNull(interval) { wake.receive() }
            var pause=600L
            while(true) {
                if(!repo.auth.isStillSignedInAs(me)) { ended("unavailable");return }
                val next=runCatching { repo.rpc("poll",room,arg=buildJsonObject { put("cursor",cursor) }) }.getOrNull()
                if(next!=null) { reply=next;lastSync=elapsedRealtime();break }
                currentCoroutineContext().ensureActive()
                change { it.copy(status="Reconnecting…") }
                if(elapsedRealtime()-lastSync>OFFLINE_LIMIT) { ended("failed");return }
                delay(pause)
                pause=minOf(5000,pause*2)
            }
        }
    }
    fun close() {
        runCatching { network.unregisterNetworkCallback(callback) }
        links.keys.toList().forEach(::remove)
        wake.close()
    }
}
