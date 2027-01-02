package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.skySurface
import com.meyouww.core.designsystem.theme.MeyouwwTheme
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
internal const val HISTORY_DAYS = 730L
internal const val AHEAD_DAYS = 1L

/**
 * The board's "Mark your period" sheet: a month to tap days on (tap again to unmark), with
 * expected and fertile days shown, days someone else marked carrying their initial, "Started
 * today" / "Ended today", and Save. [herName] is set when her boyfriend marks for her.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    fun set(days: Set<LocalDate>) { picked = days.map { it.toEpochDay() }.sorted().toLongArray() }
    val add = pickedSet - original
    val remove = original - pickedSet

    RisingSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (crayon.living) crayon.card else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp)))
        },
    ) {
        MarkSheetContent(
            info = info,
            outlook = outlook,
            herName = herName,
            busy = busy,
            today = today,
            pickedSet = pickedSet,
            month = month,
            onMonth = { monthText = it.toString() },
            onPicked = { set(it) },
            onDismiss = onDismiss,
            onSave = { onSave(add, remove) },
            canSave = add.isNotEmpty() || remove.isNotEmpty(),
        )
    }
}

/** The sheet's content (its own function so previews can show it without the sheet). */
@Composable
internal fun MarkSheetContent(
    info: CycleInfo,
    outlook: CycleOutlook?,
    herName: String?,
    busy: Boolean,
    today: LocalDate,
    pickedSet: Set<LocalDate>,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onPicked: (Set<LocalDate>) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    canSave: Boolean,
) {
    val crayon = MeyouwwTheme.crayon
    val earliest = today.minusDays(HISTORY_DAYS)
    val latest = today.plusDays(AHEAD_DAYS)
    val byOthers: Map<LocalDate, CycleMark> = remember(info) { info.days.filter { !it.byOwner }.mapNotNull { m -> m.date?.let { it to m } }.toMap() }
    val other = byOthers.values.firstNotNullOfOrNull { it.markedBy }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (herName == null) stringResource(R.string.cycle_mark_title) else stringResource(R.string.cycle_mark_title_hers, herName),
                    style = CycleType.big,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                RoundButton(SkyIcons.Close, stringResource(R.string.cycle_close), onDismiss)
            }
            Text(
                stringResource(if (herName == null) R.string.cycle_mark_hint else R.string.cycle_mark_hint_hers),
                style = CycleType.sub,
                color = crayon.textSoft,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                val locale = LocalConfiguration.current.locales[0]
                RoundButton(
                    SkyIcons.Back,
                    stringResource(R.string.cycle_prev_month),
                    onClick = { onMonth(month.minusMonths(1)) }.takeIf { month.atDay(1).isAfter(earliest) },
                )
                Text(
                    month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + month.year,
                    style = if (crayon.living) SkyType.t else MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                RoundButton(
                    SkyIcons.Next,
                    stringResource(R.string.cycle_next_month),
                    onClick = { onMonth(month.plusMonths(1)) }.takeIf { month.atEndOfMonth().isBefore(latest) },
                )
            }
            MonthGrid(
                month = month,
                today = today,
                earliest = earliest,
                latest = latest,
                picked = pickedSet,
                outlook = outlook,
                byOthers = byOthers,
                onToggle = { day -> onPicked(if (day in pickedSet) pickedSet - day else pickedSet + day) },
            )
            Legend(other?.name, other?.initial)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 14.dp)) {
                CycleButton(
                    stringResource(R.string.cycle_started_today),
                    onClick = {
                        onPicked(pickedSet + today)
                        onMonth(YearMonth.from(today))
                    },
                    kind = CycleButtonKind.Pink,
                    small = true,
                    modifier = Modifier.weight(1f),
                )
                CycleButton(
                    stringResource(R.string.cycle_ended_today),
                    onClick = {
                        // Fill in from the last marked day (if it was recent) to today.
                        val last = pickedSet.filter { !it.isAfter(today) }.maxOrNull()
                        val from = if (last != null && ChronoUnit.DAYS.between(last, today) <= 10) last else today
                        onPicked(pickedSet + generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) })
                        onMonth(YearMonth.from(today))
                    },
                    kind = CycleButtonKind.Quiet,
                    small = true,
                    modifier = Modifier.weight(1f),
                )
            }
            CycleButton(
                stringResource(R.string.cycle_save),
                onClick = onSave,
                enabled = !busy && canSave,
                loading = busy,
                block = true,
                modifier = Modifier.padding(top = 18.dp),
            )
        }
}

/** The board's small round button (44 dp) in Living Sky; a plain icon button elsewhere. Null [onClick]: can't go further. */
@Composable
private fun RoundButton(icon: ImageVector, description: String, onClick: (() -> Unit)?) {
    if (MeyouwwTheme.crayon.living) {
        SkyIconButton(icon, contentDescription = description, onClick = onClick, size = SkyIconSize.Small)
    } else {
        IconButton(onClick = { onClick?.invoke() }, enabled = onClick != null) { Icon(icon, contentDescription = description) }
    }
}

