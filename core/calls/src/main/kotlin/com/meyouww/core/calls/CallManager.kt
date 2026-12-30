package com.meyouww.core.calls

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock.elapsedRealtime
import androidx.datastore.preferences.core.edit
import androidx.core.content.ContextCompat
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.prefs.NicknameBook
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal data class CallUi(
    val id:String="",val name:String="",val peer:String="",val photo:String?=null,
    val group:Boolean=false,val video:Boolean=false,val incoming:Boolean=false,
    val status:String="",val finished:Boolean=false,val remaining:Long=0,val since:Long=0,
    val camera:Boolean=false,val front:Boolean=true,val sharing:Boolean=false,val muted:Boolean=false,
    val interrupted:Boolean=false,val preview:Feed?=null,val options:Options=Options(),
    val members:List<Member> = emptyList(),val route:String="",val routes:List<Route> = emptyList(),
    val request:Boolean=false,val asking:Boolean=false,val note:String="",val reaction:String="",val stamp:Long=0,
    val look:Look=options.look,
    val quality:Quality=Quality.Balanced,val poor:Boolean=false,val relayReady:Boolean=false
) {
    val active get()=id.isNotEmpty()&&!finished
    /** Yours or theirs. Two in the same moment still count as two. */
    fun reacted(text:String)=copy(reaction=text,stamp=maxOf(android.os.SystemClock.elapsedRealtime(),stamp+1))
}

