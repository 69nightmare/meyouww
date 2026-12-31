package com.meyouww.core.calls

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*
import org.webrtc.PictureArtist

/**
 * Draws a [WhityScene] into the camera's picture, on the camera's own thread and graphics context.
 *
 * The camera's frames lie on their side: `turn` says by how many degrees, clockwise, they have to be turned to be upright.
 * Scenes and models only know the upright picture, so every corner goes through [side] on its way to the frame.
 *
 * What is shown is a few frames late ([Lag]), so that there is a reading before and after it: a hat or an outline belongs
 * to exactly the picture it lies on, and is never guessed ahead.
 */
internal class WhityStage(private val app:Context,private val make:(Filter)->WhityScene,private val clock:()->Long,private val night:()->Boolean,private val moon:()->Double):PictureArtist {
    @Volatile var filter=Filter.None
    @Volatile var snow=false
    @Volatile var scene:WhityScene?=null
        private set
    /** Graphics or models failed here: the call goes on without filters. */
    @Volatile var broken=false
        private set
    override val wanted get()=(filter!=Filter.None || snow) && !broken
    private var reader:FaceReader?=null
    private var errors=0

    private val programs=HashMap<String,Int>()
    private val textures=HashMap<Int,Int>()
    private val shadows=HashMap<Int,Int>()
    /** Pictures to draw into: frame buffer, texture, width and height. */
    private val small=IntArray(4)
    private val kept=Array(KEPT) { IntArray(4) }
    private val keptAt=LongArray(KEPT)
    private val lag=Lag()
    private val track=FaceTrack()
    private var shift=Long.MIN_VALUE
    private var shownLast=0L
    private var newest=0
    private val cut=IntArray(4)
    private val soft=Array(2) { IntArray(4) }
    /** The last outlines, each with the picture's time: two small pictures from [Matte]. */
    private class Outline(val lines:Int,val mean:Int) { var at=0L }
    private val outlines=ArrayList<Outline>()
    private var masks=0
    private var garden=0
    private var air=0
    private var atNight=false
    private var pixels:ByteBuffer?=null
    private val corners:FloatBuffer=ByteBuffer.allocateDirect(4*8*4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    override fun paint(frameBuffer:Int,texture:Int,width:Int,height:Int,turn:Int,atNs:Long) {
        val now=clock()
        val taken=moment(now,atNs)
        val f=filter
        val s=scene?.takeIf { it.filter==f }?:make(f).also { scene=it }
        s.snowing=snow
        val needs=f.needs(s.snowing)
        val w=(if(turn%180==0) width else height).toFloat()
        val h=(if(turn%180==0) height else width).toFloat()
        try {
            GLES20.glDisable(GLES20.GL_BLEND)
            newest=(newest+1)%KEPT
            into(kept[newest],width,height)
            full()
            show("copy",texture)
            keptAt[newest]=taken
            look(texture,w,h,turn,needs,taken)
            val shown=late(taken,width,height)
            val picture=kept[shown][1]
            val outlined=(needs==Needs.Person || needs==Needs.Both) && outline(shown,width,height,turn,w,h)
            if(outlined && f.room) { surroundings(width,height);room(f,frameBuffer,width,height,turn,w,h) }
            else { target(frameBuffer,width,height);full();show("copy",picture) }
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE,GLES20.GL_ONE_MINUS_SRC_ALPHA)
            val light=light(now)
            val head=track.at(keptAt[shown])
            val sprites=s.frame(now,head?.face,w,h,head?.seen?:1f)
            if(outlined) for(p in sprites) if(p.behind) draw(p,w,h,turn,light,true)
            for(p in sprites) if(!p.behind) draw(p,w,h,turn,light,false)
        } catch(_:RuntimeException) { broken=true } finally { GLES20.glDisable(GLES20.GL_BLEND) }
        if(GLES20.glGetError()!=GLES20.GL_NO_ERROR && ++errors>3) broken=true
    }

