package com.meyouww.feature.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meyouww.core.calls.CallTimes
import com.meyouww.core.calls.PastCall
import com.meyouww.core.chat.MediaKind
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.Sticker
import com.meyouww.core.designsystem.component.WhityPacks
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.component.liquidGlass
import com.meyouww.core.designsystem.component.rememberFileImage
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** Something you can do, with its icon. [alert]: it takes something away for good. */
internal class MenuAct(val icon: ImageVector, val label: String, val action: () -> Unit, val alert: Boolean = false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RiseSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, clear: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val crayon = MeyouwwTheme.crayon
    RisingSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (clear) Color.Transparent else crayon.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = if (clear) Color.Transparent else androidx.compose.material3.BottomSheetDefaults.ScrimColor,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        modifier = modifier,
        dragHandle = { SheetGrip() },
        content = content,
    )
}

// ---- A message, lifted

/**
 * Press and hold: the chat steps back, the message stays where it was with six feelings over it and what you can do
 * under it. The everyday things are round buttons in one row; the rare ones are lines below.
 */
@Composable
internal fun MessageMenu(
    mine: Boolean,
    /** Where the message stands in the window (px), so the copy lies on top of it. */
    top: Float,
    reactions: List<String>,
    chosen: Set<String>,
    onReact: (String) -> Unit,
    onDismiss: () -> Unit,
    quick: List<MenuAct>,
    rows: List<MenuAct>,
    message: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MessageMenuContent(mine, top, reactions, chosen, onReact, onDismiss, quick, rows, message)
    }
}

@Composable
internal fun MessageMenuContent(
    mine: Boolean, top: Float, reactions: List<String>, chosen: Set<String>, onReact: (String) -> Unit, onDismiss: () -> Unit,
    quick: List<MenuAct>, rows: List<MenuAct>, message: @Composable () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val side = if (mine) Alignment.End else Alignment.Start
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val close = stringResource(R.string.menu_close)
    val tall = LocalConfiguration.current.screenHeightDp.dp
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = if (crayon.isDark) 0.66f else 0.46f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = close, onClick = onDismiss),
    ) {
        Layout(content = {
            // The feelings
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.clip(RoundedCornerShape(28.dp)).background(crayon.card).padding(4.dp),
            ) {
                reactions.forEach { emoji ->
                    val on = emoji in chosen
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(if (on) SkyTone.Pink.fill() else Color.Transparent)
                            .clickable(role = Role.Button) { onReact(emoji) }.semantics { selected = on },
                    ) { Text(emoji, style = SkyType.h2) }
                }
            }
            // The message itself, as it stands in the chat
            Box(Modifier.heightIn(max = tall * 0.36f).fillMaxWidth().verticalScroll(rememberScrollState()).clearAndSetSemantics { }) {
                message()
                Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss))
            }
            // What you can do
            Column(Modifier.widthIn(max = 348.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(crayon.card).padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(bottom = 10.dp)) {
                    quick.forEach { act ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = act.action).padding(vertical = 4.dp),
                        ) {
                            Box(Modifier.size(46.dp).clip(CircleShape).background(sheetFace), contentAlignment = Alignment.Center) {
                                Icon(act.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                            }
                            Text(act.label, style = SkyType.cap, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        }
                    }
                }
                rows.forEach { act ->
                    HorizontalDivider(color = crayon.line)
                    SheetRow(act.icon, act.label, act.action, last = true, color = if (act.alert) alertInk else MaterialTheme.colorScheme.onSurface, end = {})
                }
            }
        }) { parts, room ->
            val loose = room.copy(minWidth = 0, minHeight = 0)
            val edge = 14.dp.roundToPx()
            val gap = 10.dp.roundToPx()
            val above = parts[0].measure(loose)
            val self = parts[1].measure(loose.copy(maxWidth = loose.maxWidth - edge * 2))
            val below = parts[2].measure(loose.copy(maxWidth = loose.maxWidth - edge * 2))
            layout(room.maxWidth, room.maxHeight) {
                val ceiling = insets.getTop(density) + edge
                val floor = room.maxHeight - insets.getBottom(density) - edge
                val all = above.height + gap + self.height + gap + below.height
                val y = (top.toInt() - above.height - gap).coerceIn(ceiling, (floor - all).coerceAtLeast(ceiling))
                fun x(width: Int) = if (side == Alignment.End) room.maxWidth - edge - width else edge
                above.place(x(above.width), y)
                self.place(edge, y + above.height + gap)
                below.place(x(below.width), y + above.height + gap + self.height + gap)
            }
        }
    }
}

