package com.meyouww.core.calls

import kotlin.math.*

/** One number: calm while it rests, quick while it moves (the "one euro" filter by Casiez, Roussel and Vogel). [rest] in Hz. */
internal class Calm(private val rest:Float,private val quick:Float) {
    private var x=0f
    private var pace=0f
    private var at=-1L
    fun next(raw:Float,now:Long):Float {
        if(at<0) { x=raw;at=now;return raw }
        val dt=(now-at).coerceIn(1,400)/1000f
        at=now
        fun share(hz:Float)=1/(1+1/(2*PI.toFloat()*hz*dt))
        pace+=((raw-x)/dt-pace)*share(.6f)
        x+=(raw-x)*share(rest+quick*abs(pace))
        return x
    }
}

/**
 * Where the head is at any moment, from readings that come late, unevenly and tremble with the camera's noise.
 *
 * The picture on show is a few frames old ([Lag]), so there usually is a reading before it and one after it: what sits on
 * the head is placed between two known spots, and not guessed ahead. A missed reading or two changes nothing. When the face
 * is really gone, things fade out, and in again when it is back. The numbers were tuned on films of a drawn face in a dim
 * room, held still, talking, turning quickly and leaning in, with fast and slow phones.
 */
internal class FaceTrack {
    /** [seen]: from 0, gone, to 1. */
    class Shown(val face:Face,val seen:Float)
    private class Known(val at:Long,val face:Face)
    private val known=ArrayDeque<Known>()
    private var since=0L
    private var scale=1f
    private var calm=emptyList<Calm>()
    private var nose=Pt(0f,0f);private var lips=Pt(0f,0f);private var chin=Pt(0f,0f)
    private var brow=emptyList<Pt>()

    fun clear() { known.clear() }
    fun add(raw:Face,at:Long) {
        val old=known.lastOrNull()
        if(old!=null && at<=old.at) return
        // Somebody else, or the same face after a while: start over there instead of sliding across the picture.
        if(old==null || at-old.at>GONE || old.face.eyes.to(raw.eyes)>max(old.face.size,raw.size)*max(1.1f,(at-old.at)/130f)) start(raw,at)
        val turned=known.lastOrNull()?.face?.angle?.let { it+remainder(raw.angle-it) }?:raw.angle
        // In face widths, so that a face far away is no different from a near one.
        val eyes=Pt(calm[0].next(raw.eyes.x/scale,at),calm[1].next(raw.eyes.y/scale,at))*scale
        val f=raw.copy(eyes=eyes,angle=calm[2].next(turned,at),size=calm[3].next(raw.size/scale,at)*scale)
        // Nose, lips and chin belong to the head: only how they sit on it is followed.
        val k=if(old==null || known.isEmpty()) 1f else 1f-exp(-(at-old.at)/90f)
        fun near(was:Pt,p:Pt)=raw.on(p).let { Pt(was.x+(it.x-was.x)*k,was.y+(it.y-was.y)*k) }
        nose=near(nose,raw.nose);lips=near(lips,raw.lips);chin=near(chin,raw.chin)
        brow=raw.brow.mapIndexed { i,p-> near(brow.getOrElse(i) { raw.on(p) },p) }
        val face=if(known.isEmpty()) f else known.last().face.let { b-> f.copy(open=b.open+(raw.open-b.open)*max(k,.6f),smile=b.smile+(raw.smile-b.smile)*max(k,.6f),kiss=b.kiss+(raw.kiss-b.kiss)*max(k,.6f)) }
        known+=Known(at,placed(face.copy(turn=calm[4].next(raw.turn,at))))
        while(known.size>5) known.removeFirst()
    }
    private fun placed(f:Face)=f.copy(nose=f.at(nose.x,nose.y),lips=f.at(lips.x,lips.y),chin=f.at(chin.x,chin.y),brow=brow.map { f.at(it.x,it.y) })
    private fun start(raw:Face,at:Long) {
        known.clear()
        since=at
        scale=raw.size.coerceAtLeast(1f)
        calm=listOf(Calm(.6f,33f),Calm(.6f,33f),Calm(.35f,18f),Calm(.15f,12f),Calm(1f,10f))
        brow=emptyList()
    }

    /** The head in the picture taken at [time], or null when there is none. */
    fun at(time:Long):Shown? {
        val newest=known.lastOrNull()?:return null
        val late=time-newest.at
        if(late>GONE) return null
        val seen=min(((time-since+40)/160f).coerceIn(0f,1f),1f-((late-HOLD)/(GONE-HOLD).toFloat()).coerceIn(0f,1f))
        return Shown(between(time),seen)
    }
    private fun between(time:Long):Face {
        val n=known.size
        if(n==1 || time<=known[0].at) return known[0].face
        val end=known[n-1]
        if(time>=end.at) {
            // Only a little ahead, and only half believed.
            val b=known[n-2]
            val k=min(time-end.at,50L)*.5f/(end.at-b.at)
            return b.face.towards(end.face,1f+k).copy(open=end.face.open,smile=end.face.smile,kiss=end.face.kiss)
        }
        val i=(0 until n-1).last { known[it].at<=time }
        val a=known[i]
        val b=known[i+1]
        val d=(b.at-a.at).toFloat()
        val u=(time-a.at)/d
        val straight=a.face.towards(b.face,u)
        // A curve through the readings: heads don't turn at corners.
        fun curve(of:(Face)->Float):Float {
            fun slope(k:Int):Float { val p=known[max(0,k-1)];val q=known[min(n-1,k+1)];return (of(q.face)-of(p.face))/(q.at-p.at) }
            return (1+2*u)*(1-u)*(1-u)*of(a.face)+u*(1-u)*(1-u)*d*slope(i)+u*u*(3-2*u)*of(b.face)+u*u*(u-1)*d*slope(i+1)
        }
        val head=straight.copy(eyes=Pt(curve { it.eyes.x },curve { it.eyes.y }),angle=curve { it.angle },size=curve { it.size })
        fun moved(p:Pt)=straight.on(p).let { head.at(it.x,it.y) }
        return head.copy(nose=moved(straight.nose),lips=moved(straight.lips),chin=moved(straight.chin),brow=straight.brow.map(::moved))
    }
    private fun remainder(a:Float):Float { var r=a%(2*PI.toFloat());if(r>PI) r-=2*PI.toFloat();if(r< -PI) r+=2*PI.toFloat();return r }
    companion object {
        /** Without a new reading things stay this long, and are gone after that, in milliseconds. */
        const val HOLD=380L
        const val GONE=680L
    }
}

/**
 * How old the picture on show is, so that readings from before and after it are there. As little as this phone needs, and
 * never so much that lips and voice part. It changes a few milliseconds at a time, which nobody sees.
 */
internal class Lag {
    private var oldest=60f
    private var now=0f
    /** A reading arrived; until then the one before it was [age] old. */
    fun reading(age:Long) { oldest=max(age.coerceIn(0,400).toFloat(),oldest*.985f) }
    /** For the next frame, in milliseconds. */
    fun next():Long { now+=((oldest*.8f).coerceIn(LEAST,MOST)-now).coerceIn(-1f,4f);return now.toLong() }
    companion object { const val LEAST=60f;const val MOST=135f }
}
