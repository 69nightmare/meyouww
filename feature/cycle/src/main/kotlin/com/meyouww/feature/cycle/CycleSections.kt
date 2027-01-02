package com.meyouww.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.PastelSwitch
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SideBySide
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyPill
import com.meyouww.core.designsystem.component.SkySegmented
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.skySurface
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Condition
import com.meyouww.core.model.CycleChecks
import com.meyouww.core.model.CycleDaily
import com.meyouww.core.model.CycleForecast
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleInsights
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleMath
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import com.meyouww.core.model.Friend
import com.meyouww.core.model.StoryPage
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The phase colours (the boards'): the same in every look, so the ring reads the same everywhere. */
internal object CycleColors {
    /** The binding, panel and pins of the tear-off pad. */
    val pad = Color(0xFFC7386B)
    val period = Color(0xFFF27BA0)
    val periodDeep = Color(0xFFD8456F)
    val periodSoft = Color(0xFFF4AFC4)
    val periodInk = Color(0xFFC93D66)
    val follicular = Color(0xFFFFC4A6)
    val fertile = Color(0xFFBDA9F2)
    val fertileSoft = Color(0xFFE6DCFF)
    val luteal = Color(0xFFF6D77E)
    val ovulation = Color(0xFF8E6FD8)
    val ovulationDot = Color(0xFF7A5BD0)
    val expected = Color(0xFFE0567F)
    val expectedInk = Color(0xFF7E1F45)
    val markedBy = Color(0xFFCFF0DC)
    /** Fertile days as a line, and its words on white. */
    val go = Color(0xFF3DA27E)
    val goInk = Color(0xFF1F7355)
    val ink = Color(0xFF3A2A32)
    val inkSoft = Color(0xFF5E4853)
    /** Words on a pastel card, which turns dark with the night. The ones above stand on the phase colours, which do not. */
    val onTone: Color @Composable get() = SkyInk.onPastel
    val onToneSoft: Color @Composable get() = SkyInk.onPastelSoft
}

/** Living Sky type on the boards, the app's own type in the other looks. */
internal object CycleType {
    private val living: Boolean @Composable get() = MeyouwwTheme.crayon.living
    val title: TextStyle @Composable get() = if (living) SkyType.h3 else MaterialTheme.typography.titleLarge
    val big: TextStyle @Composable get() = if (living) SkyType.h2 else MaterialTheme.typography.headlineSmall
    val huge: TextStyle @Composable get() = if (living) SkyType.t.copy(fontSize = 40.sp, lineHeight = 40.sp) else MaterialTheme.typography.displaySmall
    val stat: TextStyle @Composable get() = if (living) SkyType.t.copy(fontSize = 22.sp, lineHeight = 26.sp) else MaterialTheme.typography.titleLarge
    val item: TextStyle @Composable get() = if (living) SkyType.tt else MaterialTheme.typography.titleMedium
    val body: TextStyle @Composable get() = if (living) SkyType.sm else MaterialTheme.typography.bodyMedium
    val label: TextStyle @Composable get() = if (living) SkyType.cap else MaterialTheme.typography.labelLarge
    val small: TextStyle @Composable get() = if (living) SkyType.hp else MaterialTheme.typography.bodySmall
    /** The boards' 12 sp bold captions (legends, stat labels, bar labels). */
    val tiny: TextStyle @Composable get() = if (living) SkyType.cap.copy(fontSize = 12.sp, lineHeight = 16.sp) else MaterialTheme.typography.labelSmall
    val sub: TextStyle @Composable get() = if (living) SkyType.sb else MaterialTheme.typography.bodyMedium
}

// ---------------------------------------------------------------------------------------------
// Hers, in her own Space (set up; the setup has its own page)

/** The four parts of My cycle. */
internal enum class CycleTab(val title: Int) { Today(R.string.tab_today), Calendar(R.string.tab_calendar), Insights(R.string.tab_insights), Learn(R.string.tab_learn) }

/** A page over the tab. */
private sealed interface Over {
    data object Forecast : Over
    data object Plan : Over
    data object Calm : Over
    data object Ask : Over
    data class Check(val condition: Condition) : Over
    data class Follow(val id: String) : Over
    data class Read(val stories: List<StoryPage>, val at: Int) : Over
}

@Composable
internal fun ColumnScope.MyCycle(section: CycleSection.Mine, state: CycleUiState, viewModel: CycleActions, onNudge: (CycleNudge, Boolean) -> Unit = { _, _ -> }) {
    val info = section.info
    var marking by rememberSaveable { mutableStateOf(false) }
    when {
        info == null && state.loadFailed -> CrayonCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cycle_load_failed), style = CycleType.body)
            CycleButton(stringResource(R.string.cycle_retry), onClick = viewModel::refresh, kind = CycleButtonKind.Pink, block = true)
        }
        info == null -> WhityLoading(stringResource(R.string.cycle_loading), Modifier.fillMaxWidth().padding(top = 32.dp))
        else -> {
            val today = LocalDate.now()
            val diary = state.diary
            val logs = diary?.logs.orEmpty()
            val outlook = remember(info, diary, today) { CycleMath.outlook(info.dates, info.cycleDays, info.periodDays, today, logs)?.let { if (diary?.goal == "contraception") it.hormonal(today) else it } }
            var writing by rememberSaveable { mutableStateOf<Long?>(null) }
            var tab by rememberSaveable { mutableStateOf(CycleTab.Today) }
            var over by remember { mutableStateOf<Over?>(null) }
            writing?.takeIf { diary != null }?.let { at ->
                val day = LocalDate.ofEpochDay(at)
                val before = logs.filter { it.date?.isAfter(day) == false }
                LogSheet(
                    log = logs.firstOrNull { it.date == day } ?: CycleLog(day.toString(), flow = "medium".takeIf { day in info.dates }),
                    last = CycleLog(day.toString(), temperature = before.lastOrNull { it.temperature != null }?.temperature, weight = before.lastOrNull { it.weight != null }?.weight),
                    pill = diary!!.goal == "contraception",
                    busy = state.busy,
                    onDismiss = { writing = null },
                ) {
                    viewModel.write(it)
                    writing = null
                }
            }
            val pregnant = diary?.pregnantSince
            val cycles = remember(info, logs, today) { CycleInsights.history(info.dates, logs, today) }
            val content = rememberContent()
            val context = LocalContext.current
            val felt = remember(info, diary, outlook, today) { if (outlook == null || pregnant != null) emptyList() else CycleForecast.felt(info.dates, logs, outlook, today) }
            val stories = remember(content, diary, outlook, today) {
                if (diary == null) emptyList() else CycleDaily.stories(content.asStories, today, diary.goal, outlook?.phase?.takeIf { pregnant == null }, logs.firstOrNull { it.date == today }, felt, diary.extras.lastRead)
                    .mapNotNull { s -> content.stories.firstOrNull { it.id == s.id } }
            }
            if (outlook == null && pregnant == null) {
                // Set up, but no day marked (she unmarked them all): start from the calendar.
                CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised) {
                    Text(stringResource(R.string.cycle_q_start), style = CycleType.title)
                    Text(stringResource(R.string.cycle_mark_hint), style = CycleType.sub)
                    CycleButton(stringResource(R.string.cycle_mark), onClick = { marking = true }, icon = SkyIcons.Plus, block = true)
                }
            } else {
                if (diary != null) SkySegmented(CycleTab.entries.map { stringResource(it.title) }, tab.ordinal, { tab = CycleTab.entries[it] }, Modifier.fillMaxWidth())
                val write = { writing = today.toEpochDay() }
                val report = outlook?.takeIf { diary != null }?.let { o -> { runCatching { CycleReport.share(context, info, diary!!, o) }; Unit } }
                when (if (diary == null) CycleTab.Today else tab) {
                    CycleTab.Today -> {
                        if (diary != null) {
                            WeekStrip(info, outlook, diary, today) { writing = it.toEpochDay() }
                            StoriesRow(stories, diary.extras.lastRead.filterValues { it == today }) { over = Over.Read(stories, it) }
                        }
                        if (pregnant != null) {
                            SideBySide(first = { PregnancyCard(pregnant, today); PageCard(logs.firstOrNull { it.date == today }, write); AskCard { over = Over.Ask } }, second = { PregnancyCards(pregnant, today) })
                        } else if (outlook != null) {
                            // On top when this was a period day already. Marked just now, she comes below the calendar: it must not jump away under a finger.
                            val careFirst = rememberSaveable { WhityCare.due(outlook) }
                            val care = state.care && WhityCare.due(outlook)
                            if (care && careFirst) WhityCareCard(outlook.day, today)
                            SideBySide(
                                first = {
                                    if (diary?.goal == "contraception") MethodCard(diary.extras.method, diary, today, state.busy, onTaken = { day, on -> viewModel.write((logs.firstOrNull { it.date == day } ?: CycleLog(day.toString())).copy(pill = on)) }, onSetup = { over = Over.Plan })
                                    TodayCard(outlook, sure = diary != null && !outlook.hormonal)
                                    if (diary == null) CyclePad(info, outlook, ownerId = null, canEdit = true, actions = viewModel)
                                },
                                second = {
                                    if (diary != null) {
                                        if (diary.goal == "conceive") TryingCard(outlook, diary, today, write)
                                        FeltCard(felt) { over = Over.Forecast }
                                        PageCard(logs.firstOrNull { it.date == today }, write)
                                        AskCard { over = Over.Ask }
                                        DayCards(outlook, diary, today)
                                    }
                                    NextPeriodCard(outlook, title = stringResource(R.string.cycle_next), learnedPill = true)
                                    if (care && !careFirst) WhityCareCard(outlook.day, today)
                                },
                            )
                        }
                    }
                    CycleTab.Calendar -> {
                        var chosen by rememberSaveable { mutableStateOf(today.toEpochDay()) }
                        SideBySide(
                            first = { CyclePad(info, outlook.takeIf { pregnant == null }, ownerId = null, canEdit = true, actions = viewModel, onDay = { chosen = it.toEpochDay() }) },
                            second = {
                                val day = LocalDate.ofEpochDay(chosen)
                                DayCard(day, logs.firstOrNull { it.date == day }, outlook, quiet = pregnant != null, onOpen = if (day.isAfter(today) || day.isBefore(today.minusDays(730))) null else ({ writing = chosen }))
                                // Several days at once, or "started" and "ended today".
                                CycleButton(stringResource(R.string.cycle_mark), onClick = { marking = true }, icon = SkyIcons.Plus, block = true)
                            },
                        )
                    }
                    CycleTab.Insights -> if (diary != null) {
                        val signs = remember(cycles, logs, today) { if (pregnant != null) emptyList() else CycleInsights.signs(cycles, logs, outlook, today) }
                        val noticed = remember(cycles, logs, today) { CycleChecks.noticed(cycles, logs, today) }
                        SideBySide(
                            first = {
                                TrendCard(cycles, logs)
                                if (cycles.count { it.length != null } < 2) CrayonCard(modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.insights_soon), style = CycleType.body) }
                                if (felt.isNotEmpty()) FeltCard(felt) { over = Over.Forecast }
                                MonthCard(info, diary, today)
                                if (outlook != null) PatternsCard(info, diary, outlook)
                            },
                            second = {
                                SignsCard(signs)
                                ChecksCard(noticed, diary.extras.answers, outlook?.hormonal == true) { over = Over.Check(it) }
                                ChartsCard(info, diary, today)
                                if (outlook != null && report != null) HistoryCard(cycles, outlook, showFertile = diary.goal != "contraception" && pregnant == null, onReport = report)
                                if (outlook != null && !outlook.hormonal && pregnant == null) PhaseCard(outlook)
                            },
                        )
                    }
                    CycleTab.Learn -> if (diary != null) LearnPage(content, stories, diary.extras, diary.goal, onStories = { all, at -> over = Over.Read(all, at) }, onCourse = { over = Over.Follow(it.id) }, onCalm = { over = Over.Calm }, onAsk = { over = Over.Ask })
                }
                val extras = diary?.extras
                if (extras != null) when (val page = over) {
                    null -> Unit
                    Over.Forecast -> ForecastPage(felt, today) { over = null }
                    Over.Calm -> CalmPage(content) { over = null }
                    Over.Ask -> AskRoute(diary, cycles, outlook.takeIf { pregnant == null }, today) { over = null }
                    Over.Plan -> MethodPage(extras.method, CycleNudge.Pill in state.nudges, state.busy, onRemind = { onNudge(CycleNudge.Pill, it) }, onSave = { plan ->
                        viewModel.keep("method", plan?.let { buildJsonObject { put("type", it.type); put("start", it.start); put("at", it.at) } }) { it.copy(method = plan) }
                        over = null
                    }) { over = null }
                    is Over.Check -> CheckPage(
                        page.condition, remember(cycles, logs, today) { CycleChecks.noticed(cycles, logs, today) }, extras.answers, outlook?.hormonal == true,
                        onAnswer = { sign, answer ->
                            val next = if (answer == null) extras.checks - sign else extras.checks + (sign to answer.name.lowercase())
                            viewModel.keep("checks", JsonObject(next.mapValues { JsonPrimitive(it.value) })) { it.copy(checks = next) }
                        },
                        onOther = { over = Over.Check(it) }, onReport = report,
                    ) { over = null }
                    is Over.Follow -> content.journeys.firstOrNull { it.id == page.id }?.let { course ->
                        fun keep(times: List<String>) {
                            val next = extras.journeys + (course.id to times)
                            viewModel.keep("journeys", JsonObject(next.mapValues { (_, v) -> JsonArray(v.map(::JsonPrimitive)) })) { it.copy(journeys = next) }
                        }
                        CoursePage(course, extras, onFinish = { keep(extras.journeys[course.id].orEmpty() + LocalDateTime.now().withSecond(0).withNano(0).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))) }, onAgain = { keep(emptyList()) }) { over = null }
                    }
                    is Over.Read -> StoryViewer(
                        page.stories, page.at, extras.saved,
                        onRead = { id ->
                            val next = extras.read + (id to today.toString())
                            viewModel.keep("read", JsonObject(next.mapValues { JsonPrimitive(it.value) })) { it.copy(read = next) }
                        },
                        onSave = { id, on ->
                            val next = if (on) extras.saved + id else extras.saved - id
                            viewModel.keep("saved", JsonArray(next.map(::JsonPrimitive))) { it.copy(saved = next) }
                        },
                    ) { over = null }
                }
            }
            section.partner?.takeIf { tab == CycleTab.Today || diary == null }?.let { partner ->
                val shared = info.sharedWith?.id == partner.id
                ShareCard(
                    partner = partner,
                    title = stringResource(if (shared) R.string.cycle_shared_with else R.string.cycle_share_with, partner.card.name),
                    detail = stringResource(if (shared) R.string.cycle_share_detail else R.string.cycle_share_off),
                    checked = shared,
                    enabled = !state.busy,
                    onChange = { on -> viewModel.share(if (on) partner.id else null) },
                )
                if (shared) com.meyouww.core.designsystem.component.SwitchRow(
                    title = stringResource(R.string.cycle_allow_edit),
                    checked = info.partnerEdits,
                    onCheckedChange = { viewModel.share(partner.id, it) },
                    enabled = !state.busy,
                )
            }
            if (marking) {
                MarkSheet(info = info, outlook = outlook, herName = null, busy = state.busy, onDismiss = { marking = false }) { add, remove ->
                    viewModel.save(null, add, remove)
                    marking = false
                }
            }
        }
    }
    if (state.failed) Failed()
}

