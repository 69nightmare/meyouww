package com.meyouww.core.calls

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import javax.inject.Inject

internal const val ACTIVE=8031
internal const val INVITE=8032
internal const val LIVE="calls_live"
internal fun Context.ringChannel(options:Options):String {
    val vibrate=options.enabled("vibrate")
    val legacy="calls_ring_"+(options.ringtone.orEmpty()+vibrate).hashCode()
    if(!options.ringtone.isNullOrBlank()) return legacy
    // Android freezes channel sounds. Preserve a user's muted or customized legacy channel.
    val old=alerts.getNotificationChannel(legacy)
    if(old!=null && (old.importance!=NotificationManager.IMPORTANCE_HIGH ||
        old.sound!=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ||
        old.shouldVibrate()!=vibrate || (Build.VERSION.SDK_INT>=30 && old.hasUserSetSound()))) return legacy
    return "calls_meyouww_v2_$vibrate"
}
internal fun Context.ringSound(options:Options):Uri =
    options.ringtone?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        ?:Uri.parse("android.resource://$packageName/raw/meyouww_ring")
internal fun Context.callIntent(id:String,action:String="open")=Intent(this,CallActivity::class.java)
    .setAction(action).putExtra("room",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
internal fun Context.action(id:String,event:String):PendingIntent {
    val broadcast=event in listOf("end","mute","stopShare")
    val intent=if(broadcast) Intent(this,CallAction::class.java).setAction(event).putExtra("room",id) else callIntent(id,event)
    intent.data=Uri.fromParts("meyouww-call",id,null)
    val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    return if(broadcast) PendingIntent.getBroadcast(this,0,intent,flags) else PendingIntent.getActivity(this,0,intent,flags)
}
internal val Context.alerts get()=getSystemService(NotificationManager::class.java)!!
internal fun Context.channels(options:Options) {
    alerts.createNotificationChannel(NotificationChannel(LIVE,"Ongoing calls",NotificationManager.IMPORTANCE_LOW))
    alerts.createNotificationChannel(NotificationChannel("calls_missed","Missed calls",NotificationManager.IMPORTANCE_DEFAULT))
    alerts.createNotificationChannel(NotificationChannel(ringChannel(options),"Incoming calls",NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(options.enabled("vibrate"))
        setSound(ringSound(options),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
        lockscreenVisibility=Notification.VISIBILITY_PRIVATE
    })
}
internal fun Context.notification(s:CallUi,incoming:Boolean):Notification {
    val who=Person.Builder().setName(s.name.ifBlank { "Meyouww" }).setImportant(true).build()
    val builder=NotificationCompat.Builder(this,if(incoming)ringChannel(s.options) else LIVE)
        .setSmallIcon(android.R.drawable.sym_call_incoming).setContentTitle(s.name)
        .setContentText(if(s.sharing) "Sharing your screen" else s.status)
        .setContentIntent(action(s.id,"open")).setOngoing(true).setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setCategory(NotificationCompat.CATEGORY_CALL)
    if(incoming) {
        builder.setStyle(NotificationCompat.CallStyle.forIncomingCall(who,action(s.id,"end"),action(s.id,"answer")).setIsVideo(s.video))
            .setPriority(NotificationCompat.PRIORITY_MAX).setTimeoutAfter(s.remaining.coerceIn(1,45000))
            // Android decides between lock-screen launch and a heads-up call alert.
            .setFullScreenIntent(action(s.id,"ring"),true)
    } else {
        builder.setStyle(NotificationCompat.CallStyle.forOngoingCall(who,action(s.id,"end")))
            .addAction(android.R.drawable.ic_lock_silent_mode,if(s.muted)"Unmute" else "Mute",action(s.id,"mute"))
        if(s.sharing) builder.addAction(android.R.drawable.ic_menu_close_clear_cancel,"Stop sharing",action(s.id,"stopShare"))
    }
    return builder.build().also { if(incoming) it.flags=it.flags or Notification.FLAG_INSISTENT }
}
@SuppressLint("MissingPermission")
internal fun Context.missed(id:String) {
    alerts.notify(id,8033,NotificationCompat.Builder(this,"calls_missed")
        .setSmallIcon(android.R.drawable.sym_call_missed).setContentTitle("Missed Meyouww call")
        .setContentText("Open your chats to call back").setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(this,0,packageManager.getLaunchIntentForPackage(packageName)!!,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
}

@AndroidEntryPoint
class CallAction:BroadcastReceiver() {
    @Inject lateinit var calls:CallManager
    override fun onReceive(context:Context,intent:Intent) {
        val id=intent.getStringExtra("room")?:return
        val pending=goAsync()
        calls.scope.launch {
            try {
                if(intent.action=="end") calls.hangup(id)
                else if(calls.ui.value.id==id) when(intent.action) {
                    "mute"->calls.mute()
                    "stopShare"->calls.stopShare()
                }
            } finally { pending.finish() }
        }
    }
}

/** What the system lets a call go on doing while another app is open. */
internal fun serviceTypes(camera:Boolean,screen:Boolean,call:Boolean):Int {
    val types=if(Build.VERSION.SDK_INT>=30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
        (if(camera) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0) else 0
    val share=if(screen && Build.VERSION.SDK_INT>=29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
    return types or share or if(call && Build.VERSION.SDK_INT>=29) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
}

@AndroidEntryPoint
class CallService:Service() {
    @Inject lateinit var calls:CallManager
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        val s=calls.ui.value
        if(s.id.isEmpty() || s.incoming || s.finished) { stopSelf();return START_NOT_STICKY }
        calls.foreground(this)
        return START_NOT_STICKY
    }
    internal fun show(s:CallUi,camera:Boolean,screen:Boolean) {
        // As a phone call where the phone allows it. A refusal must not cost the call.
        try { ServiceCompat.startForeground(this,ACTIVE,notification(s,false),serviceTypes(camera,screen,call=true)) }
        catch(_:SecurityException) { ServiceCompat.startForeground(this,ACTIVE,notification(s,false),serviceTypes(camera,screen,call=false)) }
    }
    override fun onDestroy() {
        calls.detached(this)
        super.onDestroy()
    }
}
