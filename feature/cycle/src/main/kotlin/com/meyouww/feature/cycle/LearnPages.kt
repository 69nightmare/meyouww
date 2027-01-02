package com.meyouww.feature.cycle

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.model.Course
import com.meyouww.core.model.CycleContent
import com.meyouww.core.model.CycleDaily
import com.meyouww.core.model.CycleExtras
import com.meyouww.core.model.StoryPage
import java.time.LocalDateTime

private val DUSK = listOf(Color(0xFFB9A4EE), Color(0xFFF3BFD4), Color(0xFFFFE4CC))

/** Stories to read, courses to follow and a quiet minute. [today]: the ones chosen for this day. */
@Composable
internal fun LearnPage(content: CycleContent, today: List<StoryPage>, extras: CycleExtras, goal: String, onStories: (List<StoryPage>, Int) -> Unit, onCourse: (Course) -> Unit, onCalm: () -> Unit, onAsk: () -> Unit = {}) {
    var shelf by rememberSaveable { mutableStateOf("") }
    val chips = listOf("" to stringResource(R.string.learn_for_you)) + content.shelves.map { it[0] to it[1] } + ("saved" to stringResource(R.string.learn_saved))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { (key, name) -> SkyChip(name, onClick = { shelf = key }, selected = key == shelf, tick = false) }
    }
    if (shelf == "") AskCard(onAsk)
    val shown = when (shelf) {
        "" -> today
        "saved" -> content.stories.filter { it.id in extras.saved }
        else -> content.stories.filter { it.shelf == shelf && (it.goals.isEmpty() || goal in it.goals || shelf == "baby" || shelf == "sex") }
    }
    if (shown.isEmpty()) CrayonCard(modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.learn_saved_none), style = CycleType.body) }
    shown.forEachIndexed { i, s ->
        val read = s.id in extras.read
        CrayonCard(modifier = Modifier.fillMaxWidth(), fill = toneOf(s.tone).fill(), contentColor = CycleColors.onTone, level = CardLevel.Flat, onClick = { onStories(shown, i) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WhityArt(s.art, Modifier.size(64.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.picture + "  " + s.title, style = CycleType.item)
                    Text(s.cards.first()[0] + if (read) "  ·  ✓ " + stringResource(R.string.story_read) else "", style = CycleType.small, color = CycleColors.onToneSoft)
                }
            }
        }
    }
    if (shelf == "") {
        Text(stringResource(R.string.journeys_title), style = CycleType.big, color = SkyInk.onSky, modifier = Modifier.padding(top = 6.dp).semantics { heading() })
        content.journeys.filter { it.goals.isEmpty() || goal in it.goals }.forEach { c ->
            val state = CycleDaily.journey(c.asJourney, extras.finished(c.id), LocalDateTime.now())
            Line(c.picture, c.title, if (state.done == 0) c.intro else stringResource(R.string.journey_at, state.done, c.sessions.size)) { onCourse(c) }
        }
        CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Lilac.fill(), contentColor = CycleColors.onTone, level = CardLevel.Flat, onClick = onCalm) {
            Text("🎧  " + stringResource(R.string.calm_title), style = CycleType.title)
            Text(stringResource(R.string.calm_body), style = CycleType.body)
        }
    }
}

