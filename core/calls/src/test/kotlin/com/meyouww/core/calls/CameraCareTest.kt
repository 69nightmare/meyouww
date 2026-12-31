package com.meyouww.core.calls

import org.junit.Assert.*
import org.junit.Test

class CameraCareTest {
    @Test fun itIsTriedAgainForAWhileBeforeGivingUp() {
        val care=CameraCare()
        var now=1_000_000L
        val waits=generateSequence { care.stopped(now)?.also { now+=it+4000 } }.toList()
        assertEquals(CameraCare.waits,waits)
        assertTrue(waits.sum()>=18000)
        assertNull(care.stopped(now))
    }
    @Test fun aStopAfterAGoodWhileIsANewStory() {
        val care=CameraCare()
        repeat(5) { care.stopped(1000L*it) }
        assertEquals(300L,care.stopped(4000+CameraCare.CALM+1))
        assertFalse(care.worthAWord)
        care.stopped(30000)
        assertTrue(care.worthAWord)
        care.fresh()
        assertEquals(300L,care.stopped(30500))
    }
    @Test fun theThirdTryIsPlain() {
        val care=CameraCare()
        assertEquals(listOf(false,false,true,true),List(4) { care.stopped(1000L+it);care.plain })
    }
    @Test fun anotherAppIsNamedOnlyWhenThePhoneSaysSo() {
        assertEquals(CameraWord.Stopped,whyStopped(false,0))
        assertEquals(CameraWord.Stopped,whyStopped(false,3))
        assertEquals(CameraWord.Hot,whyStopped(false,4))
        assertEquals(CameraWord.Taken,whyStopped(true,4))
        assertEquals(1,CameraWord.entries.count { "app is using" in it.text })
    }
    @Test fun wordsAboutTheCameraAreKnownAsSuch() {
        assertTrue(CameraWord.entries.all { aboutCamera(it.text) })
        assertFalse(aboutCamera("Weak signal") || aboutCamera(""))
    }
}
