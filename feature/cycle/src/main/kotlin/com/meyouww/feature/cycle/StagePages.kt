package com.meyouww.feature.cycle

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Contraction
import com.meyouww.core.model.CycleInsights
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePlan
import com.meyouww.core.model.Method
import com.meyouww.core.model.PregnancyTools
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Which pill, ring or patch, since when, and when to remind her. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MethodPage(plan: CyclePlan?, remind: Boolean, busy: Boolean, onRemind: (Boolean) -> Unit, onSave: (CyclePlan?) -> Unit, onBack: () -> Unit) {
    val content = rememberContent()
    val today = LocalDate.now()
    var type by rememberSaveable { mutableStateOf(plan?.type ?: Method.Pill21.wire) }
    var start by rememberSaveable { mutableStateOf(plan?.start ?: today.toString()) }
    var at by rememberSaveable { mutableStateOf(plan?.at ?: "21:00") }
    val method = Method.entries.first { it.wire == type }
    CyclePage(stringResource(R.string.method_title), onBack) {
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.method_which), style = CycleType.title, modifier = Modifier.semantics { heading() })
            Method.entries.forEach { m ->
                val (name, detail) = content.methods.getValue(m.wire)
                Choice(name, detail, m.wire == type) { type = m.wire }
            }
        }
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (method.daily) R.string.method_since_pack else R.string.method_since), style = CycleType.title, modifier = Modifier.semantics { heading() })
            val day = LocalDate.parse(start)
            Step(longDate(day), stringResource(R.string.method_day_before), stringResource(R.string.method_day_after), { start = day.minusDays(1).toString() }.takeIf { day.isAfter(today.minusDays(120)) }, { start = day.plusDays(1).toString() }.takeIf { day.isBefore(today.plusDays(30)) })
        }
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(title = stringResource(R.string.method_remind), detail = stringResource(if (method.daily) R.string.method_remind_again else R.string.method_remind_change), checked = remind, onCheckedChange = onRemind)
            val time = LocalTime.parse(at)
            Step(time.toString().take(5), stringResource(R.string.method_earlier), stringResource(R.string.method_later), { at = time.minusMinutes(30).toString().take(5) }, { at = time.plusMinutes(30).toString().take(5) })
        }
        CycleButton(stringResource(R.string.cycle_save), onClick = { onSave(CyclePlan(type, start, at)) }, block = true, loading = busy)
        if (plan != null) CycleButton(stringResource(R.string.method_remove), onClick = { onSave(null) }, kind = CycleButtonKind.Quiet, block = true, enabled = !busy)
    }
}

/** One of several, with a line under it. */
@Composable
internal fun Choice(name: String, detail: String?, on: Boolean, onChoose: () -> Unit) {
    CrayonCard(
        modifier = Modifier.fillMaxWidth().semantics { selected(on) }, fill = if (on) CycleColors.periodSoft else MeyouwwTheme.crayon.line.copy(alpha = 0.25f).compositeOverCard(),
        contentColor = if (on) CycleColors.ink else androidx.compose.material3.MaterialTheme.colorScheme.onSurface, level = com.meyouww.core.designsystem.component.CardLevel.Flat, onClick = onChoose,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text((if (on) "✓  " else "") + name, style = CycleType.item)
        if (detail != null) Text(detail, style = CycleType.small)
    }
}

@Composable
private fun androidx.compose.ui.graphics.Color.compositeOverCard() = androidx.compose.ui.graphics.lerp(MeyouwwTheme.crayon.card, copy(alpha = 1f), alpha)

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.selected(on: Boolean) { set(androidx.compose.ui.semantics.SemanticsProperties.Selected, on) }

/** A value with a step to either side. */
@Composable
internal fun Step(value: String, less: String, more: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        com.meyouww.core.designsystem.component.SkyIconButton(com.meyouww.core.designsystem.component.SkyIcons.Minus, less, onLess, size = com.meyouww.core.designsystem.component.SkyIconSize.Small)
        Text(value, style = CycleType.item, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        com.meyouww.core.designsystem.component.SkyIconButton(com.meyouww.core.designsystem.component.SkyIcons.Plus, more, onMore, size = com.meyouww.core.designsystem.component.SkyIconSize.Small)
    }
}