/** Stories, card by card: tap on the right for the next, on the left for the one before. */
@Composable
internal fun StoryViewer(stories: List<StoryPage>, first: Int, saved: List<String>, onRead: (String) -> Unit, onSave: (String, Boolean) -> Unit, onClose: () -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(first.coerceIn(stories.indices)) }
    var card by rememberSaveable { mutableIntStateOf(0) }
    val story = stories[at]
    fun forth() {
        if (card < story.cards.lastIndex) {
            card++
        } else {
            onRead(story.id)
            if (at < stories.lastIndex) { at++; card = 0 } else onClose()
        }
    }
    fun back() { if (card > 0) card-- else if (at > 0) { at--; card = stories[at].cards.lastIndex } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onClose() }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(DUSK))) {
            Column(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 560.dp).safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    story.cards.indices.forEach { Box(Modifier.weight(1f).height(5.dp).background(Color.White.copy(alpha = if (it <= card) 1f else 0.4f), CircleShape)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(story.picture + "  " + story.title, style = CycleType.title, color = CycleColors.ink, modifier = Modifier.weight(1f).semantics { heading() })
                    val kept = story.id in saved
                    SkyIconButton(SkyIcons.Heart, stringResource(if (kept) R.string.story_unsave else R.string.story_save), { onSave(story.id, !kept) }, size = SkyIconSize.Small, tint = if (kept) CycleColors.periodInk else null)
                    SkyIconButton(SkyIcons.Close, stringResource(R.string.cycle_close), onClose, size = SkyIconSize.Small)
                }
                val forward = stringResource(R.string.story_next)
                val (heading, words) = story.cards[card]
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(34.dp)).background(toneOf(story.tone).fill())
                        .semantics(mergeDescendants = true) { role = Role.Button; liveRegion = LiveRegionMode.Polite; onClick(forward) { forth(); true } }
                        .tapSides({ back() }, { forth() })
                        .verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 24.dp),
                ) {
                    WhityArt(story.art, Modifier.size(190.dp))
                    Text(heading, style = CycleType.big, color = CycleColors.onTone, textAlign = TextAlign.Center)
                    Text(words, style = CycleType.sub, color = CycleColors.onTone, textAlign = TextAlign.Center)
                    if (card == story.cards.lastIndex && story.source.isNotEmpty()) Text(stringResource(R.string.story_source, story.source), style = CycleType.small, color = CycleColors.onToneSoft, textAlign = TextAlign.Center)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CycleButton(stringResource(R.string.story_back), onClick = ::back, kind = CycleButtonKind.Quiet, small = true, enabled = card > 0 || at > 0, modifier = Modifier.weight(1f))
                    CycleButton(stringResource(if (card == story.cards.lastIndex && at == stories.lastIndex) R.string.story_done else R.string.story_next), onClick = ::forth, small = true, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun Modifier.tapSides(left: () -> Unit, right: () -> Unit) = pointerInput(left, right) { detectTapGestures { if (it.x < size.width / 3f) left() else right() } }

/** A course: one short session a day. The next one opens at midnight. */
@Composable
internal fun CoursePage(course: Course, extras: CycleExtras, onFinish: () -> Unit, onAgain: () -> Unit, onBack: () -> Unit) {
    var open by rememberSaveable(course.id) { mutableStateOf<Int?>(null) }
    val state = CycleDaily.journey(course.asJourney, extras.finished(course.id), LocalDateTime.now())
    val session = open?.let { course.sessions.getOrNull(it) }
    CyclePage(session?.title ?: course.title, onBack = { if (open != null) open = null else onBack() }, colours = DUSK) {
        if (session != null) {
            val now = open == state.done && state.open
            ToneCard(toneOf(course.tone)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { WhityArt(course.art, Modifier.size(150.dp)) }
                session.words.forEach { Text(it, style = CycleType.sub) }
            }
            ToneCard(SkyTone.Butter) {
                Text(stringResource(R.string.journey_do), style = CycleType.item, modifier = Modifier.semantics { heading() })
                Text(session.`do`, style = CycleType.sub)
            }
            CycleButton(stringResource(if (now) R.string.journey_finish else R.string.cycle_back), onClick = { if (now) onFinish(); open = null }, block = true)
            return@CyclePage
        }
        ToneCard(SkyTone.Mint) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WhityArt(course.art, Modifier.size(92.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (state.done >= course.sessions.size) stringResource(R.string.journey_all) else stringResource(R.string.journey_day, state.done + 1, course.sessions.size), style = CycleType.big)
                    Text(course.sessions.getOrNull(state.done)?.let { pluralStringResource(R.plurals.journey_minutes, it.minutes, it.minutes) } ?: course.intro, style = CycleType.body)
                }
            }
        }
        course.sessions.forEachIndexed { i, s ->
            val done = i < state.done
            val today = i == state.done && state.open
            val detail = stringResource(if (done) R.string.journey_done else if (today) R.string.journey_today else if (i == state.done) R.string.journey_midnight else R.string.journey_later)
            if (done || today) {
                Line(if (done) "✓" else "▶", s.title, detail) { open = i }
            } else {
                CrayonCard(modifier = Modifier.fillMaxWidth(), fill = Color.White.copy(alpha = 0.6f), contentColor = CycleColors.inkSoft, level = CardLevel.Flat) { Text("🔒  " + s.title, style = CycleType.item); if (i == state.done) Text(detail, style = CycleType.small) }
            }
        }
        if (state.open) CycleButton(stringResource(R.string.journey_start), onClick = { open = state.done }, block = true)
        else if (state.done >= course.sessions.size) CycleButton(stringResource(R.string.journey_again), onClick = onAgain, kind = CycleButtonKind.Quiet, block = true)
    }
}