@Composable
internal fun Failed() {
    Text(
        stringResource(R.string.cycle_failed),
        style = CycleType.body.copy(fontWeight = FontWeight.Bold),
        color = SkyInk.onSky,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** The board's sharing row: her boyfriend's coin, what sharing means, and the switch. */
@Composable
internal fun ShareCard(partner: Friend, title: String, detail: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(vertical = 9.dp),
        ) {
            PersonAvatar(partner.card.initial, partner.id.hashCode(), size = 38.dp, photo = partner.avatar, tint = SkyTone.Pink.fill())
            Column(Modifier.weight(1f)) {
                Text(title, style = CycleType.item)
                Text(detail, style = CycleType.sub, color = MeyouwwTheme.crayon.textSoft)
            }
            PastelSwitch(checked = checked, enabled = enabled, onCheckedChange = onChange)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Hers, in her boyfriend's Space

@Composable
internal fun ColumnScope.HerCycle(
    section: CycleSection.Hers,
    state: CycleUiState,
    viewModel: CycleActions,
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
                PersonAvatar(friend.card.initial, friend.id.hashCode(), size = 38.dp, photo = friend.avatar, tint = SkyTone.Pink.fill())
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
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PersonAvatar(friend.card.initial, friend.id.hashCode(), size = 38.dp, photo = friend.avatar, tint = SkyTone.Pink.fill())
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.space_hers, name), style = CycleType.item, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.cycle_shared_by, name), style = CycleType.sub, color = MeyouwwTheme.crayon.textSoft)
            }
        }
        if (outlook != null) {
            RingWithDetails(outlook)
        } else {
            Text(stringResource(R.string.cycle_not_set_up_hers, name), style = CycleType.body)
        }
    }
    if (outlook != null) {
        NextPeriodCard(outlook, title = stringResource(R.string.cycle_her_next), learnedPill = false)
        PartnerCards(outlook, today)
        CyclePad(info, outlook, ownerId = friend.id, canEdit = info.partnerEdits, actions = viewModel)
        CareCard(outlook, today, onDoodle = { onDoodleFor(friend.id) }, onPlan = onPlan)
    }
    if (info.partnerEdits) CycleButton(
        stringResource(R.string.cycle_mark_for, name),
        onClick = { marking = true },
        kind = CycleButtonKind.Quiet,
        icon = SkyIcons.Calendar,
        block = true,
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 2.dp)) {
        if (info.partnerEdits) Text(stringResource(R.string.cycle_mark_for_note, name), style = CycleType.body.copy(fontWeight = FontWeight.Bold), color = SkyInk.onSkySoft)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(SkyIcons.Lock, contentDescription = null, tint = SkyInk.onSkySoft, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.cycle_her_choice, name), style = CycleType.body, color = SkyInk.onSkySoft)
        }
    }
    PartnerNever(name)
    if (state.failed) Failed()
    if (marking && info.partnerEdits) {
        MarkSheet(info = info, outlook = outlook, herName = name, busy = state.busy, onDismiss = { marking = false }) { add, remove ->
            viewModel.save(friend.id, add, remove)
            marking = false
        }
    }
}

