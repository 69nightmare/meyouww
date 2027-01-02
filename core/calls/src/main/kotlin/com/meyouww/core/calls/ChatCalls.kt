package com.meyouww.core.calls

import android.content.Context
import android.media.RingtoneManager
import android.provider.Settings
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meyouww.core.designsystem.component.SkyIcons
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.time.*
import java.time.format.DateTimeFormatter

val LocalCalls=staticCompositionLocalOf<CallManager?> { null }
@Composable fun InCall()=LocalCalls.current?.ui?.collectAsStateWithLifecycle()?.value?.active==true

@Composable fun CallOverlay(calls:CallManager) {
    val s by calls.ui.collectAsStateWithLifecycle()
    val ctx=LocalContext.current
    if(!s.active)return
    fun open()=ctx.startActivity(ctx.callIntent(s.id))
    val remote=s.members.firstOrNull { it.video }
    if(remote!=null) FloatingFeed(remote.feed,false,::open)
    if(s.incoming) {
        Surface(onClick=::open,modifier=Modifier.fillMaxWidth().safeDrawingPadding().padding(10.dp),
            shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.primaryContainer,shadowElevation=5.dp) {
            Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(s.name+" · "+s.status,Modifier.weight(1f))
                TextButton({calls.end()}){Text("Decline")}
                Button(::open){Text("Open")}
            }
        }
    }
}

@Composable private fun dialer(peer:String,name:String,group:Boolean): (Boolean)->Unit {
    val ctx=LocalContext.current
    val calls=LocalCalls.current
    val permit=permissionGate()
    val opts by remember(ctx) { ctx.options() }.collectAsStateWithLifecycle(Options())
    var confirm by remember(peer) { mutableStateOf<Boolean?>(null) }
    fun launch(video:Boolean) {
        val camera=video&&opts.enabled("camera")
        permit(camera) { calls?.dial(ctx,peer,name,group,video,camera,opts) }
    }
    confirm?.let { video->
        AlertDialog(onDismissRequest={confirm=null},title={Text("Call the group?")},
            text={Text("Everyone available in this group will ring at once. Each participant connects directly and can see your network address. Large groups use more data.")},
            confirmButton={Button({confirm=null;launch(video)}) {Text("Call group")}},
            dismissButton={TextButton({confirm=null}){Text("Cancel")}})
    }
    return { video->
        val s=calls?.ui?.value
        if(s!=null && s.active) ctx.startActivity(ctx.callIntent(s.id))
        else if(group)confirm=video else launch(video)
    }
}
@Composable fun CallButtons(peer:String?,name:String,group:Boolean) {
    if(peer.isNullOrBlank()||LocalCalls.current==null)return
    val dial=dialer(peer,name,group)
    IconButton({dial(false)}) { Icon(SkyIcons.Handset,"Voice call") }
    IconButton({dial(true)}) { Icon(SkyIcons.VideoCall,"Video call") }
}

/** The same two, as round buttons in the colours of the card they stand on. */
@Composable fun CallCoins(peer:String,name:String,ink:androidx.compose.ui.graphics.Color,face:androidx.compose.ui.graphics.Color) {
    if(LocalCalls.current==null)return
    val dial=dialer(peer,name,false)
    listOf(false to SkyIcons.Handset,true to SkyIcons.VideoCall).forEach { (video,icon)->
        Box(Modifier.size(46.dp).clip(CircleShape).background(face).clickable(role=androidx.compose.ui.semantics.Role.Button) { dial(video) },contentAlignment=Alignment.Center) {
            Icon(icon,if(video)"Video call "+name else "Call "+name,Modifier.size(21.dp),tint=ink)
        }
    }
}

