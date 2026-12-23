package com.meyouww.core.calls

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.meyouww.core.designsystem.R as Art
import com.meyouww.core.designsystem.component.*
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import kotlin.math.*

/** You, at your end of the string. */
internal data class Self(val name:String="",val photo:String?=null)

internal val hang=Color(0xffd92c4c)
internal val hangDeep=Color(0xff951a35)
private val answer=Color(0xff1f7a55)
private val answerDeep=Color(0xff124c34)
internal val night=Color(0xff17102e)

/** Seconds since this was first shown, moving only while [on]. */
@Composable private fun clock(on:Boolean):State<Float> = produceState(0f,on) {
    if(!on)return@produceState
    val start=withFrameNanos { it }-(value*1e9f).toLong()
    while(true) withFrameNanos { value=(it-start)/1e9f }
}

/** Two faces and the paper-cup phone between them. The web's scene is the same (web/callview.mjs). */
@Composable internal fun Strung(s:CallUi,self:Self,beside:Boolean=false,modifier:Modifier=Modifier) {
    val crayon=MeyouwwTheme.crayon
    val phase=s.phase
    val still=LocalReducedMotion.current || !s.options.enabled("animations") || s.finished
    val time=clock(!still)
    val voice=s.members.maxOfOrNull { it.stats?.audio?:0.0 }?.toFloat()?:0f
    val loud=remember { floatArrayOf(0f,-1f) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide=maxWidth>maxHeight
        val w=maxWidth
        val h=maxHeight
        val big=if(wide) minOf(w*.25f,h*.62f,230.dp) else minOf(w*.46f,h*.44f,230.dp)
        val small=if(wide) minOf(w*.17f,h*.45f,170.dp) else minOf(w*.25f,h*.23f,118.dp)
        // Your own picture has the top right corner: they move over.
        val them=if(wide) DpOffset(w*.30f,h*.46f) else DpOffset(if(beside)minOf(w*.42f,w-138.dp-big*.5f) else w*.60f,maxOf(h*.29f,big*.5f+10.dp))
        val you=if(wide) DpOffset(w*.73f,h*.52f) else DpOffset(if(beside)w*.16f else w*.20f,minOf(h*.84f,h-small*.5f-14.dp))
        Canvas(Modifier.matchParentSize()) {
            val c=Offset(them.x.toPx(),them.y.toPx())
            val r=big.toPx()/2
            if(!still && (phase==Phase.Incoming||phase==Phase.Ringing)) repeat(2) { i->
                val at=(time.value/2.6f+i*.5f)%1f
                drawCircle(crayon.card,r*(1f+.95f*at),c,alpha=(1f-at)*.42f)
            }
            for((o,k) in listOf(c to r,Offset(you.x.toPx(),you.y.toPx()) to small.toPx()/2)) drawCircle(crayon.hardShadow,k,o+Offset(0f,6.dp.toPx()))
        }
        PersonAvatar(s.name.take(1),s.peer.hashCode(),Modifier.offset(them.x-big/2,them.y-big/2).alpha(if(phase==Phase.Lost).65f else 1f)
            .border(5.dp,crayon.card,CircleShape),size=big,photo=s.photo)
        PersonAvatar(self.name.trim().take(1).uppercase().ifEmpty { "♥" },4,Modifier.offset(you.x-small/2,you.y-small/2)
            .border(4.dp,crayon.card,CircleShape),size=small,photo=self.photo)
        Canvas(Modifier.matchParentSize()) {
            val t=time.value
            loud[0]+=(voice-loud[0])*.12f
            val goal=CallString.sag(phase,t)
            loud[1]=if(loud[1]<0||still)goal else loud[1]+(goal-loud[1])*.09f
            val sag=loud[1]
            val a=Offset(them.x.toPx(),them.y.toPx())
            val b=Offset(you.x.toPx(),you.y.toPx())
            val ends=listOf(Triple(a,b,big.toPx()/2),Triple(b,a,small.toPx()/2)).map { (p,q,r)->
                // Each cup is held to its face and points at the other one, a little downwards.
                val d=q-p+Offset(0f,(q-p).getDistance()*(.12f+sag*.9f))
                val way=d/max(1f,d.getDistance())
                val k=(r/46.dp.toPx()).coerceIn(.8f,1.9f)*1.dp.toPx()
                Triple(p+way*(r*.93f),way,k)
            }
            val dots=ends.map { (p,way,k)->p+way*(29f*k) }
            val line=Path().apply {
                CallString.points(dots[0],dots[1],phase,t,sag,loud[0],1.dp.toPx(),still).forEachIndexed { i,o->if(i==0)moveTo(o.x,o.y) else lineTo(o.x,o.y) }
            }
            drawPath(line,crayon.card,alpha=.75f,style=Stroke(7.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            drawPath(line,crayon.red,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            ends.forEachIndexed { i,(p,way,k)->cup(p,atan2(way.y,way.x),k,if(i==0)crayon.bubblegum else crayon.blue,crayon.card,crayon.red) }
        }
    }
}

private fun DrawScope.cup(at:Offset,angle:Float,k:Float,fill:Color,rim:Color,knot:Color) = withTransform({
    translate(at.x,at.y)
    rotate(angle*180f/PI.toFloat()-90f,Offset.Zero)
    scale(k,k,Offset.Zero)
}) {
    val body=Path().apply { moveTo(-15f,-1f);quadraticTo(0f,-6f,15f,-1f);lineTo(11f,27f);quadraticTo(0f,32f,-11f,27f);close() }
    val band=Path().apply { moveTo(-13.5f,9f);quadraticTo(0f,5f,13.5f,9f);lineTo(12.3f,17f);quadraticTo(0f,13f,-12.3f,17f);close() }
    drawPath(body,fill)
    drawPath(band,Color.White,alpha=.85f)
    drawPath(body,rim,style=Stroke(2.5f,join=StrokeJoin.Round))
    drawCircle(knot,2.6f,Offset(0f,29f))
}

/** Who it is, and how the call is doing. Over a picture it steps into the corner opposite your own. */
@Composable internal fun CallHead(s:CallUi,time:String,extra:String,over:Boolean,beside:Boolean,onNote:()->Unit) {
    val crayon=MeyouwwTheme.crayon
    val ink=if(over)Color.White else MaterialTheme.colorScheme.onBackground
    val glow=if(over)Shadow(Color.Black.copy(.66f),Offset(0f,2f),18f) else skyHalo()
    val state=if(s.phase==Phase.Live||s.phase==Phase.Weak)"" else s.status
    val words=listOf(state,extra).filter(String::isNotBlank).joinToString(" · ")
    val worried=s.phase==Phase.Weak||s.phase==Phase.Lost
    Column(Modifier.fillMaxWidth(if(beside).62f else 1f).padding(horizontal=if(beside)20.dp else 62.dp),
        horizontalAlignment=if(beside)Alignment.Start else Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        if(words.isNotBlank()) Row(Modifier.background(if(worried)crayon.yellow else crayon.card.copy(.9f),CircleShape).padding(start=12.dp,end=15.dp,top=7.dp,bottom=7.dp)
            .semantics { liveRegion=LiveRegionMode.Polite },verticalAlignment=Alignment.CenterVertically) {
            val on=if(worried)crayon.onFill else MaterialTheme.colorScheme.onSurface
            Icon(if(s.video)SkyIcons.VideoCall else SkyIcons.Handset,null,Modifier.size(18.dp),tint=if(worried)on else crayon.red)
            Text(words,Modifier.padding(start=8.dp),color=on,style=MaterialTheme.typography.labelLarge)
        }
        Text(s.name,color=ink,style=(if(beside)MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge).copy(shadow=glow),
            fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=if(beside)TextAlign.Start else TextAlign.Center)
        if(time.isNotBlank()) Text(time,color=ink,style=MaterialTheme.typography.titleMedium.copy(shadow=glow,fontFeatureSettings="tnum"))
        if(s.note.isNotBlank()) Text(s.note,Modifier.clip(RoundedCornerShape(16.dp)).background(crayon.card.copy(.92f)).clickable(onClick=onNote).padding(horizontal=14.dp,vertical=8.dp),
            color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
    }
}

/** A button of the call: its picture, with one word below it. */
@Composable internal fun RowScope.CallKey(icon:ImageVector,word:String,label:String,on:Boolean=false,end:Boolean=false,action:()->Unit) {
    val crayon=MeyouwwTheme.crayon
    val (face,edge,ink)=when {
        end->Triple(hang,hangDeep,Color.White)
        on->Triple(crayon.bubblegum,crayon.pressShadowFor(crayon.bubblegum),crayon.onFill)
        crayon.isDark->Triple(lerp(crayon.card,Color.White,.09f),crayon.hardShadow,MaterialTheme.colorScheme.onSurface)
        else->Triple(crayon.card,lerp(crayon.card,Color(0xff3a2a32),.13f),MaterialTheme.colorScheme.onSurface)
    }
    val press=remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(press,LocalIndication.current,onClick=action)
        .clearAndSetSemantics { contentDescription=label;role=androidx.compose.ui.semantics.Role.Button;onClick(label) { action();true } }.padding(vertical=2.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Box(Modifier.padding(bottom=4.dp).size(50.dp).offset(y=if(down)3.dp else 0.dp)
            .drawBehind { drawCircle(edge,size.minDimension/2,center+Offset(0f,(if(down)1.dp else 4.dp).toPx()));drawCircle(face) },contentAlignment=Alignment.Center) {
            Icon(icon,null,Modifier.size(25.dp),tint=ink)
            // Off is struck through, so it reads without its colour.
            if(on) Canvas(Modifier.size(25.dp)) { drawLine(ink,Offset(size.width*.12f,size.height*.12f),Offset(size.width*.88f,size.height*.88f),2.2.dp.toPx(),StrokeCap.Round) }
        }
        Text(word,color=MaterialTheme.colorScheme.onSurface,style=if(LocalConfiguration.current.screenWidthDp<350)MaterialTheme.typography.labelMedium.copy(fontSize=10.5.sp,letterSpacing=0.sp) else MaterialTheme.typography.labelMedium,
            fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

/** The card the buttons sit on, always within reach of the thumb. */
@Composable internal fun CallDock(content:@Composable RowScope.()->Unit) {
    val crayon=MeyouwwTheme.crayon
    Row(Modifier.padding(horizontal=10.dp).widthIn(max=440.dp).fillMaxWidth()
        .skySurface(crayon.card,crayon.hardShadow,crayon.shadow,crayon.sunX,cornerRadius=34.dp,depth=5.dp)
        .padding(horizontal=8.dp,vertical=11.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),content=content)
}

@Composable private fun RowScope.Pick(icon:ImageVector,label:String,face:Color,edge:Color,action:()->Unit) {
    val press=remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    Row(Modifier.weight(1f).padding(bottom=5.dp).offset(y=if(down)4.dp else 0.dp).heightIn(min=64.dp)
        .skySurface(face,edge,Color.Transparent,0f,cornerRadius=32.dp,depth=if(down)1.dp else 5.dp,belly=false)
        .clip(CircleShape).clickable(press,LocalIndication.current,role=androidx.compose.ui.semantics.Role.Button,onClick=action).padding(10.dp),
        horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(27.dp),tint=Color.White)
        Text(label,Modifier.padding(start=9.dp),color=Color.White,style=MaterialTheme.typography.titleLarge,maxLines=1)
    }
}

@Composable internal fun IncomingKeys(s:CallUi,decline:()->Unit,accept:(Boolean)->Unit) {
    val video=s.video && s.options.enabled("camera")
    if(video) SkyChip("Answer with camera off",onClick={ accept(false) },icon=SkyIcons.Handset)
    CallDock {
        Pick(SkyIcons.HangUp,"Decline",hang,hangDeep,decline)
        Spacer(Modifier.width(10.dp))
        Pick(if(video)SkyIcons.VideoCall else SkyIcons.Handset,"Answer",answer,answerDeep) { accept(video) }
    }
}

/** Whity waits with you, just above the buttons. */
@Composable internal fun BoxScope.WhityWaits(s:CallUi) {
    Image(painterResource(if(s.phase==Phase.Live) Art.drawable.whity_love else Art.drawable.whity_peek),null,
        Modifier.align(Alignment.BottomEnd).padding(end=22.dp).size(96.dp).skyBob(2))
}
