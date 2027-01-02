package com.meyouww.core.calls

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Leaves the app by the Home button, as a person does, and comes back. `ActivityScenario.moveToState(CREATED)` only
 * covers the screen with an empty one of the app's own, so the app never counts as left.
 */
internal object Leaving {
    private val device=InstrumentationRegistry.getInstrumentation()
    private fun state():Lifecycle.State { var s=Lifecycle.State.INITIALIZED;device.runOnMainSync { s=ProcessLifecycleOwner.get().lifecycle.currentState };return s }
    private fun until(what:String,done:()->Boolean) {
        val end=System.currentTimeMillis()+10_000
        while(!done()) { check(System.currentTimeMillis()<end) { what };Thread.sleep(50) }
    }
    /** A virtual phone that has just started may swallow the button. A person presses it again, and so does this, twice. */
    fun home() {
        fun left()=!state().isAtLeast(Lifecycle.State.STARTED)
        repeat(3) { press->
            check(device.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
            val end=System.currentTimeMillis()+10_000
            while(System.currentTimeMillis()<end) { if(left())return;Thread.sleep(50) }
            Log.w("Leaving","Home ${press+1} did nothing. In front: ${device.uiAutomation.rootInActiveWindow?.packageName}")
        }
        error("Home was pressed three times but the app is still showing. In front: ${device.uiAutomation.rootInActiveWindow?.packageName}")
    }
    fun back() {
        device.targetContext.getSystemService(ActivityManager::class.java)!!.appTasks.first().moveToFront()
        until("The app did not come back") { state()==Lifecycle.State.RESUMED }
    }
}