// ---- What is pinned

/** The message pinned for everyone here. A tap goes to it (and to the next, if there are more). */
@Composable
internal fun PinnedBar(text: String, at: Int, total: Int, onOpen: () -> Unit, onUnpin: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().liquidGlass(24.dp).clip(RoundedCornerShape(24.dp)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = stringResource(R.string.pin_go), onClick = onOpen).heightIn(min = 52.dp).padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(SkyIcons.Pin, contentDescription = null, tint = SkyTone.Pink.ink().takeIf { MeyouwwTheme.crayon.isDark } ?: SkyInk.link, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(if (total > 1) stringResource(R.string.pin_title_of, at, total) else stringResource(R.string.pin_title), style = SkyType.cap, color = MeyouwwTheme.crayon.textSoft)
                Text(text, style = SkyType.sb, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        PlainSkyIcon(SkyIcons.Close, stringResource(R.string.pin_off), Modifier.padding(horizontal = 2.dp), ink, onUnpin)
    }
}

// ---- Calls

private fun kindOf(call: PastCall): Int = when {
    call.missed && call.video -> R.string.call_missed_video
    call.missed -> R.string.call_missed_voice
    call.video -> R.string.call_video
    else -> R.string.call_voice
}

/** "1 min", "No answer", "Declined"; empty when there is nothing to add. */
@Composable
private fun endOf(call: PastCall): String {
    val s = call.seconds
    return when {
        s in 1..59 -> stringResource(R.string.call_seconds, s)
        s in 60..3599 -> stringResource(R.string.call_minutes, (s + 30) / 60)
        s >= 3600 -> stringResource(R.string.call_hours, s / 3600, s % 3600 / 60)
        call.missed -> ""
        call.outgoing && call.state == "missed" -> stringResource(R.string.call_no_answer)
        call.state == "declined" -> stringResource(R.string.call_declined)
        call.state == "busy" -> stringResource(R.string.call_busy)
        call.state == "cancelled" -> stringResource(R.string.call_cancelled)
        call.state == "failed" -> stringResource(R.string.call_failed)
        else -> ""
    }
}

/** One quiet line between the messages. The newest call can be made again from it. */
@Composable
internal fun CallLine(call: PastCall, last: Boolean, onOpen: () -> Unit, onAgain: () -> Unit) {
    val ink = if (call.missed) alertInk else SkyInk.onSkySoft
    val end = endOf(call)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.calls_open), onClick = onOpen).heightIn(min = 44.dp).padding(horizontal = 10.dp),
        ) {
            Icon(if (call.video) SkyIcons.VideoCall else SkyIcons.Handset, contentDescription = null, tint = ink, modifier = Modifier.size(17.dp))
            Text(stringResource(kindOf(call)) + if (end.isEmpty()) "" else ", $end", style = SkyType.sb, color = ink)
        }
        if (last) {
            Box(
                Modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onAgain).heightIn(min = 44.dp).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(if (call.outgoing) R.string.call_again else R.string.call_back), style = SkyType.tt, color = SkyInk.onSky) }
        }
    }
}

@Composable
internal fun CallsSheet(name: String, peerId: String, group: Boolean, calls: List<PastCall>, onDismiss: () -> Unit, onCall: (Boolean) -> Unit) {
    val times = com.meyouww.core.calls.rememberCallTimes(peerId, group)
    RiseSheet(onDismiss) { CallsContent(name, calls, onCall, times) }
}

