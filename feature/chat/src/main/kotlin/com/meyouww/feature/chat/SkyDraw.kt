package com.meyouww.feature.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.component.liquidGlass
import com.meyouww.core.designsystem.component.skyHalo
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import kotlin.math.roundToInt

/** The five at hand, as on the website; any other one is behind the rainbow. */
internal val skyInks = listOf(
    0xFFFF6F9C.toInt() to R.string.ink_rose, 0xFFFFFFFF.toInt() to R.string.ink_white, 0xFFFFC72C.toInt() to R.string.ink_gold,
    0xFF4FC38A.toInt() to R.string.ink_green, 0xFF5AA9FF.toInt() to R.string.ink_blue,
)

/** Over the chat while you draw on it: the way out, undo (hold it to clear everything) and Send. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DrawTop(count: Int, canUndo: Boolean, busy: Boolean, onClose: () -> Unit, onUndo: () -> Unit, onClear: () -> Unit, onSend: () -> Unit, onManage: (() -> Unit)?) {
    val crayon = MeyouwwTheme.crayon
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) {
        PlainSkyIcon(SkyIcons.Close, stringResource(R.string.chat_cancel), Modifier.alpha(if (busy) 0.5f else 1f)) { if (!busy) onClose() }
        Spacer(Modifier.weight(1f))
        if (onManage != null) PlainSkyIcon(SkyIcons.More, stringResource(R.string.canvas_layers)) { if (!busy) onManage() }
        val undo = stringResource(R.string.ink_undo)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp).clip(CircleShape).alpha(if (canUndo) 1f else 0.5f).combinedClickable(
                enabled = canUndo && !busy, role = Role.Button, onClickLabel = undo, onLongClickLabel = stringResource(R.string.ink_reset),
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClear() }, onClick = onUndo,
            ).semantics { contentDescription = undo },
        ) { Icon(SkyIcons.Undo, contentDescription = null, tint = SkyInk.onSky, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.width(8.dp))
        val ready = count > 0 && !busy
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).alpha(if (ready) 1f else 0.5f).background(crayon.red).clickable(enabled = ready, role = Role.Button, onClick = onSend).padding(horizontal = 22.dp),
        ) { Text(stringResource(R.string.chat_send), style = SkyType.button, color = crayon.onRed) }
    }
}

/** Under the chat while you draw: one bar with the colours, the eraser and the stickers. */
@Composable
internal fun DrawBar(tool: String?, color: Int, busy: Boolean, onTool: (String) -> Unit, onColor: (Int) -> Unit, onStickers: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val ink = MaterialTheme.colorScheme.onSurface
    var wheel by rememberSaveable { mutableStateOf(false) }
    if (wheel) InkWheel(color, onDismiss = { wheel = false }, onApply = { onColor(it); onTool(PEN); wheel = false })
    val hint = when (tool) {
        PEN -> null
        ERASER -> R.string.ink_rub_hint
        ARRANGE -> R.string.ink_move_hint
        else -> R.string.ink_tap_hint
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
        if (hint != null) {
            Text(stringResource(hint), style = SkyType.sb.copy(shadow = skyHalo()), color = SkyInk.onSky, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().liquidGlass(31.dp).heightIn(min = 62.dp).padding(horizontal = 6.dp),
        ) {
            Row(Modifier.weight(1f).selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
                skyInks.forEach { (argb, label) ->
                    val name = stringResource(label)
                    val on = tool == PEN && color == argb
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).height(48.dp).selectable(on, enabled = !busy, role = Role.RadioButton) { onColor(argb); onTool(PEN) }.semantics { contentDescription = name },
                    ) {
                        if (on) Box(Modifier.size(32.dp).border(3.dp, Color(argb), CircleShape))
                        Box(Modifier.size(if (on) 21.dp else 24.dp).background(Color(argb), CircleShape).border(1.dp, crayon.edge, CircleShape))
                    }
                }
                val any = stringResource(R.string.ink_wheel)
                val other = tool == PEN && skyInks.none { it.first == color }
                Box(Modifier.weight(1f).height(48.dp).clickable(enabled = !busy, role = Role.Button) { wheel = true }.semantics { contentDescription = any }, contentAlignment = Alignment.Center) {
                    if (other) Box(Modifier.size(32.dp).border(3.dp, Color(color), CircleShape))
                    Box(Modifier.size(if (other) 21.dp else 24.dp).background(Brush.sweepGradient(wheelColours), CircleShape))
                }
            }
            Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 28.dp).background(crayon.line))
            listOf(Triple(SkyIcons.Eraser, R.string.ink_eraser, tool == ERASER), Triple(SkyIcons.Smile, R.string.chat_sky_stickers, tool != null && tool != PEN && tool != ERASER)).forEach { (icon, label, on) ->
                val name = stringResource(label)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(if (on) SkyTone.Pink.fill() else Color.Transparent)
                        .selectable(on, enabled = !busy, role = Role.Button) { if (icon == SkyIcons.Eraser) onTool(if (on) PEN else ERASER) else onStickers() }.semantics { contentDescription = name },
                ) { Icon(icon, contentDescription = null, tint = if (on) SkyTone.Pink.ink() else ink, modifier = Modifier.size(24.dp)) }
            }
        }
    }
}

/** How thick the pen is: a tall wedge at the side, its knob as big as the line. */
@Composable
internal fun NibSlider(width: Int, color: Color, onWidth: (Int) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.ink_width, width)
    val haptics = LocalHapticFeedback.current
    val change by rememberUpdatedState(onWidth)
    val now by rememberUpdatedState(width)
    val face = SkyInk.onSky
    Box(
        modifier.size(48.dp, 190.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(width.toFloat(), 1f..12f, 10)
                setProgress { to -> change(to.roundToInt().coerceIn(1, 12)); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun choose(y: Float) {
                        val to = (1 + (1 - y / size.height) * 11).roundToInt().coerceIn(1, 12)
                        if (to != now) { change(to); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                    }
                    choose(down.position.y)
                    down.consume()
                    do {
                        val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        choose(move.position.y)
                        move.consume()
                    } while (move.pressed)
                }
            }
            .drawBehind {
                val edge = 14.dp.toPx()
                val wedge = Path().apply {
                    moveTo(center.x - 7.dp.toPx(), edge)
                    lineTo(center.x + 7.dp.toPx(), edge)
                    lineTo(center.x + 1.5.dp.toPx(), size.height - edge)
                    lineTo(center.x - 1.5.dp.toPx(), size.height - edge)
                    close()
                }
                drawPath(wedge, face.copy(alpha = 0.34f))
                val at = Offset(center.x, edge + (12 - width) / 11f * (size.height - edge * 2))
                drawCircle(Color.Black.copy(alpha = 0.3f), (width / 2f + 7.5f).dp.toPx(), at)
                drawCircle(face, (width / 2f + 6.5f).dp.toPx(), at)
                drawCircle(color, (width / 2f + 3.5f).dp.toPx(), at)
            },
    )
}
