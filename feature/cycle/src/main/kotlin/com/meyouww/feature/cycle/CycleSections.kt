package com.meyouww.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyPill
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleMath
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The phase colours (the boards'): the same in every look, so the ring reads the same everywhere. */
internal object CycleColors {
    val period = Color(0xFFF27BA0)
    val periodDeep = Color(0xFFD8456F)
    val periodSoft = Color(0xFFF4AFC4)
    val follicular = Color(0xFFFFC4A6)
    val fertile = Color(0xFFBDA9F2)
    val luteal = Color(0xFFF6D77E)
    val ovulation = Color(0xFF7A5BD0)
}

/** Living Sky type on the boards, the app's own type in the other looks. */
internal object CycleType {
    val title: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.h3 else MaterialTheme.typography.titleLarge
    val big: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.h2 else MaterialTheme.typography.headlineSmall
    val huge: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.big else MaterialTheme.typography.displaySmall
    val item: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.t else MaterialTheme.typography.titleMedium
    val body: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.sm else MaterialTheme.typography.bodyMedium
    val label: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.cap else MaterialTheme.typography.labelLarge
    val small: TextStyle @Composable get() = if (MeyouwwTheme.crayon.living) SkyType.hp else MaterialTheme.typography.bodySmall
}

// ---------------------------------------------------------------------------------------------
// Hers, in her own Space

@Composable
internal fun ColumnScope.MyCycle(section: CycleSection.Mine, state: CycleUiState, viewModel: CycleViewModel) {
    val info = section.info
    var editing by rememberSaveable { mutableStateOf(false) }
    var marking by rememberSaveable { mutableStateOf(false) }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    val danger = MeyouwwTheme.crayon.onError
    when {
        info == null && state.loadFailed -> CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cycle_load_failed), style = CycleType.body, modifier = Modifier.padding(bottom = 12.dp))
            CrayonButton(stringResource(R.string.cycle_retry), onClick = viewModel::refresh, kind = ButtonKind.Secondary, modifier = Modifier.fillMaxWidth())
        }
        info == null -> WhityLoading(stringResource(R.string.cycle_loading), Modifier.fillMaxWidth().padding(top = 32.dp))
        !info.setUp || editing -> CycleSetup(
            editing = info.setUp,
            cycleDays = info.cycleDays,
            periodDays = info.periodDays,
            partner = section.partner.takeIf { !info.setUp },
            busy = state.busy,
            onCancel = { editing = false },
            onDone = { cycle, period, start, share ->
                viewModel.setup(cycle, period, start, if (share) section.partner?.id else null)
                editing = false
            },
        )
        else -> {
            val today = LocalDate.now()
            val outlook = remember(info, today) { CycleMath.outlook(info.dates, info.cycleDays, info.periodDays, today) }
            if (outlook == null) {
                // Set up, but no day marked (she wasn't sure, or unmarked them all): start from the calendar.
                CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
                    Text(stringResource(R.string.cycle_q_start), style = CycleType.title)
                    Text(stringResource(R.string.cycle_mark_hint), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    CrayonButton(stringResource(R.string.cycle_mark), onClick = { marking = true }, icon = SkyIcons.Plus, modifier = Modifier.fillMaxWidth())
                }
            } else {
                TodayCard(outlook)
                NextPeriodCard(outlook, title = stringResource(R.string.cycle_next))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CrayonButton(stringResource(R.string.cycle_mark), onClick = { marking = true }, icon = SkyIcons.Plus, modifier = Modifier.weight(1f))
                    CrayonButton(stringResource(R.string.cycle_calendar), onClick = { marking = true }, kind = ButtonKind.Quiet, icon = SkyIcons.Calendar)
                }
                RhythmCard(outlook, mine = true)
                PhaseCard(outlook)
            }
            section.partner?.let { partner ->
                val shared = info.sharedWith?.id == partner.id
                CrayonCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    SwitchRow(
                        title = stringResource(if (shared) R.string.cycle_shared_with else R.string.cycle_share_with, partner.card.name),
                        detail = stringResource(if (shared) R.string.cycle_share_detail else R.string.cycle_share_off),
                        checked = shared,
                        enabled = !state.busy,
                        onCheckedChange = { on -> viewModel.share(if (on) partner.id else null) },
                    )
                }
            }
            Links(onChange = { editing = true }, onForget = { forgetting = true }, danger = danger)
            if (marking) {
                MarkSheet(info = info, outlook = outlook, herName = null, busy = state.busy, onDismiss = { marking = false }) { add, remove ->
                    viewModel.save(null, add, remove)
                    marking = false
                }
            }
            if (forgetting) {
                AlertDialog(
                    onDismissRequest = { forgetting = false },
                    title = { Text(stringResource(R.string.cycle_forget_title)) },
                    text = { Text(stringResource(R.string.cycle_forget_body)) },
                    confirmButton = {
                        TextButton(onClick = {
                            forgetting = false
                            viewModel.forget()
                        }) { Text(stringResource(R.string.cycle_forget_yes), color = danger) }
                    },
                    dismissButton = { TextButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cycle_cancel)) } },
                )
            }
        }
    }
    if (state.failed) Failed()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Links(onChange: () -> Unit, onForget: () -> Unit, danger: Color) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onChange) { Text(stringResource(R.string.cycle_change), style = CycleType.label, color = MeyouwwTheme.crayon.link) }
        TextButton(onClick = onForget) { Text(stringResource(R.string.cycle_forget), style = CycleType.label, color = danger) }
    }
}

