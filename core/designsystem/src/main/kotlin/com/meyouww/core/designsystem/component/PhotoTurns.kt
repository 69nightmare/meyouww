package com.meyouww.core.designsystem.component

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Some profile photos were saved lying on their side. How many quarter turns this phone shows each one with;
 * the photo itself, and what others see, doesn't change.
 */
object PhotoTurns {
    /** Changes with every turn, so photos on screen are loaded again. */
    var version by mutableIntStateOf(0)
        private set

    private fun store(context: Context) = context.getSharedPreferences("photo_turns", Context.MODE_PRIVATE)

    fun of(context: Context, path: String): Int = store(context).getInt(path, 0)

    fun turn(context: Context, path: String) {
        val next = (of(context, path) + 1) % 4
        store(context).edit { if (next == 0) remove(path) else putInt(path, next) }
        version++
    }
}
