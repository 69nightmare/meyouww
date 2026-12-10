package com.meyouww.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

val LocalReconnect = compositionLocalOf { 0 }

/** A screen already open when the internet returns refreshes in place. */
@Composable
fun OnReconnect(refresh: () -> Unit) {
    val generation = LocalReconnect.current
    val initial = remember { generation }
    val action = rememberUpdatedState(refresh)
    LaunchedEffect(generation) { if (generation != initial) action.value() }
}
