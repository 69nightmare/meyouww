package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.CrayonChip
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleMath
import com.meyouww.core.model.Friend
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle

/**
 * The first visit (and "Change my numbers"): when her last period started, how far apart they
 * are and how long they last; sharing with her boyfriend stays off unless she turns it on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CycleSetup(
    editing: Boolean,
    cycleDays: Int,
    periodDays: Int,
    partner: Friend?,
    busy: Boolean,
    onCancel: () -> Unit,
    onDone: (cycleDays: Int, periodDays: Int, lastStart: LocalDate?, share: Boolean) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var gap by rememberSaveable { mutableIntStateOf(cycleDays) }
    var length by rememberSaveable { mutableIntStateOf(periodDays) }
    // Epoch day of her last start; -1 = not sure.
    var start by rememberSaveable { mutableStateOf(if (editing) -1L else today.minusDays(2).toEpochDay()) }
    var share by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val crayon = MeyouwwTheme.crayon

    if (!editing) {
        CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
            Text(stringResource(R.string.cycle_setup_title), style = CycleType.big, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.cycle_setup_sub), style = CycleType.body, color = crayon.textSoft)
        }
        // 1. When did it last start? This week as tappable days, or any other date, or not sure.
        Question(1, stringResource(R.string.cycle_q_start)) {
            val locale = LocalConfiguration.current.locales[0]
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            ) {
                (6 downTo 0).forEach { back ->
                    val day = today.minusDays(back.toLong())
                    val on = start == day.toEpochDay()
                    val description = longDate(day)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(min = 44.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (on) CycleColors.period else crayon.line.copy(alpha = 0.5f))
                            .then(if (on) Modifier.border(2.dp, CycleColors.periodDeep, RoundedCornerShape(18.dp)) else Modifier)
                            .selectable(selected = on, role = Role.RadioButton) { start = day.toEpochDay() }
                            .semantics { contentDescription = description }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), style = CycleType.small, color = if (on) Color.White else crayon.textSoft)
                        Text(day.dayOfMonth.toString(), style = CycleType.item, color = if (on) Color.White else Color.Unspecified)
                    }
                }
            }
            val chosen = start.takeIf { it >= 0 }?.let { LocalDate.ofEpochDay(it) }
            if (chosen != null && chosen.isBefore(today.minusDays(6))) {
                Text(longDate(chosen), style = CycleType.label, color = CycleColors.periodDeep, modifier = Modifier.padding(top = 8.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                CrayonChip(stringResource(R.string.cycle_another_date), fill = null, onClick = { picking = true })
                CrayonChip(stringResource(R.string.cycle_not_sure), fill = null, selected = start < 0, onClick = { start = -1L })
            }
        }
    }
    // 2. How far apart?
    Question(if (editing) null else 2, stringResource(R.string.cycle_q_gap)) {
        Stepper(gap, CycleMath.MIN_CYCLE, CycleMath.MAX_CYCLE) { gap = it }
        Text(stringResource(R.string.cycle_q_gap_hint), style = CycleType.small, color = crayon.textSoft, modifier = Modifier.padding(top = 8.dp))
        QuickPicks(listOf(26, 28, 30, 32, 35), gap) { gap = it }
    }
    // 3. How long?
    Question(if (editing) null else 3, stringResource(R.string.cycle_q_length)) {
        Stepper(length, CycleMath.MIN_PERIOD, CycleMath.MAX_PERIOD) { length = it }
        QuickPicks(listOf(3, 4, 5, 6, 7), length) { length = it }
    }
    if (partner != null && !editing) {
        CrayonCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
            SwitchRow(
                title = stringResource(R.string.cycle_share_with, partner.card.name),
                detail = stringResource(if (share) R.string.cycle_share_detail else R.string.cycle_share_off),
                checked = share,
                onCheckedChange = { share = it },
            )
        }
    }
    if (!editing) Text(stringResource(R.string.cycle_setup_note), style = CycleType.small, color = crayon.textSoft)
    CrayonButton(
        stringResource(if (editing) R.string.cycle_save_numbers else R.string.cycle_start),
        onClick = { onDone(gap, length, start.takeIf { it >= 0 }?.let { LocalDate.ofEpochDay(it) }, share) },
        loading = busy,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    if (editing) {
        CrayonButton(stringResource(R.string.cycle_cancel), onClick = onCancel, kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
    }

    if (picking) {
        PastDatePicker(
            initial = start.takeIf { it >= 0 }?.let { LocalDate.ofEpochDay(it) } ?: today,
            earliest = today.minusDays(CycleMath.MAX_CYCLE * 3L),
            today = today,
            onPick = {
                start = it.toEpochDay()
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** A numbered question card, as on the board. */
@Composable
private fun Question(number: Int?, title: String, content: @Composable () -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            if (number != null) {
                Text(
                    number.toString(),
                    style = CycleType.label,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .background(CycleColors.period, RoundedCornerShape(14.dp))
                        .padding(top = 4.dp)
                        .clearAndSetSemantics { },
                )
            }
            Text(title, style = CycleType.item, modifier = Modifier.weight(1f).semantics { heading() })
        }
        content()
    }
}

/** − 28 days +, with the number big in the middle. */
@Composable
private fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        SkyIconButton(
            SkyIcons.Minus,
            contentDescription = stringResource(R.string.cycle_fewer),
            onClick = if (value > min) ({ onChange(value - 1) }) else null,
            size = SkyIconSize.Small,
        )
        Text(
            stringResource(R.string.cycle_value, value),
            style = CycleType.big,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        SkyIconButton(
            SkyIcons.Plus,
            contentDescription = stringResource(R.string.cycle_more),
            onClick = if (value < max) ({ onChange(value + 1) }) else null,
            size = SkyIconSize.Small,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPicks(options: List<Int>, value: Int, onPick: (Int) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 10.dp).selectableGroup(),
    ) {
        options.forEach { n -> CrayonChip(n.toString(), fill = null, selected = n == value, onClick = { onPick(n) }) }
    }
}

/** The system date picker, for a day between [earliest] and [today]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PastDatePicker(initial: LocalDate, earliest: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val from = earliest.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val to = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        yearRange = earliest.year..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in from..to
            override fun isSelectableYear(year: Int) = year in earliest.year..today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text(stringResource(R.string.cycle_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cycle_cancel)) } },
    ) { DatePicker(state = state) }
}

