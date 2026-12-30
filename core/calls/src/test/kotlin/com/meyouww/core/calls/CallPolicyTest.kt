package com.meyouww.core.calls

import org.junit.Assert.*
import org.junit.Test

class CallPolicyTest {
    @Test fun aGoodLineGets720pAndTheChoiceIsKept() {
        assertEquals(Quality.Balanced,chooseQuality("Auto",1,0.0))
        assertEquals(Quality.Balanced,chooseQuality("Auto",1,200e6))
        assertEquals(Quality.HD,chooseQuality("Full HD",1,5e6))
        assertEquals(Quality.Saver,chooseQuality("Data saver",1,7e6))
    }
    @Test fun aSlowLineGetsASmallerPictureThatStillMoves() {
        fun target(bps:Double)=cameraTarget(chooseQuality("Auto",1,bps),emptySet(),true,1,bps,0,CameraTarget(Quality.Balanced,30))
        assertEquals(listOf(240,360,480,720),listOf(150000.0,400000.0,900000.0,2e6).map { target(it).quality.height })
        assertTrue(listOf(60000.0,150000.0,400000.0,2e6).all { target(it).fps==30 })
        assertEquals(listOf(24,32,64,64),listOf(150000.0,400000.0,2e6,0.0).map(::voiceBudget))
    }
    /** The limit once followed the measured speed. WebRTC can't measure more than its limit, so one dip lasted the whole call. */
    @Test fun whatACallMayUseNeverDependsOnTheMeasuredSpeed() {
        assertTrue(ceiling("Auto",1)>=3000)
        assertTrue(ceiling("Full HD",1)>=6000)
        assertEquals(listOf(6000,1000,500),listOf(1,3,6).map { ceiling("Full HD",it) })
        assertEquals(400,ceiling("Data saver",1))
    }
    @Test fun manyPeopleAndAWarmPhoneMakeItSmallerNotChoppy() {
        assertEquals(Quality.Medium,chooseQuality("Auto",3,6e6))
        assertEquals(Quality.Low,chooseQuality("Auto",7,6e6))
        assertEquals(listOf(Quality.HD,Quality.HD,Quality.Medium,Quality.Low),(0..3).map { chooseQuality("Full HD",1,6e6,it) })
        assertEquals(30,cameraTarget(Quality.Low,emptySet(),true,1,6e6,3,CameraTarget(Quality.HD,60)).fps)
    }
    @Test fun weakSignalNeedsRealTroubleThatLasts() {
        fun link(bps:Double=5e6,loss:Double=0.0,rtt:Double=0.05,held:String="none")=LinkStats(false,bps,loss,0.0,0,30,30,720,true,rtt,held)
        assertFalse(poor(link()))
        // A voice call, or a still picture, simply doesn't use much.
        assertFalse(poor(link(bps=90000.0)))
        assertTrue(poor(link(bps=90000.0,held="bandwidth")))
        assertTrue(poor(link(loss=0.2)) && poor(link(rtt=1.0)))
        val patience=Patience()
        assertEquals(listOf(false,false,false,false,false,true,true,false,false),listOf(true,true,false,true,true,true,false,false,true).map(patience::next))
    }
    @Test fun aDimRoomKeepsItsFrameRate() {
        assertEquals(24 to 30,steadyRange(listOf(7 to 30,15 to 15,24 to 30,30 to 30),30))
        assertEquals(30 to 30,steadyRange(listOf(7 to 30,15 to 30,30 to 30),30))
        assertEquals(15 to 30,steadyRange(listOf(7 to 30,15 to 30,24 to 24),30))
        assertNull(steadyRange(listOf(7 to 30,10 to 30),30))
        assertNull(steadyRange(emptyList(),30))
        assertEquals(60 to 60,steadyRange(listOf(7 to 60,30 to 30,60 to 60),60))
    }
    @Test fun keepsTryingWithinTheServersPatience() {
        assertTrue(retryDelays.sum() in 40000..60000)
        assertTrue(retryDelays.first()<1500)
        assertTrue(OFFLINE_LIMIT<65000)
    }
    @Test fun noHourWrap() { assertEquals("26:05:06",duration(93906)) }
    @Test fun sixtyOnlyWhereItIsRealAndThereIsRoom() {
        val both=setOf(Quality.HD,Quality.Balanced)
        fun fps(q:Quality=Quality.HD,bps:Double=8e6,formats:Set<Quality> = both,peers:Int=1,warmth:Int=0,smooth:Boolean=true,before:Int=30)=
            cameraTarget(q,formats,smooth,peers,bps,warmth,CameraTarget(q,before)).fps
        assertEquals(60,fps())
        assertEquals(60,fps(Quality.Balanced))
        assertEquals(60,fps(bps=3.2e6,before=60))
        assertEquals(List(7) { 30 },listOf(fps(bps=3.2e6),fps(bps=0.0),fps(formats=emptySet()),fps(peers=3),fps(warmth=2),fps(smooth=false),fps(Quality.Medium)))
    }
    @Test fun opusPreservesOtherCodecsAndIsIdempotent() {
        val input="a=rtpmap:109 opus/48000/2\r\na=fmtp:109 minptime=10;useinbandfec=0\r\na=fmtp:111 other=5\r\n"
        val output=voiceSdp(input)
        assertEquals(input.replace("useinbandfec=0","useinbandfec=1;maxaveragebitrate=64000"),output)
        assertEquals(output,voiceSdp(output))
        assertEquals("a=fmtp:109 abc",voiceSdp("a=fmtp:109 abc"))
    }

    @Test fun wholePicture() {
        val phone=9f/20
        // Upright on upright fills the screen, and so does sideways on sideways.
        check(!showWhole(9f/16,phone));check(!showWhole(3f/4,phone));check(!showWhole(16f/9,20f/9))
        // One of the two is turned: all of the picture is shown.
        check(showWhole(16f/9,phone));check(showWhole(4f/3,phone));check(showWhole(9f/16,20f/9))
        check(!showWhole(0f,phone))
    }
}
