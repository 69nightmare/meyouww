package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleDaily
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleForecast
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleInsights
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleMethods
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePlan
import com.meyouww.core.model.FeltForecast
import com.meyouww.core.model.MissedStep
import com.meyouww.core.model.StoryPage
import com.meyouww.core.model.Sureness
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Under the ring: the days that hold most of the chance, and how sure that is. */
@Composable
internal fun SureLine(outlook: CycleOutlook, today: LocalDate) {
    val f = remember(outlook, today) { CycleForecast.start(outlook, today) }
    val (words, tone) = when (f.sureness) {
        Sureness.High -> R.string.sure_high to SkyTone.Mint
        Sureness.Medium -> R.string.sure_medium to SkyTone.Butter
        Sureness.Low -> R.string.sure_low to SkyTone.Peach
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.sure_range, if (f.from == f.to) shortDate(f.from) else dateRange(f.from, f.to)),
            style = CycleType.label, textAlign = TextAlign.Center,
        )
        Text(stringResource(words), style = CycleType.tiny, color = CycleColors.onTone, modifier = Modifier.background(tone.fill(), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 5.dp))
    }
}

/** What today may feel like, as bars. Opens the next two weeks. */
@Composable
internal fun FeltCard(felt: List<FeltForecast>, onOpen: () -> Unit) {
    val today = felt.filter { (it.days.firstOrNull()?.chance ?: 0.0) >= 0.2 }.sortedByDescending { it.days.first().chance }.take(3)
    val shown = today.ifEmpty { return ComingCard(felt, onOpen) }
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cycle_feels), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            Text(pluralStringResource(R.plurals.felt_from, shown.first().cycles, shown.first().cycles), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
        }
        shown.forEachIndexed { i, f -> CycleWordRes.felt(f.name)?.let { Meter(it.picture, stringResource(it.name), f.days.first().chance, feltColours[i]) } }
        CycleButton(stringResource(R.string.felt_open), onClick = onOpen, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
}

/** Nothing likely today, but something in the days ahead. */
@Composable
private fun ComingCard(felt: List<FeltForecast>, onOpen: () -> Unit) {
    val next = felt.firstOrNull() ?: return
    val word = CycleWordRes.felt(next.name) ?: return
    CrayonCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Text(stringResource(R.string.felt_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.felt_next, word.picture + " " + stringResource(word.name), shortDate(next.peak.date)), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft)
    }
}

