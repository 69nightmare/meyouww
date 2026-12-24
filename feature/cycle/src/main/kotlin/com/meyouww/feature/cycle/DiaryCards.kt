package com.meyouww.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkySegmented
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleInsights
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import com.meyouww.core.model.CycleRecord
import com.meyouww.core.model.CycleSign
import com.meyouww.core.model.PregnancyChance
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** This week at a glance: what each day is, whether something is written down, and a tap to open its page. */
@Composable
internal fun WeekStrip(info: CycleInfo, outlook: CycleOutlook?, diary: CycleDiary, today: LocalDate, onOpen: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val written = remember(diary) { diary.logs.filterNot { it.isEmpty }.mapNotNullTo(HashSet()) { it.date } }
    val marked = remember(info) { info.dates }
    val quiet = diary.goal == "contraception" || diary.goal == "pregnant"
    CrayonCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in -3L..3L) {
                val date = today.plusDays(i)
                val phase = outlook?.phaseOn(date)
                val period = date in marked
                val expected = !period && !quiet && date.isAfter(today) && outlook?.expectedOn(date) == true
                val fertile = !period && !quiet && phase == CyclePhase.Fertile
                val open = !date.isAfter(today)
                val name = longDate(date) + when {
                    period -> ", " + stringResource(R.string.cycle_legend_period)
                    expected -> ", " + stringResource(R.string.cycle_legend_expected)
                    fertile -> ", " + stringResource(R.string.cycle_legend_fertile)
                    else -> ""
                } + if (date in written) ", " + stringResource(R.string.cycle_written) else ""
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .then(if (open) Modifier.clickable(role = Role.Button) { onOpen(date) } else Modifier)
                        .clearAndSetSemantics { contentDescription = name; selected = i == 0L }
                        .padding(vertical = 4.dp),
                ) {
                    Text(date.format(DateTimeFormatter.ofPattern("EEEEE", locale)), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .background(if (period) CycleColors.period else if (fertile) CycleColors.fertile.copy(alpha = 0.45f) else Color.Transparent, CircleShape)
                            .border(2.dp, if (i == 0L) MaterialTheme.colorScheme.onSurface else if (expected) CycleColors.period else Color.Transparent, CircleShape),
                    ) { Text(date.dayOfMonth.toString(), style = CycleType.item, color = if (period) Color.White else MaterialTheme.colorScheme.onSurface) }
                    Box(Modifier.size(6.dp).background(if (date in written) CycleColors.period else Color.Transparent, CircleShape))
                }
            }
        }
    }
}

/** Today's page in short, or the question that opens it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PageCard(log: CycleLog?, onOpen: () -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.cycle_log_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        if (log == null || log.isEmpty) {
            Text(stringResource(R.string.cycle_log_body), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                CycleWordRes.groups.forEach { g -> log.words(g.field).forEach { w -> CycleWordRes.word(g.field, w)?.let { Tag(it.picture, stringResource(it.name)) } } }
                log.water?.let { Tag("💧", pluralStringResource(R.plurals.cycle_glasses, it, it)) }
                log.sleep?.let { Tag("😴", stringResource(R.string.cycle_hours, short(it))) }
                log.temperature?.let { Tag("🌡️", String.format(Locale.US, "%.2f °C", it)) }
                log.weight?.let { Tag("⚖️", short(it) + " kg") }
                if (log.pill) Tag("💊", stringResource(R.string.cycle_log_medicine))
                log.note?.let { Tag("📝", if (it.length > 40) it.take(39) + "…" else it) }
            }
        }
        CycleButton(stringResource(if (log == null || log.isEmpty) R.string.cycle_log_open else R.string.cycle_log_change), onClick = onOpen, icon = SkyIcons.Pencil, block = true)
    }
}

internal fun short(n: Double): String = String.format(Locale.US, "%.1f", n).removeSuffix(".0")

@Composable
private fun Tag(picture: String, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.background(CycleColors.periodSoft.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(picture, style = CycleType.tiny)
        Text(text, style = CycleType.tiny)
    }
}

/** Little cards to flick through: the chance of pregnancy, what she may feel, and a tip for the day. */
@Composable
internal fun DayCards(info: CycleInfo, outlook: CycleOutlook, diary: CycleDiary, today: LocalDate) {
    val feels = remember(info, diary, outlook, today) { CycleInsights.expected(info.dates, diary.logs, outlook, today) }
    val tips = CycleWordRes.tips.getValue(outlook.phase)
    val tip = tips[Math.floorMod(today.toEpochDay(), tips.size)]
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (diary.goal != "contraception") {
            val chance = CycleInsights.chance(outlook, today)
            DayCard(SkyTone.Lilac, "🌷", stringResource(R.string.cycle_chance), stringResource(chanceName(chance)), stringResource(if (outlook.ovulationSeen) R.string.cycle_chance_seen else R.string.cycle_chance_note))
        }
        if (feels.isNotEmpty()) {
            DayCard(
                SkyTone.Butter, "🔮", stringResource(R.string.cycle_feels),
                feels.mapNotNull { CycleWordRes.felt(it.name) }.map { stringResource(it.name) }.joinToString(", "),
                stringResource(R.string.cycle_feels_note, feels.first().times, feels.first().of),
            )
        }
        if (!outlook.hormonal) DayCard(SkyTone.Mint, "💡", stringResource(R.string.cycle_tip), stringResource(tip), null)
    }
}