/**
 * "Be there for her": a doodle, a cosy night the day before, a reminder on the day. The first two
 * share a row and the reminder sits under them, so the card stays short under the ring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CareCard(outlook: CycleOutlook, today: LocalDate, onDoodle: () -> Unit, onPlan: (LocalDate) -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Lilac.fill(), contentPadding = PaddingValues(16.dp)) {
        Text(stringResource(R.string.cycle_care_title), style = CycleType.title, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.cycle_care_body), style = CycleType.body)
        // Side by side at their own width; on a narrow phone the second moves under the first
        // (whole buttons wrap, never the words inside one).
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            CycleButton(stringResource(R.string.cycle_send_doodle), onClick = onDoodle, kind = CycleButtonKind.Pink, small = true)
            CycleButton(
                stringResource(R.string.cycle_plan_cosy),
                onClick = { onPlan(maxOf(today, outlook.nextStart.minusDays(1))) },
                kind = CycleButtonKind.Quiet,
                small = true,
            )
        }
        CycleButton(
            stringResource(R.string.cycle_remind_on, shortDate(outlook.nextStart)),
            onClick = { onPlan(maxOf(today, outlook.nextStart)) },
            kind = CycleButtonKind.Quiet,
            icon = SkyIcons.Bell,
            small = true,
            block = true,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Parts

/** The board's "Today" card: the ring, what the colours mean, and what's coming next. */
@Composable
private fun TodayCard(outlook: CycleOutlook, sure: Boolean = false) {
    val locale = LocalConfiguration.current.locales[0]
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cycle_today), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM", locale)), style = CycleType.label, color = MeyouwwTheme.crayon.textSoft)
        }
        RingWithDetails(outlook, forecast = forecast(outlook))
        if (sure) SureLine(outlook, LocalDate.now())
    }
}

