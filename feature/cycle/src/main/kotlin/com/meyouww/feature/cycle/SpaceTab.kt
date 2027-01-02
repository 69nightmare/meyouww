package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meyouww.core.designsystem.component.CrayonChip
import com.meyouww.core.designsystem.component.CrayonScreen
import com.meyouww.core.designsystem.component.MAX_CONTENT_WIDTH
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkySegmented
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.component.contentWidth
import com.meyouww.core.designsystem.component.skyHalo
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleMath
import java.time.LocalDate

/**
 * The Space tab (it was Create): your doodles and, for women, the period tracker; for a boyfriend,
 * his girlfriend's when she shares it. A switch at the top moves between them. [doodles] draws
 * the doodles section with the switch it is given (null when there's nothing to switch to).
 */
@Composable
fun SpaceTab(
    doodles: @Composable (switcher: (@Composable () -> Unit)?, subtitle: String?) -> Unit,
    onDoodleFor: (friendId: String) -> Unit,
    onPlan: (LocalDate) -> Unit,
    viewModel: CycleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    com.meyouww.core.designsystem.theme.OnReconnect { viewModel.refresh() }
    LaunchedEffect(state.sections.size) { viewModel.refresh() }
    val sections = state.sections
    var selected by rememberSaveable { mutableStateOf("doodles") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    if (sections.isEmpty()) {
        doodles(null, null)
        return
    }
    val keys = listOf("doodles") + sections.map { it.key }
    val labels = listOf(stringResource(R.string.space_doodles)) + sections.map { section ->
        when (section) {
            is CycleSection.Mine -> stringResource(R.string.space_my_cycle)
            is CycleSection.Hers -> stringResource(R.string.space_hers, section.friend.card.name)
        }
    }
    val index = keys.indexOf(selected).takeIf { it >= 0 } ?: 0
    val switcher: @Composable () -> Unit = { SpaceSwitcher(labels, index) { selected = keys[it] } }
    val section = sections.getOrNull(index - 1)
    if (section == null) {
        // The line under "Space" names what the switch holds, as on the boards.
        val mine = sections.any { it is CycleSection.Mine }
        val hers = sections.filterIsInstance<CycleSection.Hers>().firstOrNull()
        val subtitle = when {
            mine -> stringResource(R.string.space_sub_mine)
            hers != null -> stringResource(R.string.space_sub_hers, hers.friend.card.name)
            else -> null
        }
        doodles(switcher, subtitle)
        return
    }
    // Her first visit (or "Change my numbers", or the newer questions once): the setup, on a page of its own.
    if (section is CycleSection.Mine && section.info != null && (!section.info.setUp || editing || state.askSetupAgain)) {
        val info = section.info
        val again = info.setUp && state.askSetupAgain && !editing
        CycleSetup(
            editing = info.setUp && !again,
            cycleDays = info.cycleDays,
            periodDays = info.periodDays,
            partner = section.partner.takeIf { !info.setUp || (again && info.sharedWith == null) },
            busy = state.busy,
            onBack = { if (info.setUp && !again) editing = false else selected = "doodles" },
            onDone = { cycle, period, start, end, share ->
                viewModel.setup(cycle, period, start, end, if (share) section.partner?.id else null)
                editing = false
            },
            again = again,
            lastPeriod = if (again) CycleMath.periods(info.dates).lastOrNull() else null,
        )
        return
    }
    val subtitle = when (section) {
        is CycleSection.Mine -> stringResource(R.string.space_sub_mine)
        is CycleSection.Hers -> stringResource(R.string.space_sub_hers, section.friend.card.name)
    }
    val trailing: (@Composable () -> Unit)? = if (section is CycleSection.Mine && section.info?.setUp == true) {
        { SettingsButton { settings = true } }
    } else {
        null
    }
    // Two columns only where there is enough to fill them.
    val full = section is CycleSection.Mine && section.info?.setUp == true && section.info.days.isNotEmpty() && state.diary?.pregnantSince == null
    val context = LocalContext.current
    val lockTitle = stringResource(R.string.lock_title)
    if (section is CycleSection.Mine && CycleLock.shut(context)) {
        SpaceScaffold(subtitle, switcher, null) { Locked { } }
        return
    }
    SpaceScaffold(subtitle, switcher, trailing, wide = full) {
        if (section is CycleSection.Mine) Locked { }
        when (section) {
            is CycleSection.Mine -> MyCycle(section, state, viewModel, onNudge = viewModel::setNudge)
            is CycleSection.Hers -> HerCycle(section, state, viewModel, onDoodleFor, onPlan)
        }
    }
    if (settings) {
        CycleSettingsSheet(
            remindOn = state.remindOn,
            onRemind = viewModel::setReminder,
            nudges = state.nudges.takeIf { state.diary != null },
            onNudge = viewModel::setNudge,
            care = state.care,
            onCare = viewModel::setCare,
            locked = state.locked,
            onLock = { on -> if (on) viewModel.setLocked(true) else CycleLock.ask(context, lockTitle) { viewModel.setLocked(false) } },
            quiet = state.quiet,
            onQuiet = viewModel::setQuiet,
            onExport = (section as? CycleSection.Mine)?.info?.let { info -> { runCatching { CycleExport.share(context, info, state.diary) }; Unit } },
            goal = state.diary?.goal,
            lastStart = (section as? CycleSection.Mine)?.info?.let { CycleMath.periods(it.dates).lastOrNull()?.start },
            busy = state.busy,
            onGoal = viewModel::goal,
            onDismiss = { settings = false },
            onChange = {
                settings = false
                editing = true
            },
            onForget = {
                settings = false
                forgetting = true
            },
        )
    }
    if (forgetting) {
        val danger = MeyouwwTheme.crayon.onError
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.cycle_forget_title)) },
            text = { Text(stringResource(R.string.cycle_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    forgetting = false
                    viewModel.forget()
                }) { Text(stringResource(R.string.cycle_forget_yes), color = danger) }
            },
            dismissButton = { TextButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cycle_cancel)) } },
        )
    }
}