@Composable
private fun DayCard(tone: SkyTone, picture: String, title: String, big: String, small: String?) {
    CrayonCard(modifier = Modifier.width(214.dp).fillMaxHeight(), fill = tone.fill(), level = CardLevel.Flat, contentPadding = PaddingValues(14.dp)) {
        Text("$picture  $title", style = CycleType.label, color = CycleColors.inkSoft)
        Text(big, style = CycleType.item, color = CycleColors.ink)
        if (small != null) Text(small, style = CycleType.tiny, color = CycleColors.inkSoft)
    }
}

internal fun chanceName(chance: PregnancyChance): Int = when (chance) {
    PregnancyChance.Low -> R.string.cycle_chance_low
    PregnancyChance.Medium -> R.string.cycle_chance_medium
    PregnancyChance.High -> R.string.cycle_chance_high
    PregnancyChance.Peak -> R.string.cycle_chance_peak
}

/** Her cycles, newest first: each a bar with its period, its fertile days and its length. */
@Composable
internal fun HistoryCard(cycles: List<CycleRecord>, outlook: CycleOutlook, showFertile: Boolean, onReport: () -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    val newest = cycles.asReversed()
    val shown = if (all) newest else newest.take(4)
    val most = shown.maxOf { it.length ?: maxOf(outlook.day, outlook.cycleDays) }.coerceAtMost(60)
    val whole = cycles.mapNotNull { it.length }.filter { it in 18..60 }.takeLast(6)
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.cycle_history), style = CycleType.title, modifier = Modifier.semantics { heading() })
        if (whole.size >= 2) {
            val apart = whole.max() - whole.min()
            Text(
                stringResource(if (apart <= 9) R.string.cycle_regular else R.string.cycle_irregular, whole.min(), whole.max()),
                style = CycleType.body, color = MeyouwwTheme.crayon.textSoft,
            )
        }
        shown.forEach { c ->
            val going = c.length == null
            val length = c.length ?: outlook.day
            val ovulation = c.ovulation ?: if (going) outlook.ovulation else c.start.plusDays((length - outlook.luteal).toLong())
            val label = if (going) stringResource(R.string.cycle_history_now, length) else pluralStringResource(R.plurals.cycle_history_days, length, length)
            val detail = shortDate(c.start) + " · " + pluralStringResource(R.plurals.cycle_history_period, c.period, c.period)
            Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$label, $detail" }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(label, style = CycleType.label, modifier = Modifier.weight(1f))
                    Text(detail, style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
                }
                val rest = MeyouwwTheme.crayon.line.copy(alpha = 0.55f)
                Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    val unit = size.width / most
                    val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    fun bar(from: Float, days: Float, color: Color) = drawRoundRect(color, Offset(from * unit, 0f), androidx.compose.ui.geometry.Size((days * unit).coerceAtMost(size.width - from * unit), size.height), r)
                    // The one she is in is drawn to its expected end, fainter.
                    val whole = if (going) maxOf(length, outlook.cycleDays) else length
                    bar(0f, minOf(whole, most).toFloat(), if (going) rest.copy(alpha = 0.3f) else rest)
                    if (going) bar(0f, minOf(length, most).toFloat(), rest)
                    val o = ChronoUnit.DAYS.between(c.start, ovulation).toFloat()
                    if (showFertile && o >= c.period && o < whole) {
                        val from = maxOf(o - 5, c.period.toFloat())
                        bar(from, o - from + 1, CycleColors.fertile)
                        drawCircle(Color.White, size.height * 0.24f, Offset((o + 0.5f) * unit, size.height / 2))
                    }
                    bar(0f, c.period.toFloat(), CycleColors.period)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            if (newest.size > 4) CycleButton(stringResource(if (all) R.string.cycle_history_less else R.string.cycle_history_all), onClick = { all = !all }, kind = CycleButtonKind.Quiet, small = true, modifier = Modifier.weight(1f))
            CycleButton(stringResource(R.string.cycle_report), onClick = onReport, kind = CycleButtonKind.Quiet, small = true, modifier = Modifier.weight(1f))
        }
    }
}