@Composable
private fun Failed() {
    Text(
        stringResource(R.string.cycle_failed),
        style = CycleType.body,
        color = MeyouwwTheme.crayon.onError,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

// ---------------------------------------------------------------------------------------------
// Hers, in her boyfriend's Space

@Composable
internal fun ColumnScope.HerCycle(
    section: CycleSection.Hers,
    state: CycleUiState,
    viewModel: CycleViewModel,
    onDoodleFor: (String) -> Unit,
    onPlan: (LocalDate) -> Unit,
) {
    val info = section.info
    val friend = section.friend
    val name = friend.card.name
    var marking by rememberSaveable { mutableStateOf(false) }
    if (info == null) {
        WhityLoading(stringResource(R.string.cycle_loading), Modifier.fillMaxWidth().padding(top = 32.dp))
        return
    }
    if (info.status != "ok" || !info.setUp) {
        // Not shared (or not started): say so, and how she can, without nudging her.
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PersonAvatar(friend.card.initial, friend.id.hashCode(), size = 44.dp, photo = friend.avatar)
                Text(
                    stringResource(if (info.status != "ok") R.string.cycle_not_shared_body else R.string.cycle_not_set_up_hers, name),
                    style = CycleType.body,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }
    val today = LocalDate.now()
    val outlook = remember(info, today) { CycleMath.outlook(info.dates, info.cycleDays, info.periodDays, today) }
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PersonAvatar(friend.card.initial, friend.id.hashCode(), size = 40.dp, photo = friend.avatar)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.space_hers, name), style = CycleType.title, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.cycle_shared_by, name), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
            }
        }
        if (outlook != null) {
            CycleRing(outlook, Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp))
            Legend()
        } else {
            Text(stringResource(R.string.cycle_not_set_up_hers, name), style = CycleType.body, modifier = Modifier.padding(top = 10.dp))
        }
    }
    if (outlook != null) {
        NextPeriodCard(outlook, title = stringResource(R.string.cycle_her_next))
        CareCard(outlook, today, onDoodle = { onDoodleFor(friend.id) }, onPlan = onPlan)
        RhythmCard(outlook, mine = false)
    }
    CrayonButton(stringResource(R.string.cycle_mark_for, name), onClick = { marking = true }, kind = ButtonKind.Secondary, icon = SkyIcons.Calendar, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.cycle_mark_for_note, name), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(SkyIcons.Lock, contentDescription = null, tint = MeyouwwTheme.crayon.textSoft, modifier = Modifier.size(16.dp))
        Text(stringResource(R.string.cycle_her_choice, name), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
    }
    if (state.failed) Failed()
    if (marking) {
        MarkSheet(info = info, outlook = outlook, herName = name, busy = state.busy, onDismiss = { marking = false }) { add, remove ->
            viewModel.save(friend.id, add, remove)
            marking = false
        }
    }
}