/** The board's round settings button (sliders) in Space's top bar. */
@Composable
internal fun SettingsButton(onClick: () -> Unit) {
    val label = stringResource(R.string.cycle_settings)
    if (MeyouwwTheme.crayon.living) {
        SkyIconButton(CycleIcons.Sliders, contentDescription = label, onClick = onClick, size = SkyIconSize.Small, iconSize = 20.dp)
    } else {
        IconButton(onClick = onClick) { Icon(CycleIcons.Sliders, contentDescription = label) }
    }
}

/** Behind the settings button: change her numbers, or delete everything. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CycleSettingsSheet(
    remindOn: Boolean,
    onRemind: (Boolean) -> Unit,
    nudges: Set<CycleNudge>?,
    onNudge: (CycleNudge, Boolean) -> Unit,
    care: Boolean,
    onCare: (Boolean) -> Unit,
    locked: Boolean,
    onLock: (Boolean) -> Unit,
    quiet: Boolean,
    onQuiet: (Boolean) -> Unit,
    onExport: (() -> Unit)?,
    goal: String?,
    lastStart: LocalDate?,
    busy: Boolean,
    onGoal: (String, LocalDate?) -> Unit,
    onDismiss: () -> Unit, onChange: () -> Unit, onForget: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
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
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.cycle_settings), style = CycleType.big, modifier = Modifier.semantics { heading() })
            if (goal != null) GoalPicker(goal, lastStart, enabled = !busy, onChoose = onGoal)
            SwitchRow(
                title = stringResource(R.string.cycle_remind_setting),
                detail = stringResource(R.string.cycle_remind_setting_detail),
                checked = remindOn,
                onCheckedChange = onRemind,
            )
            nudges?.let { on -> CycleNudge.entries.forEach { n -> SwitchRow(title = stringResource(n.title), detail = stringResource(n.detail), checked = n in on, onCheckedChange = { onNudge(n, it) }) } }
            SwitchRow(title = stringResource(R.string.care_setting), detail = stringResource(R.string.care_setting_detail), checked = care, onCheckedChange = onCare)
            Text(stringResource(R.string.private_title), style = CycleType.item, modifier = Modifier.semantics { heading() })
            if (CycleLock.possible(LocalContext.current)) SwitchRow(title = stringResource(R.string.lock_setting), detail = stringResource(R.string.lock_setting_detail), checked = locked, onCheckedChange = onLock)
            SwitchRow(title = stringResource(R.string.quiet_setting), detail = stringResource(R.string.quiet_setting_detail), checked = quiet, onCheckedChange = onQuiet)
            if (onExport != null) CycleButton(stringResource(R.string.export_all), onClick = onExport, kind = CycleButtonKind.Quiet, icon = SkyIcons.Share, block = true)
            CycleButton(stringResource(R.string.cycle_change), onClick = onChange, kind = CycleButtonKind.Quiet, icon = CycleIcons.Sliders, block = true)
            CycleButton(stringResource(R.string.cycle_forget), onClick = onForget, kind = CycleButtonKind.Danger, icon = SkyIcons.Trash, block = true)
        }
    }
}

/** Doodles / My cycle / Riya's cycle: the board's segmented switch in Living Sky, chips elsewhere. */
@Composable
internal fun SpaceSwitcher(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val label = stringResource(R.string.space_sections)
    if (MeyouwwTheme.crayon.living) {
        SkySegmented(labels, selected, onSelect, Modifier.fillMaxWidth().semantics { contentDescription = label })
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup().semantics { contentDescription = label },
        ) {
            labels.forEachIndexed { i, text -> CrayonChip(text, fill = null, selected = i == selected, onClick = { onSelect(i) }) }
        }
    }
}

/**
 * A cycle section's page, as on the boards: "Space" (h1) with its line under it and the settings
 * button, the switch, then the cards 16 dp in from the edges, 14 dp apart, above the dock.
 */
@Composable
internal fun SpaceScaffold(subtitle: String, switcher: @Composable () -> Unit, trailing: (@Composable () -> Unit)?, wide: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!MeyouwwTheme.crayon.living) {
        CrayonScreen(title = stringResource(R.string.space_title), trailing = trailing) {
            switcher()
            content()
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = if (wide) contentWidth else MAX_CONTENT_WIDTH)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 112.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.space_title), style = SkyType.h1.copy(shadow = skyHalo()), color = SkyInk.onSky, modifier = Modifier.semantics { heading() })
                    Text(subtitle, style = SkyType.sm.copy(fontWeight = FontWeight.Bold, shadow = skyHalo()), color = SkyInk.onSkySoft)
                }
                trailing?.invoke()
            }
            Box(Modifier.padding(horizontal = 18.dp)) { switcher() }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
}
