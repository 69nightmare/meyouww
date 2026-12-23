package com.meyouww.core.calls

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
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
    fun home() {
        check(device.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
        until("Home was pressed but the app is still showing") { !state().isAtLeast(Lifecycle.State.STARTED) }
    }
    fun back() {
        device.targetContext.getSystemService(ActivityManager::class.java)!!.appTasks.first().moveToFront()
        until("The app did not come back") { state()==Lifecycle.State.RESUMED }
    }
}
