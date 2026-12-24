package com.meyouww.feature.cycle

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleSign
import com.meyouww.core.model.CycleWords
import com.meyouww.core.model.CyclePhase
import java.time.LocalDate
import org.junit.Test

class CycleDiaryTest {
    private fun group(field: String) = CycleWordRes.groups.first { it.field == field }

    @Test
    fun `the page offers exactly what the diary knows`() {
        val known = mapOf(
            "flow" to CycleWords.flow, "symptoms" to CycleWords.symptoms, "feelings" to CycleWords.feelings, "discharge" to CycleWords.discharge, "sex" to CycleWords.sex,
            "ovulation" to CycleWords.ovulation, "pregnancy" to CycleWords.pregnancy, "activity" to CycleWords.activity, "life" to CycleWords.life,
        )
        assertThat(CycleWordRes.groups.associate { g -> g.field to g.words.map { it.word } }).isEqualTo(known)
        assertThat(CycleWordRes.tips.keys).containsExactlyElementsIn(CyclePhase.entries)
        assertThat(CycleWordRes.signs.keys).containsExactlyElementsIn(CycleSign.entries)
        assertThat(CycleWordRes.sizes.keys).containsExactlyElementsIn(4..40)
    }

    @Test
    fun `every row is kept where it belongs`() {
        for (g in CycleWordRes.groups) for (w in g.words) {
            val log = CycleLog("2026-12-24").with(g.field, listOf(w.word))
            assertThat(log.words(g.field)).containsExactly(w.word)
            assertThat(CycleWordRes.groups.filter { it.field != g.field }.flatMap { log.words(it.field) }).isEmpty()
        }
    }

    @Test
    fun `what can't be true together isn't`() {
        assertThat(choose(group("flow"), listOf("light"), "heavy", true)).containsExactly("heavy")
        assertThat(choose(group("symptoms"), listOf("cramps", "tired"), "fine", true)).containsExactly("fine")
        assertThat(choose(group("symptoms"), listOf("fine"), "cramps", true)).containsExactly("cramps")
        assertThat(choose(group("symptoms"), listOf("cramps", "tired"), "tired", false)).containsExactly("cramps")
        assertThat(choose(group("sex"), listOf("protected", "high_drive"), "none", true)).containsExactly("high_drive", "none")
        assertThat(choose(group("sex"), listOf("none", "low_drive"), "unprotected", true)).containsExactly("low_drive", "unprotected")
        assertThat(choose(group("sex"), listOf("none", "low_drive"), "high_drive", true)).containsExactly("none", "high_drive")
    }

    @Test
    fun `reminders wait for the right day`() {
        val d = { text: String -> LocalDate.parse(text) }
        val today = d("2026-12-24")
        assertThat(CycleNudges.next(CycleNudge.Fertile, d("2026-12-30"), null, 28, today)).isEqualTo(d("2026-12-30"))
        // Already past: the one a cycle later.
        assertThat(CycleNudges.next(CycleNudge.Fertile, d("2026-12-20"), null, 28, today)).isEqualTo(d("2027-01-17"))
        assertThat(CycleNudges.next(CycleNudge.Late, null, d("2026-12-30"), 28, today)).isEqualTo(d("2026-12-31"))
        // Late once, not every day after.
        assertThat(CycleNudges.next(CycleNudge.Late, null, d("2026-12-20"), 28, today)).isNull()
        assertThat(CycleNudges.next(CycleNudge.Pill, null, null, 0, today)).isEqualTo(today)
        assertThat(CycleNudges.next(CycleNudge.Fertile, null, null, 0, today)).isNull()
    }
}
