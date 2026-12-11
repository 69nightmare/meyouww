package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.kasukabeBackdrop
import com.meyouww.core.designsystem.theme.MeyouwwLook
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.designsystem.theme.SkyPhase
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleMark
import com.meyouww.core.model.CycleMath
import com.meyouww.core.model.Friend
import com.meyouww.core.model.PersonCard
import com.meyouww.core.model.RelationshipLevel
import java.time.LocalDate
import java.time.YearMonth

/** Debug-only: the period tracker in the Living Sky look with sample data, to compare with its design boards. */
private object NoActions : CycleActions {
    override fun refresh() = Unit
    override fun save(ownerId: String?, add: Collection<LocalDate>, remove: Collection<LocalDate>) = Unit
    override fun share(partnerId: String?, allowEdit: Boolean) = Unit
}

private val kabir = Friend("kabir", "kabir", "Kabir", level = RelationshipLevel.Partner.wire, label = "Boyfriend")
private val riya = Friend("riya", "riya.sun", "Riya", level = RelationshipLevel.Partner.wire, label = "Girlfriend")

/** Her last four periods (five days each): today is day [day]; the cycles before were [gaps] days. */
private fun sampleInfo(day: Int, cycle: Int, gaps: List<Int>, sharedWith: PersonCard?, byKabir: Boolean): CycleInfo {
    val today = LocalDate.now()
    val last = today.minusDays((day - 1).toLong())
    var start = last
    val starts = mutableListOf(last)
    gaps.reversed().forEach { gap ->
        start = start.minusDays(gap.toLong())
        starts += start
    }
    val marks = starts.flatMap { s -> (0 until 5).map { s.plusDays(it.toLong()) } }.sorted().map { d ->
        val his = byKabir && d == last.plusDays(1)
        CycleMark(d.toString(), byOwner = !his, markedBy = if (his) kabir.card else null)
    }
    return CycleInfo(status = "ok", mine = true, setUp = true, cycleDays = cycle, periodDays = 5, days = marks, sharedWith = sharedWith)
}

@Preview(name = "Living Sky · my cycle · dawn", widthDp = 390, heightDp = 1290, apiLevel = 37)
@Composable
fun SkyCycleDawnPreview() = CycleSample(SkyPhase.Dawn) {
    val info = sampleInfo(day = 9, cycle = 29, gaps = listOf(28, 30, 29), sharedWith = kabir.card, byKabir = true)
    val section = CycleSection.Mine(info, kabir)
    SpaceScaffold(
        stringResource(R.string.space_sub_mine),
        switcher = { SpaceSwitcher(listOf(stringResource(R.string.space_doodles), stringResource(R.string.space_my_cycle)), 1) {} },
        trailing = { SettingsButton {} },
    ) { MyCycle(section, CycleUiState(listOf(section)), NoActions) }
}

@Preview(name = "Living Sky · cycle setup · day", widthDp = 390, heightDp = 1100, apiLevel = 37)
@Composable
fun SkyCycleSetupPreview() = CycleSample(SkyPhase.Day) {
    CycleSetup(editing = false, cycleDays = 28, periodDays = 5, partner = kabir, busy = false, onBack = {}, onDone = { _, _, _, _, _ -> })
}

@Preview(name = "Living Sky · mark days · dawn", widthDp = 390, heightDp = 844, apiLevel = 37)
@Composable
fun SkyCycleMarkPreview() = CycleSample(SkyPhase.Dawn) {
    val info = sampleInfo(day = 8, cycle = 29, gaps = listOf(28, 30, 29), sharedWith = kabir.card, byKabir = true)
    val today = LocalDate.now()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(top = 84.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(Color(0xFFF3E1DA), RoundedCornerShape(3.dp)))
            MarkSheetContent(
                info = info,
                outlook = CycleMath.outlook(info.dates, info.cycleDays, info.periodDays, today),
                herName = null,
                busy = false,
                today = today,
                pickedSet = info.dates,
                month = YearMonth.from(today),
                onMonth = {},
                onPicked = {},
                onDismiss = {},
                onSave = {},
                canSave = false,
            )
        }
    }
}

@Preview(name = "Living Sky · her cycle · dusk", widthDp = 390, heightDp = 1170, apiLevel = 37)
@Composable
fun SkyCyclePartnerPreview() = CycleSample(SkyPhase.Dusk) {
    val info = sampleInfo(day = 24, cycle = 28, gaps = listOf(28, 28, 29), sharedWith = null, byKabir = false).copy(mine = false, owner = riya.card)
    val section = CycleSection.Hers(riya, info)
    SpaceScaffold(
        stringResource(R.string.space_sub_hers, "Riya"),
        switcher = { SpaceSwitcher(listOf(stringResource(R.string.space_doodles), stringResource(R.string.space_hers, "Riya")), 1) {} },
        trailing = null,
    ) { HerCycle(section, CycleUiState(listOf(section)), NoActions, {}, {}) }
}

@Composable
private fun CycleSample(phase: SkyPhase, content: @Composable () -> Unit) {
    MeyouwwTheme(look = MeyouwwLook.Sky, skyPhase = phase) {
        Surface(Modifier.fillMaxSize().kasukabeBackdrop(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { content() }
    }
}