/** "Be there for her": a doodle, a cosy night the day before, a reminder on the day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CareCard(outlook: CycleOutlook, today: LocalDate, onDoodle: () -> Unit, onPlan: (LocalDate) -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Lilac.fill()) {
        Text(stringResource(R.string.cycle_care_title), style = CycleType.title)
        Text(stringResource(R.string.cycle_care_body), style = CycleType.body, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CrayonButton(stringResource(R.string.cycle_send_doodle), onClick = onDoodle, icon = SkyIcons.Pencil)
            CrayonButton(
                stringResource(R.string.cycle_plan_cosy),
                onClick = { onPlan(maxOf(today, outlook.nextStart.minusDays(1))) },
                kind = ButtonKind.Quiet,
                icon = SkyIcons.Heart,
            )
            CrayonButton(
                stringResource(R.string.cycle_remind_on, shortDate(outlook.nextStart)),
                onClick = { onPlan(maxOf(today, outlook.nextStart)) },
                kind = ButtonKind.Quiet,
                icon = SkyIcons.Bell,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Parts

/** The board's "Today" card: the ring with today's day and phase, and what the colours mean. */
@Composable
private fun TodayCard(outlook: CycleOutlook) {
    val locale = LocalConfiguration.current.locales[0]
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cycle_today), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM", locale)), style = CycleType.label, color = MeyouwwTheme.crayon.textSoft)
        }
        CycleRing(outlook, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
        Legend()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
    ) {
        listOf(
            CycleColors.period to R.string.cycle_phase_period,
            CycleColors.follicular to R.string.cycle_phase_follicular,
            CycleColors.fertile to R.string.cycle_phase_fertile,
            CycleColors.luteal to R.string.cycle_phase_luteal,
        ).forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(12.dp).background(color, CircleShape))
                Text(stringResource(label), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
            }
        }
    }
}

/** The ring: the cycle's days in phase colours, a ring on the likely ovulation, a knob on today, the day in the middle. */
@Composable
private fun CycleRing(outlook: CycleOutlook, modifier: Modifier = Modifier) {
    val crayon = MeyouwwTheme.crayon
    val track = crayon.line
    val knob = crayon.red
    val total = maxOf(outlook.cycleDays, outlook.day)
    val phase = phaseName(outlook.phase)
    val description = stringResource(R.string.cycle_ring_desc, outlook.day, outlook.cycleDays, phase)
    Box(modifier.size(224.dp).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 26.dp.toPx()
            val inset = stroke / 2 + 16.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val perDay = 360f / total
            val gap = 0.8f
            fun arc(fromDay: Int, toDay: Int, color: Color) {
                if (toDay < fromDay) return
                val start = -90f + (fromDay - 1) * perDay + gap / 2
                val sweep = (toDay - fromDay + 1) * perDay - gap
                drawArc(color, start, sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            }
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            val period = outlook.periodDays.coerceAtMost(total)
            val fertileFrom = outlook.fertileFromDay.coerceIn(period + 1, total)
            val ovulation = outlook.ovulationDay.coerceIn(fertileFrom, total)
            arc(1, period, CycleColors.period)
            arc(period + 1, fertileFrom - 1, CycleColors.follicular)
            arc(fertileFrom, ovulation, CycleColors.fertile)
            arc(ovulation + 1, outlook.cycleDays, CycleColors.luteal)
            if (total > outlook.cycleDays) arc(outlook.cycleDays + 1, total, CycleColors.periodSoft) // late
            val r = arcSize.width / 2
            val c = Offset(size.width / 2, size.height / 2)
            fun at(day: Int): Offset {
                val a = Math.toRadians((-90f + (day - 0.5f) * perDay).toDouble())
                return Offset(c.x + r * Math.cos(a).toFloat(), c.y + r * Math.sin(a).toFloat())
            }
            drawCircle(Color.White, 6.dp.toPx(), at(ovulation))
            drawCircle(CycleColors.ovulation, 6.dp.toPx(), at(ovulation), style = Stroke(3.dp.toPx()))
            val todayAt = at(outlook.day.coerceIn(1, total))
            drawCircle(Color.Black.copy(alpha = 0.14f), 17.dp.toPx(), todayAt + Offset(0f, 3.dp.toPx()))
            drawCircle(Color.White, 16.dp.toPx(), todayAt)
            drawCircle(knob, 7.dp.toPx(), todayAt)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            Text(stringResource(R.string.cycle_day), style = CycleType.label, color = crayon.textSoft)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(outlook.day.toString(), style = CycleType.huge)
                Text(" " + stringResource(R.string.cycle_of, outlook.cycleDays), style = CycleType.label, color = crayon.textSoft, modifier = Modifier.padding(bottom = 8.dp))
            }
            SkyPill(phase, tone = phaseTone(outlook.phase))
        }
    }
}

