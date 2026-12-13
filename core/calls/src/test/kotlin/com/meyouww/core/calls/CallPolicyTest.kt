package com.meyouww.core.calls

import org.junit.Assert.*
import org.junit.Test

class CallPolicyTest {
    @Test fun capForThermalsAndGroupSize() {
        assertEquals(Quality.Saver,chooseQuality("Full HD",1,6000000.0,0.0,true))
        assertEquals(Quality.Low,chooseQuality("Auto",3,5000000.0,0.0,false))
        assertEquals(Quality.Saver,chooseQuality("Auto",7,5000000.0,0.0,false))
    }
    @Test fun dataSaverWinsEvenOnWifi() {
        assertEquals(Quality.Saver,chooseQuality("Data saver",1,7000000.0,0.0,false))
        assertEquals(Quality.HD,chooseQuality("Auto",1,5000000.0,0.0,false))
    }
    @Test fun defaultIs720AndDropsBeforeAudio() {
        assertEquals(Quality.Balanced,chooseQuality("Auto",1,0.0,0.0,false))
        assertEquals(Quality.Medium,chooseQuality("Auto",1,950000.0,0.0,false))
        assertEquals(Quality.Saver,chooseQuality("Auto",1,4000000.0,0.3,false))
    }
    @Test fun weakLinkKeepsAVideoBudget() {
        fun target(bps:Double,loss:Double)=cameraTarget(chooseQuality("Auto",1,bps,loss,false),
            emptySet(),true,1,bps,loss,false,CameraTarget(Quality.HD,60))
        assertEquals(480,target(950000.0,0.0).quality.height)
        assertEquals(240,target(320000.0,0.0).quality.height)
        for(t in listOf(target(150000.0,0.0), target(5000000.0,0.32))) {
            assertEquals(240,t.quality.height)
            assertTrue(t.kbps in 1..120)
            assertTrue(t.fps in 1..10)
        }
    }
    @Test fun noHourWrap() { assertEquals("26:05:06",duration(93906)) }
    @Test fun prefersRealSixtyWithNetworkHeadroom() {
        val both=setOf(Quality.HD,Quality.Balanced)
        val base=CameraTarget(Quality.Balanced,30)
        fun target(bps:Int=8000000,formats:Set<Quality> = both,peers:Int=1,loss:Double=0.0,
                   hot:Boolean=false,smooth:Boolean=true,previous:CameraTarget=base)=
            cameraTarget(Quality.HD,formats,smooth,peers,bps.toDouble(),loss,hot,previous)
        val hd=CameraTarget(Quality.HD,60)
        val balanced=CameraTarget(Quality.Balanced,60)
        assertEquals(hd,target())
        assertEquals(balanced,target(4400000))
        assertEquals(balanced,target(formats=setOf(Quality.Balanced)))
        assertEquals(30,target(formats=emptySet()).fps)
        assertEquals(30,target(peers=3).fps)
        assertEquals(30,target(loss=0.05).fps)
        assertEquals(30,target(hot=true).fps)
        assertEquals(30,target(smooth=false).fps)
        assertEquals(30,target(0).fps)
        assertEquals(hd,target(6000000,previous=hd))
        assertEquals(balanced,target(3400000,previous=balanced))
        assertEquals(30,target(2400000,previous=balanced).fps)
        assertEquals(15,cameraTarget(Quality.Saver,both,true,1,8e6,0.0,false,base).fps)
    }
    @Test fun opusPreservesOtherCodecsAndIsIdempotent() {
        val input="a=rtpmap:109 opus/48000/2\r\na=fmtp:109 minptime=10;useinbandfec=0\r\na=fmtp:111 other=5\r\n"
        val output=voiceSdp(input)
        assertEquals(input.replace("useinbandfec=0","useinbandfec=1;maxaveragebitrate=64000"),output)
        assertEquals(output,voiceSdp(output))
        assertEquals("a=fmtp:109 abc",voiceSdp("a=fmtp:109 abc"))
    }
}
