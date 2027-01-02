package com.meyouww.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.model.Answer
import com.meyouww.core.model.CheckResult
import com.meyouww.core.model.CycleChecks
import com.meyouww.core.model.CycleForecast
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleRecord
import com.meyouww.core.model.CycleTrend
import com.meyouww.core.model.Condition
import com.meyouww.core.model.Match
import com.meyouww.core.model.SignState
import com.meyouww.core.model.Stands
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Her last cycles next to her own middle. The odd one stands out, with what she wrote down around it. */
@Composable
internal fun TrendCard(cycles: List<CycleRecord>, logs: List<CycleLog>) {
    val trend = remember(cycles) { CycleForecast.trend(cycles) } ?: return
    val locale = LocalConfiguration.current.locales[0]
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(pluralStringResource(R.plurals.cycle_history_days, trend.middle.roundToInt(), trend.middle.roundToInt()), style = CycleType.big)
                Text(pluralStringResource(R.plurals.trend_middle, trend.spread, trend.spread), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
            }
            val regular = trend.spread <= 9 && trend.points.count { it.outside } < 2
            Text(stringResource(if (regular) R.string.trend_regular else R.string.trend_irregular), style = CycleType.tiny, color = CycleColors.onTone, modifier = Modifier.background((if (regular) SkyTone.Mint else SkyTone.Butter).fill(), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        val most = maxOf(trend.points.maxOf { it.cycle.length!! }, trend.middle.roundToInt() + 4).coerceAtMost(90)
        val rest = MeyouwwTheme.crayon.line.copy(alpha = 0.45f)
        val line = MeyouwwTheme.crayon.textSoft
        trend.points.forEach { p ->
            val length = p.cycle.length!!
            val month = p.cycle.start.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
            val said = longDate(p.cycle.start) + ", " + pluralStringResource(R.plurals.cycle_history_days, length, length) + ", " + pluralStringResource(R.plurals.cycle_history_period, p.cycle.period, p.cycle.period)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }) {
                Text(month, style = CycleType.tiny, color = MeyouwwTheme.crayon.textSoft, modifier = Modifier.width(34.dp))
                Canvas(Modifier.weight(1f).height(18.dp)) {
                    val unit = size.width / most
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(rest, cornerRadius = r)
                    drawRoundRect(if (p.stands == Stands.Usual) CycleColors.periodSoft else feltColours[1], size = Size(minOf(length, most) * unit, size.height), cornerRadius = r)
                    drawRoundRect(CycleColors.period, size = Size(p.cycle.period * unit, size.height), cornerRadius = r)
                    val x = trend.middle.toFloat() * unit
                    drawLine(line, Offset(x, -3.dp.toPx()), Offset(x, size.height + 3.dp.toPx()), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
                }
                Text(length.toString(), style = CycleType.label, modifier = Modifier.width(26.dp))
            }
        }
    }
    OddOne(trend, logs)
}

/** The latest cycle that differs by more than a week, and what was going on then. */
@Composable
private fun OddOne(trend: CycleTrend, logs: List<CycleLog>) {
    val odd = trend.points.lastOrNull { it.stands != Stands.Usual } ?: return
    val end = odd.cycle.start.plusDays(odd.cycle.length!!.toLong())
    val life = remember(odd, logs) {
        logs.filter { l -> l.date?.let { !it.isBefore(odd.cycle.start) && it.isBefore(end) } == true }.flatMap { it.life }.filter { it in listOf("travel", "stress", "ill", "late_night") }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val month = odd.cycle.start.month.getDisplayName(TextStyle.FULL_STANDALONE, LocalConfiguration.current.locales[0])
    ToneCard(SkyTone.Peach) {
        Text(pluralStringResource(if (odd.stands == Stands.Longer) R.plurals.trend_longer else R.plurals.trend_shorter, abs(odd.from), month, abs(odd.from)), style = CycleType.title, modifier = Modifier.semantics { heading() })
        val noted = life.mapNotNull { CycleWordRes.word("life", it) }.map { stringResource(it.name).lowercase() }
        Text(stringResource(R.string.trend_odd) + if (noted.isEmpty()) "" else " " + stringResource(R.string.trend_noted, noted.joinToString(", ")), style = CycleType.body)
    }
}

/** The five self-checks, each with what is known so far. */
@Composable
internal fun ChecksCard(noticed: Set<String>, answers: Map<String, Answer>, hormonal: Boolean, onOpen: (Condition) -> Unit) {
    val content = rememberContent()
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.checks_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.checks_body), style = CycleType.body, color = MeyouwwTheme.crayon.textSoft)
        Condition.entries.forEach { c ->
            val text = content.checks[c.wire] ?: return@forEach
            val r = CycleChecks.result(c, noticed, answers, hormonal)
            val begun = c.signs.any { it in answers }
            Line(text.picture, text.title, if (begun || r.match == Match.Strong) stringResource(matchName(r.match)) else stringResource(R.string.checks_start)) { onOpen(c) }
        }
    }
}

/** A row that opens something. */
@Composable
internal fun Line(picture: String, title: String, detail: String?, onClick: () -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(picture, style = CycleType.title)
            Column(Modifier.weight(1f)) {
                Text(title, style = CycleType.item)
                if (detail != null) Text(detail, style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
            }
            Text("›", style = CycleType.title, color = MeyouwwTheme.crayon.textSoft)
        }
    }
}

