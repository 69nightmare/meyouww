package com.meyouww.core.designsystem.component

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.R
import com.meyouww.core.model.WallpaperFeedback

@Composable
fun WallpaperActions(id: String, fromMe: Boolean, feedback: WallpaperFeedback, onAction: (String, String, String?) -> Unit) {
    var menu by rememberSaveable(id) { mutableStateOf(false) }
    var removing by rememberSaveable(id) { mutableStateOf<String?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        listOfNotNull(feedback.mine, feedback.theirs).forEach { Text(it) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(SkyIcons.More, stringResource(R.string.wall_actions)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf(listOf("❤️", "😂", "😮"), listOf("😢", "👍", "🙏")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { emoji ->
                            FilterChip(selected = feedback.mine == emoji, onClick = {
                                menu = false
                                onAction(id, "react", emoji.takeUnless { it == feedback.mine })
                            }, label = { Text(emoji) })
                        }
                    }
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.wall_delete_me)) },
                    onClick = { menu = false; removing = "me" })
                if (fromMe) DropdownMenuItem(text = { Text(stringResource(R.string.wall_delete_all)) },
                    onClick = { menu = false; removing = "everyone" })
            }
        }
    }
    removing?.let { scope ->
        AlertDialog(onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.wall_confirm, stringResource(if (scope == "me") R.string.wall_scope_me else R.string.wall_scope_all))) },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.wall_cancel)) } },
            confirmButton = { TextButton(onClick = { removing = null; onAction(id, scope, null) }) { Text(stringResource(R.string.wall_delete)) } })
    }
}
