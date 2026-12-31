package com.meyouww.core.calls

/**
 * What to do when the camera stops by itself in a call: try again for about twenty seconds, first quickly, then with more
 * patience. Only then it is switched off, and said so. Pure, so it can be tested.
 */
internal class CameraCare {
    private var tries=0
    private var at=0L
    /** How long to wait before the next try, or null when it is time to stop trying. */
    fun stopped(now:Long):Long? {
        // It had been running well for a while: this is a new story.
        if(now-at>CALM) tries=0
        at=now
        return waits.getOrNull(tries++)
    }
    /** Twice with our own smooth settings, then as plain as WebRTC asks for it. */
    val plain get()=tries>2
    /** A blink at the first stop isn't worth a word. */
    val worthAWord get()=tries>1
    fun fresh() { tries=0 }
    companion object {
        val waits=listOf(300L,800L,1500L,3000L,5000L,8000L)
        const val CALM=20000L
    }
}

/** What is said about the camera. These stay until the camera runs again or is switched, and never longer. */
internal enum class CameraWord(val text:String) {
    Again("Your camera stopped. Starting it again…"),
    Taken("Another app is using your camera. Close it, then tap Camera."),
    Hot("Your phone is too hot for the camera. Let it cool down, then tap Camera."),
    Stopped("Your camera stopped. Tap Camera to try again."),
    Refused("Your camera didn’t start. Tap Camera to try again, or check the camera permission in App settings."),
}
internal fun aboutCamera(note:String)=CameraWord.entries.any { it.text==note }
/** Only what is known: another app is named only when the phone says that one has the camera. */
internal fun whyStopped(taken:Boolean,heat:Int)=when { taken->CameraWord.Taken;heat>=4->CameraWord.Hot;else->CameraWord.Stopped }
