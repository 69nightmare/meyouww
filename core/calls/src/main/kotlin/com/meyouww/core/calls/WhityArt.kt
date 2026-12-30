package com.meyouww.core.calls

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

/** The pictures the filters use: Whity's stickers from the resources, and a few shapes drawn here. */
internal object WhityArt {
    fun bitmap(res:Resources,art:Int,moon:Double=.5):Bitmap = when(art) {
        Art.HEART -> heart(null)
        Art.LEFT -> heart(true)
        Art.RIGHT -> heart(false)
        Art.DOT -> dot(.0f)
        Art.FLAKE -> dot(.55f)
        Art.Z -> letter()
        Art.MOON -> moon(moon)
        Art.GRASS -> grass(false)
        Art.GRASS_NIGHT -> grass(true)
        Art.FIREFLY -> canvas(96,96) { drawCircle(48f,48f,48f,Paint().apply { shader=RadialGradient(48f,48f,48f,intArrayOf(0xffffffe0.toInt(),0xe6fff08a.toInt(),0x38ffe070,0x00ffe070),floatArrayOf(0f,.12f,.34f,1f),Shader.TileMode.CLAMP) }) }
        Art.PETAL -> canvas(96,68) { drawPath(Path().apply { moveTo(4f,40f);cubicTo(16f,2f,64f,0f,92f,26f);cubicTo(76f,62f,30f,72f,4f,40f);close() },Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=LinearGradient(0f,20f,96f,48f,0xffffd9e4.toInt(),0xfff28bab.toInt(),Shader.TileMode.CLAMP) }) }
        else -> checkNotNull(BitmapFactory.decodeResource(res,art,BitmapFactory.Options().apply { inScaled=false }))
    }
    private fun canvas(w:Int,h:Int,draw:Canvas.()->Unit)=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also { Canvas(it).draw() }
    private fun shape()=Path().apply {
        moveTo(100f,176f)
        cubicTo(20f,116f,6f,78f,14f,46f)
        cubicTo(24f,8f,78f,2f,100f,44f)
        cubicTo(122f,2f,176f,8f,186f,46f)
        cubicTo(194f,78f,180f,116f,100f,176f)
        close()
    }
    /** Whole, or the half with a zigzag where the other one belongs. */
    private fun heart(left:Boolean?)=canvas(200,180) {
        val path=shape()
        if(left!=null) {
            val side=Path().apply {
                moveTo(if(left) 0f else 200f,0f)
                lineTo(100f,0f);lineTo(100f,34f);lineTo(114f,60f);lineTo(88f,88f);lineTo(112f,116f);lineTo(92f,142f);lineTo(100f,180f)
                lineTo(if(left) 0f else 200f,180f);close()
            }
            path.op(side,Path.Op.INTERSECT)
        }
        drawPath(path,Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=LinearGradient(0f,10f,0f,170f,0xffff7d9f.toInt(),0xffd92f63.toInt(),Shader.TileMode.CLAMP) })
        drawPath(path,Paint(Paint.ANTI_ALIAS_FLAG).apply { style=Paint.Style.STROKE;strokeWidth=9f;strokeJoin=Paint.Join.ROUND;color=Color.WHITE })
        if(left!=false) drawOval(RectF(38f,34f,70f,58f),Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0x99ffffff.toInt() })
    }
    private fun dot(solid:Float)=canvas(64,64) {
        drawCircle(32f,32f,31f,Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=RadialGradient(32f,32f,31f,intArrayOf(Color.WHITE,Color.WHITE,0x00ffffff),floatArrayOf(0f,solid,1f),Shader.TileMode.CLAMP) })
    }
    /** The soft dark shape under a picture, with room around it for its blur: 1.5 times as wide. */
    fun shadow(b:Bitmap):Bitmap {
        val w=64
        val h=(w.toFloat()*b.height/b.width).toInt().coerceIn(12,128)
        val small=Bitmap.createScaledBitmap(b,w,h,true)
        val edge=w/4
        val fw=w+edge*2
        val fh=h+edge*2
        val from=IntArray(w*h).also { small.getPixels(it,0,w,0,0,w,h) }
        if(small!==b) small.recycle()
        var a=FloatArray(fw*fh)
        for(y in 0 until h) for(x in 0 until w) a[(y+edge)*fw+x+edge]=(from[y*w+x] ushr 24)/255f
        // Three times an average over a small square is as soft as a real shadow.
        repeat(3) { val t=FloatArray(a.size)
            for(y in 0 until fh) for(x in 0 until fw) { var s=0f;for(j in -2..2) for(i in -2..2) { val p=x+i;val q=y+j;if(p in 0 until fw && q in 0 until fh) s+=a[q*fw+p] };t[y*fw+x]=s/25 }
            a=t }
        return Bitmap.createBitmap(IntArray(a.size) { (a[it]*255).toInt().coerceIn(0,255) shl 24 },fw,fh,Bitmap.Config.ARGB_8888)
    }
    /** Long grass and flowers, right in front of the camera: a little out of focus at the bottom. */
    private fun grass(night:Boolean)=canvas(1080,320) {
        val dice=kotlin.random.Random(19)
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND;style=Paint.Style.FILL }
        for(row in 0..2) repeat(120) {
            val x=dice.nextFloat()*1120-20
            val tall=(150-row*22)*(.55f+.6f*dice.nextFloat())*(.82f+.3f*abs(x/1080-.5f)*2)
            val lean=(dice.nextFloat()-.5f)*70
            val wide=5f+dice.nextFloat()*5
            val shade=.62f+.19f*row+dice.nextFloat()*.1f
            p.shader=LinearGradient(0f,320f,0f,320f-tall,if(night) Color.rgb((10*shade).toInt(),(34*shade).toInt(),(40*shade).toInt()) else Color.rgb((44*shade).toInt(),(110*shade).toInt(),(52*shade).toInt()),
                if(night) Color.rgb((44*shade).toInt(),(92*shade).toInt(),(98*shade).toInt()) else Color.rgb((150*shade).toInt(),(214*shade).toInt(),(108*shade).toInt()),Shader.TileMode.CLAMP)
            drawPath(Path().apply { moveTo(x-wide,325f);quadTo(x-wide*.4f+lean*.2f,320f-tall*.6f,x+lean,320f-tall);quadTo(x+wide*.7f+lean*.2f,320f-tall*.6f,x+wide,325f);close() },p)
        }
        p.shader=null
        val petals=longArrayOf(0xffff9dbe,0xffffd166,0xffb9a3f5,0xffffffff,0xffff8a80)
        repeat(17) { i->
            val x=(i+.5f)/17*1080+(dice.nextFloat()-.5f)*50
            val y=150f+dice.nextFloat()*110-60*abs(x/1080-.5f)*2
            val r=13f+dice.nextFloat()*9
            p.style=Paint.Style.STROKE
            p.strokeWidth=4f
            p.color=if(night) 0xff1e4a4c.toInt() else 0xff4f9a4a.toInt()
            drawLine(x,y,x+(dice.nextFloat()-.5f)*24,322f,p)
            p.style=Paint.Style.FILL
            val c=petals[i%petals.size].toInt()
            val k=if(night) .58f else 1f
            repeat(6) { n-> val a=n*PI/3+i
                val px=x+(cos(a)*r*.86).toFloat();val py=y+(sin(a)*r*.80).toFloat()
                p.shader=RadialGradient(px,py,r*.72f,Color.rgb((Color.red(c)*k).toInt(),(Color.green(c)*k).toInt(),(Color.blue(c)*k*1.0f).toInt()),Color.rgb((Color.red(c)*k*.84f).toInt(),(Color.green(c)*k*.76f).toInt(),(Color.blue(c)*k*.86f).toInt()),Shader.TileMode.CLAMP)
                drawCircle(px,py,r*.62f,p) }
            p.shader=RadialGradient(x-r*.12f,y-r*.12f,r*.5f,if(night) 0xffd9ae52.toInt() else 0xffffd75e.toInt(),if(night) 0xff8a6424.toInt() else 0xffe39a1f.toInt(),Shader.TileMode.CLAMP)
            drawCircle(x,y,r*.46f,p)
            p.shader=null
        }
    }
    private fun letter()=canvas(96,96) {
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=88f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD);textAlign=Paint.Align.CENTER;strokeJoin=Paint.Join.ROUND }
        drawText("z",48f,74f,p.apply { style=Paint.Style.STROKE;strokeWidth=14f;color=Color.WHITE })
        drawText("z",48f,74f,p.apply { style=Paint.Style.FILL;color=0xff4f6fa8.toInt() })
    }
    /** A garden to sit in: by day, or at night under tonight's moon. */
    fun garden(res:Resources,night:Boolean,phase:Double)=canvas(720,960) {
        val dice=kotlin.random.Random(7)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        fun fill(from:Float,to:Float,vararg colours:Long) { p.shader=LinearGradient(0f,from,0f,to,colours.map { it.toInt() }.toIntArray(),null,Shader.TileMode.CLAMP) }
        if(night) fill(0f,760f,0xff080a1e,0xff1a1f4a,0xff3c3a78) else fill(0f,760f,0xff7fc1f7,0xffbfe2ff,0xfffdf3dc)
        drawRect(0f,0f,720f,960f,p)
        p.shader=null
        if(night) {
            repeat(130) { p.color=Color.argb(90+dice.nextInt(165),255,250,232);drawCircle(dice.nextFloat()*720,dice.nextFloat()*560,.8f+dice.nextFloat()*1.9f,p) }
            moon(phase).let { m-> drawBitmap(m,null,RectF(476f,64f,676f,264f),Paint(Paint.FILTER_BITMAP_FLAG)) }
        } else {
            p.shader=RadialGradient(580f,150f,190f,intArrayOf(0xfffff6cf.toInt(),0x66fff0b8,0x00fff0b8),floatArrayOf(0f,.35f,1f),Shader.TileMode.CLAMP)
            drawCircle(580f,150f,190f,p)
            p.shader=null
            for((x,y,s) in listOf(Triple(110f,170f,1f),Triple(330f,90f,.7f),Triple(640f,330f,.9f))) { p.color=0xeeffffff.toInt();for((a,b,r) in listOf(Triple(-52f,8f,34f),Triple(0f,-10f,48f),Triple(54f,8f,36f))) drawCircle(x+a*s,y+b*s,r*s,p);drawRoundRect(x-88*s,y+6*s,x+92*s,y+44*s,20f,20f,p) }
        }
        // Three hills, each nearer and stronger than the one behind.
        val greens=if(night) listOf(0xff2a2f63L to 0xff23285aL,0xff1e2c50L to 0xff182444L,0xff1a3a3eL to 0xff0e2328L) else listOf(0xffbfe3b4L to 0xffa9d8a0L,0xff9bd38fL to 0xff82c57aL,0xff7cc46fL to 0xff4f9f52L)
        greens.forEachIndexed { i,(top,low)->
            val y=600f+i*88f
            val hill=Path().apply { moveTo(0f,960f);lineTo(0f,y+(if(i==1) -30 else 24));cubicTo(200f,y-(if(i==1) -40 else 70),430f,y+(if(i==1) -90 else 70),720f,y-(if(i==1) -10 else 26));lineTo(720f,960f);close() }
            fill(y-60,y+200,top,low)
            drawPath(hill,p)
        }
        p.shader=null
        p.strokeCap=Paint.Cap.ROUND
        repeat(260) {
            val x=dice.nextFloat()*720
            val y=800f+dice.nextFloat()*170
            p.strokeWidth=2.4f
            p.color=if(night) Color.rgb(28,66+dice.nextInt(30),70) else Color.rgb(70+dice.nextInt(40),160+dice.nextInt(30),80)
            drawLine(x,y,x+dice.nextInt(-9,10),y-22-dice.nextFloat()*26,p)
        }
        val petals=longArrayOf(0xffff9dbe,0xffffd166,0xffb9a3f5,0xffffffff,0xffff8a80)
        repeat(34) {
            val x=dice.nextFloat()*720
            val y=790f+dice.nextFloat()*160
            val r=5f+(y-780)/26
            p.color=petals[dice.nextInt(petals.size)].toInt()
            if(night) p.alpha=175
            repeat(5) { k-> val a=k*2*PI/5;drawCircle(x+(cos(a)*r).toFloat(),y+(sin(a)*r).toFloat(),r*.72f,p) }
            p.color=if(night) 0xccffd98a.toInt() else 0xfff7b733.toInt()
            drawCircle(x,y,r*.55f,p)
        }
        if(night) repeat(16) {
            val x=dice.nextFloat()*720
            val y=560f+dice.nextFloat()*330
            p.shader=RadialGradient(x,y,15f,0xccfff3a0.toInt(),0x00fff3a0,Shader.TileMode.CLAMP)
            drawCircle(x,y,15f,p)
        }
    }
    /** How far the moon is between one new moon and the next, from 0 to 1. */
    fun phase(at:Long):Double=((at/86400000.0-10962.76)/29.530588853).let { it-floor(it) }
    /** [phase] 0 is new, 0.5 full. */
    private fun moon(phase:Double)=canvas(256,256) {
        val r=96f
        val glow=.35f+.65f*(1-cos(2*PI*phase)).toFloat()/2
        drawCircle(128f,128f,127f,Paint().apply { shader=RadialGradient(128f,128f,127f,intArrayOf(Color.argb((150*glow).toInt(),255,244,214),0x00fff4d6),floatArrayOf(.6f,1f),Shader.TileMode.CLAMP) })
        drawCircle(128f,128f,r,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xff2b3150.toInt() })
        // The lit part: half a disc, and an ellipse that adds to it or takes from it.
        val waxing=phase<.5
        val lit=Path().apply { addArc(RectF(128-r,128-r,128+r,128+r),if(waxing) -90f else 90f,180f);close() }
        val k=cos(2*PI*phase).toFloat()
        val lens=Path().apply { addOval(RectF(128-r*abs(k),128-r,128+r*abs(k),128+r),Path.Direction.CW) }
        lit.op(lens,if(k<0) Path.Op.UNION else Path.Op.DIFFERENCE)
        save()
        clipPath(lit)
        drawColor(0xfff7efd9.toInt())
        val dark=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0x33a89a7c }
        for((x,y,s) in listOf(Triple(98f,96f,22f),Triple(150f,82f,13f),Triple(160f,140f,26f),Triple(108f,158f,17f),Triple(136f,186f,11f),Triple(76f,132f,10f))) drawCircle(x,y,s,dark)
        restore()
    }
}
