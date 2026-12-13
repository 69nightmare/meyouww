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
    @Test fun noHourWrap() { assertEquals("26:05:06",duration(93906)) }
}
