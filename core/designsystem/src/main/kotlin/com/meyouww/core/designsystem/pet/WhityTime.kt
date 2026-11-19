package com.meyouww.core.designsystem.pet

import androidx.compose.runtime.Composable
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.SkyPhase
import java.time.LocalTime

/** The part of the day Whity lives in. */
enum class WhityTime { Morning, Day, Evening, Night }

/**
 * Whity's time of day. In the Living Sky look it is the sky's own phase (which may be one held all
 * day in Settings), so she sleeps under the night sky and greets the dawn. Elsewhere it is the clock.
 */
@Composable
fun whityTime(): WhityTime {
    val phase = LocalSky.current?.phase
    if (phase != null) {
        return when (phase) {
            SkyPhase.Dawn -> WhityTime.Morning
            SkyPhase.Day -> WhityTime.Day
            SkyPhase.Gold, SkyPhase.Dusk -> WhityTime.Evening
            SkyPhase.Night -> WhityTime.Night
        }
    }
    return when (LocalTime.now().hour) {
        in 6..10 -> WhityTime.Morning
        in 11..16 -> WhityTime.Day
        in 17..21 -> WhityTime.Evening
        else -> WhityTime.Night
    }
}

/** A greeting that fits the hour: "GM" in the morning, a wave by day, cosy in the evening, "GN" at night. */
@Composable
fun whityGreeting(): WhitySticker = when (whityTime()) {
    WhityTime.Morning -> WhitySticker.GreetGM
    WhityTime.Day -> WhitySticker.MoodWave
    WhityTime.Evening -> WhitySticker.MoodCozy
    WhityTime.Night -> WhitySticker.GreetGN
}