/** The next fourteen days, a hill for each. */
@Composable
internal fun ForecastPage(felt: List<FeltForecast>, today: LocalDate, onBack: () -> Unit) = CyclePage(stringResource(R.string.felt_title), onBack) {
    if (felt.isEmpty()) CrayonCard(modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.felt_none), style = CycleType.body) }
    felt.take(6).forEachIndexed { i, f ->
        val word = CycleWordRes.felt(f.name) ?: return@forEachIndexed
        val name = stringResource(word.name)
        val peak = (f.peak.chance * 100).toInt()
        val said = when (ChronoUnit.DAYS.between(today, f.peak.date)) { 0L -> stringResource(R.string.cycle_when_today); 1L -> stringResource(R.string.cycle_when_tomorrow); else -> shortDate(f.peak.date) }
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(word.picture + "  " + name, style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
                Text("$said · $peak%", style = CycleType.label)
            }
            Curve(f.days.map { it.chance }, feltColours[i % feltColours.size], Modifier.fillMaxWidth().height(86.dp).clearAndSetSemantics { }, top = 1.0, mark = f.days.indexOf(f.peak))
            Row {
                Text(stringResource(R.string.cycle_when_today), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.weight(1f))
                Text(shortDate(f.days.last().date), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
            }
            Text(stringResource(R.string.felt_seen, f.seen, f.cycles), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
        }
    }
    felt.firstOrNull { it.name in listOf("cramps", "backache", "pelvic_pain") && it.peak.date.isAfter(today) }?.let { f ->
        ToneCard(SkyTone.Butter) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WhityArt("whity_teddy", Modifier.size(76.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.felt_ready), style = CycleType.item)
                    Text(stringResource(R.string.felt_ready_body, shortDate(f.peak.date)), style = CycleType.body)
                }
            }
        }
    }
    Text(stringResource(R.string.felt_note), style = CycleType.small, color = com.meyouww.core.designsystem.component.SkyInk.onSkySoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

/** Today's stories: a ring round the ones she hasn't opened. */
@Composable
internal fun StoriesRow(stories: List<StoryPage>, read: Map<String, LocalDate>, onOpen: (Int) -> Unit) {
    if (stories.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        stories.forEachIndexed { i, s ->
            val seen = s.id in read
            val state = stringResource(if (seen) R.string.story_read else R.string.story_new)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.width(86.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { onOpen(i) }.clearAndSetSemantics { contentDescription = s.title + ", " + state }.padding(vertical = 2.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(74.dp).border(3.dp, if (seen) MeyouwwTheme.crayon.line else CycleColors.periodInk, RoundedCornerShape(26.dp)).padding(6.dp).background(toneOf(s.tone).fill(), RoundedCornerShape(20.dp)),
                ) { Text(s.picture, style = CycleType.big) }
                Text(s.title, style = CycleType.tiny, color = com.meyouww.core.designsystem.component.SkyInk.onSky, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
            }
        }
    }
}

/** For who is trying: today's chance, this cycle's curve and the temperature, with the two things to add. */
@Composable
internal fun TryingCard(outlook: CycleOutlook, diary: CycleDiary, today: LocalDate, onWrite: () -> Unit) {
    val chance = remember(outlook, today) { CycleForecast.conception(outlook, today) }
    val days = remember(outlook) { generateSequence(outlook.lastStart) { it.plusDays(1) }.takeWhile { !it.isAfter(outlook.nextStart) }.toList() }
    val curve = remember(outlook) { days.map { (CycleForecast.conception(outlook, it) ?: 0).toDouble() } }
    if (chance == null) {
        CrayonCard(modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.trying_hidden), style = CycleType.body) }
        return
    }
    val best = days.zip(curve).filter { it.second >= curve.max() * 0.8 }.map { it.first }
    ToneCard(SkyTone.Pink) {
        Text(stringResource(R.string.cycle_when_today).replaceFirstChar(Char::uppercase), style = CycleType.label, color = CycleColors.onToneSoft)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(if (chance < 1) R.string.trying_under else R.string.trying_percent, chance.coerceAtLeast(1)), style = CycleType.huge)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.trying_today), style = CycleType.body)
                if (best.isNotEmpty() && !best.last().isBefore(today)) Text(stringResource(R.string.trying_best, dateRange(best.first(), best.last())), style = CycleType.body.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.trying_cycle), style = CycleType.title, modifier = Modifier.semantics { heading() })
        val name = stringResource(R.string.trying_curve, best.firstOrNull()?.let { shortDate(it) }.orEmpty(), curve.max().toInt())
        Curve(curve, CycleColors.go, Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = name }, mark = days.indexOf(today).takeIf { it >= 0 })
        Row {
            Text(shortDate(days.first()), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.weight(1f))
            Text(shortDate(days.last()), style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft)
        }
        val warm = remember(diary, outlook) { diary.logs.filter { l -> l.temperature != null && l.date?.let { !it.isBefore(outlook.lastStart) } == true }.mapNotNull { it.temperature } }
        if (warm.size >= 3) {
            Text(stringResource(R.string.cycle_log_temperature), style = CycleType.item)
            Curve(warm, CycleColors.period, Modifier.fillMaxWidth().height(70.dp).clearAndSetSemantics { }, top = warm.max() + 0.05, floor = warm.min() - 0.05)
        }
        val seen = remember(diary, outlook) { CycleInsights.seenOvulation(diary.logs, outlook.lastStart, today.plusDays(1)) }
        if (seen != null) Text("✓ " + stringResource(R.string.trying_seen, shortDate(seen)), style = CycleType.label, color = if (MeyouwwTheme.crayon.isDark) Color(0xFF7FD9B4) else CycleColors.goInk)
        CycleButton(stringResource(R.string.trying_add), onClick = onWrite, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
    ToneCard(SkyTone.Butter) { Text(stringResource(R.string.trying_help), style = CycleType.body) }
}

