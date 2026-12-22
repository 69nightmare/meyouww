package com.meyouww.feature.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.meyouww.core.designsystem.component.WhitySticker

/** A sticker on its way from a picker to a place on the chat. The picker may be a window of its own, so places are on the screen. */
@Stable
internal class StickerDrag {
    var sticker by mutableStateOf<WhitySticker?>(null)
    var at by mutableStateOf(Offset.Zero)
    /** The chat's own check: is this place on it? */
    var over: (Offset) -> Boolean = { false }
    var drop: (WhitySticker, Offset) -> Unit = { _, _ -> }
}

/**
 * A tap sends the sticker. Holding it picks it up: carried onto the chat and let go, it stays there ([onDropped]).
 * Held and let go without moving, it is placed with a tap as before ([onPlace]).
 */
@Composable
internal fun Modifier.pickSticker(sticker: WhitySticker, drag: StickerDrag?, label: String, placeLabel: String, onPlace: () -> Unit, onDropped: () -> Unit, onPick: () -> Unit): Modifier {
    val cell = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val haptics = LocalHapticFeedback.current
    val place by rememberUpdatedState(onPlace)
    val dropped by rememberUpdatedState(onDropped)
    return this
        .onGloballyPositioned { cell[0] = it }
        .clickable(onClickLabel = label, onClick = onPick)
        .semantics { onLongClick(placeLabel) { place(); true } }
        .then(
            if (drag == null) {
                Modifier
            } else {
                Modifier.pointerInput(sticker, drag) {
                    var moved = false
                    fun follow(to: Offset) { cell[0]?.takeIf { it.isAttached }?.let { drag.at = it.localToScreen(to) } }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { start ->
                            moved = false
                            follow(start)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, by ->
                            change.consume()
                            if (!moved && by == Offset.Zero) return@detectDragGesturesAfterLongPress
                            moved = true
                            follow(change.position)
                            drag.sticker = sticker
                        },
                        onDragEnd = {
                            val on = drag.sticker != null && drag.over(drag.at)
                            val to = drag.at
                            drag.sticker = null
                            if (on) { dropped(); drag.drop(sticker, to) } else if (!moved) place()
                        },
                        onDragCancel = { drag.sticker = null },
                    )
                }
            },
        )
}