/** A call that is over, as the server remembers it (the last hundred with this person or group). */
data class PastCall(val id:String,val at:Long,val outgoing:Boolean,val video:Boolean,val state:String,val seconds:Long) {
    /** They rang and nobody answered. */
    val missed get()=state=="missed" && !outgoing
}
/** The calls with this person or group, newest first; empty until they are known. Looks again when a call ends. */
@Composable fun rememberPastCalls(peer:String?,group:Boolean):List<PastCall> {
    val calls=LocalCalls.current
    var list by remember(peer) { mutableStateOf<List<PastCall>>(emptyList()) }
    if(calls==null || peer.isNullOrBlank())return list
    val active by calls.ui.collectAsStateWithLifecycle()
    LaunchedEffect(peer,active.active) {
        if(!active.active) runCatching {
            val r=calls.repo.rpc("history",peer=peer,arg=buildJsonObject { put("group",group) })
            check(r.state=="ok")
            list=r.rows("items").mapNotNull { row->
                val at=runCatching { Instant.parse(row.str("created")).toEpochMilli() }.getOrNull()?:return@mapNotNull null
                PastCall(row.str("id"),at,row.str("outgoing")=="true",row.str("video")=="true",row.state,row.str("seconds").toDoubleOrNull()?.toLong()?:0)
            }
        }
    }
    return list
}
/** How long we have talked: in all, the longest call, and the last six months ("2027-01" to seconds), this one last. */
data class CallTimes(val seconds:Long,val longest:Long,val voice:Int,val video:Int,val months:List<Pair<String,Long>>)
@Composable fun rememberCallTimes(peer:String?,group:Boolean):CallTimes? {
    val calls=LocalCalls.current
    var times by remember(peer) { mutableStateOf<CallTimes?>(null) }
    if(calls==null || peer.isNullOrBlank())return times
    val active by calls.ui.collectAsStateWithLifecycle()
    LaunchedEffect(peer,active.active) { if(!active.active) runCatching { calls.repo.times(peer,group) }.getOrNull()?.let { times=it } }
    return times
}
/** Calls this person or group. */
@Composable fun rememberDial(peer:String,name:String,group:Boolean):(Boolean)->Unit=dialer(peer,name,group)

/** While a call with them is on: the way back to it. */
@Composable fun OngoingCall() {
    val calls=LocalCalls.current?:return
    val ctx=LocalContext.current
    val active by calls.ui.collectAsStateWithLifecycle()
    if(!active.active)return
    Surface(onClick={ctx.startActivity(ctx.callIntent(active.id))},modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=3.dp),
        color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(horizontal=14.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(SkyIcons.Handset,null)
            Text("Return to "+active.name+" · "+active.status,Modifier.padding(horizontal=10.dp).weight(1f),maxLines=1,style=MaterialTheme.typography.labelLarge)
            Icon(SkyIcons.Next,"Resume call")
        }
    }
}

@Composable fun CallHistory(peer:String,name:String,group:Boolean) {
    val calls=LocalCalls.current?:return
    val ctx=LocalContext.current
    val active by calls.ui.collectAsStateWithLifecycle()
    val dial=dialer(peer,name,group)
    var history by remember(peer) { mutableStateOf<List<JsonObject>>(emptyList()) }
    var show by remember(peer) { mutableStateOf(false) }
    var failed by remember(peer) { mutableStateOf(false) }
    val fmt=remember { DateTimeFormatter.ofPattern("d MMM · h:mm a").withZone(ZoneId.systemDefault()) }
    LaunchedEffect(peer,active.active,show) {
        if(!active.active) runCatching {
            val r=calls.repo.rpc("history",peer=peer,arg=buildJsonObject { put("group",group) })
            check(r.state=="ok")
            history=r.rows("items")
            failed=false
        }.onFailure { failed=true }
    }
    fun summary(row:JsonObject):String {
        val kind=if(row.str("video")=="true")"video" else "voice"
        val where=if(row.str("outgoing")=="true")"Outgoing" else "Incoming"
        val status=when(row.state) {
            "ended"->duration(row.str("seconds").toLongOrNull()?:0)
            "missed"->if(where=="Outgoing")"No answer" else "Missed"
            else->row.state.replaceFirstChar { it.uppercase() }
        }
        return where+" "+kind+" · "+status
    }
    if(active.active || history.isNotEmpty()) {
        Surface(onClick={if(active.active)ctx.startActivity(ctx.callIntent(active.id)) else show=true},
            modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=3.dp),
            color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(22.dp)) {
            Row(Modifier.padding(horizontal=14.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(if(active.active) SkyIcons.Handset else SkyIcons.Clock,null)
                Text(if(active.active)"Return to "+active.name+" · "+active.status else summary(history.first()),
                    Modifier.padding(horizontal=10.dp).weight(1f),maxLines=1,style=MaterialTheme.typography.labelLarge)
                Icon(SkyIcons.Next,if(active.active)"Resume call" else "Call history")
            }
        }
    }
    if(show) AlertDialog(onDismissRequest={show=false},title={Text("Calls · "+name)},text={
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(failed)item { Text("Could not refresh calls") }
            items(history,key={it.str("id")}) { row->
                Card {
                    Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(summary(row),color=if(row.state=="missed")MaterialTheme.colorScheme.error else LocalContentColor.current)
                            Text(runCatching { fmt.format(Instant.parse(row.str("created"))) }.getOrDefault(""),style=MaterialTheme.typography.labelMedium)
                        }
                        IconButton({show=false;dial(row.str("video")=="true")}) {
                            Icon(if(row.str("video")=="true")SkyIcons.VideoCall else SkyIcons.Handset,"Call back")
                        }
                    }
                }
            }
        }
    },confirmButton={TextButton({show=false}){Text("Close")}})
}

