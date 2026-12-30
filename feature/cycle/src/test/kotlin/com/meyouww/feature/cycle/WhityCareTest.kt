package com.meyouww.feature.cycle

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.model.CycleMath
import org.junit.Test
import java.time.LocalDate

class WhityCareTest {
    private val start: LocalDate = LocalDate.of(2026, 12, 1)
    private fun outlook(today: LocalDate, days: Int) = CycleMath.outlook((0L until days).map { start.plusDays(it) }, 28, 5, today)

    @Test
    fun `she comes only on period days`() {
        assertThat(WhityCare.due(outlook(start, 1))).isTrue()
        assertThat(WhityCare.due(outlook(start.plusDays(4), 3))).isTrue()
        assertThat(WhityCare.due(outlook(start.plusDays(12), 5))).isFalse()
        // Late, pregnant or nothing marked: not her moment.
        assertThat(WhityCare.due(outlook(start.plusDays(33), 5))).isFalse()
        assertThat(WhityCare.due(null)).isFalse()
    }

    @Test
    fun `the days for the other screens end with the period`() {
        val until = start.plusDays(4)
        assertThat(WhityCare.within(start, until, start)).isTrue()
        assertThat(WhityCare.within(start, until, until)).isTrue()
        assertThat(WhityCare.within(start, until, until.plusDays(1))).isFalse()
        assertThat(WhityCare.within(start, until, start.minusDays(1))).isFalse()
        assertThat(WhityCare.within(null, null, start)).isFalse()
    }

    @Test
    fun `she doesn't say the same thing twice in a row`() {
        for (size in listOf(3, 13)) for (d in 0L..20L) {
            val today = start.plusDays(d)
            val said = List(size) { WhityCare.line(size, today, it) }
            assertThat(said.toSet()).hasSize(size)
            assertThat(said.all { it in 0 until size }).isTrue()
        }
        assertThat(WhityCare.opening(1)).isNotEqualTo(WhityCare.opening(2))
        assertThat(WhityCare.opening(3)).isEqualTo(WhityCare.opening(7))
    }
}