/** Sounds made on the phone, and a circle to breathe with. */
@Composable
internal fun CalmPage(content: CycleContent, onBack: () -> Unit) {
    val player = remember { CalmPlayer() }
    var playing by rememberSaveable { mutableStateOf<String?>(null) }
    var breath by rememberSaveable { mutableStateOf(content.breaths.first().id) }
    DisposableEffect(playing) {
        playing?.let(player::play) ?: player.stop()
        onDispose { player.stop() }
    }
    CyclePage(stringResource(R.string.calm_title), onBack, colours = DUSK) {
        val way = content.breaths.first { it.id == breath }
        BreathCircle(way.steps)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            content.breaths.forEach { SkyChip(it.title, onClick = { breath = it.id }, selected = it.id == breath, tick = false) }
        }
        Text(way.why, style = CycleType.body, color = CycleColors.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.calm_sounds), style = CycleType.title, modifier = Modifier.semantics { heading() })
            content.calm.chunked(2).forEach { two ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    two.forEach { s ->
                        val on = playing == s.id
                        CycleButton((if (on) "⏸ " else s.picture + " ") + s.title, onClick = { playing = if (on) null else s.id }, kind = if (on) CycleButtonKind.Pink else CycleButtonKind.Quiet, small = true, modifier = Modifier.weight(1f))
                    }
                    if (two.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Where a round of breathing is [t] seconds in: which step, how many seconds of it are left, and how big the circle is. */
internal fun breathAt(steps: List<Int>, t: Double): Triple<Int, Int, Float> {
    var at = t % steps.sum()
    for ((i, seconds) in steps.withIndex()) {
        if (at < seconds) {
            val part = (at / seconds).toFloat()
            // In and out in a gentle curve; held in between.
            val ease = part * part * (3 - 2 * part)
            val full = when (i) { 0 -> ease; 1 -> 1f; 2 -> 1f - ease; else -> 0f }
            return Triple(i, seconds - at.toInt(), 0.6f + 0.4f * full)
        }
        at -= seconds
    }
    return Triple(0, steps[0], 0.6f)
}

@Composable
private fun BreathCircle(steps: List<Int>) {
    var time by remember(steps) { mutableDoubleStateOf(0.0) }
    val still = LocalReducedMotion.current
    LaunchedEffect(steps) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9 }
    }
    // The words change once a second; the circle is only drawn again, not laid out.
    val now by remember(steps) { derivedStateOf { breathAt(steps, time).let { it.first to it.second } } }
    Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(250.dp).graphicsLayer { (if (still) 0.85f else breathAt(steps, time).third).let { scaleX = it; scaleY = it } }
                .background(Brush.radialGradient(listOf(Color.White, Color(0xFFFFD3E2), Color(0xFFE6DCFF))), CircleShape),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(when (now.first) { 0 -> R.string.breath_in; 2 -> R.string.breath_out; else -> R.string.breath_hold }), style = CycleType.big, color = CycleColors.ink, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Text(now.second.toString(), style = CycleType.title, color = CycleColors.inkSoft)
        }
    }
}
