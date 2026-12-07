package com.meyouww.feature.cycle

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkySegmented
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.skyHalo
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import java.time.LocalDate

/**
 * The Space tab (it was Create): your doodles and, for women, the period tracker; for a boyfriend,
 * his girlfriend's when she shares it. A switch at the top moves between them. [doodles] draws
 * the doodles section with the switch it is given (null when there's nothing to switch to).
 */
@Composable
fun SpaceTab(
    doodles: @Composable (switcher: (@Composable () -> Unit)?) -> Unit,
    onDoodleFor: (friendId: String) -> Unit,
    onPlan: (LocalDate) -> Unit,
    viewModel: CycleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(state.sections.size) { viewModel.refresh() }
    val sections = state.sections
    var selected by rememberSaveable { mutableStateOf("doodles") }
    if (sections.isEmpty()) {
        doodles(null)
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
        doodles(switcher)
        return
    }
    val subtitle = when (section) {
        is CycleSection.Mine -> stringResource(R.string.space_sub_mine)
        is CycleSection.Hers -> stringResource(R.string.space_sub_hers, section.friend.card.name)
    }
    SpaceScaffold(subtitle, switcher) {
        when (section) {
            is CycleSection.Mine -> MyCycle(section, state, viewModel)
            is CycleSection.Hers -> HerCycle(section, state, viewModel, onDoodleFor, onPlan)
        }
    }
}

/** Doodles / My cycle / Riya's cycle: the board's segmented switch in Living Sky, chips elsewhere. */
@Composable
private fun SpaceSwitcher(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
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

/** A cycle section's page: Space's title (as the doodles section has it), the switch, then the content. */
@Composable
private fun SpaceScaffold(subtitle: String, switcher: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!MeyouwwTheme.crayon.living) {
        CrayonScreen(title = stringResource(R.string.space_title)) {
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
                .widthIn(max = MAX_CONTENT_WIDTH)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.space_title), style = SkyType.h1.copy(shadow = skyHalo()), color = SkyInk.onSky, modifier = Modifier.semantics { heading() })
                Text(subtitle, style = SkyType.sm.copy(fontWeight = FontWeight.Bold, shadow = skyHalo()), color = SkyInk.onSkySoft)
            }
            Box(Modifier.padding(horizontal = 18.dp)) { switcher() }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
}