private fun matchName(match: Match) = when (match) {
    Match.Strong -> R.string.match_strong
    Match.Some -> R.string.match_some
    Match.No -> R.string.match_no
    Match.None -> R.string.match_none
}

/** One self-check: question by question, then what it adds up to and what to ask a doctor. The rules are shown, never a score. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CheckPage(condition: Condition, noticed: Set<String>, answers: Map<String, Answer>, hormonal: Boolean, onAnswer: (String, Answer?) -> Unit, onOther: (Condition) -> Unit, onReport: (() -> Unit)?, onBack: () -> Unit) {
    val content = rememberContent()
    val text = content.checks[condition.wire] ?: return
    val result = CycleChecks.result(condition, noticed, answers, hormonal)
    var asking by rememberSaveable(condition) { mutableStateOf(condition.signs.none { it in answers }) }
    var at by rememberSaveable(condition) { mutableIntStateOf(0) }
    CyclePage(text.title, onBack) {
        if (asking) {
            val sign = condition.signs[at.coerceIn(condition.signs.indices)]
            ToneCard(SkyTone.Blue) { Text(text.intro, style = CycleType.body) }
            CrayonCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.checks_of, at + 1, condition.signs.size), style = CycleType.label, color = MeyouwwTheme.crayon.textSoft)
                Text(content.signs[sign]?.ask.orEmpty(), style = CycleType.big, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (sign in noticed && !(hormonal && sign == "irregular")) Text("🟠 " + stringResource(R.string.checks_noticed), style = CycleType.label)
                fun next(answer: Answer) {
                    onAnswer(sign, answer)
                    if (at < condition.signs.lastIndex) at++ else asking = false
                }
                CycleButton(stringResource(R.string.answer_yes), onClick = { next(Answer.Yes) }, block = true)
                CycleButton(stringResource(R.string.answer_no), onClick = { next(Answer.No) }, kind = CycleButtonKind.Quiet, block = true)
                CycleButton(stringResource(R.string.answer_unsure), onClick = { next(Answer.Unsure) }, kind = CycleButtonKind.Quiet, block = true)
            }
            if (at > 0) CycleButton(stringResource(R.string.checks_before), onClick = { at-- }, kind = CycleButtonKind.Quiet, small = true)
        } else {
            Result(text, result)
            CrayonCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.checks_looked), style = CycleType.title, modifier = Modifier.semantics { heading() })
                result.signs.forEach { (sign, state) ->
                    val (dot, words) = when (state) {
                        SignState.Noticed -> "🟠" to R.string.sign_noticed
                        SignState.Confirmed -> "🟠" to R.string.sign_yes
                        SignState.Rejected -> "⚪" to R.string.sign_no
                        SignState.Unknown -> "❔" to R.string.sign_unknown
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics(mergeDescendants = true) { }) {
                        Text(dot, style = CycleType.label)
                        Column(Modifier.weight(1f)) {
                            Text(content.signs[sign]?.name.orEmpty(), style = CycleType.item)
                            Text(stringResource(words), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
                        }
                    }
                }
                CycleButton(stringResource(R.string.checks_again), onClick = { at = 0; asking = true }, kind = CycleButtonKind.Quiet, small = true, block = true)
            }
            CrayonCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.checks_ask), style = CycleType.title, modifier = Modifier.semantics { heading() })
                text.ask.forEach { Text("•  $it", style = CycleType.body) }
                if (onReport != null) CycleButton(stringResource(R.string.checks_report), onClick = onReport, small = true, block = true)
            }
            CrayonCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.checks_more), style = CycleType.item, modifier = Modifier.semantics { heading() })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Condition.entries.filter { it != condition }.forEach { c -> content.checks[c.wire]?.let { SkyChip(it.picture + " " + shortCheck(c), onClick = { onOther(c) }) } }
                }
            }
            Text(stringResource(R.string.checks_note) + "\n" + text.source, style = CycleType.small, color = SkyInk.onSkySoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun shortCheck(c: Condition) = stringResource(when (c) {
    Condition.Pcos -> R.string.check_pcos
    Condition.Endometriosis -> R.string.check_endometriosis
    Condition.Fibroids -> R.string.check_fibroids
    Condition.Pmdd -> R.string.check_pmdd
    Condition.HeavyPeriods -> R.string.check_heavy
})

@Composable
private fun Result(text: com.meyouww.core.model.CheckText, result: CheckResult) {
    val (tone, words) = when (result.match) {
        Match.Strong -> SkyTone.Butter to text.strong
        Match.Some -> SkyTone.Blue to text.some
        Match.No -> SkyTone.Mint to text.no
        Match.None -> SkyTone.Blue to stringResource(R.string.match_none_body)
    }
    ToneCard(tone) {
        Text(stringResource(R.string.checks_from), style = CycleType.label, color = CycleColors.onToneSoft)
        Text(stringResource(matchName(result.match)), style = CycleType.big, modifier = Modifier.semantics { heading() })
        Text(words, style = CycleType.body)
    }
    if (result.soon) ToneCard(SkyTone.Peach) { Text("🩺 " + stringResource(R.string.checks_soon), style = CycleType.item) }
}