/**
 * The ring, what its colours mean, and (after tapping a colour on the ring or in the key) that
 * phase's dates in a box right under it, so it shows without scrolling. Tapping the middle or
 * the same colour again goes back to today.
 */
@Composable
private fun ColumnScope.RingWithDetails(outlook: CycleOutlook, forecast: AnnotatedString? = null) {
    var picked by rememberSaveable(outlook.lastStart, outlook.cycleDays) { mutableStateOf<CyclePhase?>(null) }
    val segments = remember(outlook) { ringSegments(outlook) }
    val segment = segments.firstOrNull { it.phase == picked }
    CycleRing(
        outlook,
        Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
        selected = segment,
        onSelect = { phase -> picked = if (phase == picked) null else phase },
    )
    Legend(segments.map { it.phase }.distinct(), picked, outlook.hormonal) { phase -> picked = if (phase == picked) null else phase }
    if (segment != null) {
        PhaseDetails(outlook, segment)
    } else {
        if (forecast != null) Text(forecast, style = CycleType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
        Text(
            stringResource(R.string.cycle_ring_hint),
            style = CycleType.tiny,
            color = MeyouwwTheme.crayon.textSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One phase of the ring: its days of the cycle (from 1) and so its dates. */
internal data class RingSegment(val phase: CyclePhase, val fromDay: Int, val toDay: Int) {
    fun from(outlook: CycleOutlook): LocalDate = outlook.lastStart.plusDays((fromDay - 1).toLong())
    fun to(outlook: CycleOutlook): LocalDate = outlook.lastStart.plusDays((toDay - 1).toLong())
}

/** The ring's phases, the same days it draws (the period, the days after it, the fertile window to ovulation, the rest, and any late days). */
internal fun ringSegments(outlook: CycleOutlook): List<RingSegment> {
    val total = maxOf(outlook.thisCycle, outlook.day)
    val period = outlook.periodDays.coerceIn(1, total)
    val fertileFrom = outlook.fertileFromDay.coerceIn(period + 1, maxOf(period + 1, total))
    val ovulation = outlook.ovulationDay.coerceIn(fertileFrom, maxOf(fertileFrom, total))
    if (outlook.hormonal) {
        return listOf(RingSegment(CyclePhase.Period, 1, period), RingSegment(CyclePhase.Follicular, period + 1, outlook.thisCycle), RingSegment(CyclePhase.Late, outlook.thisCycle + 1, total))
            .filter { it.toDay >= it.fromDay && it.fromDay <= total }
    }
    return listOf(
        RingSegment(CyclePhase.Period, 1, period),
        RingSegment(CyclePhase.Follicular, period + 1, fertileFrom - 1),
        RingSegment(CyclePhase.Fertile, fertileFrom, ovulation),
        RingSegment(CyclePhase.Luteal, ovulation + 1, outlook.thisCycle),
        RingSegment(CyclePhase.Late, outlook.thisCycle + 1, total),
    ).filter { it.toDay >= it.fromDay && it.fromDay <= total }
}

/** The tapped phase: its name and dates, how far off it is, and what it tends to mean. */
@Composable
private fun PhaseDetails(outlook: CycleOutlook, segment: RingSegment) {
    val today = LocalDate.now()
    val from = segment.from(outlook)
    val to = segment.to(outlook)
    val days = ChronoUnit.DAYS.between(today, from).toInt()
    val whenText = when {
        !today.isBefore(from) && !today.isAfter(to) -> stringResource(R.string.cycle_phase_now)
        today.isAfter(to) -> stringResource(R.string.cycle_phase_done)
        days == 1 -> stringResource(R.string.cycle_phase_starts_tomorrow)
        else -> pluralStringResource(R.plurals.cycle_phase_starts_in, days, days)
    }
    val tip = when (segment.phase) {
        CyclePhase.Period -> stringResource(R.string.cycle_tip_period)
        CyclePhase.Follicular -> stringResource(R.string.cycle_tip_follicular)
        CyclePhase.Fertile -> stringResource(R.string.cycle_tip_fertile, shortDate(outlook.ovulation))
        CyclePhase.Luteal -> stringResource(R.string.cycle_tip_luteal)
        CyclePhase.Late -> stringResource(R.string.cycle_tip_late)
    }
    val color = phaseColor(segment.phase)
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(Modifier.padding(top = 4.dp).size(14.dp).background(color, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.cycle_phase_title, phaseName(segment.phase, outlook.hormonal)), style = CycleType.item)
            Text(
                (if (from == to) shortDate(from) else dateRange(from, to)) + " · " + whenText,
                style = CycleType.body.copy(fontWeight = FontWeight.Bold),
            )
            Text(tip, style = CycleType.sub, color = MeyouwwTheme.crayon.textSoft)
        }
    }
}

internal fun phaseColor(phase: CyclePhase): Color = when (phase) {
    CyclePhase.Period -> CycleColors.period
    CyclePhase.Follicular -> CycleColors.follicular
    CyclePhase.Fertile -> CycleColors.fertile
    CyclePhase.Luteal -> CycleColors.luteal
    CyclePhase.Late -> CycleColors.periodSoft
}

/** "Your fertile window starts tomorrow." and the like, with the when in bold. */
@Composable
private fun forecast(outlook: CycleOutlook): AnnotatedString {
    val today = LocalDate.now()
    val target: LocalDate? = when (outlook.phase) {
        CyclePhase.Follicular -> if (outlook.hormonal) outlook.nextStart else outlook.fertileFrom
        CyclePhase.Fertile -> outlook.ovulation
        CyclePhase.Luteal -> outlook.nextStart
        else -> null
    }
    val days = target?.let { ChronoUnit.DAYS.between(today, it).toInt() } ?: 0
    val soon = when {
        days <= 0 -> stringResource(R.string.cycle_when_today)
        days == 1 -> stringResource(R.string.cycle_when_tomorrow)
        else -> pluralStringResource(R.plurals.cycle_when_in_days, days, days)
    }
    val (template, bold) = when (outlook.phase) {
        CyclePhase.Period -> stringResource(R.string.cycle_fc_period) to pluralStringResource(R.plurals.cycle_fc_period_day, outlook.day, outlook.day)
        CyclePhase.Follicular -> stringResource(if (outlook.hormonal) R.string.cycle_fc_next else R.string.cycle_fc_fertile) to soon
        CyclePhase.Fertile -> stringResource(R.string.cycle_fc_ovulation) to soon
        CyclePhase.Luteal -> stringResource(R.string.cycle_fc_next) to soon
        CyclePhase.Late -> stringResource(R.string.cycle_fc_late) to pluralStringResource(R.plurals.cycle_late_by, outlook.lateBy, outlook.lateBy)
    }
    // The sentences hold {when} where the bold part goes.
    val at = template.indexOf("{when}")
    return buildAnnotatedString {
        if (at < 0) {
            append(template)
        } else {
            append(template.substring(0, at))
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(bold) }
            append(template.substring(at + "{when}".length))
        }
    }
}

/** What the ring's colours mean; each one is also a button that shows that phase's dates. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(phases: List<CyclePhase>, picked: CyclePhase?, hormonal: Boolean, onPick: (CyclePhase) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth(),
    ) {
        phases.forEach { phase ->
            val on = phase == picked
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) phaseColor(phase).copy(alpha = 0.3f) else Color.Transparent)
                    .selectable(selected = on, role = Role.Button) { onPick(phase) }
                    .padding(horizontal = 8.dp),
            ) {
                Box(Modifier.size(12.dp).background(phaseColor(phase), CircleShape))
                Text(phaseName(phase, hormonal), style = CycleType.tiny.copy(fontWeight = FontWeight.ExtraBold), color = if (on) MaterialTheme.colorScheme.onSurface else crayon.textSoft)
            }
        }
    }
}

/**
 * The board's ring (224 dp): the cycle's days in phase colours on a 26 dp band, a ring on the
 * likely ovulation, a knob on today, and a raised disc in the middle with the day and phase.
 * Tap a colour to pick that phase (the others dim and the middle shows its dates); tap the
 * middle to go back to today.
 */
@Composable
internal fun CycleRing(
    outlook: CycleOutlook,
    modifier: Modifier = Modifier,
    selected: RingSegment? = null,
    onSelect: ((CyclePhase?) -> Unit)? = null,
) {
    val crayon = MeyouwwTheme.crayon
    val track = crayon.line
    val knob = crayon.red
    val total = maxOf(outlook.thisCycle, outlook.day)
    val phase = phaseName(outlook.phase, outlook.hormonal)
    val description = stringResource(R.string.cycle_ring_desc, outlook.day, outlook.thisCycle, phase)
    val card = MaterialTheme.colorScheme.surface
    val segments = remember(outlook) { ringSegments(outlook) }
    val tap = if (onSelect == null) {
        Modifier
    } else {
        Modifier.pointerInput(outlook) {
            detectTapGestures { point ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val d = point - c
                val distance = d.getDistance()
                val unit = size.width / 224f
                when {
                    // The middle: back to today.
                    distance < 70f * unit -> onSelect(null)
                    distance <= 112f * unit -> {
                        val angle = (Math.toDegrees(kotlin.math.atan2(d.y, d.x).toDouble()) + 90.0 + 360.0) % 360.0
                        val day = (angle / (360.0 / total)).toInt() + 1
                        segments.firstOrNull { day in it.fromDay..it.toDay }?.let { onSelect(it.phase) }
                    }
                }
            }
        }
    }
    Box(modifier.size(224.dp).semantics { contentDescription = description }.then(tap), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / 224f
            val stroke = 24f * unit
            val r = 90f * unit
            val c = Offset(size.width / 2, size.height / 2)
            val topLeft = Offset(c.x - r, c.y - r)
            val arcSize = Size(r * 2, r * 2)
            val perDay = 360f / total
            val gap = 0.14f * perDay
            fun arc(fromDay: Int, toDay: Int, color: Color, width: Float) {
                if (toDay < fromDay) return
                val start = -90f + (fromDay - 1) * perDay
                val sweep = (toDay - fromDay + 1) * perDay - gap
                drawArc(color, start, sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(width, cap = StrokeCap.Butt))
            }
            drawCircle(track, r, c, style = Stroke(stroke))
            segments.forEach { seg ->
                val on = selected == null || seg.phase == selected.phase
                val color = phaseColor(seg.phase)
                // The picked phase stands out a little thicker; the others fade back.
                arc(seg.fromDay, seg.toDay, if (on) color else color.copy(alpha = 0.3f), if (selected != null && on) stroke + 8f * unit else stroke)
            }
            val period = outlook.periodDays.coerceAtMost(total)
            val fertileFrom = outlook.fertileFromDay.coerceIn(period + 1, maxOf(period + 1, total))
            val ovulation = outlook.ovulationDay.coerceIn(fertileFrom, maxOf(fertileFrom, total))
            fun at(day: Int): Offset {
                val a = Math.toRadians((-90f + (day - 0.5f) * perDay).toDouble())
                return Offset(c.x + r * Math.cos(a).toFloat(), c.y + r * Math.sin(a).toFloat())
            }
            if (!outlook.hormonal) {
                drawCircle(Color.White, 6f * unit, at(ovulation))
                drawCircle(CycleColors.ovulation, 6f * unit, at(ovulation), style = Stroke(3f * unit))
            }
            val todayAt = at(outlook.day.coerceIn(1, total))
            drawCircle(Color(0x40965023), 16f * unit, todayAt + Offset(0f, 3f * unit))
            drawCircle(Color.White, 16f * unit, todayAt)
            drawCircle(knob, 7f * unit, todayAt)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            modifier = Modifier
                .size(148.dp)
                .then(
                    if (crayon.living) {
                        Modifier.skySurface(card, crayon.pressShadowFor(card), Color.Transparent, crayon.sunX, cornerRadius = 74.dp, depth = 4.dp, lift = 0.dp, blur = 0.dp)
                    } else {
                        Modifier.background(card, CircleShape)
                    },
                )
                .clearAndSetSemantics { },
        ) {
            if (selected != null) {
                // The picked phase: its name and dates in the middle.
                SkyPill(phaseName(selected.phase, outlook.hormonal), tone = phaseTone(selected.phase))
                val from = selected.from(outlook)
                val to = selected.to(outlook)
                Text(
                    if (from == to) shortDate(from) else dateRange(from, to),
                    style = CycleType.item,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                val length = selected.toDay - selected.fromDay + 1
                Text(pluralStringResource(R.plurals.cycle_phase_days, length, length), style = CycleType.tiny, color = crayon.textSoft)
            } else {
                Text(stringResource(R.string.cycle_day), style = CycleType.label, color = crayon.textSoft)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(outlook.day.toString(), style = CycleType.huge)
                    Text(stringResource(R.string.cycle_of, outlook.thisCycle), style = CycleType.label.copy(fontSize = 14.sp), color = crayon.textSoft, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                }
                SkyPill(phase, tone = phaseTone(outlook.phase))
            }
        }
    }
}

/** The pink card: the next period's dates, how soon, and (hers) where the numbers come from. */
@Composable
private fun NextPeriodCard(outlook: CycleOutlook, title: String, learnedPill: Boolean) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Pink.fill(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCoin(CycleIcons.Drop, face = Color.White, edge = CycleColors.periodSoft, tint = CycleColors.periodInk)
            Column(Modifier.weight(1f)) {
                Text(title, style = CycleType.label, color = CycleColors.onToneSoft)
                Text(dateRange(outlook.nextStart, outlook.nextEnd), style = CycleType.big, color = CycleColors.onTone)
                val soon = when {
                    outlook.lateBy > 0 -> pluralStringResource(R.plurals.cycle_late_by, outlook.lateBy, outlook.lateBy)
                    outlook.daysUntil <= 0 -> stringResource(R.string.cycle_due_today)
                    else -> pluralStringResource(R.plurals.cycle_in_days, outlook.daysUntil, outlook.daysUntil)
                }
                Text(soon + " · " + pluralStringResource(R.plurals.cycle_usually, outlook.periodDays, outlook.periodDays), style = CycleType.body, color = CycleColors.onTone)
                if (outlook.lateBy == 0) Text(pluralStringResource(R.plurals.cycle_give_or_take, outlook.spread, outlook.spread), style = CycleType.tiny, color = CycleColors.onToneSoft)
            }
        }
        if (learnedPill) {
            SkyPill(
                if (outlook.learned) pluralStringResource(R.plurals.cycle_learned, outlook.recentCycles.size, outlook.recentCycles.size) else stringResource(R.string.cycle_learning),
                tone = null,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** A 38 dp coin with an icon: the board's small avatar coin used as an icon holder. */
@Composable
internal fun IconCoin(icon: ImageVector, face: Color, edge: Color, tint: Color) {
    val crayon = MeyouwwTheme.crayon
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(bottom = 4.dp)
            .size(38.dp)
            .then(
                if (crayon.living) {
                    Modifier.skySurface(face, edge, crayon.shadow, crayon.sunX, cornerRadius = 19.dp, depth = 4.dp, lift = 10.dp, blur = 14.dp)
                } else {
                    Modifier.background(face, CircleShape)
                },
            ),
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

/** Her rhythm: how far apart, how long, the likely ovulation, and her recent cycles as bars. */
@Composable
private fun RhythmCard(outlook: CycleOutlook, info: CycleInfo) {
    val crayon = MeyouwwTheme.crayon
    val field = if (crayon.living) Color.White.copy(alpha = if (crayon.isDark) 0.06f else 1f) else crayon.line.copy(alpha = 0.55f)
    CrayonCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cycle_rhythm), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            if (outlook.learned) SkyPill(stringResource(R.string.cycle_personal), tone = SkyTone.Mint)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 2.dp).height(IntrinsicSize.Max)) {
            listOfNotNull(
                outlook.cycleDays.toString() to stringResource(R.string.cycle_days_apart),
                outlook.periodDays.toString() to stringResource(R.string.cycle_days_long),
                (shortDate(outlook.ovulation) to stringResource(R.string.cycle_ovulation)).takeIf { !outlook.hormonal },
            ).forEach { (big, small) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(field, RoundedCornerShape(18.dp))
                        .then(
                            if (crayon.living) {
                                Modifier.background(
                                    Brush.verticalGradient(0f to CycleColors.ink.copy(alpha = 0.10f), 0.22f to Color.Transparent),
                                    RoundedCornerShape(18.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                ) {
                    Text(big, style = CycleType.stat, maxLines = 1)
                    Text(small, style = CycleType.tiny, color = crayon.textSoft, textAlign = TextAlign.Center)
                }
            }
        }
        val cycles = remember(info) { recentCycleBars(info) }.takeLast(3)
        if (cycles.isNotEmpty()) {
            val max = cycles.maxOf { it.second }.coerceAtLeast(1)
            val locale = LocalConfiguration.current.locales[0]
            val month = DateTimeFormatter.ofPattern("MMM", locale)
            val description = stringResource(R.string.cycle_recent, cycles.joinToString(", ") { it.second.toString() })
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 6.dp, end = 6.dp)
                    .height(64.dp)
                    .semantics { contentDescription = description },
            ) {
                cycles.forEachIndexed { i, (start, length) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).clearAndSetSemantics { }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((48f * length / max).dp)
                                .background(
                                    if (i == cycles.lastIndex) CycleColors.period else CycleColors.periodSoft,
                                    RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                ),
                        )
                        Text(start.format(month) + " · " + length, style = CycleType.tiny, color = crayon.textSoft, maxLines = 1)
                    }
                }
            }
        }
        Text(stringResource(R.string.cycle_rhythm_note), style = CycleType.small, color = crayon.textSoft)
    }
}

