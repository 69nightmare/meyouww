package com.meyouww.core.calls

import android.content.Context
import android.graphics.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.io.File
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Puts a picture from a call into the chat with that person, end-to-end encrypted like any photo there. */
interface CallAlbum {
    suspend fun keep(peer:String,name:String,picture:File,width:Int,height:Int,thumb:ByteArray?):Boolean
}

/** Four pictures of the two of you, in a frame with Whity. Only after both said yes. */
internal object CallBooth {
    const val SHOTS=4
    /** The next picture of [feed], upright, or null when none comes. */
    suspend fun snap(feed:Feed):Bitmap? {
        val got=CompletableDeferred<Bitmap?>()
        val sink=VideoSink { f-> if(!got.isCompleted) got.complete(runCatching { bitmap(f) }.getOrNull()) }
        feed.add(sink)
        return try { withTimeoutOrNull(1500) { got.await() } } finally { feed.remove(sink) }
    }
    private fun bitmap(f:VideoFrame):Bitmap {
        val b=checkNotNull(f.buffer.toI420())
        try {
            val w=b.width
            val h=b.height
            val out=IntArray(w*h)
            for(y in 0 until h) for(x in 0 until w) {
                val l=1.164f*((b.dataY.get(y*b.strideY+x).toInt() and 255)-16)
                val u=(b.dataU.get(y/2*b.strideU+x/2).toInt() and 255)-128
                val v=(b.dataV.get(y/2*b.strideV+x/2).toInt() and 255)-128
                fun c(n:Float)=n.toInt().coerceIn(0,255)
                out[y*w+x]=Color.rgb(c(l+1.596f*v),c(l-.392f*u-.813f*v),c(l+2.017f*u))
            }
            val flat=Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
            return if(f.rotation==0) flat else Bitmap.createBitmap(flat,0,0,w,h,Matrix().apply { postRotate(f.rotation.toFloat()) },true)
        } finally { b.release() }
    }
    /** One strip: me on the left, them on the right, four rows. */
    fun strip(context:Context,pairs:List<Pair<Bitmap?,Bitmap?>>,day:LocalDate=LocalDate.now()):Bitmap {
        val cell=360
        val gap=22
        val head=46
        val foot=170
        val width=cell*2+gap*3
        val height=head+pairs.size*(cell+gap)+foot
        val out=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        val c=Canvas(out)
        val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader=LinearGradient(0f,0f,0f,height.toFloat(),0xffffe3ec.toInt(),0xffe9defc.toInt(),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,width.toFloat(),height.toFloat(),p)
        p.shader=null
        p.color=Color.WHITE
        for(i in 0..width/34) { c.drawCircle(i*34f+17,22f,7f,p);c.drawCircle(i*34f+17,height-20f,7f,p) }
        pairs.forEachIndexed { row,(a,b)-> listOf(a,b).forEachIndexed { col,picture->
            val box=RectF((gap+col*(cell+gap)).toFloat(),(head+row*(cell+gap)).toFloat(),(gap+col*(cell+gap)+cell).toFloat(),(head+row*(cell+gap)+cell).toFloat())
            p.color=Color.WHITE
            c.drawRoundRect(RectF(box).apply { inset(-7f,-7f) },32f,32f,p)
            c.save()
            c.clipPath(Path().apply { addRoundRect(box,26f,26f,Path.Direction.CW) })
            p.color=0xffd9d2e6.toInt()
            c.drawRect(box,p)
            if(picture!=null) {
                val side=minOf(picture.width,picture.height)
                val top=((picture.height-side)*.35f).toInt()
                c.drawBitmap(picture,Rect((picture.width-side)/2,top,(picture.width+side)/2,top+side),box,p)
            }
            c.restore()
        } }
        val y=(height-foot).toFloat()
        val whity=WhityArt.bitmap(context.resources,R.drawable.fx_laugh)
        c.drawBitmap(whity,null,RectF(26f,y-34,26f+214,y-34+152),p)
        val text=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xff962350.toInt();textAlign=Paint.Align.RIGHT;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD) }
        c.drawText("meyouww",width-34f,y+64,text.apply { textSize=54f })
        c.drawText(day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),width-34f,y+108,text.apply { textSize=30f;color=0xff6b4a5e.toInt() })
        val heart=WhityArt.bitmap(context.resources,Art.HEART)
        c.drawBitmap(heart,null,RectF(width/2f-30,head+cell-24f,width/2f+30,head+cell+30f),p)
        c.drawBitmap(heart,null,RectF(width/2f-30,head+3*(cell+gap)-38f,width/2f+30,head+3*(cell+gap)+16f),p)
        return out
    }
    fun jpeg(b:Bitmap,quality:Int)=ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG,quality,it) }.toByteArray()
    fun thumb(b:Bitmap):ByteArray? {
        val small=Bitmap.createScaledBitmap(b,160,(160f*b.height/b.width).toInt(),true)
        return listOf(60,45,30).firstNotNullOfOrNull { q-> jpeg(small,q).takeIf { it.size<=12_000 } }
    }
}
