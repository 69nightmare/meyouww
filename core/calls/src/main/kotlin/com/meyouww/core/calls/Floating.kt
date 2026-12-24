package com.meyouww.core.calls

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.SystemClock.elapsedRealtime
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.*
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.fastestScreen
import kotlin.math.*
import kotlin.random.Random

/** One of the many copies of a reaction. Places are parts of the screen, times are seconds. */
internal data class Floater(val x:Float,val wait:Float,val life:Float,val size:Float,val sway:Float,val phase:Float,val top:Float)
internal data class FloatPose(val x:Float,val y:Float,val scale:Float,val turn:Float,val alpha:Float)

internal const val FLOATERS=18
/** A burst: the first ones leave at once and the rest follow, spread over the whole width (callview.mjs does the same). */
internal fun floaters(seed:Int,count:Int=FLOATERS):List<Floater> {
    val dice=Random(seed)
    // Each has a lane of its own, in mixed order, so they don't clump.
    return (0 until count).shuffled(dice).mapIndexed { i,lane->
        Floater(x=.08f+.84f*(lane+dice.nextFloat())/count,wait=i*.055f,life=2.3f+dice.nextFloat()*1.1f,size=.72f+dice.nextFloat()*.62f,
            sway=.012f+dice.nextFloat()*.03f,phase=dice.nextFloat()*6.28f,top=.04f+dice.nextFloat()*.3f)
    }
}
/** Where one is, or null before it leaves and after it is gone. */
internal fun floatPose(f:Floater,seconds:Float):FloatPose? {
    val p=(seconds-f.wait)/f.life
    if(p<0f || p>=1f)return null
    // Quick off the bottom, slower as it climbs.
    val rise=1f-(1f-p).pow(1.7f)
    val born=((seconds-f.wait)/.34f).coerceAtMost(1f)
    // Grows past its size and settles.
    val pop=1f+2.2f*(born-1f).pow(3)+1.2f*(born-1f).pow(2)
    val swing=sin(f.phase+p*f.life*2.6f)
    return FloatPose(f.x+swing*f.sway*(.3f+p),1.02f+(f.top-1.02f)*rise,max(0f,pop)*(1f-.12f*p),swing*13f,((1f-p)/.3f).coerceAtMost(1f))
}
internal val floatsFor=floaters(1).maxOf { it.wait }+3.4f

private class Burst(val picture:String,val pieces:List<Floater>,var start:Long=0)
private tailrec fun Context.activity():Activity?=when(this) { is Activity->this;is ContextWrapper->baseContext.activity();else->null }

/** An emoji as a picture, drawn once and then only moved. */
private fun emoji(text:String,px:Int):ImageBitmap {
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=px*.8f;textAlign=Paint.Align.CENTER }
    val map=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(map).drawText(text,px/2f,px/2f-(paint.ascent()+paint.descent())/2,paint)
    return map.asImageBitmap()
}

/**
 * Reactions rise over the call, many at once, whoever sent them. Only drawing follows the clock, so nothing is laid out
 * again while they move, and the screen is asked for its fastest rate just while there is something to see.
 */
@Composable internal fun Floating(reaction:String,stamp:Long,modifier:Modifier=Modifier) {
    val still=LocalReducedMotion.current
    val bursts=remember { mutableStateListOf<Burst>() }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(stamp) {
        // An old one isn't shown again when the screen is turned or opened.
        if(reaction.isBlank() || elapsedRealtime()-stamp>1200)return@LaunchedEffect
        if(bursts.size>=6)bursts.removeAt(0)
        bursts+=Burst(reaction,if(still)listOf(Floater(.5f,0f,1.8f,1.7f,0f,0f,.4f)) else floaters(stamp.toInt()))
    }
    val busy=bursts.isNotEmpty()
    LaunchedEffect(busy) {
        while(bursts.isNotEmpty()) withFrameNanos { t->
            bursts.forEach { if(it.start==0L)it.start=t }
            now=t
            bursts.removeAll { (t-it.start)/1e9f>floatsFor }
        }
    }
    if(!busy)return
    val activity=LocalContext.current.activity()
    DisposableEffect(activity) { activity?.fastestScreen();onDispose { activity?.fastestScreen(false) } }
    BoxWithConstraints(modifier) {
        val side=with(LocalDensity.current) { (maxWidth*.135f).coerceIn(24.dp,58.dp).toPx() }
        val whity=ImageBitmap.imageResource(com.meyouww.core.designsystem.R.drawable.whity_teddy)
        val pictures=remember(side) { mutableMapOf<String,ImageBitmap>() }
        Canvas(Modifier.matchParentSize()) {
            for(b in bursts) {
                val seconds=if(b.start==0L)0f else (now-b.start)/1e9f
                val face=if(b.picture=="whity")whity else pictures.getOrPut(b.picture) { emoji(b.picture,(side*1.35f).roundToInt()) }
                for(f in b.pieces) {
                    val at=if(still)FloatPose(.5f,.42f,1f,0f,1f) else floatPose(f,seconds)?:continue
                    val w=side*f.size*at.scale*if(b.picture=="whity")1.35f else 1f
                    if(w<1f)continue
                    val h=w*face.height/face.width
                    withTransform({ translate(at.x*size.width-w/2,at.y*size.height-h/2);rotate(at.turn,androidx.compose.ui.geometry.Offset(w/2,h/2)) }) {
                        drawImage(face,dstSize=IntSize(w.roundToInt(),h.roundToInt()),alpha=at.alpha,filterQuality=FilterQuality.Medium)
                    }
                }
            }
        }
    }
}