/** The whole month, with the days of the months either side shown faintly (and still tappable). */
@Composable
private fun MonthGrid(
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
    val first = month.atDay(1)
    val lead = Math.floorMod(first.dayOfWeek.value - firstDay.value, 7)
    val gridStart = first.minusDays(lead.toLong())
    val weeks = (lead + month.lengthOfMonth() + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                Text(
                    firstDay.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = SkyType.cap.copy(fontSize = 11.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold),
                    color = crayon.textSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clearAndSetSemantics { },
                )
            }
        }
        (0 until weeks).forEach { w ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { d ->
                    val date = gridStart.plusDays((w * 7 + d).toLong())
                    val on = date in picked
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        DayCell(
                            date = date,
                            faded = YearMonth.from(date) != month,
                            today = date == today,
                            allowed = !date.isBefore(earliest) && !date.isAfter(latest),
                            on = on,
                            expected = !on && outlook?.expectedOn(date) == true,
                            fertile = !on && outlook?.phaseOn(date) == CyclePhase.Fertile,
                            ovulation = !on && outlook?.ovulation == date,
                            markedBy = byOthers[date]?.markedBy?.takeIf { on },
                            onToggle = { onToggle(date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    faded: Boolean,
    today: Boolean,
    allowed: Boolean,
    on: Boolean,
    expected: Boolean,
    fertile: Boolean,
    ovulation: Boolean,
    markedBy: com.meyouww.core.model.PersonCard?,
    onToggle: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val name = longDate(date)
    val description = when {
        on && markedBy != null -> stringResource(R.string.cycle_cell_by, name, markedBy.name)
        on -> stringResource(R.string.cycle_cell_period, name)
        expected -> stringResource(R.string.cycle_cell_expected, name)
        ovulation -> stringResource(R.string.cycle_cell_ovulation, name)
        fertile -> stringResource(R.string.cycle_cell_fertile, name)
        today -> stringResource(R.string.cycle_cell_today, name)
        else -> name
    }
    val accent = crayon.red
    val card = MaterialTheme.colorScheme.surface
    Box(Modifier.size(40.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .alpha(if (faded) (if (on) 0.7f else 0.55f) else if (!allowed && date.isBefore(LocalDate.now())) 0.4f else 1f)
                .then(if (today && !on) Modifier.border(3.dp, accent, CircleShape) else Modifier)
                .then(
                    when {
                        on && crayon.living -> Modifier.skySurface(CycleColors.period, CycleColors.periodDeep, Color.Transparent, 0f, cornerRadius = 20.dp, depth = 3.dp, lift = 0.dp, blur = 0.dp, belly = false)
                        on -> Modifier.background(CycleColors.period, CircleShape)
                        fertile || ovulation -> Modifier.background(CycleColors.fertileSoft, CircleShape)
                        expected -> Modifier.drawBehind {
                            val w = 2.5.dp.toPx()
                            drawCircle(
                                CycleColors.expected,
                                radius = size.minDimension / 2 - w / 2,
                                style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                            )
                        }
                        else -> Modifier
                    },
                )
                .clip(CircleShape)
                .toggleable(value = on, enabled = allowed, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { contentDescription = description },
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = SkyType.t.copy(fontSize = 15.sp, lineHeight = 15.sp),
                color = when {
                    on -> CycleColors.ink
                    expected -> CycleColors.expectedInk
                    fertile || ovulation -> CycleColors.ink
                    faded -> crayon.textSoft
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.clearAndSetSemantics { },
            )
            if (ovulation) {
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(6.dp).background(CycleColors.ovulationDot, CircleShape))
            }
        }
        if (markedBy != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(17.dp)
                    .border(2.dp, card, CircleShape)
                    .background(CycleColors.markedBy, CircleShape)
                    .clearAndSetSemantics { },
            ) { Text(markedBy.initial, style = SkyType.cap.copy(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.ExtraBold), color = CycleColors.ink) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(otherName: String?, otherInitial: String?) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clearAndSetSemantics { },
    ) {
        LegendItem(stringResource(R.string.cycle_legend_period)) { Box(Modifier.size(14.dp).background(CycleColors.period, CircleShape)) }
        LegendItem(stringResource(R.string.cycle_legend_expected)) {
            Box(
                Modifier.size(14.dp).drawBehind {
                    val w = 2.5.dp.toPx()
                    drawCircle(CycleColors.expected, radius = size.minDimension / 2 - w / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))))
                },
            )
        }
        LegendItem(stringResource(R.string.cycle_legend_fertile)) { Box(Modifier.size(14.dp).background(CycleColors.fertileSoft, CircleShape)) }
        if (otherName != null && otherInitial != null) {
            LegendItem(stringResource(R.string.cycle_legend_by, otherName)) {
                Box(Modifier.size(16.dp).background(CycleColors.markedBy, CircleShape), contentAlignment = Alignment.Center) {
                    Text(otherInitial, style = SkyType.cap.copy(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.ExtraBold), color = CycleColors.ink)
                }
            }
        }
    }
}

@Composable
private fun LegendItem(text: String, swatch: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        swatch()
        Text(text, style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
    }
}