/** What she counts while pregnant. On this phone only: it is for the next hours, not for keeping. */
internal object PregnancyCounts {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(CycleRepository.PREFS, Context.MODE_PRIVATE)
    fun kicks(context: Context): List<Long> = list(context, "kicks")
    fun kicks(context: Context, all: List<Long>) = keep(context, "kicks", all)
    fun contractions(context: Context): List<Contraction> = list(context, "contractions").chunked(2).filter { it.size == 2 }.map { (a, s) -> Contraction(Instant.ofEpochMilli(a), s.toInt()) }
    fun contractions(context: Context, all: List<Contraction>) = keep(context, "contractions", all.takeLast(40).flatMap { listOf(it.start.toEpochMilli(), it.seconds.toLong()) })
    fun done(context: Context): Set<String> = prefs(context).getStringSet("week_done", emptySet()).orEmpty()
    fun done(context: Context, all: Set<String>) = prefs(context).edit().putStringSet("week_done", all).apply()
    private fun list(context: Context, key: String) = prefs(context).getString(key, null).orEmpty().split(',').mapNotNull(String::toLongOrNull)
    private fun keep(context: Context, key: String, all: List<Long>) = prefs(context).edit().putString(key, all.joinToString(",")).apply()
}

private fun clock(seconds: Long) = "%d:%02d".format(java.util.Locale.US, seconds / 60, seconds % 60)

/** Under the week: the baby, her, what is due this week, and the two things to count later on. */
@Composable
internal fun PregnancyCards(since: LocalDate, today: LocalDate) {
    val p = CycleInsights.pregnancy(since, today)
    val text = rememberContent().weeks[p.week.coerceIn(4, 41).toString()]
    val context = LocalContext.current
    if (text != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            CrayonCard(modifier = Modifier.weight(1f)) { Text("👶 " + stringResource(R.string.baby_title), style = CycleType.item); Text(text.baby, style = CycleType.body) }
            CrayonCard(modifier = Modifier.weight(1f)) { Text("🤰 " + stringResource(R.string.you_title), style = CycleType.item); Text(text.you, style = CycleType.body) }
        }
        if (text.todo.isNotEmpty()) {
            var done by remember { mutableStateOf(PregnancyCounts.done(context)) }
            ToneCard(SkyTone.Butter) {
                Text(stringResource(R.string.week_todo), style = CycleType.title, modifier = Modifier.semantics { heading() })
                text.todo.forEach { t ->
                    val key = p.week.toString() + ":" + t
                    val on = key in done
                    LogChip(LogWord(key, R.string.week_todo, if (on) "☑️" else "⬜"), on, t) { yes -> done = (if (yes) done + key else done - key).also { PregnancyCounts.done(context, it) } }
                }
            }
        }
    }
    PregnancyTools.size(p.week)?.let { (cm, grams) ->
        ToneCard(SkyTone.Mint) { Text(stringResource(R.string.baby_size, short(cm), if (grams < 1000) "$grams g" else String.format(java.util.Locale.US, "%.1f kg", grams / 1000.0)), style = CycleType.title); Text(stringResource(R.string.baby_size_note), style = CycleType.small, color = CycleColors.onToneSoft) }
    }
    if (p.week >= 24) Kicks()
    if (p.week >= 36) Contractions()
    ToneCard(SkyTone.Peach) {
        Text("☎️  " + stringResource(R.string.call_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.call_body), style = CycleType.body)
    }
}

