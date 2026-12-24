package com.meyouww.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.isKusurimas
import com.meyouww.core.designsystem.component.isSnowSeason
import com.meyouww.core.designsystem.component.popUp
import com.meyouww.core.designsystem.component.snowAt
import java.time.LocalDate
import org.junit.Test

class KusurimasTest {
    @Test
    fun `the greeting is for Christmas Day only`() {
        val days = generateSequence(LocalDate.of(2026, 12, 1)) { it.plusDays(1) }.take(400).filter(::isKusurimas).toList()
        assertThat(days).containsExactly(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 12, 25))
    }

    @Test
    fun `it snows from Christmas Eve to New Year's Day`() {
        val days = generateSequence(LocalDate.of(2026, 7, 1)) { it.plusDays(1) }.take(365).filter(::isSnowSeason).toList()
        assertThat(days).hasSize(9)
        assertThat(days.first()).isEqualTo(LocalDate.of(2026, 12, 24))
        assertThat(days.last()).isEqualTo(LocalDate.of(2027, 1, 1))
    }

    @Test
    fun `Whity has settled long before the three seconds are over`() {
        assertThat(popUp(0f)).isEqualTo(0f)
        assertThat((0..30).maxOf { popUp(it / 20f) }).isGreaterThan(1.05f)
        for (i in 24..60) assertThat(popUp(i / 20f)).isWithin(0.01f).of(1f)
    }

    @Test
    fun `snow falls all over the screen`() {
        for (flake in 0 until 78) {
            val a = snowAt(flake, 1f)
            val b = snowAt(flake, 1.05f)
            assertThat(a.y).isIn(com.google.common.collect.Range.closedOpen(0f, 1f))
            if (b.y > a.y) assertThat(b.y - a.y).isLessThan(0.02f)
        }
        val at = (0 until 78).map { snowAt(it, 2f) }
        for (q in 0 until 4) assertThat(at.count { it.x in q / 4f..(q + 1) / 4f }).isAtLeast(12)
    }
}