/** When in her cycle things come up: a row for each, darker where it is logged more. */
@Composable
internal fun PatternsCard(info: CycleInfo, diary: CycleDiary, outlook: CycleOutlook) {
    val patterns = remember(info, diary, outlook) { CycleInsights.patterns(info.dates, diary.logs, outlook).filter { it.total >= 2 } }
    if (patterns.isEmpty()) return
    val phases = listOf(CyclePhase.Period, CyclePhase.Follicular, CyclePhase.Fertile, CyclePhase.Luteal)
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.cycle_patterns), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.cycle_patterns_body), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.clearAndSetSemantics { }) {
            Box(Modifier.weight(1.5f))
            phases.forEach { Text(phaseName(it), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f)) }
        }
        patterns.forEach { p ->
            val word = CycleWordRes.felt(p.name) ?: return@forEach
            val name = stringResource(word.name)
            val top = p.parts.maxBy { it.value }.key
            val said = "$name, " + pluralStringResource(R.plurals.cycle_patterns_times, p.total, p.total) + ", " + phaseName(top)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.clearAndSetSemantics { contentDescription = said }) {
                Text(word.picture + " " + name, style = CycleType.tiny, modifier = Modifier.weight(1.5f), maxLines = 2)
                phases.forEach { phase ->
                    val n = p.parts[phase] ?: 0
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).height(30.dp).background(phaseColor(phase).copy(alpha = if (n == 0) 0.10f else 0.30f + 0.70f * n / p.parts.values.max()), RoundedCornerShape(10.dp)),
                    ) { if (n > 0) Text(n.toString(), style = CycleType.tiny, color = CycleColors.ink) }
                }
            }
        }
    }
}

/** Temperature and weight as lines over the last weeks. */
@Composable
internal fun ChartsCard(info: CycleInfo, diary: CycleDiary, today: LocalDate) {
    val series = remember(diary, today) {
        val from = today.minusDays(89)
        listOf<Pair<Int, (CycleLog) -> Double?>>(R.string.cycle_log_temperature to { it.temperature }, R.string.cycle_log_weight to { it.weight }, R.string.cycle_log_sleep to { it.sleep })
            .map { (name, value) -> name to diary.logs.mapNotNull { l -> l.date?.takeIf { !it.isBefore(from) }?.let { d -> value(l)?.let { d to it } } } }
            .filter { it.second.size >= 2 }
    }
    if (series.isEmpty()) return
    var picked by rememberSaveable { mutableStateOf(0) }
    val (name, points) = series[picked.coerceIn(series.indices)]
    val title = stringResource(name)
    val locale = LocalConfiguration.current.locales[0]
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.cycle_charts), style = CycleType.title, modifier = Modifier.semantics { heading() })
        if (series.size > 1) SkySegmented(series.map { stringResource(shortName(it.first)) }, picked.coerceIn(series.indices), { picked = it }, Modifier.fillMaxWidth())
        val low = points.minOf { it.second }
        val high = points.maxOf { it.second }
        val digits = if (name == R.string.cycle_log_temperature) 2 else 1
        fun say(n: Double) = String.format(Locale.US, "%.${digits}f", n)
        val said = title + ": " + say(points.first().second) + " → " + say(points.last().second)
        val grid = MeyouwwTheme.crayon.line
        val dates = info.dates
        Row(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text(say(high), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
                Text(say(low), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
            }
            Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 7.dp)) {
                val first = points.first().first
                val span = ChronoUnit.DAYS.between(first, points.last().first).coerceAtLeast(1).toFloat()
                fun x(d: LocalDate) = ChronoUnit.DAYS.between(first, d) / span * size.width
                fun y(n: Double) = if (high == low) size.height / 2 else ((high - n) / (high - low) * size.height).toFloat()
                // Her period days stand behind the line.
                val wide = size.width / (span + 1)
                dates.filter { !it.isBefore(first) && !it.isAfter(points.last().first) }.forEach { drawRect(CycleColors.period.copy(alpha = 0.16f), Offset(x(it) - wide / 2, -6.dp.toPx()), androidx.compose.ui.geometry.Size(wide, size.height + 12.dp.toPx())) }
                for (i in 0..2) drawLine(grid, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                val line = Path()
                points.forEachIndexed { i, (d, n) -> if (i == 0) line.moveTo(x(d), y(n)) else line.lineTo(x(d), y(n)) }
                drawPath(line, CycleColors.period, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (points.size <= 45) points.forEach { (d, n) -> drawCircle(CycleColors.period, 3.dp.toPx(), Offset(x(d), y(n))) }
            }
        }
        Row {
            Text(points.first().first.format(DateTimeFormatter.ofPattern("d MMM", locale)), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.weight(1f))
            Text(points.last().first.format(DateTimeFormatter.ofPattern("d MMM", locale)), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
        }
    }
}