/** The pink card: the next period's dates, how soon, and where the numbers come from. */
@Composable
private fun NextPeriodCard(outlook: CycleOutlook, title: String) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Pink.fill()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Icon(SkyIcons.Calendar, contentDescription = null, tint = CycleColors.periodDeep, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = CycleType.label)
                Text(shortDate(outlook.nextStart) + " – " + shortDate(outlook.nextEnd), style = CycleType.big)
                val soon = when {
                    outlook.lateBy > 0 -> pluralStringResource(R.plurals.cycle_late_by, outlook.lateBy, outlook.lateBy)
                    outlook.daysUntil <= 0 -> stringResource(R.string.cycle_due_today)
                    else -> pluralStringResource(R.plurals.cycle_in_days, outlook.daysUntil, outlook.daysUntil)
                }
                Text(soon + " · " + pluralStringResource(R.plurals.cycle_usually, outlook.periodDays, outlook.periodDays), style = CycleType.body)
            }
        }
        Text(
            if (outlook.learned) {
                pluralStringResource(R.plurals.cycle_learned, outlook.recentCycles.size, outlook.recentCycles.size)
            } else {
                stringResource(R.string.cycle_learning)
            },
            style = CycleType.small,
            color = LocalContentColor.current.copy(alpha = 0.8f),
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** The rhythm: how far apart, how long, the likely ovulation, and the recent cycles as bars. */
@Composable
private fun RhythmCard(outlook: CycleOutlook, mine: Boolean) {
    val crayon = MeyouwwTheme.crayon
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (mine) R.string.cycle_rhythm else R.string.cycle_rhythm_her), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            if (outlook.learned) SkyPill(stringResource(R.string.cycle_personal), tone = SkyTone.Mint)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Max),
        ) {
            listOf(
                outlook.cycleDays.toString() to stringResource(R.string.cycle_days_apart),
                outlook.periodDays.toString() to stringResource(R.string.cycle_days_long),
                shortDate(outlook.ovulation) to stringResource(R.string.cycle_ovulation),
            ).forEach { (big, small) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(crayon.line.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                ) {
                    Text(big, style = CycleType.title, maxLines = 1)
                    Text(small, style = CycleType.small, color = crayon.textSoft, textAlign = TextAlign.Center)
                }
            }
        }
        val recent = outlook.recentCycles.takeLast(4)
        if (recent.isNotEmpty()) {
            val max = recent.max().coerceAtLeast(1)
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, start = 6.dp, end = 6.dp)
                    .height(80.dp)
                    .clearAndSetSemantics { },
            ) {
                recent.forEachIndexed { i, length ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((56f * length / max).dp)
                                .background(if (i == recent.lastIndex) CycleColors.period else CycleColors.periodSoft, RoundedCornerShape(10.dp)),
                        )
                        Text(length.toString(), style = CycleType.small, color = crayon.textSoft)
                    }
                }
            }
            Text(stringResource(R.string.cycle_recent, recent.joinToString(", ")), style = CycleType.small, color = crayon.textSoft, modifier = Modifier.padding(top = 6.dp))
        }
        if (mine && !outlook.learned) {
            Text(stringResource(R.string.cycle_rhythm_note), style = CycleType.small, color = crayon.textSoft, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** A line about the phase she's in, on its colour. */
@Composable
private fun PhaseCard(outlook: CycleOutlook) {
    val tip = when (outlook.phase) {
        CyclePhase.Period -> stringResource(R.string.cycle_tip_period)
        CyclePhase.Follicular -> stringResource(R.string.cycle_tip_follicular)
        CyclePhase.Fertile -> stringResource(R.string.cycle_tip_fertile, shortDate(outlook.ovulation))
        CyclePhase.Luteal -> stringResource(R.string.cycle_tip_luteal)
        CyclePhase.Late -> stringResource(R.string.cycle_tip_late)
    }
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = phaseTone(outlook.phase).fill(), level = CardLevel.Flat) {
        Text(phaseName(outlook.phase), style = CycleType.item)
        Text(tip, style = CycleType.body, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun phaseName(phase: CyclePhase): String = stringResource(
    when (phase) {
        CyclePhase.Period -> R.string.cycle_phase_period
        CyclePhase.Follicular -> R.string.cycle_phase_follicular
        CyclePhase.Fertile -> R.string.cycle_phase_fertile
        CyclePhase.Luteal -> R.string.cycle_phase_luteal
        CyclePhase.Late -> R.string.cycle_phase_late
    },
)

internal fun phaseTone(phase: CyclePhase): SkyTone = when (phase) {
    CyclePhase.Period, CyclePhase.Late -> SkyTone.Pink
    CyclePhase.Follicular -> SkyTone.Peach
    CyclePhase.Fertile -> SkyTone.Lilac
    CyclePhase.Luteal -> SkyTone.Butter
}

@Composable
internal fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0]))

@Composable
internal fun longDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(LocalConfiguration.current.locales[0]))
