package com.meyouww.core.designsystem.theme

import android.app.Activity
import android.os.Build

/**
 * Some phones (Xiaomi, Oppo, Vivo...) keep apps at 60 Hz unless they ask for more.
 * Asks for the screen's fastest mode at its current resolution (90 or 120 Hz), or leaves the choice to the phone again.
 */
fun Activity.fastestScreen(on: Boolean = true) {
    runCatching {
        @Suppress("DEPRECATION")
        val display = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay) ?: return
        val current = display.mode
        val fastest = if (!on) null else display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        val mode = fastest?.modeId ?: 0
        if (window.attributes.preferredDisplayModeId != mode) {
            window.attributes = window.attributes.also {
                it.preferredDisplayModeId = mode
                it.preferredRefreshRate = fastest?.refreshRate ?: 0f
            }
        }
    }
}
