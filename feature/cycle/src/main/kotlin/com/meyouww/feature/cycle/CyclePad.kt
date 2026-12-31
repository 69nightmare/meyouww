package com.meyouww.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.meyouww.core.designsystem.component.PadDay
import com.meyouww.core.designsystem.component.PadMark
import com.meyouww.core.designsystem.component.PadNote
import com.meyouww.core.designsystem.component.PadPaper
import com.meyouww.core.designsystem.component.TearOffPad
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import java.time.LocalDate
import java.time.YearMonth

/**
 * The cycle on the tear-off pad: logged days are pinned as pink notes, expected ones have a dashed ring,
 * fertile ones are lilac. Tap a day to log it or take it off ([canEdit]).
 */
@Composable
internal fun CyclePad(info: CycleInfo, outlook: CycleOutlook?, ownerId: String?, canEdit: Boolean, actions: CycleActions, onDay: ((LocalDate) -> Unit)? = null) {
    val today = LocalDate.now()
    var selected by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val shown = YearMonth.parse(month)
    val chosen = LocalDate.ofEpochDay(selected)
    val logged = remember(info) { info.dates }
    val others = remember(info) { info.days.filter { !it.byOwner }.mapNotNull { m -> m.date?.let { it to m.markedBy?.name } }.toMap() }
    val period = stringResource(R.string.cycle_legend_period)
    val expected = stringResource(R.string.cycle_legend_expected)
    val fertile = stringResource(R.string.cycle_legend_fertile)
    val open = { date: LocalDate -> canEdit && !date.isBefore(today.minusDays(HISTORY_DAYS)) && !date.isAfter(today.plusDays(AHEAD_DAYS)) }
    fun day(date: LocalDate): PadDay {
        val on = date in logged
        val mark = when {
            on -> PadMark.None
            outlook?.expectedOn(date) == true -> PadMark.Expected
            outlook?.phaseOn(date) == CyclePhase.Fertile -> PadMark.Fertile
            else -> PadMark.None
        }
        return PadDay(
            notes = if (on) listOf(PadNote(date.toString(), listOfNotNull(period, others[date]).joinToString(" · "), PadPaper.Pink, editable = false, removable = open(date))) else emptyList(),
            mark = mark,
            words = when (mark) { PadMark.Expected -> expected; PadMark.Fertile -> fertile; PadMark.None -> null },
            canPin = !on && open(date),
        )
    }
    val count = logged.count { YearMonth.from(it) == shown }
    TearOffPad(
        month = shown,
        selected = chosen,
        today = today,
        day = ::day,
        onMonth = { month = it.toString() },
        onSelect = { selected = it.toEpochDay(); onDay?.invoke(it) },
        accent = CycleColors.pad,
        count = if (count > 0) pluralStringResource(R.plurals.cycle_pad_logged, count, count) else null,
        pinLabel = stringResource(R.string.cycle_pad_log),
        action = if (day(chosen).canPin) stringResource(R.string.cycle_pad_log_on, chosen.dayOfMonth) else null,
        onPin = { actions.mark(ownerId, it, true) },
        onRemove = { date, _ -> actions.mark(ownerId, date, false) },
    )
}
