package com.meyouww.feature.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.math.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meyouww.core.chat.ChatArt
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.PastelIcons
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIconTone
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme

private val inks = listOf(
    ChatArt.DEFAULT_INK to R.string.ink_rose, 0xFF212121.toInt() to R.string.ink_black,
    0xFFFFFFFF.toInt() to R.string.ink_white, 0xFF1666CC.toInt() to R.string.ink_blue,
    0xFF32844C.toInt() to R.string.ink_green, 0xFFE5A500.toInt() to R.string.ink_gold,
)

@Composable
internal fun DrawingToolbar(tool: String?, color: Int, width: Int, count: Int, busy: Boolean,
    onTool: (String) -> Unit, onColor: (Int) -> Unit, onWidth: (Int) -> Unit,
    onReset: () -> Unit, onClose: () -> Unit, onSend: () -> Unit, onManage: (() -> Unit)? = null) {
    val theme = MeyouwwTheme.crayon
    var wheel by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    if (wheel) InkWheel(color, onDismiss = { wheel = false }, onApply = { onColor(it); wheel = false })
    val resize = if (LocalReducedMotion.current) Modifier else Modifier.animateContentSize(tween(160))
    CrayonCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        cornerRadius = 24.dp, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Column(resize) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DrawingAction(SkyIcons.Close, R.string.chat_cancel, !busy, onClose)
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.selectableGroup()) {
                        DrawingTool(SkyIcons.Pencil, R.string.ink_pen, tool == PEN, !busy) { onTool(PEN) }
                        DrawingTool(SkyIcons.Eraser, R.string.ink_eraser, tool == ERASER, !busy) { onTool(ERASER) }
                        DrawingTool(SkyIcons.Scroll, R.string.ink_scroll, tool == SCROLL_CHAT, !busy) { onTool(SCROLL_CHAT) }
                    }
                    if (onManage != null) DrawingAction(SkyIcons.More, R.string.canvas_layers, !busy, onManage)
                    DrawingAction(SkyIcons.Trash, R.string.ink_reset, count > 0 && !busy, onReset)
                }
                DrawingAction(if (theme.living) SkyIcons.Send else PastelIcons.Send,
                    R.string.chat_send, count > 0 && !busy, onSend, primary = true)
            }
            if (tool == PEN || tool == ERASER) {
                val label = stringResource(R.string.ink_width, width)
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(width.dp).background(if (tool == ERASER) theme.textSoft else Color(color), CircleShape))
                    }
                    Slider(value = width.toFloat(), onValueChange = { onWidth(it.roundToInt()) }, valueRange = 1f..12f,
                        steps = 10, enabled = !busy, modifier = Modifier.weight(1f).semantics { contentDescription = label },
                        onValueChangeFinished = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) })
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (tool == PEN) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    val wheelLabel = stringResource(R.string.ink_wheel)
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy, role = Role.Button) { wheel = true }
                        .semantics { contentDescription = wheelLabel }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(30.dp).background(Brush.sweepGradient(wheelColours), CircleShape))
                    }
                    Row(Modifier.selectableGroup()) {
                        inks.forEach { (argb, label) ->
                            val name = stringResource(label)
                            val swatch = Color(argb)
                            Box(Modifier.size(48.dp).clip(CircleShape)
                                .selectable(color == argb, enabled = !busy, role = Role.RadioButton, onClick = { onColor(argb) })
                                .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                                Box(Modifier.size(28.dp).background(swatch, CircleShape).border(1.dp, theme.edge, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    if (color == argb) Icon(SkyIcons.Check, null, Modifier.size(18.dp),
                                        tint = if (swatch.luminance() < 0.18f) Color.White else Color.Black)
                                }
                            }
                        }
                    }
                }
            } else if (tool != null && tool != ERASER && tool != SCROLL_CHAT) {
                Text(stringResource(R.string.ink_place_hint), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = theme.textSoft)
            } else if (tool == ERASER) {
                Text(stringResource(R.string.ink_erase_hint), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = theme.textSoft)
            }
        }
    }
}

