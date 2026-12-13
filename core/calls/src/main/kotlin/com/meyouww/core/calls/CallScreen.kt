package com.meyouww.core.calls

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.meyouww.core.designsystem.component.*
import kotlinx.coroutines.delay
import org.webrtc.*

/** A TextureView can be clipped, moved and stacked by Compose, including while in PiP. */
@Composable internal fun Video(feed:Feed,mirror:Boolean,modifier:Modifier,fit:Boolean=false) {
    var ratio by remember(feed) { mutableFloatStateOf(0f) }
    val egl=remember(feed) { EglRenderer("Meyouww") }
    val sink=remember(feed) { VideoSink { frame->
        if(fit && frame.rotatedHeight>0) {
            val aspect=frame.rotatedWidth.toFloat()/frame.rotatedHeight
            if(aspect!=ratio) ratio=aspect
        }
        egl.onFrame(frame)
    } }
    DisposableEffect(feed) {
        egl.init(CallMedia.egl.eglBaseContext,EglBase.CONFIG_PLAIN,GlRectDrawer())
        feed.add(sink)
        onDispose { feed.remove(sink);egl.release() }
    }
    Box(modifier.background(Color.Black),contentAlignment=Alignment.Center) {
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
            },update={ egl.setMirror(mirror) },modifier=if(fit&&ratio>0)Modifier.aspectRatio(ratio) else Modifier.fillMaxSize())
        }
    }
}
@Composable internal fun FloatingFeed(feed:Feed,mirror:Boolean,onTap:()->Unit,onDouble:()->Unit=onTap) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp)) {
        val w=minOf(118.dp,maxWidth*0.34f)
        val h=minOf(w*1.42f,maxHeight*0.47f)
        val right=with(LocalDensity.current) { (maxWidth-w).roundToPx() }
        val bottom=with(LocalDensity.current) { (maxHeight-h).roundToPx() }
        var pos by remember(right,bottom) { mutableStateOf(Offset(right.toFloat(),bottom*0.10f)) }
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
private val berry=Color(0xffbd345b)
private val glass=Color(0xc3382b50)
@Composable private fun Key(icon:ImageVector,label:String,fill:Color=glass,action:()->Unit) {
    FilledIconButton(action,modifier=Modifier.size(50.dp),colors=IconButtonDefaults.filledIconButtonColors(
        containerColor=fill,contentColor=Color.White)) { Icon(icon,label) }
}
@Composable private fun Portrait(s:CallUi) {
    val enabled=s.options.enabled("animations")
    val pulse=if(enabled) {
        val transition=rememberInfiniteTransition(label="Heartbeat")
        transition.animateFloat(0f,1f,infiniteRepeatable(tween(1350),RepeatMode.Reverse),label="Halo").value
    } else 0f
    val level=if(enabled) s.members.maxOfOrNull { it.stats?.audio?:0.0 }?.toFloat()?:0f else 0f
    Box(Modifier.size(160.dp),contentAlignment=Alignment.Center) {
        Box(Modifier.size(128.dp).scale(1f+pulse*0.09f+level.coerceAtMost(.2f)).background(Color(0x40ffd4ed),CircleShape))
        PersonAvatar(s.name.take(1),s.peer.hashCode(),size=112.dp,photo=s.photo)
        Icon(SkyIcons.Heart,"Heart",Modifier.align(Alignment.BottomCenter).scale(1f+pulse*.16f)
            .background(berry,CircleShape).padding(8.dp),tint=Color.White)
    }
}
@Composable internal fun CallScreen(s:CallUi,calls:CallManager,pip:Boolean,accept:(Boolean)->Unit,minimize:()->Unit,
    camera:()->Unit,share:()->Unit) {
    var menu by remember { mutableStateOf("") }
    var controls by remember { mutableStateOf(true) }
    var swap by remember { mutableStateOf(false) }
    var time by remember { mutableLongStateOf(elapsedRealtime()) }
    val remote=s.members.firstOrNull { it.video }
    val local=if(s.camera)s.preview else null
    val showingVideo=remote!=null || local!=null
    LaunchedEffect(s.since) { while(true) {time=elapsedRealtime();delay(1000)} }
    LaunchedEffect(controls,showingVideo,s.since,menu) {
        if(controls&&showingVideo&&s.since>0&&menu.isEmpty()) { delay(5500);controls=false }
    }
    val ink=MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink.primaryContainer,ink.surface,ink.secondaryContainer)))
        .pointerInput(Unit){detectTapGestures(onTap={controls=!controls},onDoubleTap={swap=!swap})}) {
        if(s.group && s.members.isNotEmpty() && !pip) {
            LazyVerticalGrid(GridCells.Adaptive(158.dp),Modifier.fillMaxSize().safeDrawingPadding().padding(vertical=86.dp)) {
                items(s.members,key={it.id}) { m->
                    Box(Modifier.padding(3.dp).aspectRatio(.83f).clip(RoundedCornerShape(22.dp)).background(glass),contentAlignment=Alignment.Center) {
                        if(m.video) Video(m.feed,false,Modifier.fillMaxSize(),m.shared)
                        else PersonAvatar(m.name.take(1),m.id.hashCode(),size=64.dp)
                        Text(m.name+if(m.muted)" · Muted" else "",Modifier.align(Alignment.BottomCenter).background(glass).padding(6.dp),color=Color.White,maxLines=1)
                    }
                }
            }
        } else if(remote!=null && (!swap||local==null||pip)) Video(remote.feed,false,Modifier.fillMaxSize(),remote.shared)
        else if(local!=null&&!pip) Video(local,s.front,Modifier.fillMaxSize())
        else Box(Modifier.align(Alignment.Center).padding(bottom=42.dp)) { Portrait(s) }
        if(pip) return@Box
        if(local!=null && (remote!=null || s.group)) {
            val flipped=swap && !s.group && remote!=null
            FloatingFeed(if(flipped)remote!!.feed else local,!flipped&&s.front,{controls=true},{ swap=!swap })
        }
        if(s.reaction.isNotBlank() && time-s.stamp<2600) {
            Box(Modifier.align(Alignment.Center).offset(y=(-((time-s.stamp).coerceAtLeast(0)/22)).toInt().dp)) {
                if(s.reaction=="whity") Image(painterResource(com.meyouww.core.designsystem.R.drawable.whity_teddy),"Whity hug",Modifier.size(120.dp))
                else Text(s.reaction,fontSize=64.sp)
            }
        }
        if(!showingVideo || controls || s.incoming || s.finished || s.sharing || s.status=="Reconnecting…") {
            Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(10.dp).align(Alignment.TopCenter),horizontalAlignment=Alignment.CenterHorizontally) {
                Surface(color=glass,shape=RoundedCornerShape(22.dp),contentColor=Color.White) {
                    Column(Modifier.padding(horizontal=18.dp,vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(s.name,style=MaterialTheme.typography.titleLarge,maxLines=1)
                        Text(listOfNotNull(s.status,if(s.since>0) duration(((time-s.since)/1000).coerceAtLeast(0)) else if(!s.incoming&&s.active)if(s.video)"Video" else "Voice" else null,
                            if(s.members.any {it.muted})"Muted" else null,if(s.poor)"Weak signal" else null,
                            if(s.sharing)"Sharing screen" else if(s.members.any{it.shared})"Screen share" else null,
                            if(s.interrupted)"Audio paused" else null).joinToString(" · "),textAlign=TextAlign.Center)
                        if(s.note.isNotBlank())Text(s.note,Modifier.clickable { calls.note("") },textAlign=TextAlign.Center)
                    }
                }
            }
        }
        if(controls||!showingVideo||s.incoming||s.since==0L||s.sharing) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(bottom=14.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(s.incoming) {
                    if(s.video) FilledTonalButton({accept(false)}) { Text("Answer with camera off") }
                    Row(horizontalArrangement=Arrangement.spacedBy(36.dp)) {
                        Key(SkyIcons.Close,"Decline",berry,calls::end)
                        Key(if(s.video) SkyIcons.VideoCall else SkyIcons.Handset,"Answer",Color(0xff257856)) { accept(s.video && s.options.enabled("camera")) }
                    }
                } else if(s.finished) Button(minimize){Text("Back to chat")}
                else {
                    if(s.sharing) Button(calls::stopShare){Text("Stop sharing")}
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Key(SkyIcons.Down,"Minimize",action=minimize)
                        Key(SkyIcons.Mic,if(s.muted)"Unmute" else "Mute",if(s.muted)berry else glass,calls::mute)
                        Key(SkyIcons.Handset,"End call",berry,calls::end)
                        Key(SkyIcons.Speaker,"Audio output",action={menu="Audio output"})
                        if(s.video&&!s.sharing)Key(SkyIcons.VideoCall,if(s.camera)"Camera off" else "Camera on",if(!s.camera)berry else glass,camera)
                        Key(SkyIcons.More,"More options",action={menu="More options"})
                    }
                }
            }
        }
    }
    if(pip)return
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
                    if(s.camera) TextButton({calls.flip();menu=""}) { Text("Switch camera") }
                    if(s.since>0) {
                        if(s.video&&!s.sharing) TextButton({menu="Share your screen?"}) { Text("Share screen") }
                        if(!s.video&&!s.asking&&!s.group) TextButton({calls.requestVideo();menu=""}) {Text("Request video")}
                        if(s.options.enabled("reactions")) Row(Modifier.horizontalScroll(rememberScrollState())) {
                            reactions.forEach { r->IconButton({calls.react(r);menu=""}) {
                                if(r=="whity") Image(painterResource(com.meyouww.core.designsystem.R.drawable.whity_teddy),"Send a Whity hug")
                                else Text(r,fontSize=23.sp)
                            } }
                        }
                        Text("Connection",style=MaterialTheme.typography.titleMedium)
                        if(s.video) Text(s.quality.label+if(s.videoPaused)" · Video paused" else "")
                        if(!s.relayReady) Text("Relay unavailable. Direct connections only.")
                        s.members.forEach { m->m.stats?.let { st->
                            Text(m.name+" · "+(if(st.relay)"Relayed" else "Direct")+" · "+st.bytes/1000000+" MB")
                            if(st.opus) Text("Opus · 48 kHz",style=MaterialTheme.typography.bodySmall)
                            if(s.video) {
                                val resolution=st.pixels?.let { " · ${it}p" }.orEmpty()
                                if(s.camera || s.sharing) Text("Sending ${st.sentFps?:"—"} fps$resolution",style=MaterialTheme.typography.bodySmall)
                                if(m.video) Text("Receiving ${st.receivedFps?:"—"} fps",style=MaterialTheme.typography.bodySmall)
                            }
                        } }
                    }
                }
            }
        }
    },confirmButton={TextButton({menu=""}){Text("Close")}})
}
