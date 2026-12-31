package com.meyouww.core.calls

import android.Manifest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Actual encoder, DTLS, ICE, data channel, camera capture and remote decoder in one emulator. */
@RunWith(AndroidJUnit4::class)
class MediaTest {
    @get:Rule val permissions:GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO)
    /** On a weak signal the first answer can vanish. Repeating the offer must still connect the call. */
    @Test fun connectsWhenTheFirstAnswerIsLost() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val job=SupervisorJob()
            val scope=CoroutineScope(job+Dispatchers.Main)
            val frames=AtomicInteger()
            val lost=AtomicInteger()
            val media=CallMedia(context,Options(),{},{},{},{})
            lateinit var a:PeerLink
            lateinit var b:PeerLink
            try {
                media.resize(CameraTarget(Quality.Medium,30))
                media.capture()
                a=PeerLink(media.factory,emptyList(),true,media.audio,media.video,scope,{b.receive(it)},{},{},{},{},{})
                b=PeerLink(media.factory,emptyList(),false,media.audio,media.video,scope,
                    { if(it.str("kind")!="answer" || lost.getAndIncrement()>0) a.receive(it) },
                    {},{ track->track.addSink { frame->if(frame.rotatedWidth>0)frames.incrementAndGet() } },{},{},{})
                try {
                    withTimeout(20000) { while(lost.get()==0) delay(50) }
                    delay(1200)
                    check(frames.get()==0)
                    withTimeout(24000) {
                        while(frames.get()<3) { a.restart();delay(1500) }
                    }
                    check(lost.get()>=2)
                } finally { job.cancel();a.close();b.close() }
            } finally { media.close() }
        }
    }
    /** Each tap while it was still turning once counted as a broken camera. After a few, the call switched it off and blamed another app. */
    @Test fun impatientTapsOnSwitchAreNoFailure() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val lost=mutableListOf<String>()
            var runs=0
            var front:Boolean?=null
            val frames=AtomicInteger()
            val media=CallMedia(context,Options(),{ lost+=it },{ runs++ },{},{ front=it })
            suspend fun moving(what:String) {
                val before=frames.get()
                withTimeoutOrNull(20000) { while(frames.get()<before+10) delay(50) }?:error("No picture $what. Stopped: $lost")
            }
            try {
                media.preview.add { frames.incrementAndGet() }
                media.resize(CameraTarget(Quality.Medium,30))
                media.capture()
                moving("at the start")
                check(runs>0) { "Nobody was told that it runs" }
                val first=front
                media.flip()
                delay(4000)
                moving("after one switch")
                val both=org.webrtc.Camera2Enumerator(context).deviceNames.map { org.webrtc.Camera2Enumerator(context).isFrontFacing(it) }.toSet().size==2
                check(both) { "This test needs a front and a back camera" }
                check(front!=first) { "It didn't switch" }
                repeat(6) { media.flip();delay(130) }
                delay(4000)
                moving("after quick taps")
                check(lost.isEmpty()) { "Counted as a failure: $lost" }
                // Opened again after a real failure, it is still the lens they chose.
                val chosen=front
                media.capture(plain=true)
                moving("after opening again")
                check(front==chosen) { "Another lens" }
                media.stopCapture()
                withTimeoutOrNull(5000) { while(media.taken) delay(100) }?:error("Our own closed camera counts as another app's")
            } finally { media.close() }
        }
    }
    @Test fun receivesCameraFramesAndReactionTwice() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        repeat(2) {
            withContext(Dispatchers.Main) {
                val job=SupervisorJob()
                val scope=CoroutineScope(job+Dispatchers.Main)
                val frames=AtomicInteger()
                val emoji=CompletableDeferred<String>()
                val failure=CompletableDeferred<String>()
                val media=CallMedia(context,Options(),{failure.complete("Camera stopped: "+it)},{},{},{})
                lateinit var a:PeerLink
                lateinit var b:PeerLink
                try {
                    media.resize(CameraTarget(Quality.Medium,30))
                    val tuned=AtomicInteger()
                    val plain=AtomicInteger()
                    media.preview.add { frame-> (if((frame.buffer as? org.webrtc.VideoFrame.TextureBuffer)?.type==org.webrtc.VideoFrame.TextureBuffer.Type.RGB) tuned else plain).incrementAndGet() }
                    media.capture()
                    // The camera's colours are tuned before anyone sees the picture, and Natural leaves them alone.
                    withTimeout(20000) { while(tuned.get()<5) delay(50) }
                    check(plain.get()==0) { "A frame in other colours" }
                    media.look=Look.Natural
                    withTimeout(8000) { while(plain.get()<5) delay(50) }
                    media.look=Look.Warm
                    a=PeerLink(media.factory,emptyList(),true,media.audio,media.video,scope,
                        {b.receive(it)},{},{},{},{a.send("❤️")},{failure.complete("Offer failed")})
                    b=PeerLink(media.factory,emptyList(),false,media.audio,media.video,scope,
                        {a.receive(it)},{},{ track->track.addSink { frame->if(frame.rotatedWidth>0)frames.incrementAndGet() } },
                        {emoji.complete(it)},{},{failure.complete("Answer failed")})
                    try {
                        repeat(200) {
                            if(failure.isCompleted)error(failure.await())
                            if(frames.get()>=3 && emoji.isCompleted)return@repeat
                            delay(120)
                        }
                        check(emoji.isCompleted && emoji.await()=="❤️") { "No reaction" }
                        check(frames.get()>=3) { "No decoded camera frames" }
                        check(a.tune(CameraTarget(Quality.Balanced,60),3500,64,false)) { "60 fps or voice sender rejected" }
                        check(b.tune(CameraTarget(Quality.Saver,30),400,32,false)) { "Adaptive sender rejected" }
                        val measured=CompletableDeferred<LinkStats>()
                        repeat(40) {
                            if(!measured.isCompleted) {
                                a.sample { if(it.opus && (it.sentFps?:0)>0 && (it.receivedFps?:0)>0) measured.complete(it) }
                                delay(150)
                            }
                        }
                        check(measured.isCompleted) { "No Opus / live two-way FPS measurements" }
                        val weak=CameraTarget(Quality.Saver,30)
                        media.resize(weak)
                        check(a.tune(weak,3500,24,false) && b.tune(weak,3500,24,false))
                        val before=frames.get()
                        withTimeout(12000) {
                            while(frames.get()<before+6) delay(100)
                        }
                        check(media.video.enabled())
                        media.mute(true)
                        check(!media.audio.enabled())
                        media.stopCapture()
                        check(!media.video.enabled())
                    } finally { job.cancel();a.close();b.close() }
                } finally { media.close() }
                delay(500)
            }
        }
    }
}