/** Her pill, ring or patch: the pack, today, and what to do after a forgotten one. */
@Composable
internal fun MethodCard(plan: CyclePlan?, diary: CycleDiary, today: LocalDate, busy: Boolean, onTaken: (LocalDate, Boolean) -> Unit, onSetup: () -> Unit) {
    val content = rememberContent()
    val method = plan?.method
    val start = plan?.from
    if (plan == null || method == null || start == null) {
        ToneCard(SkyTone.Lilac) {
            Text("💊  " + stringResource(R.string.method_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.method_empty), style = CycleType.body)
            CycleButton(stringResource(R.string.method_setup), onClick = onSetup, block = true)
        }
        return
    }
    val taken = remember(diary) { diary.logs.filter { it.pill }.mapNotNullTo(HashSet()) { it.date } }
    val at = CycleMethods.day(method, start, today)
    ToneCard(SkyTone.Lilac) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(content.methods[method.wire]?.first().orEmpty(), style = CycleType.label, color = CycleColors.onToneSoft)
                Text(if (at == null) stringResource(R.string.method_from, shortDate(start)) else stringResource(R.string.method_day, at.day), style = CycleType.big, modifier = Modifier.semantics { heading() })
                if (at?.resting == true) Text(stringResource(R.string.method_rest), style = CycleType.body)
            }
            if (at != null && method.daily && !at.resting) {
                val done = today in taken
                CycleButton(stringResource(if (done) R.string.method_done else R.string.method_take), onClick = { onTaken(today, !done) }, kind = if (done) CycleButtonKind.Quiet else CycleButtonKind.Accent, small = true, enabled = !busy)
            }
        }
        if (at != null && method.daily) Pack(method.on, method.round, at.day, today, taken)
        if (at?.changeToday == true && !method.daily) Text("🔔 " + stringResource(R.string.method_change), style = CycleType.item)
        if (at != null) Text(stringResource(if (method.off > 0 || !method.daily) R.string.method_next else R.string.method_next_pack, longDate(at.nextRound)), style = CycleType.small, color = CycleColors.onToneSoft)
        CycleButton(stringResource(R.string.method_edit), onClick = onSetup, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
    val trouble = remember(plan, taken, today) { CycleMethods.trouble(method, start, taken, today) }
    if (trouble != null) {
        val forgotten = trouble.days
        val sex = diary.logs.any { l -> "unprotected" in l.sex && l.date?.let { ChronoUnit.DAYS.between(it, today) in 0..5 } == true }
        // Once the next ones were taken, only the protection counts.
        var steps = CycleMethods.missed(method, trouble.late, trouble.week, sex)
        if (!trouble.now) steps = steps - MissedStep.TakeNow
        // The break it speaks of is over when a new pack has begun.
        if (at != null && forgotten.first().isBefore(today.minusDays(at.day - 1L))) steps = steps - MissedStep.SkipBreak
        ToneCard(SkyTone.Peach) {
            Text(pluralStringResource(R.plurals.method_missed, forgotten.size, forgotten.size), style = CycleType.title, modifier = Modifier.semantics { heading() })
            Text(forgotten.map { shortDate(it) }.joinToString(", "), style = CycleType.label, color = CycleColors.onToneSoft)
            MissedStep.entries.filter { it in steps }.forEach { step -> content.missed[wire(step)]?.let { Text("•  $it", style = CycleType.body) } }
            Text(stringResource(R.string.method_leaflet), style = CycleType.item)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CycleButton(stringResource(R.string.method_did_take), onClick = { forgotten.forEach { onTaken(it, true) } }, kind = CycleButtonKind.Quiet, small = true, enabled = !busy)
            }
        }
    }
    ToneCard(SkyTone.Blue) {
        Text(stringResource(R.string.method_hidden), style = CycleType.item)
        Text(stringResource(R.string.method_hidden_body), style = CycleType.body)
    }
}

private fun wire(step: MissedStep) = when (step) {
    MissedStep.TakeNow -> "take_now"
    MissedStep.TakeNowAndBackup -> "take_now_and_backup"
    MissedStep.SkipBreak -> "skip_break"
    MissedStep.AskAboutEmergency -> "ask_about_emergency"
}

/** The pack, seven in a row: taken, today, still to come, and the days without. */
@Composable
private fun Pack(on: Int, round: Int, day: Int, today: LocalDate, taken: Set<LocalDate>) {
    // A long pack shows the four weeks around today.
    val first = if (round <= 28) 1 else ((day - 1) / 28) * 28 + 1
    val said = stringResource(R.string.method_pack, day, round, taken.count { ChronoUnit.DAYS.between(it, today) in 0 until day.toLong() })
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until 4) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until 7) {
                val n = first + row * 7 + i
                if (n > round) {
                    Box(Modifier.weight(1f))
                    continue
                }
                val had = n <= day && today.minusDays((day - n).toLong()) in taken
                val rest = n > on
                val now = n == day
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).aspectRatio(1f)
                        .background(if (had) CycleColors.ovulation else if (now) CycleColors.periodInk else if (rest) Color.Transparent else Color.White.copy(alpha = 0.85f), CircleShape)
                        .then(if (rest) Modifier.drawBehind { drawCircle(CycleColors.ovulation, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))) } else if (n < day && !had) Modifier.border(2.dp, CycleColors.expected, CircleShape) else Modifier),
                ) { Text(if (had) "✓" else n.toString(), style = CycleType.label, color = if (had || now) Color.White else if (rest) CycleColors.onTone else CycleColors.ink) }
            }
        }
    }
}

