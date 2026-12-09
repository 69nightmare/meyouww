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
import androidx.compose.runtime.Composable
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
    onReset: () -> Unit, onClose: () -> Unit, onSend: () -> Unit) {
    val theme = MeyouwwTheme.crayon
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
                    DrawingAction(SkyIcons.Trash, R.string.ink_reset, count > 0 && !busy, onReset)
                }
                DrawingAction(if (theme.living) SkyIcons.Send else PastelIcons.Send,
                    R.string.chat_send, count > 0 && !busy, onSend, primary = true)
            }
            if (tool == PEN) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.selectableGroup()) {
                        for (value in listOf(2, 4, 8)) {
                            val label = stringResource(R.string.ink_width, value)
                            val chosen = value == width
                            Box(Modifier.size(48.dp).clip(CircleShape)
                                .selectable(chosen, enabled = !busy, role = Role.RadioButton, onClick = { onWidth(value) })
                                .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                                Box(Modifier.size(34.dp).background(if (chosen) theme.lilac else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(20.dp, value.dp).background(
                                        if (chosen) theme.onFill else MaterialTheme.colorScheme.onSurface, CircleShape))
                                }
                            }
                        }
                    }
                    Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 24.dp).background(theme.edge))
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
            } else if (tool == ERASER) {
                Text(stringResource(R.string.ink_erase_hint), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = theme.textSoft)
            }
        }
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