/** Each of her recent whole cycles: the day it started and how long it was. */
private fun recentCycleBars(info: CycleInfo): List<Pair<LocalDate, Int>> {
    val starts = CycleMath.periods(info.dates).map { it.start }.sorted()
    return starts.zipWithNext { a, b -> a to ChronoUnit.DAYS.between(a, b).toInt() }
        .filter { it.second in CycleMath.MIN_CYCLE..CycleMath.MAX_CYCLE }
}

/** The phase she's in, on its colour, with a line about it. */
@Composable
private fun PhaseCard(outlook: CycleOutlook) {
    val tip = when (outlook.phase) {
        CyclePhase.Period -> stringResource(R.string.cycle_tip_period)
        CyclePhase.Follicular -> stringResource(R.string.cycle_tip_follicular)
        CyclePhase.Fertile -> stringResource(R.string.cycle_tip_fertile, shortDate(outlook.ovulation))
        CyclePhase.Luteal -> stringResource(R.string.cycle_tip_luteal)
        CyclePhase.Late -> stringResource(R.string.cycle_tip_late)
    }
    val tone = phaseTone(outlook.phase)
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = tone.fill(), level = CardLevel.Flat, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCoin(phaseIcon(outlook.phase), face = tone.fill(), edge = MeyouwwTheme.crayon.pressShadowFor(tone.fill()), tint = CycleColors.onTone)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cycle_phase_title, phaseName(outlook.phase)), style = CycleType.item, color = CycleColors.onTone)
                Text(tip, style = CycleType.body, color = CycleColors.onTone)
            }
        }
    }
}

private fun phaseIcon(phase: CyclePhase): ImageVector = when (phase) {
    CyclePhase.Period, CyclePhase.Late -> CycleIcons.Drop
    CyclePhase.Follicular -> SkyIcons.Sun
    CyclePhase.Fertile -> SkyIcons.Heart
    CyclePhase.Luteal -> SkyIcons.Moon
}

@Composable
internal fun phaseName(phase: CyclePhase, hormonal: Boolean = false): String = stringResource(
    if (hormonal && phase == CyclePhase.Follicular) R.string.cycle_phase_between else when (phase) {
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

/** "13 – 17 Dec" within a month, "29 Dec – 2 Jan" across two, as the boards write them. */
@Composable
internal fun dateRange(from: LocalDate, to: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val first = if (from.month == to.month && from.year == to.year) from.dayOfMonth.toString() else from.format(DateTimeFormatter.ofPattern("d MMM", locale))
    return first + " – " + to.format(DateTimeFormatter.ofPattern("d MMM", locale))
}

@Composable
internal fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0]))

@Composable
internal fun longDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(LocalConfiguration.current.locales[0]))