/** The month so far, in a few lines. */
@Composable
internal fun MonthCard(info: CycleInfo, diary: CycleDiary, today: LocalDate) {
    var back by rememberSaveable { mutableStateOf(0) }
    val month = java.time.YearMonth.from(today).minusMonths(back.toLong())
    val m = remember(info, diary, month) { CycleDaily.month(month, info.dates, diary.logs, CycleInsights.history(info.dates, diary.logs, today)) }
    val name = month.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.month_title, name), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            com.meyouww.core.designsystem.component.SkyIconButton(com.meyouww.core.designsystem.component.SkyIcons.Back, stringResource(R.string.month_before), if (back < 11) ({ back++ }) else null, size = com.meyouww.core.designsystem.component.SkyIconSize.Small)
        }
        if (m.pages == 0 && m.periodDays == 0) {
            Text(stringResource(R.string.month_empty), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft)
        } else {
            Fact("🩸", pluralStringResource(R.plurals.month_period, m.periodDays, m.periodDays))
            m.cycle?.let { c -> Fact("🔁", pluralStringResource(R.plurals.month_cycle, c.length!!, c.length!!) + m.before?.length?.let { b -> val d = c.length!! - b; if (d == 0) "" else " · " + pluralStringResource(if (d > 0) R.plurals.month_longer else R.plurals.month_shorter, kotlin.math.abs(d), kotlin.math.abs(d)) }.orEmpty()) }
            m.top.take(3).forEach { (w, n) -> CycleWordRes.felt(w)?.let { Fact(it.picture, stringResource(it.name) + " " + n + "×") } }
            m.feelings.take(2).forEach { (w, n) -> CycleWordRes.felt(w)?.let { Fact(it.picture, stringResource(it.name) + " " + n + "×") } }
            m.sleep?.let { Fact("😴", stringResource(R.string.month_sleep, short(it))) }
            m.water?.let { Fact("💧", stringResource(R.string.month_water, short(it))) }
            if (m.active > 0) Fact("🏃", pluralStringResource(R.plurals.month_active, m.active, m.active))
            Text(pluralStringResource(R.plurals.month_pages, m.pages, m.pages), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
        }
        if (back > 0) CycleButton(stringResource(R.string.month_now), onClick = { back = 0 }, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
}

@Composable
private fun Fact(picture: String, words: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(picture, style = CycleType.label, modifier = Modifier.width(26.dp))
    Text(words, style = CycleType.label, modifier = Modifier.weight(1f))
}

/** One day of the calendar: what it is, what she wrote, and its page a tap away. */
@Composable
internal fun DayCard(day: LocalDate, log: CycleLog?, outlook: CycleOutlook?, quiet: Boolean, onOpen: (() -> Unit)?) {
    ToneCard(SkyTone.Pink) {
        val n = outlook?.let { ChronoUnit.DAYS.between(it.lastStart, day).toInt() + 1 }?.takeIf { it in 1..60 }
        Text(shortDate(day) + (n?.let { " · " + stringResource(R.string.day_of_cycle, it) } ?: ""), style = CycleType.title, modifier = Modifier.semantics { heading() })
        if (log != null && !log.isEmpty) PageTags(log) else if (onOpen != null) Text(stringResource(R.string.day_empty), style = CycleType.body)
        val chance = if (quiet || outlook == null || day.isBefore(outlook.lastStart) || day.isAfter(outlook.nextStart)) null else CycleForecast.conception(outlook, day)
        if (chance != null) Text(if (chance < 1) stringResource(R.string.day_chance_low) else stringResource(R.string.day_chance, chance), style = CycleType.small, color = CycleColors.onToneSoft)
        if (onOpen != null) CycleButton(stringResource(if (log == null || log.isEmpty) R.string.cycle_log_open else R.string.cycle_log_change), onClick = onOpen, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
}