@Composable
private fun Kicks() {
    val context = LocalContext.current
    var kicks by remember { mutableStateOf(PregnancyCounts.kicks(context).filter { System.currentTimeMillis() - it < 12 * 3_600_000L }) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(kicks.isEmpty()) { while (kicks.isNotEmpty()) { now = System.currentTimeMillis(); delay(15_000) } }
    fun set(all: List<Long>) { kicks = all; now = System.currentTimeMillis(); PregnancyCounts.kicks(context, all) }
    val since = kicks.firstOrNull()?.let { Duration.ofMillis(now - it) } ?: Duration.ZERO
    ToneCard(SkyTone.Pink) {
        Text(stringResource(R.string.kicks_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        if (kicks.isEmpty()) {
            Text(stringResource(R.string.kicks_body), style = CycleType.body)
        } else {
            Text(pluralStringResource(R.plurals.kicks_count, kicks.size, kicks.size) + " · " + stringResource(R.string.kicks_minutes, since.toMinutes()), style = CycleType.big, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (kicks.size >= 10) Text("💗 " + stringResource(R.string.kicks_enough), style = CycleType.item)
            else if (PregnancyTools.movementsLow(kicks.size, since)) Text("☎️ " + stringResource(R.string.kicks_low), style = CycleType.item)
        }
        CycleButton(stringResource(R.string.kicks_add), onClick = { set(kicks + System.currentTimeMillis()) }, block = true)
        if (kicks.isNotEmpty()) CycleButton(stringResource(R.string.kicks_reset), onClick = { set(emptyList()) }, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
}

@Composable
private fun Contractions() {
    val context = LocalContext.current
    var all by remember { mutableStateOf(PregnancyCounts.contractions(context)) }
    var began by rememberSaveable { mutableStateOf<Long?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(began) { while (began != null) { now = System.currentTimeMillis(); delay(250) } }
    val pattern = remember(all, began) { PregnancyTools.labour(all, Instant.now()) }
    ToneCard(SkyTone.Lilac) {
        Text(stringResource(R.string.labour_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        val b = began
        if (b != null) Text(clock((now - b) / 1000), style = CycleType.huge)
        else if (pattern != null) Text(stringResource(R.string.labour_every, clock(pattern.every.seconds), pattern.lasting), style = CycleType.item)
        else Text(stringResource(R.string.labour_body), style = CycleType.body)
        if (pattern?.time == true) Text("☎️ " + stringResource(R.string.labour_call), style = CycleType.item, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        CycleButton(
            stringResource(if (b != null) R.string.labour_stop else R.string.labour_start),
            onClick = {
                val t = System.currentTimeMillis()
                if (b == null) began = t.also { now = it } else { all = (all + Contraction(Instant.ofEpochMilli(b), ((t - b) / 1000).toInt().coerceIn(1, 600))).also { PregnancyCounts.contractions(context, it) }; began = null }
            },
            block = true,
        )
        all.takeLast(4).asReversed().forEach { c -> Text(c.start.atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) + "  ·  " + clock(c.seconds.toLong()), style = CycleType.label, color = CycleColors.onToneSoft) }
        if (all.isNotEmpty() && b == null) CycleButton(stringResource(R.string.labour_reset), onClick = { all = emptyList(); PregnancyCounts.contractions(context, all) }, kind = CycleButtonKind.Quiet, small = true, block = true)
    }
}

/** For him: what may help today. Worked out from the dates she shares, and nothing else. */
@Composable
internal fun PartnerCards(outlook: CycleOutlook, today: LocalDate) {
    val text = rememberContent().partner[outlook.phase.name.lowercase()] ?: return
    // Two tips a day, by turns.
    val at = Math.floorMod(today.toEpochDay(), text.tips.size)
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.partner_help), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(text.title, style = CycleType.label, color = MeyouwwTheme.crayon.textSoft)
        listOf(text.tips[at], text.tips[(at + 1) % text.tips.size]).distinct().forEach { Text("•  $it", style = CycleType.body) }
    }
    ToneCard(SkyTone.Butter) {
        Text(stringResource(R.string.partner_know), style = CycleType.item, modifier = Modifier.semantics { heading() })
        Text(text.know, style = CycleType.body)
    }
}

@Composable
internal fun PartnerNever(name: String) = ToneCard(SkyTone.Blue) {
    Text(stringResource(R.string.partner_never), style = CycleType.item, modifier = Modifier.semantics { heading() })
    Text(stringResource(R.string.partner_never_body, name), style = CycleType.body)
}
