package com.meyouww.feature.cycle

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Quiet sounds worked out on the phone, sample by sample: nothing to download, and never the same twice. */
internal class CalmSound(private val kind: String, private val random: Random = Random.Default) {
    private var brown = 0.0
    private var low = 0.0
    private var high = 0.0
    private var drop = 0.0
    private var pitch = 0.0
    private var n = 0L

    /** The next sample, from -1 to 1. */
    fun next(): Double {
        val t = n++ / RATE.toDouble()
        val white = random.nextDouble() * 2 - 1
        // Noise with its hiss taken out, and again softer.
        brown = (brown + 0.02 * white) / 1.02
        low += 0.12 * (white - low)
        high = 0.85 * high + 0.15 * (white - low)
        val out = when (kind) {
            "rain" -> {
                if (random.nextInt(RATE / 14) == 0) { drop = 0.35 * random.nextDouble(); pitch = 900 + 1400 * random.nextDouble() }
                drop *= 0.9988
                high * 0.34 + low * 0.12 + drop * sin(2 * PI * pitch * t)
            }
            // A wave comes in quickly and runs out slowly, about every nine seconds.
            "waves" -> {
                val at = (t % 9.0) / 9.0
                val swell = if (at < 0.35) sin(at / 0.35 * PI / 2) else exp(-(at - 0.35) * 3.4)
                brown * 2.2 * (0.25 + 0.75 * swell) + high * 0.20 * swell * swell
            }
            "wind" -> (brown * 2.4 + low * 0.10) * (0.55 + 0.30 * sin(2 * PI * t / 7.3) + 0.15 * sin(2 * PI * t / 3.1 + 1))
            // Two soft thumps, sixty times a minute.
            "heart" -> {
                val at = t % 1.0
                fun thump(from: Double, deep: Double, loud: Double) = if (at < from) 0.0 else loud * exp(-(at - from) * 16) * sin(2 * PI * deep * (at - from))
                thump(0.0, 54.0, 0.95) + thump(0.30, 66.0, 0.60) + brown * 0.35
            }
            else -> brown * 3.0
        }
        // Fades in, so it never starts with a click.
        return (out * minOf(1.0, t / 1.5)).coerceIn(-1.0, 1.0)
    }

    companion object { const val RATE = 22_050 }
}

internal class CalmPlayer {
    @Volatile private var running: Any? = null

    fun play(kind: String) {
        val me = Any()
        running = me
        thread(name = "calm", isDaemon = true) {
            runCatching {
                val size = maxOf(AudioTrack.getMinBufferSize(CalmSound.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), CalmSound.RATE / 2)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(CalmSound.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(size).build()
                try {
                    val sound = CalmSound(kind)
                    val part = ShortArray(2048)
                    track.play()
                    while (running === me) {
                        for (i in part.indices) part[i] = (sound.next() * 0.7 * Short.MAX_VALUE).toInt().toShort()
                        track.write(part, 0, part.size)
                    }
                    track.pause()
                    track.flush()
                } finally {
                    track.release()
                }
            }
        }
    }

    fun stop() { running = null }
}