private fun shortName(name: Int) = when (name) {
    R.string.cycle_log_temperature -> R.string.cycle_chart_temperature
    R.string.cycle_log_weight -> R.string.cycle_chart_weight
    else -> R.string.cycle_chart_sleep
}

/** What is worth asking a doctor about. Said calmly, and never as a diagnosis. */
@Composable
internal fun SignsCard(signs: List<CycleSign>) {
    if (signs.isEmpty()) return
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Peach.fill(), level = CardLevel.Flat) {
        Text("🩺  " + stringResource(R.string.cycle_signs), style = CycleType.title, color = CycleColors.ink, modifier = Modifier.semantics { heading() })
        signs.forEach { sign ->
            val (title, body) = CycleWordRes.signs.getValue(sign)
            Column {
                Text(stringResource(title), style = CycleType.item, color = CycleColors.ink)
                Text(stringResource(body), style = CycleType.body, color = CycleColors.ink)
            }
        }
        Text(stringResource(R.string.cycle_signs_note), style = CycleType.small, color = CycleColors.inkSoft)
    }
}

/** While she is pregnant: the week, about how big the baby is, and the due date. No periods or fertile days. */
@Composable
internal fun PregnancyCard(since: LocalDate, today: LocalDate) {
    val p = CycleInsights.pregnancy(since, today)
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Text(CycleWordRes.sizes[p.week.coerceIn(4, 40)]!!.second, style = CycleType.huge)
            Text(stringResource(R.string.cycle_week, p.week), style = CycleType.big, modifier = Modifier.semantics { heading() })
            Text(pluralStringResource(R.plurals.cycle_week_days, p.day, p.day) + " · " + stringResource(R.string.cycle_trimester, p.trimester), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft)
            CycleWordRes.sizes[p.week]?.let { Text(stringResource(R.string.cycle_size, stringResource(it.first)), style = CycleType.item, textAlign = TextAlign.Center) }
            Box(Modifier.fillMaxWidth().height(12.dp).background(MeyouwwTheme.crayon.line.copy(alpha = 0.5f), CircleShape)) {
                Box(Modifier.fillMaxWidth(((280 - p.left) / 280f).coerceIn(0.03f, 1f)).fillMaxHeight().background(CycleColors.period, CircleShape))
            }
            Text(stringResource(R.string.cycle_due, longDate(p.due)) + " · " + pluralStringResource(R.plurals.cycle_left, p.left, p.left), style = CycleType.label, textAlign = TextAlign.Center)
            Text(stringResource(CycleWordRes.trimesters[p.trimester - 1]), style = CycleType.body, textAlign = TextAlign.Center)
            Text(stringResource(R.string.cycle_pregnancy_note), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft, textAlign = TextAlign.Center)
        }
    }
}

/** What she tracks for. Everything else on the page follows from it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GoalPicker(goal: String, lastStart: LocalDate?, enabled: Boolean, onChoose: (String, LocalDate?) -> Unit) {
    val names = listOf(
        "track" to R.string.cycle_goal_track, "conceive" to R.string.cycle_goal_conceive,
        "contraception" to R.string.cycle_goal_contraception, "pregnant" to R.string.cycle_goal_pregnant,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cycle_goal), style = CycleType.item, modifier = Modifier.semantics { heading() })
        names.forEach { (key, name) ->
            // A pregnancy is counted from the last period, so it needs one that is marked.
            if (key == "pregnant" && lastStart == null) return@forEach
            val on = key == goal
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .background(if (on) CycleColors.periodSoft else MeyouwwTheme.crayon.line.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                    .border(2.dp, if (on) CycleColors.period else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable(enabled = enabled && !on, role = Role.RadioButton) { onChoose(key, lastStart.takeIf { key == "pregnant" }) }
                    .semantics { selected = on }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) { Text(stringResource(name), style = CycleType.label, color = if (on) CycleColors.ink else MaterialTheme.colorScheme.onSurface) }
        }
    }
}
