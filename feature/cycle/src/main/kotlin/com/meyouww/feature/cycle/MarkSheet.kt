package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonChip
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CalendarGrid
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleMark
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields

/** How far back the calendar goes, and how far ahead a day can be marked (as the server allows). */
private const val HISTORY_DAYS = 730L
private const val AHEAD_DAYS = 1L

/**
 * The month calendar for marking period days: tap to mark, tap again to unmark, then Save.
 * Expected and fertile days are shown faintly; days someone else marked carry a dot.
 * [herName] is set when her boyfriend marks for her.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MarkSheet(
    info: CycleInfo,
    outlook: CycleOutlook?,
    herName: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (add: Set<LocalDate>, remove: Set<LocalDate>) -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val today = remember { LocalDate.now() }
    val original = remember(info) { info.dates }
    var picked by rememberSaveable { mutableStateOf(original.map { it.toEpochDay() }.toLongArray()) }
    val pickedSet = remember(picked) { picked.mapTo(HashSet()) { LocalDate.ofEpochDay(it) } }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)
    val earliest = today.minusDays(HISTORY_DAYS)
    val latest = today.plusDays(AHEAD_DAYS)
    val byOthers: Map<LocalDate, CycleMark> = remember(info) { info.days.filter { !it.byOwner }.mapNotNull { m -> m.date?.let { it to m } }.toMap() }
    val otherName = byOthers.values.firstNotNullOfOrNull { it.markedBy?.name }
    fun set(days: Set<LocalDate>) { picked = days.map { it.toEpochDay() }.sorted().toLongArray() }
    fun toggle(day: LocalDate) = set(if (day in pickedSet) pickedSet - day else pickedSet + day)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (crayon.living) crayon.card else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp)))
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (herName == null) stringResource(R.string.cycle_mark_title) else stringResource(R.string.cycle_mark_title_hers, herName),
                style = CycleType.big,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(if (herName == null) R.string.cycle_mark_hint else R.string.cycle_mark_hint_hers),
                style = CycleType.body,
                color = crayon.textSoft,
            )
            MonthHeader(
                month = month,
                canBack = month.atDay(1).isAfter(earliest),
                canForward = month.atEndOfMonth().isBefore(latest),
                onMonth = { monthText = it.toString() },
            )
            MonthCalendar(
                month = month,
                today = today,
                earliest = earliest,
                latest = latest,
                picked = pickedSet,
                outlook = outlook,
                byOthers = byOthers,
                onToggle = ::toggle,
            )
            Legend(otherName)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CrayonChip(stringResource(R.string.cycle_started_today), fill = null, onClick = {
                    set(pickedSet + today)
                    monthText = YearMonth.from(today).toString()
                })
                CrayonChip(stringResource(R.string.cycle_ended_today), fill = null, onClick = {
                    // Fill in from the last marked day (if it was recent) to today.
                    val last = pickedSet.filter { !it.isAfter(today) }.maxOrNull()
                    val from = if (last != null && ChronoUnit.DAYS.between(last, today) <= 10) last else today
                    set(pickedSet + generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) })
                    monthText = YearMonth.from(today).toString()
                })
            }
            val add = pickedSet - original
            val remove = original - pickedSet
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CrayonButton(
                    stringResource(R.string.cycle_save),
                    onClick = { onSave(add, remove) },
                    enabled = !busy && (add.isNotEmpty() || remove.isNotEmpty()),
                    loading = busy,
                    modifier = Modifier.weight(1f),
                )
                CrayonButton(stringResource(R.string.cycle_close), onClick = onDismiss, kind = ButtonKind.Quiet)
            }
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, canBack: Boolean, canForward: Boolean, onMonth: (YearMonth) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        SkyIconButton(
            SkyIcons.Back,
            contentDescription = stringResource(R.string.cycle_prev_month),
            onClick = if (canBack) ({ onMonth(month.minusMonths(1)) }) else null,
            size = SkyIconSize.Small,
        )
        Text(
            month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + month.year,
            style = CycleType.title,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        SkyIconButton(
            SkyIcons.Next,
            contentDescription = stringResource(R.string.cycle_next_month),
            onClick = if (canForward) ({ onMonth(month.plusMonths(1)) }) else null,
            size = SkyIconSize.Small,
        )
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth,
    today: LocalDate,
    earliest: LocalDate,
    latest: LocalDate,
    picked: Set<LocalDate>,
    outlook: CycleOutlook?,
    byOthers: Map<LocalDate, CycleMark>,
    onToggle: (LocalDate) -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val cells = remember(month, firstDay) { CalendarGrid.cells(month, firstDay) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            CalendarGrid.weekdays(firstDay).forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, locale),
                    style = CycleType.label,
                    color = crayon.textSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clearAndSetSemantics { },
                )
            }
        }
        cells.chunked(7).filter { week -> week.any { it != null } }.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (date != null) {
                            DayCell(
                                date = date,
                                today = today,
                                allowed = !date.isBefore(earliest) && !date.isAfter(latest),
                                on = date in picked,
                                expected = date !in picked && outlook?.expectedOn(date) == true,
                                fertile = date !in picked && outlook?.phaseOn(date) == CyclePhase.Fertile,
                                markedBy = byOthers[date]?.markedBy?.name?.takeIf { date in picked },
                                onToggle = { onToggle(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    today: LocalDate,
    allowed: Boolean,
    on: Boolean,
    expected: Boolean,
    fertile: Boolean,
    markedBy: String?,
    onToggle: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val name = longDate(date)
    val description = when {
        on && markedBy != null -> stringResource(R.string.cycle_cell_by, name, markedBy)
        on -> stringResource(R.string.cycle_cell_period, name)
        expected -> stringResource(R.string.cycle_cell_expected, name)
        fertile -> stringResource(R.string.cycle_cell_fertile, name)
        date == today -> stringResource(R.string.cycle_cell_today, name)
        else -> name
    }
    val expectedColor = CycleColors.period
    val todayColor = crayon.red
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(
                when {
                    on -> CycleColors.period
                    fertile -> CycleColors.fertile.copy(alpha = 0.35f)
                    else -> Color.Transparent
                },
            )
            .then(
                when {
                    expected -> Modifier.drawBehind {
                        val w = 2.dp.toPx()
                        drawCircle(
                            expectedColor,
                            radius = size.minDimension / 2 - w,
                            style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                    date == today && !on -> Modifier.border(2.dp, todayColor, CircleShape)
                    else -> Modifier
                },
            )
            .toggleable(value = on, enabled = allowed, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = description },
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = CycleType.item,
            color = when {
                on -> Color.White
                !allowed -> crayon.textSoft.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.clearAndSetSemantics { },
        )
        if (on && markedBy != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(6.dp)
                    .background(Color.White, CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(otherName: String?) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
    ) {
        LegendItem(stringResource(R.string.cycle_legend_period)) {
            Box(Modifier.size(14.dp).background(CycleColors.period, CircleShape))
        }
        LegendItem(stringResource(R.string.cycle_legend_expected)) {
            Box(Modifier.size(14.dp).border(2.dp, CycleColors.period, CircleShape))
        }
        LegendItem(stringResource(R.string.cycle_legend_fertile)) {
            Box(Modifier.size(14.dp).background(CycleColors.fertile.copy(alpha = 0.5f), CircleShape))
        }
        if (otherName != null) {
            LegendItem(stringResource(R.string.cycle_legend_by, otherName)) {
                Box(Modifier.size(14.dp).background(CycleColors.period, CircleShape), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.padding(bottom = 2.dp).size(4.dp).background(Color.White, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun LegendItem(text: String, swatch: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        swatch()
        Text(text, style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
    }
}
