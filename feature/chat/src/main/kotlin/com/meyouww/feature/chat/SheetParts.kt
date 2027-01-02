package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.theme.MeyouwwTheme

/** A step lighter than the sheet by night, a step darker by day: what a group of rows or a round button lies on. */
internal val sheetFace: Color
    @Composable get() = (if (MeyouwwTheme.crayon.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF3A2A32).copy(alpha = 0.055f)).compositeOver(MeyouwwTheme.crayon.card)

/** Red that tells itself apart from the pink: a missed call, deleting. */
internal val alertInk: Color
    @Composable get() = if (MeyouwwTheme.crayon.isDark) Color(0xFFFFA587) else Color(0xFFA3142B)

/** Rows that belong together, on one rounded face. */
@Composable
internal fun SheetLines(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(sheetFace), content = content)
}

/** One row: an icon, its words, and something at the end (an arrow unless told otherwise). */
@Composable
internal fun SheetRow(icon: ImageVector, text: String, onClick: () -> Unit, last: Boolean = false, value: String? = null, color: Color = MaterialTheme.colorScheme.onSurface, end: (@Composable () -> Unit)? = null) {
    val crayon = MeyouwwTheme.crayon
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(text, style = SkyType.body, color = color, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = SkyType.body, color = crayon.textSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp))
        if (end != null) end() else Icon(SkyIcons.Next, contentDescription = null, tint = crayon.textSoft, modifier = Modifier.size(18.dp))
    }
    if (!last) HorizontalDivider(color = crayon.line)
}

/** A quiet button as wide as the sheet. */
@Composable
internal fun SheetButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(sheetFace).clickable(role = Role.Button, onClick = onClick),
    ) { Text(text, style = SkyType.tt, color = color) }
}

/** A round button with its name underneath: Call, Alarm, Mute. */
@Composable
internal fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean = false) {
    val crayon = MeyouwwTheme.crayon
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(if (on) crayon.red else sheetFace), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (on) crayon.onRed else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
        Text(label, style = SkyType.cap.copy(fontSize = 14.sp), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** One of the three large tiles of the + sheet, in a colour and its partner. */
@Composable
internal fun BigTile(icon: ImageVector, label: String, tone: SkyTone, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        modifier = modifier.heightIn(min = 104.dp).clip(RoundedCornerShape(24.dp)).background(tone.fill()).clickable(role = Role.Button, onClick = onClick).padding(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tone.ink(), modifier = Modifier.size(28.dp))
        Text(label, style = SkyType.cap.copy(fontSize = 15.sp, lineHeight = 19.sp), color = tone.ink(), textAlign = TextAlign.Center)
    }
}