@Singleton
class CallManager @Inject internal constructor(
    @param:ApplicationContext private val app:Context,
    internal val repo:CallRepository, private val friends:FriendsRepository,
) {
    internal val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    internal val ui=MutableStateFlow(CallUi())
    private val now get()=ui.value
    private var job:Job?=null
    private var timer:Job?=null
    private var service:CallService?=null
    private var media:CallMedia?=null
    private var mesh:CallMesh?=null
    private var audio:CallAudio?=null
    private var owner=""
    private var resumeCamera=false
    private var answered=false
    private var busy=false
    private var cameraFaults=0
    private var cameraFaultAt=0L
    private fun change(block:(CallUi)->CallUi) { ui.update(block) }
    internal fun note(message:String)=change { it.copy(note=message) }
    private fun session(block:suspend CoroutineScope.()->Unit) {
        job?.cancel()
        job=scope.launch(Dispatchers.Main) {
            try { coroutineScope(block) }
            catch(e:Exception) { if(isActive) finish("failed",true) }
        }
    }
    internal fun dial(context:Context,peer:String,name:String,group:Boolean,video:Boolean,camera:Boolean,options:Options) {
        if(now.active) { context.startActivity(app.callIntent(now.id));return }
        val id=UUID.randomUUID().toString()
        val network=app.getSystemService(ConnectivityManager::class.java)
        val online=network?.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true
        owner=repo.auth.currentUserId().orEmpty()
        val photo=friends.friends.value?.find { it.id==peer }?.avatar
        ui.value=CallUi(id,name,peer,photo,group,video,status="Calling…",camera=camera,options=options)
        context.startActivity(app.callIntent(id))
        if(!online || owner.isBlank()) { finish(if(!online)"offline" else "unavailable");return }
        answered=false
        launchService()
    }
    private fun launchService() {
        app.channels(now.options)
        runCatching { ContextCompat.startForegroundService(app,Intent(app,CallService::class.java)) }
            .onFailure { finish("permission",true) }
    }
    internal fun foreground(host:CallService) {
        if(service===host)return
        service=host
        try { host.show(now,now.camera,false) } catch(_:Exception) { finish("permission",true);return }
        session {
            val id=now.id
            audio=CallAudio(app,{ routes,current->change { it.copy(routes=routes,route=current) } },{ interrupted->
                if(now.id==id&&now.active) {
                    change { it.copy(interrupted=interrupted) }
                    media?.mute(now.muted||interrupted)
                    mesh?.flags()
                }
            }).also { it.start(now.options.enabled("speaker",now.video)) }
            media=CallMedia(app,now.options,::cameraLost,
                ::stopShare,{ front->change { it.copy(front=front) } })
            change { it.copy(preview=media?.preview) }
            media?.mute(now.muted||now.interrupted)
            if(now.camera) camera(true)
            check(repo.auth.ensureFreshSession() && owner==repo.auth.currentUserId())
            var reply=if(answered) repo.rpc("accept",id)
                else repo.rpc("start",id,now.peer,buildJsonObject { put("video",now.video);put("group",now.group) })
            var nextTone=0L
            var lastReply=elapsedRealtime()
            while(reply.state=="calling"||reply.state=="ringing") {
                change { it.copy(status=if(reply.state=="ringing") "Ringing…" else "Calling…") }
                if(reply.state=="ringing" && elapsedRealtime()>=nextTone) {
                    runCatching { audio?.ringback() }
                    nextTone=elapsedRealtime()+4200
                }
                delay(600)
                // One slow answer on a weak signal must not cancel a ringing call.
                val next=runCatching { repo.rpc("poll",id) }.getOrNull()
                currentCoroutineContext().ensureActive()
                if(next!=null) { reply=next;lastReply=elapsedRealtime() }
                else if(elapsedRealtime()-lastReply>OFFLINE_LIMIT) error("offline")
            }
            audio?.quiet()
            if(reply.state!="accepted") { finish(reply.state);return@session }
            change { it.copy(status="Connecting…") }
            val links=CallMesh(app,this,repo,owner,id,checkNotNull(media),{now},::change,{ finish(it,it=="failed") })
            mesh=links
            links.run(reply)
        }
    }
    internal fun detached(host:CallService) { if(service===host) finish("failed",true) }
    /** Called on Firebase's worker thread. Never trust the push to open media or to identify the caller. */
    fun push(id:String,event:String) {
        if(runCatching { UUID.fromString(id) }.isFailure)return
        runCatching { runBlocking { withTimeout(8500) { withContext(Dispatchers.Main) {
            if(event=="stop") {
                app.alerts.cancel(id,INVITE)
                if(now.id==id && now.active) {
                    val state=repo.rpc("peek",id).state
                    if(state !in listOf("incoming","accepted")) finish(state)
                }
            } else if(event=="invite") incoming(id)
        } } } }
    }
    fun sync() {
        if(now.active) return
        scope.launch { runCatching { incoming(null) } }
    }
    @SuppressLint("MissingPermission")
    internal suspend fun incoming(id:String?) {
        if(now.active||busy)return
        busy=true
        try {
            if(!repo.auth.ensureFreshSession())return
            val r=repo.rpc(if(id==null)"current" else "peek",id)
            val remaining=r.str("left").toLongOrNull()?:return
            if(now.active || r.state!="incoming" || remaining<=0)return
            val options=app.options().first()
            if(now.active)return
            val key=r.str("id")
            val peer=r.str("peer")
            val group=r.str("group")=="true"
            val video=r.str("video")=="true"
            val friend=friends.friends.value?.find { it.id==peer }
            val title=if(group) "Group · "+r.str("name").ifBlank { "Meyouww" }
                else NicknameBook.nameFor(app,peer,r.str("name").ifBlank { "Meyouww" })
            owner=repo.auth.currentUserId()?:return
            ui.value=CallUi(key,title,peer,friend?.avatar,group,video,true,
                if(video)"Incoming video call" else "Incoming voice call",remaining=remaining,options=options)
            app.channels(options)
            val allowed=app.alerts.areNotificationsEnabled() &&
                app.alerts.getNotificationChannel(app.ringChannel(options)).importance!=NotificationManager.IMPORTANCE_NONE
            if(allowed) runCatching { app.alerts.notify(key,INVITE,app.notification(now,true)) }
            timer=scope.launch {
                delay(remaining)
                if(now.id==key && now.incoming) finish("missed")
            }
            session {
                if(allowed) repo.rpc("ring",key)
                while(isActive) {
                    delay(2000)
                    val state=runCatching { repo.rpc("peek",key).state }.getOrNull()?:continue
                    if(state!="incoming") { finish(state);return@session }
                }
            }
        } finally { busy=false }
    }
    internal fun accept(camera:Boolean) {
        if(!now.incoming||!now.active)return
        if(repo.auth.currentUserId()!=owner) { finish("unavailable");return }
        answered=true
        timer?.cancel()
        job?.cancel()
        app.alerts.cancel(now.id,INVITE)
        change { it.copy(incoming=false,status="Connecting…",camera=it.video&&camera) }
        launchService()
    }
    internal suspend fun hangup(id:String) {
        if(id.isEmpty())return
        // Saying no to a ringing call only says no to that: if another of your devices has answered, it goes on there.
        val op=if(now.id==id && !now.incoming)"end" else "decline"
        if(now.id==id && now.active) finish("ended")
        app.alerts.cancel(id,INVITE)
        runCatching { if(repo.auth.ensureFreshSession()) repo.rpc(op,id) }
    }
    internal fun end() { val id=now.id; scope.launch { hangup(id) } }
    private fun finish(reason:String,send:Boolean=false) {
        if(!now.active)return
        val s=now
        val status=when(reason) {
            "offline"->"No internet connection"
            "busy"->"Already on a call"
            "limited"->"Too many calls. Try again later."
            "missed"->if(s.incoming)"Missed call" else "No answer"
            "declined"->"Call declined"
            "cancelled"->"Call cancelled"
            "permission"->"Open the app and check call permissions"
            "failed"->"Connection failed. Try another network."
            "unavailable"->"Call unavailable. Check your account and chat."
            else->"Call ended"
        }
        ui.value=CallUi(id=s.id,name=s.name,peer=s.peer,photo=s.photo,finished=true,status=status)
        // Not for one that only rang here.
        if(!s.incoming) runCatching { CallBuzz.Over.on(app) }
        if(send) scope.launch { runCatching { repo.rpc("fail",s.id) } }
        timer?.cancel()
        job?.cancel()
        if(reason=="ended") runCatching { mesh?.broadcast("bye") }
        runCatching { mesh?.close() };mesh=null
        runCatching { media?.close() };media=null
        runCatching { audio?.close() };audio=null
        val host=service
        service=null
        host?.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)
        host?.stopSelf()
        app.alerts.cancel(s.id,INVITE)
        if(s.incoming && reason=="missed") runCatching { app.missed(s.id) }
        resumeCamera=false
    }
    internal fun mute() {
        if(!now.active || now.incoming)return
        change { it.copy(muted=!it.muted) }
        media?.mute(now.muted||now.interrupted)
        mesh?.flags()
        refresh()
    }
    private fun refresh() { runCatching { service?.show(now,now.camera,now.sharing) } }
    internal fun route(id:Int) { runCatching { audio?.select(id) }.onFailure { note("Audio output unavailable") } }
    internal fun look(look:Look) {
        media?.look=look
        change { it.copy(look=look) }
        scope.launch { runCatching { app.callStore.edit { it[androidx.datastore.preferences.core.stringPreferencesKey("look")]=look.label } } }
    }
    internal fun flip() { runCatching { media?.flip() }.onFailure { note("Camera unavailable") } }
    internal fun camera(on:Boolean) {
        if(now.sharing||!now.video||!now.active)return
        try {
            if(on) {
                service?.show(now,true,false)
                media?.capture()
            } else media?.stopCapture()
            change { it.copy(camera=on) }
        } catch(_:Exception) {
            media?.stopCapture()
            change { it.copy(camera=false,note="Camera unavailable. Check permissions or close other camera apps.") }
        }
        mesh?.flags()
        refresh()
    }
    /** A stalled encoder or another app can interrupt the camera for a moment. Reopen it before giving up. */
    private fun cameraLost() {
        val id=now.id
        if(!now.active || !now.camera || now.sharing)return
        if(elapsedRealtime()-cameraFaultAt>30000) cameraFaults=0
        cameraFaultAt=elapsedRealtime()
        val giveUp={ camera(false);note("Camera unavailable. Close other camera apps and retry.") }
        if(++cameraFaults>3) { giveUp();return }
        scope.launch {
            delay(500L*cameraFaults)
            if(now.id==id && now.active && now.camera && !now.sharing) runCatching { media?.capture() }.onFailure { giveUp() }
        }
    }
    internal fun share(result:Intent) {
        if(now.since==0L||!now.video||now.sharing)return
        resumeCamera=now.camera
        try {
            change { it.copy(sharing=true,camera=false) }
            checkNotNull(service).show(now,resumeCamera,true)
            media?.capture(result)
            mesh?.flags()
        } catch(_:Exception) { stopShare();note("Screen sharing could not start") }
    }
    internal fun stopShare() {
        if(!now.sharing)return
        media?.stopCapture()
        change { it.copy(sharing=false) }
        camera(resumeCamera)
        resumeCamera=false
    }
    internal fun requestVideo() {
        if(now.group) { note("Start a new group video call for everyone to opt in.");return }
        change { it.copy(asking=true,note="Waiting for video permission") }
        mesh?.broadcast("video?")
    }
    internal fun allowVideo(ok:Boolean) {
        change { it.copy(request=false,video=ok||it.video) }
        mesh?.broadcast(if(ok)"video+" else "video-")
    }
    internal fun react(text:String) {
        if(text !in reactions || !now.options.enabled("reactions"))return
        mesh?.broadcast(text)
        change { it.reacted(text) }
    }
}