internal val wheelColours = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

@Composable
internal fun InkWheel(initial: Int, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    val hsv = remember(initial) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by rememberSaveable { mutableFloatStateOf(hsv[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(hsv[1]) }
    var value by rememberSaveable { mutableFloatStateOf(hsv[2]) }
    val colour = Color.hsv(hue, saturation, value)
    val label = stringResource(R.string.ink_wheel)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(label) }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(164.dp).semantics { contentDescription = label }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val radius = minOf(size.width, size.height) / 2f
                    fun choose(at: Offset) {
                        val dx = at.x - size.width / 2f
                        val dy = at.y - size.height / 2f
                        hue = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                        saturation = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
                    }
                    choose(down.position)
                    down.consume()
                    do {
                        val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        choose(move.position)
                        move.consume()
                    } while (move.pressed)
                }
            }) {
                drawCircle(Brush.sweepGradient(wheelColours))
                drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = size.minDimension / 2f))
                drawCircle(Color.Black.copy(alpha = 1f - value))
                val angle = hue * PI.toFloat() / 180f
                val marker = center + Offset(cos(angle), sin(angle)) * (saturation * size.minDimension / 2f)
                drawCircle(Color.Black, 7.dp.toPx(), marker, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, 7.dp.toPx(), marker, style = Stroke(1.dp.toPx()))
            }
            // The sliders also expose the entire wheel to keyboard and TalkBack users.
            ColourSlider(stringResource(R.string.ink_hue), hue, 359.99f) { hue = it }
            ColourSlider(stringResource(R.string.ink_saturation), saturation, 1f) { saturation = it }
            ColourSlider(stringResource(R.string.ink_brightness), value, 1f) { value = it }
        }
    }, confirmButton = {
        TextButton(onClick = { onApply(colour.toArgb()) }) {
            Box(Modifier.size(20.dp).background(colour, CircleShape).border(1.dp, Color.Gray, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ink_apply))
        }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.chat_cancel)) } })
}

@Composable
private fun ColourSlider(label: String, value: Float, maximum: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.widthIn(min = 72.dp), style = MaterialTheme.typography.labelMedium)
        Slider(value.coerceIn(0f, maximum), onValueChange = onChange, valueRange = 0f..maximum,
            modifier = Modifier.weight(1f).semantics { contentDescription = label })
    }
}

@Composable
private fun DrawingTool(icon: ImageVector, label: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val theme = MeyouwwTheme.crayon
    val ink = if (selected) theme.onFill else MaterialTheme.colorScheme.onSurface
    Column(Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(15.dp))
        .background(if (selected) theme.lilac else Color.Transparent)
        .selectable(selected, enabled = enabled, role = Role.Tab, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(stringResource(label), color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun DrawingAction(icon: ImageVector, label: Int, enabled: Boolean, onClick: () -> Unit, primary: Boolean = false) {
    val theme = MeyouwwTheme.crayon
    val description = stringResource(label)
    val modifier = if (enabled) Modifier else Modifier.alpha(0.45f).semantics { disabled() }
    if (theme.living) {
        SkyIconButton(icon, description, onClick.takeIf { enabled }, modifier = modifier,
            size = SkyIconSize.Small, tone = if (primary) SkyIconTone.Accent else SkyIconTone.Card)
    } else {
        RoundButton(if (primary) theme.red else theme.card, description, onClick, modifier = modifier, enabled = enabled) {
            Icon(icon, null, tint = if (primary) theme.onRed else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun RemoveDrawingDialog(onDismiss: () -> Unit, onRemove: (Boolean) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        CrayonCard(contentPadding = PaddingValues(18.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ink_remove), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() })
                CrayonButton(stringResource(R.string.ink_for_me), { onRemove(false) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
                CrayonButton(stringResource(R.string.ink_for_all), { onRemove(true) }, Modifier.fillMaxWidth(),
                    kind = ButtonKind.Danger, icon = SkyIcons.Trash)
                CrayonButton(stringResource(R.string.chat_cancel), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet)
            }
        }
    }
}