    // ---------------------------------------------------------------- which picture is shown, and what is known about it
    /** When the camera took this picture, on our clock. The time of drawing it would add its own unevenness. */
    private fun moment(now:Long,atNs:Long):Long {
        val at=atNs/1_000_000
        if(atNs<=0) shift=Long.MIN_VALUE else if(shift==Long.MIN_VALUE || abs(at+shift-now)>120) shift=now-at
        return max(if(atNs<=0) now else at+shift,if(now-keptAt[newest] in -500L..5000L) keptAt[newest]+1 else 0L)
    }
    /** The kept picture that is about [lag] old, never one before the last one shown. */
    private fun late(taken:Long,width:Int,height:Int):Int {
        reader?.reading?.let { r-> if(r!==last) { last?.let { lag.reading(taken-it.at) };last=r;track.add(r.face,r.at) } }
        val want=taken-lag.next()
        var best=newest
        for(i in 0 until KEPT) {
            if(kept[i][2]!=width || kept[i][3]!=height || taken-keptAt[i] !in 0..400 || keptAt[i]<shownLast) continue
            if(abs(keptAt[i]-want)<abs(keptAt[best]-want)) best=i
        }
        shownLast=keptAt[best]
        return best
    }
    private var last:FaceReader.Reading?=null
    private var lit=RoomLight()
    private var litAt=0L
    private fun light(now:Long):RoomLight {
        val k=if(litAt==0L) 1f else 1f-exp(-(now-litAt).coerceIn(1,300)/350f)
        reader?.reading?.let { lit=lit.towards(it.light,k);litAt=now }
        return lit
    }

    // ---------------------------------------------------------------- pictures into pictures
    /** Upright, from 0 to 1 and down from the top, to the same spot on the frame. */
    private fun side(x:Float,y:Float,turn:Int)=when((turn%360+360)%360) { 90->Pt(y,1-x);180->Pt(1-x,1-y);270->Pt(1-y,x);else->Pt(x,y) }