@Composable fun CallSettings() {
    val calls=LocalCalls.current?:return
    val ctx=LocalContext.current
    var open by remember { mutableStateOf(false) }
    val stream=remember(ctx){ctx.options()}
    val opt by stream.collectAsStateWithLifecycle(Options())
    val scope=rememberCoroutineScope()
    val ringtone=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r->
        if(r.resultCode==android.app.Activity.RESULT_OK) {
            val uri=r.data?.let { androidx.core.content.IntentCompat.getParcelableExtra(it,RingtoneManager.EXTRA_RINGTONE_PICKED_URI,android.net.Uri::class.java) }
            scope.launch { ctx.callStore.edit { it[stringPreferencesKey("ringtone")]=uri?.toString().orEmpty() } }
        }
    }
    FilledTonalButton({open=true},Modifier.fillMaxWidth()) {
        Icon(SkyIcons.Handset,null)
        Text("Calls",Modifier.padding(start=10.dp))
    }
    if(!open)return
    var stats by remember { mutableStateOf<JsonObject?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { stats=calls.repo.rpc("history")["stats"]!!.jsonObject }.onFailure { failed=true } }
    AlertDialog(onDismissRequest={open=false},title={Text("Calls")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            if(android.os.Build.VERSION.SDK_INT>=34) {
                var allowed by remember { mutableStateOf(ctx.alerts.canUseFullScreenIntent()) }
                androidx.lifecycle.compose.LifecycleResumeEffect(ctx) {
                    allowed=ctx.alerts.canUseFullScreenIntent()
                    onPauseOrDispose { }
                }
                Text("Lock screen",style=MaterialTheme.typography.titleMedium)
                Text(if(allowed) "Full-screen calls allowed" else "Allow full-screen alerts to see calls when your phone is locked.",
                    style=MaterialTheme.typography.bodySmall)
                TextButton({
                    val pkg=android.net.Uri.parse("package:"+ctx.packageName)
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,pkg)) }
                        .onFailure { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,pkg)) }
                }) { Text("Full-screen calls") }
            }
            Text("Video quality · "+opt.quality,style=MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                (listOf("Auto")+Quality.entries.map { it.label }).forEach { label->
                    FilterChip(opt.quality==label,{scope.launch { ctx.callStore.edit { it[stringPreferencesKey("quality")]=label } }},{Text(label)})
                }
            }
            Text("Camera colours · "+opt.look.label,style=MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Look.entries.forEach { look->
                    FilterChip(opt.look==look,{scope.launch { ctx.callStore.edit { it[stringPreferencesKey("look")]=look.label } }},{Text(look.label)})
                }
            }
            Text("Auto is 720p at 30 fps. Full HD and 60 fps need a compatible camera and a strong connection, and warm the phone up.",style=MaterialTheme.typography.bodySmall)
            listOf("smooth" to "Prefer 60 fps","camera" to "Start video with camera on","speaker" to "Prefer speaker","noise" to "Noise suppression",
                "echo" to "Echo cancellation","pip" to "Picture-in-picture","vibrate" to "Vibrate on ring",
                "animations" to "Heart animations","reactions" to "Live reactions").forEach { (key,label)->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f))
                    Switch(opt.enabled(key,key!="speaker" && key!="smooth"),{v->scope.launch {ctx.callStore.edit { it[booleanPreferencesKey(key)]=v }}})
                }
            }
            Text(if(opt.ringtone.isNullOrBlank()) "Ringtone · Meyouww" else "Ringtone · Custom")
            if(!opt.ringtone.isNullOrBlank()) TextButton({
                scope.launch { ctx.callStore.edit { it.remove(stringPreferencesKey("ringtone")) } }
            }) { Text("Use Meyouww ringtone") }
            TextButton({ringtone.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_RINGTONE)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false))}){Text("Incoming ringtone")}
            TextButton({
                ctx.channels(opt)
                ctx.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID,ctx.ringChannel(opt)))
            }) { Text("Call notifications") }
            HorizontalDivider()
            Text("Call time",style=MaterialTheme.typography.titleMedium)
            stats?.let { st->
                fun d(k:String)=duration(st.str(k).toLongOrNull()?:0)
                Text("Today "+d("today")+"  ·  Week "+d("week")+"\nTotal "+d("seconds")+"  ·  Longest "+d("longest")+
                    "\n"+st.str("voice")+" voice  ·  "+st.str("video")+" video")
            }
            if(failed)Text("Connect to refresh your statistics")
            Text("Changes apply on your next call. Media is encrypted in transit. Other participants may see your IP address. Screen sharing can expose notifications and other apps. Check More options in a call for connection and data use.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton({open=false}){Text("Done")}})
}
