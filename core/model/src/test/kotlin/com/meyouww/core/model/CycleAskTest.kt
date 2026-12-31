package com.meyouww.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class CycleAskTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val log = CycleLog("2026-12-30", symptoms = listOf("cramps", "tender_breasts"), feelings = listOf("sad"), note = "secret words", weight = 61.5, temperature = 36.6, sex = listOf("protected"), pregnancy = "negative")
    private val diary = CycleDiary(logs = listOf(log, CycleLog("2026-12-10", symptoms = listOf("acne")), CycleLog("2026-12-29", symptoms = listOf("cramps", "fine"))))

    @Test
    fun `what stayed here is not told again`() {
        val talk = listOf(Said(true, "a"), Said(false, "b"), Said(true, "heavy", aside = true), Said(false, null, warning = WhityWarning("crisis"), aside = true), Said(true, "c"), Said(false, "x".repeat(2000)))
        assertThat(CycleAsk.turns(talk)).containsExactly("me" to "a", "whity" to "b", "me" to "c", "whity" to "x".repeat(1500)).inOrder()
        assertThat(CycleAsk.turns(List(20) { Said(it % 2 == 0, "$it") }).map { it.second }).containsExactly("14", "15", "16", "17", "18", "19").inOrder()
    }

    @Test
    fun `nothing is told that she didn't switch on`() {
        assertThat(CycleAsk.facts(diary, emptyList(), null, today, dates = false, felt = false)).isEmpty()
        assertThat(CycleAsk.facts(diary, emptyList(), null, today, dates = false, felt = true)).containsExactly("Felt in the last 14 days: cramps 2x, tender breasts 1x, sad 1x.")
        assertThat(CycleAsk.facts(diary, emptyList(), null, today, dates = true, felt = false).joinToString()).doesNotContain("cramps")
    }

    @Test
    fun `her note, sex, tests, weight and temperature are never told`() {
        val days = listOf(56L, 28L, 0L).flatMap { a -> (0L..4L).map { today.minusDays(a + 10 - it) } }
        val outlook = CycleMath.outlook(days, 28, 5, today, diary.logs)
        for (goal in CycleWords.goals) {
            val all = CycleAsk.facts(diary.copy(goal = goal, since = "2026-10-20"), CycleInsights.history(days, diary.logs, today), outlook, today, dates = true, felt = true)
            assertThat(all.joinToString()).doesNotContainMatch("secret|protected|61|36\\.6|negative|acne")
            // The server takes 14 lines of 200 signs.
            assertThat(all.size).isAtMost(14)
            assertThat(all.maxOf { it.length }).isAtMost(200)
        }
    }
}
