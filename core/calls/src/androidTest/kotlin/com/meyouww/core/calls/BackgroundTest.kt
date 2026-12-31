package com.meyouww.core.calls

import android.Manifest
import android.app.ActivityManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.meyouww.core.designsystem.scene.SkyBackdrop
import com.meyouww.core.designsystem.scene.SkySceneSwitch
import com.meyouww.core.designsystem.theme.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Leaving the app during a video call: the picture's views come and go with the 3D sky, and the call's media lives on. */
@RunWith(AndroidJUnit4::class)
class BackgroundTest {
    @get:Rule val permissions:GrantPermissionRule=GrantPermissionRule.grant(Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO)
    private val device=InstrumentationRegistry.getInstrumentation()

    @Test fun leavingAndComingBackKeepsTheCall() {
        SkySceneSwitch.forced=true
        val frames=AtomicInteger()
        lateinit var media:CallMedia
        lateinit var scope:CoroutineScope
        lateinit var a:PeerLink
        lateinit var b:PeerLink
        val theirs=Feed()
        device.runOnMainSync {
            scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
            media=CallMedia(device.targetContext,Options(),{},{},{},{})
            media.resize(CameraTarget(Quality.Medium,30));media.capture()
            a=PeerLink(media.factory,emptyList(),true,media.audio,media.video,scope,{b.receive(it)},{},{},{},{},{})
            b=PeerLink(media.factory,emptyList(),false,media.audio,media.video,scope,{a.receive(it)},{},
                { track->track.addSink(theirs);track.addSink { frames.incrementAndGet() } },{},{},{})
        }
        fun until(what:String,limit:Long=20000,ok:()->Boolean) {
            val end=System.currentTimeMillis()+limit
            while(!ok()) { check(System.currentTimeMillis()<end) { what };Thread.sleep(60) }
        }
        until("No picture") { frames.get()>5 }
        var full by mutableStateOf(false)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario->
            scenario.onActivity { it.setContent { MeyouwwTheme(look=MeyouwwLook.Sky) { SkyBackdrop(Modifier.fillMaxSize()) {
                if(full) Video(theirs,false,Modifier.fillMaxSize())
                FloatingFeed(if(full)media.preview else theirs,false,{})
            } } } }
            val hold=android.content.Intent(device.targetContext,HoldingService::class.java)
            device.targetContext.startForegroundService(hold)
            until("No call service") { HoldingService.running }
            repeat(5) { round->
                // From the call to the chat and straight out of the app, as quickly as a person does it.
                device.runOnMainSync { full=round%2==0 }
                Thread.sleep(if(round<2)2600 else 350)
                Leaving.home()
                val before=frames.get()
                Thread.sleep(1500)
                if(round==0) until("The call's picture stopped in the background",8000) { frames.get()>before }
                Leaving.back()
                until("No picture after coming back, round $round") { frames.get()>before+3 }
            }
        }
        device.targetContext.stopService(android.content.Intent(device.targetContext,HoldingService::class.java))
        device.runOnMainSync { a.close();b.close();media.close();scope.cancel() }
        SkySceneSwitch.forced=false
        if(Build.VERSION.SDK_INT>=30) check(device.targetContext.getSystemService(ActivityManager::class.java)!!
            .getHistoricalProcessExitReasons(null,0,3).none { it.reason==5 && System.currentTimeMillis()-it.timestamp<60000 })
    }

    /** The system must know it as a call, or it may end it once another app is open. */
    @Test fun serviceIsDeclaredAsAPhoneCall() {
        val info=device.targetContext.packageManager.getServiceInfo(android.content.ComponentName(device.targetContext,CallService::class.java),0)
        check(info.foregroundServiceType and android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL!=0)
        check(info.flags and android.content.pm.ServiceInfo.FLAG_STOP_WITH_TASK==0)
    }
}
