package com.meyouww.core.calls

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class FaceTrackTest {
    private fun face(x:Float,y:Float=500f,size:Float=200f,angle:Float=0f):Face {
        val f=Face(Pt(x,y),angle,size,Pt(x,y),Pt(x,y),Pt(x,y),emptyList(),0f,0f,0f,0f)
        return f.copy(nose=f.at(0f,-.28f),lips=f.at(0f,-.5f),chin=f.at(0f,-.85f),brow=List(15) { f.at(it/14f-.5f,.3f) })
    }
    /** Where a hat sits: the spot that shows every wrong size and tilt most. */
    private fun hat(f:Face)=f.at(0f,.95f)
    private class Seen(val time:Long,val shown:FaceTrack.Shown?)
    /** A phone that needs [took] ms for each reading and sees [truth] with the noise of a dim room, frame by frame. */
    private fun film(length:Long,took:Long=60,lost:(Long)->Boolean={ false },track:FaceTrack=FaceTrack(),truth:(Long)->Face):List<Seen> {
        val dice=Random(7)
        fun off(by:Float):Float { var s=0f;repeat(12) { s+=dice.nextFloat() };return (s-6)*by }
        val lag=Lag()
        val out=ArrayList<Seen>()
        val taken=ArrayList<Long>()
        var under:Pair<Long,Face>?=null
        var last=-1L
        var shown=0L
        for(i in 0..(length/33).toInt()) {
            val now=1000L+i*33
            taken+=now
            under?.takeIf { now-it.first>=took }?.let { (at,f)->
                under=null
                if(!lost(at-1000)) { if(last>=0) lag.reading(now-last);last=at;track.add(f,at) }
            }
            if(under==null) under=now to truth(now-1000).let { face(it.eyes.x+off(.7f),it.eyes.y+off(.7f),it.size*(1+off(.009f)),it.angle+off(.006f)) }
            val want=now-lag.next()
            shown=taken.takeLast(6).filter { it>=shown }.minBy { abs(it-want) }
            out+=Seen(shown-1000,track.at(shown))
        }
        return out
    }
    private fun tremble(l:List<Seen>,truth:(Long)->Face):Float {
        val off=l.map { hat(it.shown!!.face)-hat(truth(it.time)) }
        return sqrt(off.zipWithNext { a,b-> a.to(b).pow(2) }.average().toFloat())
    }

    @Test fun aHatOnAStillHeadIsStill() {
        val truth={ _:Long-> face(360f) }
        val l=film(6000,truth=truth).drop(40)
        // Half a pixel on a face of 200: nobody sees that.
        assertTrue("${tremble(l,truth)}",tremble(l,truth)<.5f)
        assertTrue(l.all { hat(it.shown!!.face).to(hat(face(360f)))<3f && it.shown.seen==1f })
    }
    @Test fun itStaysOnAHeadThatTurnsQuickly() {
        // 130 pixels in a quarter of a second, and back.
        val truth={ t:Long-> val k=(t%2400)/1000f;val e=((k-.4f)/.25f).coerceIn(0f,1f)-((k-1.5f)/.25f).coerceIn(0f,1f);face(360f+130*e*e*(3-2*e),angle=.22f*e) }
        for(took in listOf(25L,60L,95L)) {
            val l=film(8000,took,truth=truth).drop(40)
            val worst=l.maxOf { hat(it.shown!!.face).to(hat(truth(it.time))) }
            val most=if(took>90) 45f else 26f
            assertTrue("$took ms a reading: $worst",worst < most)
        }
    }
    @Test fun leaningInMakesItBiggerInTime() {
        val truth={ t:Long-> face(360f,size=200f*(1+.4f*((t-2000)/500f).coerceIn(0f,1f))) }
        val l=film(5000,truth=truth)
        assertEquals(280f,l.last { it.time<3100 }.shown!!.face.size,14f)
        assertEquals(200f,l.last { it.time<1900 }.shown!!.face.size,5f)
    }
    @Test fun aFewMissedReadingsChangeNothing() {
        val l=film(5000,lost={ it in 2000..2250 }) { face(360f) }.drop(40)
        assertTrue(l.all { it.shown?.seen==1f })
    }
    @Test fun aLostFaceFadesAndComesBack() {
        val l=film(8000,lost={ it in 2000..4000 }) { face(360f) }
        val seen=l.map { it.time to (it.shown?.seen?:0f) }
        assertTrue(seen.filter { it.first in 2800..3900 }.all { it.second==0f })
        assertTrue(seen.filter { it.first in 4700..8000 }.all { it.second==1f })
        // Never off or on from one picture to the next.
        assertTrue(seen.drop(20).zipWithNext().all { (a,b)-> abs(a.second-b.second)<.6f })
        assertTrue(seen.count { it.second>0f && it.second<1f }>=5)
    }
    @Test fun anotherPersonIsNotReachedBySliding() {
        val l=film(5000) { t-> face(if(t<2500) 200f else 560f) }
        assertTrue(l.mapNotNull { it.shown }.none { it.face.eyes.x in 230f..530f && it.seen>.05f })
        assertEquals(560f,l.last().shown!!.face.eyes.x,3f)
    }
    @Test fun aNewStartForgetsTheOldFace() {
        val track=FaceTrack()
        film(1000,track=track) { face(360f) }
        track.clear()
        assertNull(track.at(1500))
    }
    @Test fun spotsOnTheHeadAreFoundAgain() {
        val f=face(300f,angle=.4f)
        val p=f.on(f.at(.3f,-.7f))
        assertEquals(.3f,p.x,.001f)
        assertEquals(-.7f,p.y,.001f)
    }
    @Test fun thePictureIsNeverHeldBackForLong() {
        val slow=Lag()
        val delays=(0..300).map { if(it%6==0) slow.reading(400);slow.next() }
        assertTrue(delays.last()<=Lag.MOST.toLong() && delays.zipWithNext().all { (a,b)-> b-a<=5 })
        val fast=Lag()
        repeat(300) { fast.reading(45);fast.next() }
        assertEquals(Lag.LEAST,fast.next().toFloat(),1f)
    }
    /** Turned aside, a head looks narrower but is not smaller. */
    @Test fun turningTheHeadDoesNotShrinkIt() {
        val dice=Random(3)
        val head=List(478) { floatArrayOf(dice.nextFloat()*120-60,dice.nextFloat()*150-75,dice.nextFloat()*80-40) }
        fun turned(a:Float)=FloatArray(1434).also { r-> head.forEachIndexed { i,p-> r[i*3]=128+p[0]*cos(a)+p[2]*sin(a);r[i*3+1]=128+p[1];r[i*3+2]=-p[0]*sin(a)+p[2]*cos(a) } }
        val crop=Crop(Pt(0f,0f),300f,0f)
        val front=FaceMath.spread(turned(0f),crop)
        assertEquals(1f,FaceMath.spread(turned(.7f),crop)/front,.06f)
        assertEquals(2f,FaceMath.spread(turned(0f),crop.copy(side=600f))/front,.001f)
    }
}
