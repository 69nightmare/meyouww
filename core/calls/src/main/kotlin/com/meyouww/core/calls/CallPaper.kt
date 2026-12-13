package com.meyouww.core.calls

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.meyouww.core.designsystem.R as Art
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.crayon.crayonSurface

internal val plum=Color(0xff482540)
internal val paper=Color(0xfffff8e8)
private val rose=Color(0xffcf4976)

@Composable internal fun CallPaper() {
    val grain=ImageBitmap.imageResource(Art.drawable.crayon_grain)
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val wash=Brush.verticalGradient(listOf(Color(0xffc8bafa),Color(0xffffc3d6),Color(0xffffe6b7)))
        val texture=ShaderBrush(ImageShader(grain,TileMode.Repeated,TileMode.Repeated))
        val random=kotlin.random.Random(412)
        val stars=List(50) { Offset(random.nextFloat()*size.width,random.nextFloat()*size.height) }
        val hills=List(3) { i->
            val w=size.width
            val h=size.height
            val y=h*(.71f+i*.085f)
            val bend=h*(if(i%2==0) .22f else -.2f)
            Path().apply {
                moveTo(0f,y)
                cubicTo(w*.35f,y+bend,w*.65f,y-bend,w,y)
                lineTo(w,h);lineTo(0f,h);close()
            }
        }
        val fills=listOf(Color(0xffffb9a9),Color(0xffefa9c3),Color(0xffbea9ed))
        onDrawBehind {
            drawRect(wash)
            hills.forEachIndexed { i,p->drawPath(p,fills[i]) }
            stars.forEachIndexed { i,c->
                val r=(if(i%4==0) 4.5.dp else 1.8.dp).toPx()
                drawCircle(paper.copy(.8f),r*.65f,c)
                if(i%4==0) {
                    drawLine(paper,c-Offset(r,0f),c+Offset(r,0f),1.8.dp.toPx(),StrokeCap.Round)
                    drawLine(paper,c-Offset(0f,r*1.45f),c+Offset(0f,r*1.45f),2.dp.toPx(),StrokeCap.Round)
                }
            }
            drawRect(texture,alpha=.16f,blendMode=BlendMode.Multiply)
        }
    })
}

@Composable internal fun CallPortrait(s:CallUi,status:String,onNote:()->Unit) {
    val animated=s.options.enabled("animations") && !s.finished
    val pulse=if(animated) {
        val beat=rememberInfiniteTransition(label="Heartbeat")
        beat.animateFloat(0f,1f,infiniteRepeatable(tween(1350),RepeatMode.Reverse),label="Halo").value
    } else 0f
    val voice=if(animated) s.members.maxOfOrNull { it.stats?.audio?:0.0 }?.toFloat()?:0f else 0f
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp)) {
        val compact=maxHeight<460.dp
        val reserve=if(s.incoming && s.video) 158.dp else if(s.incoming) 110.dp else 88.dp
        val diameter=minOf(270.dp,maxWidth*.79f,(maxHeight-reserve)*.60f).coerceAtLeast(64.dp)
        Column(Modifier.fillMaxWidth().padding(bottom=reserve).align(Alignment.Center).verticalScroll(rememberScrollState()),
            horizontalAlignment=Alignment.CenterHorizontally) {
            if(!compact) {
                Row(Modifier.rotate(-3f).crayonSurface(paper,plum,13,24.dp,2.dp,1.dp,plum.copy(.23f))
                    .padding(horizontal=17.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(if(s.video) SkyIcons.VideoCall else SkyIcons.Handset,null,Modifier.size(18.dp),tint=rose)
                    Text(if(s.incoming)"Meyouww" else if(s.video)"Video call" else "Voice call",Modifier.padding(start=7.dp),color=plum,
                        style=MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(16.dp))
            }
            Box(Modifier.size(diameter),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize().scale(1f+pulse*.045f+voice.coerceAtMost(.08f))) {
                    drawCircle(paper.copy(.46f),size.minDimension*.425f)
                    drawCircle(rose,size.minDimension*.43f,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round,
                        pathEffect=PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(),7.dp.toPx()))))
                }
                PersonAvatar(s.name.take(1),s.peer.hashCode(),Modifier.border(5.dp,paper,CircleShape),
                    size=diameter*.71f,photo=s.photo)
                Icon(SkyIcons.Heart,null,Modifier.align(Alignment.TopStart).padding(diameter*.07f)
                    .size(diameter*.18f).rotate(-17f).scale(1f+pulse*.13f),tint=rose)
                Image(painterResource(if(s.incoming) Art.drawable.whity_peek else Art.drawable.whity_love),
                    "Whity",Modifier.align(Alignment.BottomEnd).size(diameter*.51f).rotate(8f))
            }
            Text(s.name,style=if(compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                fontWeight=FontWeight.Bold,color=plum,textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(status,style=MaterialTheme.typography.titleMedium,color=plum,textAlign=TextAlign.Center)
            if(s.note.isNotBlank()) Text(s.note,Modifier.clickable(onClick=onNote),color=plum,textAlign=TextAlign.Center)
        }
    }
}

@Composable private fun AnswerKey(icon:ImageVector,label:String,fill:Color,act:()->Unit) {
    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable(onClick=act).padding(4.dp)) {
        Box(Modifier.size(68.dp).crayonSurface(fill,plum,icon.name.hashCode(),34.dp,2.5.dp,1.dp,plum),
            contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(30.dp),tint=plum) }
        Text(label,Modifier.padding(top=6.dp),color=plum,style=MaterialTheme.typography.labelLarge)
    }
}

@Composable internal fun IncomingKeys(s:CallUi,decline:()->Unit,accept:(Boolean)->Unit) {
    val video=s.video && s.options.enabled("camera")
    if(video) FilledTonalButton({accept(false)},colors=ButtonDefaults.filledTonalButtonColors(
        containerColor=paper,contentColor=plum)) { Text("Answer with camera off") }
    Row(horizontalArrangement=Arrangement.spacedBy(56.dp)) {
        AnswerKey(SkyIcons.Close,"Decline",Color(0xffff8c9b),decline)
        AnswerKey(if(video) SkyIcons.VideoCall else SkyIcons.Handset,"Answer",Color(0xff80e4bf)) { accept(video) }
    }
}
