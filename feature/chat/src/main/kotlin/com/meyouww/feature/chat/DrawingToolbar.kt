package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meyouww.core.chat.ChatArt
import com.meyouww.core.designsystem.component.SkyIcons

private val inks = listOf(
    ChatArt.DEFAULT_INK to R.string.ink_rose, 0xFF212121.toInt() to R.string.ink_black,
    0xFFFFFFFF.toInt() to R.string.ink_white, 0xFF1666CC.toInt() to R.string.ink_blue,
    0xFF32844C.toInt() to R.string.ink_green, 0xFFE5A500.toInt() to R.string.ink_gold,
)

@Composable
internal fun DrawingToolbar(tool: String?, color: Int, width: Int, count: Int, busy: Boolean,
    onTool: (String) -> Unit, onColor: (Int) -> Unit, onWidth: (Int) -> Unit,
    onReset: () -> Unit, onClose: () -> Unit, onSend: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onClose, enabled = !busy) {
                Icon(SkyIcons.Close, contentDescription = stringResource(R.string.chat_cancel))
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(PEN to R.string.ink_pen, ERASER to R.string.ink_eraser, SCROLL_CHAT to R.string.ink_scroll).forEach { (key, label) ->
                    FilterChip(selected = tool == key, onClick = { onTool(key) }, enabled = !busy, label = { Text(stringResource(label)) })
                }
                TextButton(onClick = onReset, enabled = count > 0 && !busy) { Text(stringResource(R.string.ink_reset)) }
            }
            Button(enabled = count > 0 && !busy, onClick = onSend) { Text(stringResource(R.string.chat_send)) }
        }
        if (tool == PEN) Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            inks.forEach { (argb, label) ->
                val name = stringResource(label)
                Box(Modifier.size(44.dp).selectable(selected = color == argb, role = Role.RadioButton, onClick = { onColor(argb) })
                    .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (argb == color) 30.dp else 22.dp).background(Color(argb), CircleShape)
                        .border(if (argb == color) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                }
            }
            listOf(2, 4, 8).forEach { value ->
                FilterChip(selected = width == value, onClick = { onWidth(value) }, label = { Text(stringResource(R.string.ink_width, value)) })
            }
        }
        if (tool == ERASER) Text(stringResource(R.string.ink_erase_hint), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun RemoveDrawingDialog(onDismiss: () -> Unit, onRemove: (Boolean) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.ink_remove)) },
        text = {
            Column {
                TextButton(onClick = { onRemove(false) }) { Text(stringResource(R.string.ink_for_me)) }
                TextButton(onClick = { onRemove(true) }) { Text(stringResource(R.string.ink_for_all)) }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.chat_cancel)) } })
}