/** Every call with them, by day: which way it went, when, how long; missed ones in red. */
@Composable
internal fun CallsContent(name: String, calls: List<PastCall>, onCall: (Boolean) -> Unit, times: CallTimes? = null) {
    val crayon = MeyouwwTheme.crayon
    var only by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val days = remember(calls, only) { calls.filter { !only || it.missed }.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toList() }
    val locale = LocalConfiguration.current.locales[0]
    LazyColumn(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
    ) {
        item {
            Text(stringResource(R.string.calls_title, name), style = SkyType.h2, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp).semantics { heading() })
            if (times != null && times.seconds > 0) TalkTime(times)
            Segments(listOf(stringResource(R.string.calls_all), stringResource(R.string.calls_missed)), if (only) 1 else 0) { only = it == 1 }
        }
        if (days.isEmpty()) {
            item { Text(stringResource(if (only) R.string.calls_none_missed else R.string.calls_none), style = SkyType.body, color = crayon.textSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 36.dp)) }
        }
        itemsIndexed(days, key = { _, d -> d.first.toEpochDay() }) { _, (day, list) ->
            Text(
                when (day) {
                    today -> stringResource(R.string.chat_day_today)
                    today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
                    else -> day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
                },
                style = SkyType.h3, modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
            )
            SheetLines {
                list.forEachIndexed { i, call ->
                    val ink = if (call.missed) alertInk else MaterialTheme.colorScheme.onSurface
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 18.dp, end = 8.dp)) {
                        Icon(
                            if (call.outgoing) SkyIcons.CallOut else SkyIcons.CallIn,
                            contentDescription = stringResource(if (call.outgoing) R.string.call_outgoing else R.string.call_incoming), tint = ink, modifier = Modifier.size(20.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(kindOf(call)), style = SkyType.tt, color = ink)
                            val end = endOf(call)
                            Text(DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(call.at)) + if (end.isEmpty()) "" else " · $end", style = SkyType.sb, color = crayon.textSoft)
                        }
                        PlainSkyIcon(
                            if (call.video) SkyIcons.VideoCall else SkyIcons.Handset, stringResource(if (call.video) R.string.calls_again_video else R.string.calls_again_voice, name),
                            tint = MaterialTheme.colorScheme.onSurface,
                        ) { onCall(call.video) }
                    }
                    if (i < list.lastIndex) HorizontalDivider(color = crayon.line)
                }
            }
        }
    }
}

/** "9 h 24 min", "48 min", "35 s". */
@Composable
internal fun spell(seconds: Long): String = when {
    seconds < 60 -> stringResource(R.string.call_seconds, seconds)
    seconds < 3600 -> stringResource(R.string.call_minutes, seconds / 60)
    seconds % 3600 < 60 || seconds >= 360_000 -> stringResource(R.string.call_whole_hours, seconds / 3600)
    else -> stringResource(R.string.call_hours, seconds / 3600, seconds % 3600 / 60)
}

/** All the time on calls with them: the sum, this month and the longest, and the last six months as bars. */
@Composable
internal fun TalkTime(times: CallTimes) {
    val ink = SkyTone.Pink.ink()
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.padding(bottom = 14.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(SkyTone.Pink.fill()).padding(16.dp)) {
        Text(spell(times.seconds), style = SkyType.h1, color = ink, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.calls_total), style = SkyType.body, color = ink)
        val most = times.months.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(112.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            times.months.forEachIndexed { i, (month, seconds) ->
                val at = remember(month) { runCatching { java.time.YearMonth.parse(month) }.getOrNull() } ?: return@forEachIndexed
                val said = at.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale) + ", " + spell(seconds)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = said },
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(if (seconds == 0L) 0.04f else (seconds.toFloat() / most).coerceAtLeast(0.08f)).clip(RoundedCornerShape(10.dp))
                                .background(if (i == times.months.lastIndex) MeyouwwTheme.crayon.red else ink.copy(alpha = if (seconds == 0L) 0.2f else 0.42f)),
                        )
                    }
                    Text(at.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, locale), style = if (i == times.months.lastIndex) SkyType.cap else SkyType.hp, color = ink)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TalkFact(spell(times.months.lastOrNull()?.second ?: 0), stringResource(R.string.calls_this_month), ink)
            TalkFact(spell(times.longest), stringResource(R.string.calls_longest), ink)
            TalkFact((times.voice + times.video).toString(), stringResource(R.string.calls_count), ink)
        }
    }
}

@Composable
private fun RowScope.TalkFact(value: String, label: String, ink: Color) {
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(ink.copy(alpha = 0.11f)).padding(horizontal = 11.dp, vertical = 9.dp)) {
        Text(value, style = SkyType.tt, color = ink)
        Text(label, style = SkyType.sm, color = ink)
    }
}

/** Two or three choices side by side in one well; the chosen one is raised. */
@Composable
internal fun Segments(labels: List<String>, chosen: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(sheetFace).padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { i, label ->
            val on = i == chosen
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(20.dp)).background(if (on) SkyTone.Pink.fill() else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onChoose(i) },
            ) { Text(label, style = SkyType.tt, color = if (on) SkyTone.Pink.ink() else crayon.textSoft) }
        }
    }
}

// ---- + and stickers

