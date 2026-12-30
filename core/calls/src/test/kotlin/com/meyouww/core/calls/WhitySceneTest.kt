package com.meyouww.core.calls

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class WhitySceneTest {
    private val w=720f
    private val h=1280f
    private fun face(x:Float=360f,y:Float=520f,size:Float=250f,angle:Float=0f,open:Float=0f,smile:Float=0f,kiss:Float=0f,turn:Float=0f):Face {
        val f=Face(Pt(x,y),angle,size,Pt(x,y),Pt(x,y),Pt(x,y),emptyList(),open,smile,kiss,turn)
        return f.copy(nose=f.at(0f,-.28f),lips=f.at(0f,-.5f),chin=f.at(0f,-.85f),brow=(-7..7).map { f.at(it/7f*.5f,.36f-.3f*(it/7f)*(it/7f)) })
    }
    private fun run(s:WhityScene,from:Long,to:Long,f:(Long)->Face?):List<Sprite> { var out=emptyList<Sprite>();for(t in from..to step 33) out=s.frame(t,f(t),w,h).toList();return out }

    @Test fun everythingStaysOnATiltedHead() {
        for(filter in listOf(Filter.Shades,Filter.Beanie,Filter.Crown,Filter.Bow,Filter.Party,Filter.Santa,Filter.Whity)) for(angle in listOf(-.6f,0f,.6f)) {
            val f=face(angle=angle)
            val sprites=run(WhityScene(filter),0,2000) { f }
            assertTrue("$filter",sprites.isNotEmpty())
            for(s in sprites) assertTrue("$filter $s",Pt(s.x,s.y).to(f.eyes)<f.size*1.35f && abs(s.angle-angle)<.35f && s.shadow>0 && s.lit)
            if(filter!=Filter.Shades && filter!=Filter.Whity) assertTrue((sprites[0].y-f.eyes.y)*cos(angle)-(sprites[0].x-f.eyes.x)*sin(angle)<0)
        }
        assertTrue(run(WhityScene(Filter.Beanie),0,500) { null }.isEmpty())
    }
    @Test fun earsLagBehindAndSettle() {
        val s=WhityScene(Filter.Whity)
        run(s,0,1000) { face() }
        val swung=(0..6).map { i-> s.frame(1033L+i*33,face(angle=i*.07f),w,h).first().angle-i*.07f }
        assertTrue(swung.min()<-.08f)
        val calm=run(s,1300,5000) { face(angle=.42f) }.first().angle
        assertEquals(.42f,calm,.02f)
        assertTrue(s.frame(5033,face(open=.9f),w,h).any { it.art==R.drawable.fx_tongue })
    }
    @Test fun sleepsUntilTheHeadMovesTooFastAndComesBack() {
        val s=WhityScene(Filter.Nap)
        assertTrue(run(s,0,3000) { face(x=360+20*sin(it/900f)) }.any { it.art==R.drawable.fx_nap })
        val fast=run(s,3033,3700) { face(x=360+240*sin(it/70f)) }
        assertTrue(fast.any { it.art==R.drawable.fx_startled })
        assertTrue(run(s,3733,9000) { face() }.any { it.art==R.drawable.fx_nap })
    }
    @Test fun aKissIsDeliveredOnce() {
        var kissed=0
        val s=WhityScene(Filter.Kiss) { if(it==Happening.Kissed) kissed++ }
        run(s,0,1000) { face(kiss=.2f) }
        assertEquals(0,kissed)
        val seen=mutableSetOf<Int>()
        for(t in 1033L..4000L step 33) s.frame(t,face(kiss=if(t<1500) .9f else 0f),w,h).forEach { seen+=it.art }
        assertEquals(1,kissed)
        assertTrue(R.drawable.fx_fly in seen && Art.HEART in seen)
        s.kissNow=true
        run(s,5000,8500) { null }
        assertEquals(2,kissed)
    }
    @Test fun halvesJoinOnlyWhenBothLeanIn() {
        val told=mutableListOf<Boolean>()
        val s=WhityScene(Filter.Hearts) { if(it is Happening.Leaning) told+=it.near }
        run(s,0,2000) { face(size=200f) }
        val alone=run(s,2033,4000) { face(size=320f) }
        assertEquals(listOf(true),told)
        assertTrue(alone.any { it.art==Art.LEFT } && alone.none { it.art==Art.HEART && it.alpha>.2f })
        s.theyLean=true
        val both=run(s,4033,6500) { face(size=320f) }
        assertTrue(both.any { it.art==Art.HEART && it.alpha>.9f } && both.none { it.art==Art.LEFT })
        run(s,6533,9000) { face(size=200f) }
        assertEquals(listOf(true,false),told)
    }
    @Test fun snowPilesUpAndIsShakenOff() {
        val s=WhityScene(Filter.None).apply { snowing=true }
        run(s,0,12000) { face() }
        val deep=s.pile
        assertTrue(deep>.6f)
        run(s,12033,13500) { face(turn=.3f*sin(it/80f)) }
        assertTrue(s.pile<deep/2)
    }
    @Test fun whatIsBehindIsMarked() {
        val whity=run(WhityScene(Filter.Shoulder),0,3000) { face(size=200f) }.single()
        assertTrue(whity.behind && whity.x>360f && whity.art==R.drawable.fx_calm)
        assertEquals(R.drawable.fx_laugh,run(WhityScene(Filter.Shoulder),0,3000) { face(size=200f,smile=1f) }.single().art)
        val snow=run(WhityScene(Filter.None).apply { snowing=true },0,9000) { face(size=200f) }
        assertTrue(snow.any { it.behind } && snow.any { it.art==Art.FLAKE && !it.behind })
        // Snow lies on both shoulders, mirrored, and the cap's lower edge doesn't rise with it.
        assertEquals(2,snow.count { it.art==R.drawable.fx_snow_drift });assertTrue(snow.any { it.art==R.drawable.fx_snow_drift && it.w<0 })
        val low={ all:List<Sprite>-> all.first { it.art==R.drawable.fx_snow_cap }.let { it.y+it.h/2 } }
        assertEquals(low(snow),low(run(WhityScene(Filter.None).apply { snowing=true },0,16000) { face(size=200f) }),1f)
        // Over every filter, on top of what is worn, and gone when it is switched off.
        for(filter in Filter.entries) {
            val scene=WhityScene(filter).apply { snowing=true }
            val all=run(scene,0,9000) { face(size=200f) }
            assertTrue("$filter",all.any { it.art==Art.FLAKE && it.behind } && all.any { it.art==R.drawable.fx_snow_cap })
            assertEquals(Needs.Both,filter.needs(true))
            scene.snowing=false
            assertTrue("$filter",run(scene,9033,9200) { face(size=200f) }.none { it.art==Art.FLAKE || it.art==R.drawable.fx_snow_cap || it.art==R.drawable.fx_snow_drift })
        }
        fun top(filter:Filter)=run(WhityScene(filter).apply { snowing=true },0,16000) { face(size=200f) }.filter { it.art==R.drawable.fx_snow_cap }.minOf { it.y }
        assertTrue(top(Filter.Beanie)<top(Filter.None)-100f)
        for(hour in listOf(12,22)) assertTrue(run(WhityScene(Filter.Garden,hour=hour),0,500) { null }.any { it.art==(if(hour==12) Art.GRASS else Art.GRASS_NIGHT) })
    }
    @Test fun theOutlineFollowsColoursNotTheRoughMask() {
        // Dark hair, one spot wide, on a light wall; the model only sees a blurred edge at 128.
        val n=256
        val rgba=java.nio.ByteBuffer.allocateDirect(n*n*4)
        val truth=FloatArray(n*n)
        for(y in 0 until n) for(x in 0 until n) {
            val person=x<128 || (y%8==0 && x<136)
            truth[y*n+x]=if(person) 1f else 0f
            val c=if(person) intArrayOf(58,40,30) else intArrayOf(200,190,178)
            for(k in 0..2) rgba.put((y*n+x)*4+k,(c[k]+(x*7+y*13)%5).toByte())
        }
        val rough=FloatArray(n*n) { val x=it%n;(.5f-(x-129)/12f).coerceIn(0f,1f) }
        val lines=java.nio.ByteBuffer.allocateDirect(n*n*4)
        val mean=java.nio.ByteBuffer.allocateDirect(n*n*4)
        Matte().solve(rgba,rough,lines,mean)
        // The same sum as in WhityStage's shader.
        fun b(from:java.nio.ByteBuffer,i:Int)=(from.get(i).toInt() and 255)/255f
        fun step(lo:Float,hi:Float,v:Float)=((v-lo)/(hi-lo)).coerceIn(0f,1f).let { it*it*(3-2*it) }
        fun alpha(x:Int,y:Int):Float {
            val i=(y*n+x)*4
            val l=b(lines,i+3)
            var a=l
            for(k in 0..2) a+=(b(lines,i+k)-128f/255)*Matte.STEEP*(b(rgba,i+k)-b(mean,i+k))
            return maxOf(step(.08f,.92f,a),step(.95f,.995f,l))*step(.012f,.06f,l)
        }
        var before=0f
        var after=0f
        for(y in 20 until 236) for(x in 118..142) { before+=abs(rough[y*n+x]-truth[y*n+x]);after+=abs(alpha(x,y).coerceIn(0f,1f)-truth[y*n+x]) }
        assertTrue("$after of $before",after<before*.55f)
        // A hair against the wall beside it.
        assertTrue("${alpha(130,80)} beside ${alpha(130,84)}, further out ${alpha(133,80)} beside ${alpha(133,84)}",alpha(130,80)>alpha(130,84)+.4f && alpha(133,80)>alpha(133,84)*1.5f)
        assertEquals(1f,alpha(40,100),.02f);assertEquals(0f,alpha(220,100),.02f)
    }
    @Test fun lightIsReadFromTheRoomNotFromTheSkin() {
        fun room(wall:Int,skin:Int,right:Float=1f,blue:Float=1f):RoomLight {
            val p=java.nio.ByteBuffer.allocateDirect(256*256*4)
            for(y in 0 until 256) for(x in 0 until 256) { val face=x in 80..176 && y in 60..200;val v=(if(face) skin*(if(x>128) right else 1f) else wall.toFloat())
                for(k in 0..2) p.put((y*256+x)*4+k,(v*(if(k==2) blue else 1f)).toInt().toByte()) }
            return RoomLight.of(p,256,Pt(105f,130f),Pt(151f,130f),24f)
        }
        val light=room(210,190)
        val dark=room(210,70)
        assertEquals(light.g,dark.g,.02f)
        assertTrue(room(60,50).g<light.g*.65f)
        assertEquals(0f,light.side,.01f);assertTrue(room(210,150,right=.6f).side<-.15f)
        assertTrue(room(210,150,blue=.6f).let { it.b<it.r*.88f })
    }
    @Test fun treatsAreCaughtWithAnOpenMouthOnly() {
        var best=0
        fun play(open:Float):Int { val s=WhityScene(Filter.Treats) { if(it is Happening.Caught) best=it.score }
            var x=360f
            for(t in 0L..20000L step 33) { val under=s.frame(t,face(x=x,open=open),w,h).filter { it.art in WhityScene.TREATS }.maxByOrNull { it.y };if(under!=null) x+=(under.x-x)*.2f }
            return s.score }
        assertEquals(0,play(0f))
        val caught=play(.8f)
        assertTrue("$caught",caught>=6)
        assertEquals(caught,best)
    }
    @Test fun theModelsAreReadTheRightWay() {
        // One sure box in the first grid, on the right half, tilted.
        val boxes=Array(896) { FloatArray(16) }
        val scores=Array(896) { floatArrayOf(-20f) }
        val at=2*(16*8+12)
        scores[at][0]=3f
        boxes[at]=FloatArray(16).also { it[2]=32f;it[3]=32f;it[4]=-6f;it[5]=-6f;it[6]=6f;it[7]=0f }
        val c=checkNotNull(FaceMath.find(boxes,scores,Crop(Pt(360f,640f),1280f,0f)))
        assertEquals(360f+(12.5f/16-.5f)*1280,c.centre.x,1f)
        assertEquals(480f,c.side,1f)
        assertEquals(atan2(6f,12f),c.angle,.01f)
        assertNull(FaceMath.find(boxes,Array(896) { floatArrayOf(-3f) },Crop(Pt(0f,0f),1f,0f)))
        // Points come back through the turned square to where they were.
        val raw=FloatArray(1434)
        raw[3*4]=192f;raw[3*4+1]=128f
        val p=FaceMath.points(raw,Crop(Pt(100f,200f),80f,(PI/2).toFloat()))
        assertEquals(100f,p[4].x,.01f);assertEquals(220f,p[4].y,.01f)
    }
    @Test fun expressionsAreMeasuredAgainstTheirOwnMouth() {
        fun points(mouth:Float,gap:Float):List<Pt> = MutableList(478) { Pt(0f,0f) }.also { p->
            p[33]=Pt(-50f,0f);p[263]=Pt(50f,0f);p[234]=Pt(-80f,20f);p[454]=Pt(80f,20f);p[10]=Pt(0f,-60f);p[152]=Pt(0f,130f);p[4]=Pt(0f,40f)
            p[61]=Pt(-mouth*50,80f);p[291]=Pt(mouth*50,80f);p[13]=Pt(0f,80f-gap*95);p[14]=Pt(0f,80f+gap*95) }
        for(usual in listOf(.50f,.56f,.62f)) {
            val rest=FaceMath.Rest()
            repeat(400) { FaceMath.face(points(usual,.01f),rest) }
            val calm=FaceMath.face(points(usual,.01f),rest)
            assertTrue("$usual $calm",calm.smile<.1f && calm.kiss<.1f && calm.open==0f)
            assertTrue(FaceMath.face(points(usual*1.27f,.02f),rest).smile>.8f)
            assertTrue(FaceMath.face(points(usual*.75f,.02f),rest).kiss>.8f)
            assertTrue(FaceMath.face(points(usual,.2f),rest).open>.9f)
        }
        val f=FaceMath.follow(points(.56f,.01f))
        assertEquals(0f,f.angle,.001f);assertEquals(285f,f.side,1f)
    }
}
