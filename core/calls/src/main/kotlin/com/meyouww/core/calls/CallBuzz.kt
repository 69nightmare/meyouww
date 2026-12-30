package com.meyouww.core.calls

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/** Felt with the phone at the ear: one buzz when the call connects, two short ones when it is over. */
internal enum class CallBuzz(private val pattern:LongArray) {
    Connected(longArrayOf(0,70)), Over(longArrayOf(0,45,80,45));

    @Suppress("DEPRECATION") // the replacements need Android 12 and 13
    fun on(context:Context) {
        val vibrator=context.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }?:return
        val effect=VibrationEffect.createWaveform(pattern,-1)
        // As part of a call it also reaches a phone whose screen is off.
        if(Build.VERSION.SDK_INT>=33) vibrator.vibrate(effect,VibrationAttributes.createForUsage(VibrationAttributes.USAGE_COMMUNICATION_REQUEST))
        else vibrator.vibrate(effect,AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING).build())
    }
}