/** What the + opens: three large things for the chat, and under them what happens on their phone. */
@Composable
internal fun SendSheet(peerName: String?, big: List<Pair<MenuAct, SkyTone>>, round: List<MenuAct>, onRinger: ((String) -> Unit)?, onDismiss: () -> Unit) {
    RiseSheet(onDismiss) { SendContent(peerName, big, round, onRinger) }
}

@Composable
internal fun SendContent(peerName: String?, big: List<Pair<MenuAct, SkyTone>>, round: List<MenuAct>, onRinger: ((String) -> Unit)?) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            big.forEach { (act, tone) -> BigTile(act.icon, act.label, tone, act.action, Modifier.weight(1f).fillMaxHeight()) }
        }
        if (round.isNotEmpty()) {
            Text(
                if (peerName != null) stringResource(R.string.send_on_phone, peerName) else stringResource(R.string.send_group), style = SkyType.h3,
                modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 12.dp).semantics { heading() },
            )
            Rounds(round)
        }
        if (onRinger != null) {
            val modes = listOf("ring" to R.string.send_ring, "vibrate" to R.string.send_vibrate, "mute" to R.string.send_mute)
            Text(stringResource(R.string.send_sound), style = SkyType.t, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(sheetFace).padding(4.dp)) {
                modes.forEach { (mode, label) ->
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onRinger(mode) }, contentAlignment = Alignment.Center) {
                        Text(stringResource(label), style = SkyType.tt, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

/** Round buttons next to each other, four to a row. */
@Composable
private fun Rounds(acts: List<MenuAct>, on: Set<String> = emptySet()) {
    acts.chunked(4).forEachIndexed { i, line ->
        Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 12.dp)) {
            line.forEach { RoundAction(it.icon, it.label, it.action, Modifier.weight(1f), on = it.label in on) }
            if (i > 0) repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Whity's packs behind the smile: a tab with a picture per pack. Tap sends one; hold and carry puts it on the chat. */
@Composable
internal fun StickerSheet(onSticker: (WhitySticker) -> Unit, onPlace: (WhitySticker) -> Unit, drag: StickerDrag?, onDropped: () -> Unit, onDismiss: () -> Unit) {
    // While a sticker is carried the sheet is see-through. It stays: the finger's drag belongs to it.
    val carrying = drag?.sticker != null
    RiseSheet(onDismiss, Modifier.graphicsLayer { alpha = if (carrying) 0f else 1f }, clear = carrying) { StickerContent(onSticker, onPlace, drag, onDropped) }
}

@Composable
internal fun StickerContent(onSticker: (WhitySticker) -> Unit, onPlace: (WhitySticker) -> Unit, drag: StickerDrag?, onDropped: () -> Unit) {
    val packs = WhityPacks.all
    var selected by rememberSaveable { mutableStateOf(packs.first().first) }
    val current = packs.firstOrNull { it.first == selected }?.second ?: packs.first().second
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            packs.forEach { (pack, list) ->
                val on = pack == selected
                val title = stringResource(WhityPacks.title(pack))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(if (on) SkyTone.Pink.fill() else Color.Transparent)
                        .selectable(on, role = Role.Tab) { selected = pack }.semantics { contentDescription = title },
                ) { Sticker(list.first(), size = 42.dp, decorative = true) }
            }
        }
        Text(stringResource(WhityPacks.title(selected)), style = SkyType.h3, modifier = Modifier.padding(start = 6.dp, top = 10.dp).semantics { heading() })
        Text(stringResource(R.string.chat_sticker_gesture), style = SkyType.hp, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(78.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().height(340.dp),
        ) {
            items(current, key = { it.name }) { sticker ->
                Box(contentAlignment = Alignment.Center) {
                    Sticker(
                        sticker, size = 78.dp,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).pickSticker(
                            sticker, drag, stringResource(sticker.label), stringResource(R.string.chat_place_sticker),
                            onPlace = { onPlace(sticker) }, onDropped = onDropped, onPick = { onSticker(sticker) },
                        ),
                    )
                }
            }
        }
    }
}

// ---- The person

/** Everything about the person behind the chat, the everyday things first. */
@Composable
internal fun ContactSheet(
    peer: Friend?, peerId: String, name: String, nickname: String?, muted: Boolean, pinned: Boolean, shared: List<TimelineItem>, busy: Boolean,
    onDismiss: () -> Unit, onPhoto: () -> Unit, onSearch: () -> Unit, onToggleMute: () -> Unit, onTogglePin: () -> Unit, onGallery: () -> Unit, onCalls: () -> Unit,
    onNickname: () -> Unit, onBond: () -> Unit, onSafety: () -> Unit, onProfile: () -> Unit, onClear: () -> Unit,
    onInvite: (RelationshipLevel, String?) -> Unit, onAnswerInvite: (Boolean) -> Unit, onCancelInvite: () -> Unit,
    together: java.time.Duration? = null, onTogether: () -> Unit = {},
) {
    val dial = com.meyouww.core.calls.rememberDial(peerId, name, false)
    RiseSheet(onDismiss) {
        ContactContent(
            peer, peerId, name, nickname, muted, pinned, shared, busy, onPhoto, { video -> onDismiss(); dial(video) }, onSearch, onToggleMute, onTogglePin, onGallery, onCalls,
            onNickname, onBond, onSafety, onProfile, onClear, onInvite, onAnswerInvite, onCancelInvite, together, onTogether,
        )
    }
}

@Composable
internal fun ContactContent(
    peer: Friend?, peerId: String, name: String, nickname: String?, muted: Boolean, pinned: Boolean, shared: List<TimelineItem>, busy: Boolean,
    onPhoto: () -> Unit, onCall: (Boolean) -> Unit, onSearch: () -> Unit, onToggleMute: () -> Unit, onTogglePin: () -> Unit, onGallery: () -> Unit, onCalls: () -> Unit,
    onNickname: () -> Unit, onBond: () -> Unit, onSafety: () -> Unit, onProfile: () -> Unit, onClear: () -> Unit,
    onInvite: (RelationshipLevel, String?) -> Unit, onAnswerInvite: (Boolean) -> Unit, onCancelInvite: () -> Unit,
    together: java.time.Duration? = null, onTogether: () -> Unit = {},
) {
    val crayon = MeyouwwTheme.crayon
    val ink = MaterialTheme.colorScheme.onSurface
    var change by rememberSaveable { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 26.dp).navigationBarsPadding(),
    ) {
        val look = stringResource(R.string.chat_view_photo)
        Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = look, onClick = onPhoto).semantics { contentDescription = look }) {
            RingedCoin(name, peerId, peer?.let { skyLevelTone(it.levelValue) }, peer?.avatar, 92.dp)
        }
        Text(name, style = SkyType.h2, color = ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
        val line = listOfNotNull(peer?.card?.handle?.takeIf { it.isNotEmpty() }, peer?.let { skyLevelLabel(it) }).joinToString(" · ")
        if (line.isNotEmpty()) Text(line, style = SkyType.body, color = crayon.textSoft)
        InviteCard(peer, name, busy, onAnswerInvite, onCancelInvite)
        val mute = stringResource(if (muted) R.string.contact_unmute else R.string.contact_mute)
        Box(Modifier.padding(top = 18.dp)) {
            Column {
                Rounds(
                    listOf(
                        MenuAct(SkyIcons.Handset, stringResource(R.string.contact_call), { onCall(false) }),
                        MenuAct(SkyIcons.VideoCall, stringResource(R.string.contact_video), { onCall(true) }),
                        MenuAct(if (muted) SkyIcons.Bell else SkyIcons.Mute, mute, onToggleMute),
                        MenuAct(SkyIcons.Search, stringResource(R.string.contact_search), onSearch),
                    ),
                    on = if (muted) setOf(mute) else emptySet(),
                )
            }
        }
        Shared(shared, onGallery)
        Spacer(Modifier.height(18.dp))
        SheetLines {
            SheetRow(SkyIcons.Together, stringResource(R.string.contact_together), onTogether, value = together?.let { spell(it.seconds) })
            SheetRow(SkyIcons.Clock, stringResource(R.string.contact_calls), onCalls)
            if (peer != null) {
                SheetRow(SkyIcons.Heart, stringResource(R.string.contact_bond, name), onBond)
                if (peer.invite == null && peer.levelValue != RelationshipLevel.Partner) {
                    SheetRow(SkyIcons.Group, stringResource(R.string.contact_relation), { change = !change }, value = skyLevelLabel(peer))
                    if (change) RelationChoices(peer, busy, onInvite)
                }
            }
            SheetRow(SkyIcons.Edit, stringResource(R.string.chat_nickname), onNickname, value = nickname)
            SheetRow(SkyIcons.Pin, stringResource(if (pinned) R.string.chat_unpin else R.string.contact_pin), onTogglePin)
            SheetRow(SkyIcons.Lock, stringResource(R.string.contact_safety), onSafety)
            SheetRow(SkyIcons.Info, stringResource(R.string.sheet_profile), onProfile, last = true)
        }
        Spacer(Modifier.height(14.dp))
        SheetLines { SheetRow(SkyIcons.Trash, stringResource(R.string.chat_clear), onClear, last = true, color = alertInk, end = {}) }
    }
}

