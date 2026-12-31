package com.meyouww.core.calls

import android.content.res.Configuration
import android.os.SystemClock.elapsedRealtime
import android.view.TextureView
import android.graphics.SurfaceTexture
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.meyouww.core.designsystem.component.*
import com.meyouww.core.designsystem.theme.SkySystemBars
import kotlinx.coroutines.delay
import org.webrtc.*

/** A TextureView can be clipped, moved and stacked by Compose, including while in PiP. */
/**
 * Does filling [box] cut most of a picture off: someone holding their phone sideways, seen on an upright one, or the
 * other way round? Then all of it is shown. The same line as on the website.
 */
internal fun showWhole(picture:Float,box:Float)=picture>0f && box>0f && maxOf(picture,box)/minOf(picture,box)>1.75f
@Composable internal fun Video(feed:Feed,mirror:Boolean,modifier:Modifier,fit:Boolean=false) {
    val egl=remember(feed) { EglRenderer("Meyouww") }
    val sink=remember(feed) { VideoSink { egl.onFrame(it) } }
    DisposableEffect(feed) {
        egl.init(CallMedia.egl.eglBaseContext,EglBase.CONFIG_PLAIN,GlRectDrawer())
        feed.add(sink)
        onDispose { feed.remove(sink);egl.release() }
    }
    BoxWithConstraints(modifier.background(Color.Black),contentAlignment=Alignment.Center) {
        val ratio=feed.shape
        val whole=ratio>0f && (fit || constraints.hasBoundedHeight && showWhole(ratio,constraints.maxWidth.toFloat()/constraints.maxHeight.coerceAtLeast(1)))
        key(feed) {
            AndroidView(factory={ context->
                TextureView(context).apply {
                    surfaceTextureListener=object:TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface:SurfaceTexture,w:Int,h:Int) {
                            egl.setLayoutAspectRatio(w.toFloat()/h)
                            egl.createEglSurface(surface)
                        }
                        override fun onSurfaceTextureSizeChanged(surface:SurfaceTexture,w:Int,h:Int) { egl.setLayoutAspectRatio(w.toFloat()/h) }
                        override fun onSurfaceTextureUpdated(surface:SurfaceTexture) {}
                        override fun onSurfaceTextureDestroyed(surface:SurfaceTexture):Boolean {
                            egl.releaseEglSurface { surface.release() }
                            return false
                        }
                    }
                }
            },update={ egl.setMirror(mirror) },modifier=if(whole)Modifier.aspectRatio(ratio) else Modifier.fillMaxSize())
        }
    }
}
@Composable internal fun FloatingFeed(feed:Feed,mirror:Boolean,onTap:()->Unit,onDouble:()->Unit=onTap) {
    // It never covers the buttons at the bottom.
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(start=14.dp,end=14.dp,top=14.dp,bottom=126.dp)) {
        // Upright like the phone, or lying down when it is turned.
        val wide=feed.shape>1f
        val w=if(wide)minOf(168.dp,maxWidth*0.44f) else minOf(118.dp,maxWidth*0.34f,maxHeight*0.36f)
        val h=if(wide)w/feed.shape.coerceIn(1.2f,1.78f) else minOf(w*1.42f,maxHeight*0.52f)
        val right=with(LocalDensity.current) { (maxWidth-w).roundToPx() }
        val bottom=with(LocalDensity.current) { (maxHeight-h).roundToPx() }
        var pos by remember(right,bottom) { mutableStateOf(Offset(right.toFloat(),0f)) }
        Video(feed,mirror,Modifier.offset { IntOffset(pos.x.toInt(),pos.y.toInt()) }.size(w,h)
            .clip(RoundedCornerShape(22.dp)).border(2.dp,Color.White.copy(.6f),RoundedCornerShape(22.dp))
            .pointerInput(right,bottom) {
                detectDragGestures(onDragEnd={ pos=Offset(if(pos.x>right/2)right.toFloat() else 0f,if(pos.y>bottom/2)bottom.toFloat() else 0f) }) { c,d->
                    c.consume()
                    pos=Offset((pos.x+d.x).coerceIn(0f,right.toFloat()),(pos.y+d.y).coerceIn(0f,bottom.toFloat()))
                }
            }.pointerInput(onTap,onDouble) { detectTapGestures(onTap={onTap()},onDoubleTap={onDouble()}) })
    }
}
private val glass=Color(0xd0382b50)
@Composable internal fun CallScreen(s:CallUi,calls:CallManager,pip:Boolean,accept:(Boolean)->Unit,minimize:()->Unit,
    camera:()->Unit,share:()->Unit,self:Self=Self(),turn:()->Unit={}) {
    var menu by remember { mutableStateOf("") }
    var controls by remember { mutableStateOf(true) }
    var swap by remember { mutableStateOf(false) }
    var tray by remember { mutableStateOf(false) }
    var time by remember { mutableLongStateOf(elapsedRealtime()) }
    val remote=s.members.firstOrNull { it.video }
    val local=if(s.camera)s.preview else null
    val grid=s.group && s.members.isNotEmpty() && !pip
    LaunchedEffect(s.since) { while(true) {time=elapsedRealtime();delay(1000)} }
    // Said and read. What is about the camera stays until the camera runs; what waits for an answer, until it comes.
    LaunchedEffect(s.note,s.asking) { if(s.note.isNotBlank() && !s.asking && !aboutCamera(s.note)) { delay(8000);calls.note("") } }
    LaunchedEffect(controls,remote?.id,s.since,menu,tray) {
        if(controls&&remote!=null&&s.since>0&&menu.isEmpty()&&!tray) { delay(5500);controls=false }
    }
    // Your own picture fills the screen while it rings, theirs once it arrives. Otherwise the sky shows.
    val mirrored=local!=null && remote==null && !grid && s.since==0L
    val pictured=!grid && (remote!=null || mirrored)
    // Your own small picture stands in the corner, so the words keep to the other side.
    val beside=!grid && !mirrored && (remote!=null || local!=null)
    val spent=if(s.since>0) duration(((time-s.since)/1000).coerceAtLeast(0)).removePrefix("00:") else ""
    val extra=listOfNotNull(if(s.muted)"You’re muted" else null,if(!s.group&&s.members.any {it.muted})"Muted on their side" else null,
            if(s.poor)"Weak signal" else null,
            if(s.sharing)"Sharing screen" else if(s.members.any{it.shared})"Screen share" else null,
            if(s.interrupted)"Audio paused" else null).joinToString(" · ")
    if(pictured||pip) SkySystemBars(light=true) else SkySystemBars()
    val open=controls || remote==null || grid || s.incoming || s.finished || s.since==0L || s.sharing || s.phase==Phase.Lost
    Box((if(pictured||pip)Modifier.fillMaxSize().background(night) else Modifier.fillMaxSize().kasukabeBackdrop(garden=true))
        .pointerInput(Unit){detectTapGestures(onTap={controls=!controls},onDoubleTap={swap=!swap})}) {
        // Behind the words here, and never over a face.
        if(!pictured&&!pip) Snowfall()
        if(grid) {
            LazyVerticalGrid(GridCells.Adaptive(158.dp),Modifier.fillMaxSize().safeDrawingPadding().padding(top=116.dp,bottom=122.dp,start=6.dp,end=6.dp)) {
                items(s.members,key={it.id}) { m->
                    Box(Modifier.padding(3.dp).aspectRatio(.83f).clip(RoundedCornerShape(26.dp)).background(glass),contentAlignment=Alignment.Center) {
                        if(m.video) Video(m.feed,false,Modifier.fillMaxSize(),m.shared)
                        else PersonAvatar(m.name.take(1),m.id.hashCode(),size=72.dp)
                        Text(m.name+if(m.muted)" · Muted" else "",Modifier.align(Alignment.BottomCenter).padding(8.dp).background(glass,CircleShape).padding(horizontal=12.dp,vertical=5.dp),
                            color=Color.White,style=MaterialTheme.typography.labelLarge,maxLines=1)
                    }
                }
            }
        } else if(remote!=null && (!swap||local==null||pip)) Video(remote.feed,false,Modifier.fillMaxSize(),remote.shared)
        else if(remote!=null || mirrored&&!pip) Video(local!!,s.front,Modifier.fillMaxSize())
        else if(pip) Box(Modifier.align(Alignment.Center)) { PersonAvatar(s.name.take(1),s.peer.hashCode(),photo=s.photo,size=72.dp) }
        if(pip) {
            // The small window over other apps: them, and you in its corner, away from the phone's own buttons at the top.
            if(local!=null) Video(local,s.front,Modifier.align(Alignment.BottomEnd).padding(6.dp).fillMaxWidth(if(local.shape>1f).42f else .34f).aspectRatio(if(local.shape>1f)1.4f else .72f)
                .clip(RoundedCornerShape(12.dp)).border(1.5.dp,Color.White.copy(.75f),RoundedCornerShape(12.dp)))
            Floating(s.reaction,s.stamp,Modifier.matchParentSize())
            return@Box
        }
        if(pictured&&open) Box(Modifier.fillMaxWidth().height(210.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(.6f),Color.Transparent))))
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().padding(top=6.dp)) {
                if(open&&!s.incoming&&!s.finished) SkyIconButton(SkyIcons.Down,"Minimize",minimize,Modifier.align(Alignment.TopStart).padding(start=14.dp,top=4.dp),SkyIconSize.Small,SkyIconTone.Glass)
                if(open) Box(Modifier.fillMaxWidth().padding(top=if(beside)60.dp else 14.dp)) { CallHead(s,spent,extra,pictured,beside) { calls.note("") } }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if(mirrored) PersonAvatar(s.name.take(1),s.peer.hashCode(),Modifier.align(Alignment.TopCenter).padding(top=16.dp).border(4.dp,Color.White,CircleShape),size=92.dp,photo=s.photo)
                else if(!grid&&!pictured) {
                    Strung(s,self,beside)
                    WhityWaits(s)
                }
            }
            if(open) Column(Modifier.fillMaxWidth().padding(bottom=16.dp,top=8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(s.incoming) IncomingKeys(s,calls::end,accept)
                else if(s.finished) SkyButton("Back to chat",onClick=minimize)
                else {
                    if(s.sharing) SkyButton("Stop sharing",onClick=calls::stopShare)
                    if(s.filter==Filter.Treats) SkyChip("🍪 You ${s.treats} · ${s.theirTreats} ${s.name}")
                    if(tray&&s.camera&&!s.sharing) FilterTray(s.filter,s.snow,!s.group&&remote!=null,calls::filter,calls::snow,calls::booth)
                    CallDock {
                        CallKey(SkyIcons.Speaker,"Sound","Audio output") {menu="Audio output"}
                        CallKey(SkyIcons.Mic,if(s.muted)"Unmute" else "Mute",if(s.muted)"Unmute" else "Mute",s.muted,action=calls::mute)
                        if(s.video&&!s.sharing)CallKey(SkyIcons.VideoCall,"Camera",if(s.camera)"Camera off" else "Camera on",!s.camera,action=camera)
                        if(s.camera&&!s.sharing)CallKey(SkyIcons.FlipCamera,"Switch","Switch camera",action=calls::flip)
                        if(s.camera&&!s.sharing)CallKey(SkyIcons.Sticker,"Whity","Whity filters",tray) {tray=!tray}
                        CallKey(SkyIcons.More,"More","More options") {menu="More options"}
                        CallKey(SkyIcons.HangUp,"End","End call",end=true,action=calls::end)
                    }
                }
            }
        }
        // Above everything but the menus: it can be dragged over the words, never under them.
        if(local!=null&&!mirrored) {
            val flipped=swap && !s.group && remote!=null
            FloatingFeed(if(flipped)remote.feed else local,!flipped&&s.front,{controls=true},{ swap=!swap })
        }
        Floating(s.reaction,s.stamp,Modifier.matchParentSize())
        BoothCount(s.booth,Modifier.matchParentSize())
    }
    if(pip)return
    if(s.boothAsked) AlertDialog(onDismissRequest={calls.boothAnswer(false)},title={Text("Photo booth?")},
        text={Text(s.name+" wants to take four photos of you both. The strip goes into your chat, only for the two of you.")},confirmButton={TextButton({calls.boothAnswer(true)}){Text("Say cheese")}},
        dismissButton={TextButton({calls.boothAnswer(false)}){Text("Not now")}})
    if(s.request) AlertDialog(onDismissRequest={calls.allowVideo(false)},title={Text("Switch to video?")},
        text={Text("Your camera stays off until you turn it on.")},confirmButton={TextButton({calls.allowVideo(true)}){Text("Allow")}},
        dismissButton={TextButton({calls.allowVideo(false)}){Text("Stay on voice")}})
    if(menu.isNotEmpty()) AlertDialog(onDismissRequest={menu=""},title={Text(menu)},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when(menu) {
                "Audio output"->s.routes.forEach { route->TextButton({calls.route(route.id);menu=""}) { Text(route.title+if(s.route==route.title)" ✓" else "") } }
                "Share your screen?"->{
                    Text("Others may see notifications, passwords and anything you open. Choose a single app when possible. Sharing replaces your camera.")
                    Button({menu="";share()}) { Text("Choose what to share") }
                }
                else->{
                    if(s.since>0) {
                        if(s.video&&!pip) TextButton({menu="";turn()}) { Text(if(LocalConfiguration.current.orientation==Configuration.ORIENTATION_LANDSCAPE)"Turn upright" else "Turn sideways") }
                        if(s.video&&!s.sharing) TextButton({menu="Share your screen?"}) { Text("Share screen") }
                        if(s.video&&!s.sharing) {
                            Text("Camera colours",style=MaterialTheme.typography.titleMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                Look.entries.forEach { look-> FilterChip(s.look==look,{calls.look(look)},{Text(look.label)}) }
                            }
                        }
                        if(!s.video&&!s.asking&&!s.group) TextButton({calls.requestVideo();menu=""}) {Text("Request video")}
                        if(s.options.enabled("reactions")) Row(Modifier.horizontalScroll(rememberScrollState())) {
                            reactions.forEach { r->IconButton({calls.react(r);menu=""}) {
                                if(r=="whity") Image(painterResource(com.meyouww.core.designsystem.R.drawable.whity_teddy),"Send a Whity hug")
                                else Text(r,fontSize=23.sp)
                            } }
                        }
                        Text("Connection",style=MaterialTheme.typography.titleMedium)
                        if(s.video) Text("Target · "+s.quality.height+"p")
                        if(s.trouble.isNotBlank()) Text("Your camera last stopped: "+s.trouble,style=MaterialTheme.typography.bodySmall)
                        if(!s.relayReady) Text("Relay unavailable. Direct connections only.")
                        s.members.forEach { m->m.stats?.let { st->
                            Text(m.name+" · "+(if(st.relay)"Relayed" else "Direct")+" · "+st.bytes/1000000+" MB")
                            if(st.opus) Text("Opus · 48 kHz",style=MaterialTheme.typography.bodySmall)
                            if(s.video) {
                                val resolution=st.pixels?.let { " · ${it}p" }.orEmpty()
                                if(s.camera || s.sharing) Text("Sending ${st.sentFps?:"—"} fps$resolution",style=MaterialTheme.typography.bodySmall)
                                val held=when(st.held) { "bandwidth"->"Picture held back by the connection";"cpu"->"Picture held back by this phone";else->null }
                                if((s.camera || s.sharing) && held!=null) Text(held,style=MaterialTheme.typography.bodySmall)
                                if(m.video) Text("Receiving ${st.receivedFps?:"—"} fps",style=MaterialTheme.typography.bodySmall)
                            }
                        } }
                    }
                }
            }
        }
    },confirmButton={TextButton({menu=""}){Text("Close")}})
}