    private fun look(texture:Int,w:Float,h:Float,turn:Int,needs:Needs,now:Long) {
        val r=reader?:FaceReader(app).also { reader=it }
        if(r.broken) { broken=true;return }
        if(!r.idle) return
        val l=r.look(w,h,needs,now)
        val n=l.pixels
        into(small,256,256)
        GLES20.glViewport(0,0,n,n)
        // The turned square, upright, with its first row where glReadPixels starts.
        val c=cos(l.crop.angle)
        val s=sin(l.crop.angle)
        quad { x,y->
            val a=(x-.5f)*l.crop.side
            val b=(y-.5f)*l.crop.side
            val p=side((l.crop.centre.x+a*c-b*s)/w,(l.crop.centre.y+a*s+b*c)/h,turn)
            floatArrayOf(x*2-1,y*2-1,p.x,1-p.y,0f,0f)
        }
        // Four spots for each of the few pixels, so that fine hair doesn't turn into dots.
        val step=l.crop.side/n*.25f
        val flat=turn%180==0
        val program=program("shrink")
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program,"part"),step/if(flat) w else h,step/if(flat) h else w)
        show("shrink",texture)
        val out=pixels?:ByteBuffer.allocateDirect(256*256*4).order(ByteOrder.nativeOrder()).also { pixels=it }
        out.rewind()
        GLES20.glReadPixels(0,0,n,n,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,out)
        r.read(l,out,now)
    }
    /** The picture with the person's exact outline as its alpha, in [cut]. */
    private fun outline(shown:Int,width:Int,height:Int,turn:Int,w:Float,h:Float):Boolean {
        val r=reader?:return false
        if(r.masks==0) return false
        if(masks!=r.masks) {
            val o=if(outlines.size<4) Outline(texture(),texture()) else outlines.removeAt(0)
            synchronized(r.lines) {
                masks=r.masks
                o.at=r.maskAt
                for((id,from) in listOf(o.lines to r.lines,o.mean to r.mean)) {
                    from.rewind()
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,id)
                    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,256,256,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,from)
                }
            }
            // Without a face to read, outlines say how late the picture has to be.
            outlines.lastOrNull()?.let { lag.reading(keptAt[newest]-it.at) }
            outlines+=o
        }
        // Between the outline before this picture and the one after it, the edge flows instead of stepping.
        val time=keptAt[shown]
        val a=outlines.lastOrNull { it.at<=time }?:outlines.first()
        val b=outlines.firstOrNull { it.at>time }?:a
        val between=if(a===b || b.at-a.at>400) 0f else ((time-a.at).toFloat()/(b.at-a.at)).coerceIn(0f,1f)
        into(cut,width,height)
        val m=maxOf(w,h)
        quad { x,y-> val p=side(x,y,turn);floatArrayOf(p.x*2-1,1-p.y*2,p.x,1-p.y,.5f+(x-.5f)*w/m,.5f+(y-.5f)*h/m) }
        val program=program("outline")
        GLES20.glUseProgram(program)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program,"between"),between)
        show("outline",kept[shown][1],"lines" to a.lines,"mean" to a.mean,"lines2" to b.lines,"mean2" to b.mean,"earlier" to beside(shown,-1),"later" to beside(shown,1))
        return true
    }
    /** The picture taken just before or after [shown], or that one itself. */
    private fun beside(shown:Int,step:Int):Int {
        val i=(shown+step+KEPT)%KEPT
        val apart=(keptAt[i]-keptAt[shown])*step
        return (if(apart in 1..120 && kept[i][2]==kept[shown][2] && kept[i][3]==kept[shown][3]) kept[i] else kept[shown])[1]
    }
    /** What is around the person, out of focus like behind a portrait lens, and without any of the person in it: in [soft]. */
    private fun surroundings(width:Int,height:Int) {
        val w=(width/4).coerceAtLeast(16)
        val h=(height/4).coerceAtLeast(16)
        into(soft[0],w,h)
        full()
        val around=program("around")
        GLES20.glUseProgram(around)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(around,"part"),1f/width,1f/height)
        show("around",cut[1])
        val disc=program("disc")
        for(pass in 0..1) {
            into(soft[1-pass],w,h)
            full()
            GLES20.glUseProgram(disc)
            // A wide disc, then a small one that smooths what is left of its spots.
            val reach=min(w,h)*(if(pass==0) .046f else .012f)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(disc,"part"),reach/w,reach/h)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(disc,"glow"),if(pass==0) 3f else 0f)
            show("disc",soft[pass][1])
        }
    }
    /** The person, in a soft room or in the garden. */
    private fun room(f:Filter,frameBuffer:Int,width:Int,height:Int,turn:Int,w:Float,h:Float) {
        var back=soft[0][1]
        var haze=soft[0][1]
        var kx=1f
        var ky=1f
        if(f==Filter.Garden) {
            if(garden==0) {
                atNight=night()
                val b=WhityArt.garden(app.resources,atNight,moon())
                garden=texture(b)
                air=texture(Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b,48,64,true),12,16,true))
                b.recycle()
            }
            back=garden
            haze=air
            val shape=(w/h)/(3f/4)
            kx=min(1f,shape)
            ky=min(1f,1/shape)
        }
        target(frameBuffer,width,height)
        val place=f==Filter.Garden
        quad { x,y->
            val p=side(x,y,turn)
            // The whole height of the garden, and as much of its width as fits, or the other way round.
            if(place) floatArrayOf(p.x*2-1,1-p.y*2,p.x,1-p.y,.5f+(x-.5f)*kx,1-ky+y*ky) else floatArrayOf(p.x*2-1,1-p.y*2,p.x,1-p.y,p.x,1-p.y)
        }
        val program=program("room")
        GLES20.glUseProgram(program)
        fun u(name:String)=GLES20.glGetUniformLocation(program,name)
        GLES20.glUniform1f(u("place"),if(place) 1f else 0f)
        GLES20.glUniform2f(u("part"),1f/width,1f/height)
        // Moonlight is cooler and darker than the room somebody sits in; daylight a little warmer.
        if(place && atNight) GLES20.glUniform3f(u("tint"),.80f,.86f,1.02f) else if(place) GLES20.glUniform3f(u("tint"),1.03f,1.01f,.97f) else GLES20.glUniform3f(u("tint"),1f,1f,1f)
        show("room",cut[1],"around" to soft[0][1],"back" to back,"haze" to haze)
    }
    private fun draw(p:Sprite,w:Float,h:Float,turn:Int,light:RoomLight,behind:Boolean) {
        if(p.shadow>0) {
            val id=shadows.getOrPut(p.art) { WhityArt.bitmap(app.resources,p.art).let { b-> WhityArt.shadow(b).let { s-> texture(s).also { s.recycle();b.recycle() } } } }
            // Twice as wide as the thing itself, because it is soft; a little lower, because lamps hang above people.
            val wide=abs(p.w)
            val down=p.h*.02f+wide*.045f
            lay(p.copy(x=p.x-sin(p.angle)*down*.4f,y=p.y+down,w=p.w*1.5f*.96f,h=p.h+wide*.5f),w,h,turn)
            paint(id,p.alpha*p.shadow,0f,0f,0f,0f,behind)
        }
        lay(p,w,h,turn)
        val id=textures.getOrPut(p.art) { WhityArt.bitmap(app.resources,p.art,moon()).let { b-> texture(b,true).also { b.recycle() } } }
        if(p.lit) paint(id,p.alpha,light.r,light.g,light.b,light.side,behind) else paint(id,p.alpha,1f,1f,1f,0f,behind)
    }
    private fun lay(p:Sprite,w:Float,h:Float,turn:Int) {
        val c=cos(p.angle)
        val s=sin(p.angle)
        quad { x,y->
            val a=(x-.5f)*p.w
            val b=(y-.5f)*p.h
            val q=side((p.x+a*c-b*s)/w,(p.y+a*s+b*c)/h,turn)
            // Pictures start with their first row, so they are read from the top down.
            floatArrayOf(q.x*2-1,1-q.y*2,x,y,q.x,1-q.y)
        }
    }
    private fun paint(texture:Int,alpha:Float,r:Float,g:Float,b:Float,side:Float,behind:Boolean) {
        val program=program("sprite")
        GLES20.glUseProgram(program)
        fun u(name:String)=GLES20.glGetUniformLocation(program,name)
        GLES20.glUniform1f(u("alpha"),alpha)
        GLES20.glUniform3f(u("light"),r,g,b)
        GLES20.glUniform1f(u("side"),side)
        GLES20.glUniform1f(u("behind"),if(behind) 1f else 0f)
        show("sprite",texture,"cut" to if(cut[1]!=0) cut[1] else texture)
    }

    // ---------------------------------------------------------------- plumbing
    /** Six numbers for each corner: where it goes, and two spots to read from. */
    private inline fun quad(corner:(Float,Float)->FloatArray) {
        corners.clear()
        for((x,y) in SQUARE) corners.put(corner(x,y))
    }
    private fun full()=quad { x,y-> floatArrayOf(x*2-1,y*2-1,x,y,x,y) }
    private fun show(name:String,texture:Int,vararg more:Pair<String,Int>) {
        val program=program(name)
        GLES20.glUseProgram(program)
        more.forEachIndexed { i,(uniform,id)->
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1+i)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,id)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program,uniform),i+1)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"picture"),0)
        for((i,attribute) in listOf("at","pc","qc").withIndex()) {
            val a=GLES20.glGetAttribLocation(program,attribute)
            if(a<0) continue
            corners.position(i*2)
            GLES20.glEnableVertexAttribArray(a)
            GLES20.glVertexAttribPointer(a,2,GLES20.GL_FLOAT,false,24,corners)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
        for(attribute in listOf("at","pc","qc")) GLES20.glGetAttribLocation(program,attribute).let { if(it>=0) GLES20.glDisableVertexAttribArray(it) }
    }
    /** [fine]: stays clean at any size, however small it is drawn. */
    private fun texture(b:Bitmap?=null,fine:Boolean=false):Int {
        val id=IntArray(1)
        GLES20.glGenTextures(1,id,0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,id[0])
        for((k,v) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to if(fine) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR,GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR,GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE,GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,k,v)
        if(b!=null && fine) {
            // Smaller copies of itself need sides of 64, 128, 256 and so on.
            fun even(v:Int):Int { var n=32;while(n<v && n<512) n*=2;return n }
            val square=Bitmap.createScaledBitmap(b,even(b.width),even(b.height),true)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,square,0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            if(square!==b) square.recycle()
        } else if(b!=null) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,b,0)
        return id[0]
    }
    private fun target(frameBuffer:Int,width:Int,height:Int) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,frameBuffer)
        GLES20.glViewport(0,0,width,height)
    }
    /** From here on everything goes into [t], made or changed to this size if it has to be. */
    private fun into(t:IntArray,width:Int,height:Int) {
        if(t[2]!=width || t[3]!=height) {
            if(t[1]==0) t[1]=texture() else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,t[1])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,width,height,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null)
            if(t[0]==0) GLES20.glGenFramebuffers(1,t,0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,t[0])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,t[1],0)
            check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE)
            t[2]=width
            t[3]=height
        }
        target(t[0],width,height)
    }
    private fun program(name:String)=programs.getOrPut(name) {
        val p=GLES20.glCreateProgram()
        for((kind,text) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX,GLES20.GL_FRAGMENT_SHADER to HEAD+SHADERS.getValue(name))) {
            val id=GLES20.glCreateShader(kind)
            GLES20.glShaderSource(id,text)
            GLES20.glCompileShader(id)
            GLES20.glAttachShader(p,id)
            GLES20.glDeleteShader(id)
        }
        GLES20.glLinkProgram(p)
        val ok=IntArray(1)
        GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0)
        check(ok[0]!=0) { "Filter shader $name: "+GLES20.glGetProgramInfoLog(p) }
        p
    }
    override fun close() {
        reader?.close()
        reader=null
        programs.values.forEach(GLES20::glDeleteProgram)
        val drawn=listOf(small,cut)+kept+soft
        val every=(textures.values+shadows.values+outlines.flatMap { listOf(it.lines,it.mean) }+listOf(garden,air)+drawn.map { it[1] }).filter { it!=0 }.toIntArray()
        if(every.isNotEmpty()) GLES20.glDeleteTextures(every.size,every,0)
        for(t in drawn) { if(t[0]!=0) GLES20.glDeleteFramebuffers(1,t,0);t.fill(0) }
        programs.clear();textures.clear();shadows.clear()
        outlines.clear();garden=0;air=0;masks=0
        last=null;track.clear();shownLast=0;shift=Long.MIN_VALUE;litAt=0
    }
    private companion object {
        /** Pictures to keep: as many as [Lag] can ask for at 30 a second, and one on each side. */
        const val KEPT=6
        val SQUARE=listOf(0f to 0f,1f to 0f,0f to 1f,1f to 1f)
        const val VERTEX="attribute vec2 at;attribute vec2 pc;attribute vec2 qc;varying vec2 p;varying vec2 q;void main(){gl_Position=vec4(at,0.,1.);p=pc;q=qc;}"
        const val HEAD="""#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 p;varying vec2 q;uniform sampler2D picture;
"""
        val SHADERS=mapOf(
            "copy" to "void main(){gl_FragColor=vec4(texture2D(picture,p).rgb,1.);}",
            "shrink" to """uniform vec2 part;
void main(){
  vec2 i=step(vec2(0.),p)*step(p,vec2(1.));
  vec3 c=texture2D(picture,p+part).rgb+texture2D(picture,p-part).rgb+texture2D(picture,p+vec2(part.x,-part.y)).rgb+texture2D(picture,p+vec2(-part.x,part.y)).rgb;
  gl_FragColor=vec4(c*.25*i.x*i.y,1.);
}""",
            // Each pixel's own colour decides how much of it is the person: see Matte.
            "outline" to """uniform sampler2D lines;uniform sampler2D mean;uniform sampler2D lines2;uniform sampler2D mean2;uniform sampler2D earlier;uniform sampler2D later;uniform float between;
float part(vec4 l,vec4 m,vec3 g){return dot((l.rgb-128./255.)*16.,g-m.rgb)+l.a;}
void main(){
  vec3 c=texture2D(picture,p).rgb;
  // A camera's grain is new in every picture, a person's edge is not: ask three of them, where they agree.
  vec3 x=texture2D(earlier,p).rgb-c;
  vec3 y=texture2D(later,p).rgb-c;
  float u=exp(-dot(x,x)*50.);
  float v=exp(-dot(y,y)*50.);
  vec3 g=c+(x*u+y*v)/(1.+u+v);
  vec4 l=texture2D(lines,q);
  vec4 k=texture2D(lines2,q);
  float a=mix(part(l,texture2D(mean,q),g),part(k,texture2D(mean2,q),g),between);
  float s=mix(l.a,k.a,between);
  a=smoothstep(.08,.92,a);
  a=max(a,smoothstep(.95,.995,s))*smoothstep(.012,.06,s);
  gl_FragColor=vec4(c,a);
}""",
            "around" to """uniform vec2 part;
void main(){
  vec4 s=vec4(0.);
  for(int i=0;i<4;i++){
    vec2 d=vec2(i==0||i==2?-1.:1.,i<2?-1.:1.)*part;
    vec4 c=texture2D(picture,p+d);
    float w=(1.-c.a)*(1.-c.a);
    s+=vec4(c.rgb*w,w);
  }
  gl_FragColor=s*.25;
}""",
            // Round spots of light, as a lens makes them. Bright ones count more, so lamps stay bright.
            "disc" to """uniform vec2 part;uniform float glow;
void main(){
  vec4 s=vec4(0.);float n=0.;
  for(int i=0;i<30;i++){
    float k=float(i);
    float r=sqrt((k+.5)/30.);
    float a=k*2.39996;
    vec4 c=texture2D(picture,p+vec2(cos(a),sin(a))*r*part);
    float b=dot(c.rgb,vec3(.33))/max(c.a,.02);
    float w=1.+glow*b*b*b*b;
    s+=c*w;n+=w;
  }
  gl_FragColor=s/n;
}""",
            "room" to """uniform sampler2D around;uniform sampler2D back;uniform sampler2D haze;uniform float place;uniform vec2 part;uniform vec3 tint;
void main(){
  vec4 c=texture2D(picture,p);
  float a=c.a;
  vec4 s=texture2D(around,p);
  vec3 old=s.a>.015?s.rgb/s.a:c.rgb;
  // A hair's pixel is part hair, part old wall: take the wall out before the new place comes in.
  vec3 f=clamp((c.rgb-(1.-a)*old)/max(a,.34),0.,1.);
  vec3 blur=(texture2D(picture,p+vec2(part.x,0.)).rgb+texture2D(picture,p-vec2(part.x,0.)).rgb+texture2D(picture,p+vec2(0.,part.y)).rgb+texture2D(picture,p-vec2(0.,part.y)).rgb)*.25;
  // A little crisper, but not the camera's grain.
  vec3 fine=c.rgb-blur;
  f=clamp(f+fine*.45*smoothstep(.018,.06,length(fine))*smoothstep(.9,1.,a),0.,1.);
  // Light from the new place reaches round the edge of the person.
  float edge=0.;
  for(int i=0;i<8;i++){float t=float(i)*.7854;edge+=1.-texture2D(picture,p+vec2(cos(t),sin(t))*part*9.).a;}
  edge=edge/8.*a;
  vec3 air=texture2D(haze,q).rgb;
  f=mix(f*tint,max(f*tint,air),place*edge*.30);
  vec3 there=place>.5?texture2D(back,q).rgb:old;
  // Half a step of noise, or a soft wall shows bands.
  float grain=(fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5)/200.;
  gl_FragColor=vec4(mix(there,f,a)+grain,1.);
}""",
            "sprite" to """uniform sampler2D cut;uniform float alpha;uniform vec3 light;uniform float side;uniform float behind;
void main(){
  vec4 c=texture2D(picture,p,-.6);
  c.rgb*=light*(1.+side*(p.x*2.-1.));
  float seen=mix(1.,1.-texture2D(cut,q).a,behind);
  gl_FragColor=vec4(min(c.rgb,c.a),c.a)*alpha*seen;
}""",
        )
    }
}