/** They asked you (or you them) to be closer: first thing on the page, until it is answered. */
@Composable
private fun InviteCard(peer: Friend?, name: String, busy: Boolean, onAnswer: (Boolean) -> Unit, onCancel: () -> Unit) {
    val invite = peer?.invite ?: return
    val asked = levelName(invite.levelValue, invite.label)
    val ink = SkyTone.Pink.ink()
    Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SkyTone.Pink.fill()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(if (invite.incoming) R.string.sheet_invite_incoming else R.string.sheet_invite_waiting, name, asked), style = SkyType.body, color = ink)
        if (invite.incoming && invite.levelValue == RelationshipLevel.Partner) Text(stringResource(R.string.sheet_partner_hint), style = SkyType.sb, color = ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (invite.incoming) {
                Answer(stringResource(R.string.sheet_yes), busy) { onAnswer(true) }
                Answer(stringResource(R.string.sheet_not_now), busy) { onAnswer(false) }
            } else {
                Answer(stringResource(R.string.sheet_invite_cancel), busy, onCancel)
            }
        }
    }
}

@Composable
private fun RowScope.Answer(text: String, busy: Boolean, onClick: () -> Unit) {
    val ink = SkyTone.Pink.ink()
    Box(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(ink.copy(alpha = 0.14f)).clickable(enabled = !busy, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, style = SkyType.tt, color = ink.copy(alpha = if (busy) 0.5f else 1f))
    }
}

/** Ask them to be a best friend, a girlfriend or a boyfriend. */
@Composable
private fun RelationChoices(peer: Friend, busy: Boolean, onInvite: (RelationshipLevel, String?) -> Unit) {
    val girlfriend = stringResource(R.string.sheet_label_girlfriend)
    val boyfriend = stringResource(R.string.sheet_label_boyfriend)
    Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.contact_relation_ask), style = SkyType.sb, color = MeyouwwTheme.crayon.textSoft)
        if (peer.levelValue.rank < RelationshipLevel.BestFriend.rank) SheetButton(stringResource(R.string.chat_level_bestie), { if (!busy) onInvite(RelationshipLevel.BestFriend, null) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(girlfriend, { if (!busy) onInvite(RelationshipLevel.Partner, girlfriend) }, Modifier.weight(1f))
            SheetButton(boyfriend, { if (!busy) onInvite(RelationshipLevel.Partner, boyfriend) }, Modifier.weight(1f))
        }
        Text(stringResource(R.string.sheet_partner_hint), style = SkyType.hp, color = MeyouwwTheme.crayon.textSoft)
    }
    HorizontalDivider(color = MeyouwwTheme.crayon.line)
}

/** The newest four pictures, and the way to everything shared. */
@Composable
private fun Shared(timeline: List<TimelineItem>, onGallery: () -> Unit) {
    val pictures = remember(timeline) {
        timeline.asReversed().asSequence().mapNotNull { item ->
            when (item) {
                is TimelineItem.Wallpaper -> item.file?.let { it to null }
                is TimelineItem.Message -> item.message.attachment?.takeIf { it.kind == MediaKind.Image && !item.message.deleted && (it.file != null || it.thumb != null) }?.let { it.file to it.thumb }
            }
        }.take(4).toList()
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.contact_shared), style = SkyType.h3, modifier = Modifier.weight(1f).padding(start = 6.dp).semantics { heading() })
        Box(Modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onGallery).heightIn(min = 44.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.contact_all), style = SkyType.tt, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (pictures.isEmpty()) return
    Row(Modifier.fillMaxWidth().clickable(onClick = onGallery).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pictures.forEach { (file, thumb) ->
            val picture = (if (file != null) rememberFileImage(file, maxPx = 240) else null) ?: rememberThumb(thumb)
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(sheetFace)) {
                if (picture != null) androidx.compose.foundation.Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        repeat(4 - pictures.size) { Spacer(Modifier.weight(1f)) }
    }
}
