package com.meyouww.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class CycleMathTest {

    private fun d(text: String) = LocalDate.parse(text)

    private fun period(start: String, length: Int) = (0 until length).map { d(start).plusDays(it.toLong()) }

    @Test
    fun `nothing marked, nothing to say`() {
        assertThat(CycleMath.outlook(emptyList(), 28, 5, d("2026-12-08"))).isNull()
    }

    @Test
    fun `one period uses what she said at setup`() {
        val o = CycleMath.outlook(period("2026-11-30", 5), 28, 5, d("2026-12-08"))!!
        assertThat(o.learned).isFalse()
        assertThat(o.cycleDays).isEqualTo(28)
        assertThat(o.day).isEqualTo(9)
        assertThat(o.nextStart).isEqualTo(d("2026-12-28"))
        assertThat(o.nextEnd).isEqualTo(d("2027-01-01"))
        assertThat(o.daysUntil).isEqualTo(20)
        assertThat(o.lateBy).isEqualTo(0)
        // Ovulation 14 days before the next period; fertile the 5 days before and the day itself.
        assertThat(o.ovulation).isEqualTo(d("2026-12-14"))
        assertThat(o.fertileFrom).isEqualTo(d("2026-12-09"))
        assertThat(o.phase).isEqualTo(CyclePhase.Follicular)
    }

    @Test
    fun `after three whole cycles it learns her own rhythm`() {
        val days = period("2026-08-05", 5) + period("2026-09-02", 5) + period("2026-10-02", 6) + period("2026-10-31", 5)
        // Gaps: 28, 30, 29. Lengths of the whole periods: 5, 5, 6.
        val o = CycleMath.outlook(days, 35, 3, d("2026-11-10"))!!
        assertThat(o.learned).isTrue()
        assertThat(o.recentCycles).containsExactly(28, 30, 29).inOrder()
        assertThat(o.cycleDays).isEqualTo(29)
        assertThat(o.periodDays).isEqualTo(5)
        assertThat(o.nextStart).isEqualTo(d("2026-11-29"))
    }

    @Test
    fun `two cycles are not enough yet`() {
        val days = period("2026-09-02", 5) + period("2026-10-02", 5) + period("2026-10-31", 5)
        val o = CycleMath.outlook(days, 27, 4, d("2026-11-05"))!!
        assertThat(o.learned).isFalse()
        assertThat(o.cycleDays).isEqualTo(27)
    }

    @Test
    fun `past the expected day with nothing marked is late`() {
        val o = CycleMath.outlook(period("2026-11-01", 5), 28, 5, d("2026-12-02"))!!
        assertThat(o.nextStart).isEqualTo(d("2026-11-29"))
        assertThat(o.lateBy).isEqualTo(3)
        assertThat(o.phase).isEqualTo(CyclePhase.Late)
    }

    @Test
    fun `a period being marked today is the period`() {
        val o = CycleMath.outlook(period("2026-12-07", 2), 28, 5, d("2026-12-08"))!!
        assertThat(o.phase).isEqualTo(CyclePhase.Period)
        assertThat(o.day).isEqualTo(2)
    }

    @Test
    fun `a forgotten day inside a period doesn't split it`() {
        val runs = CycleMath.periods(listOf(d("2026-12-01"), d("2026-12-02"), d("2026-12-04"), d("2026-12-20")))
        assertThat(runs).hasSize(2)
        assertThat(runs[0].start).isEqualTo(d("2026-12-01"))
        assertThat(runs[0].endInclusive).isEqualTo(d("2026-12-04"))
    }

    @Test
    fun `odd gaps don't count as cycles`() {
        // A 70-day gap (a missed month of marking) is left out of the average.
        val days = period("2026-01-01", 5) + period("2026-03-12", 5) + period("2026-04-09", 5)
        val o = CycleMath.outlook(days, 28, 5, d("2026-04-20"))!!
        assertThat(o.recentCycles).containsExactly(28)
    }

    @Test
    fun `phases through the cycle`() {
        val o = CycleMath.outlook(period("2026-11-30", 5), 29, 5, d("2026-12-01"))!!
        assertThat(o.phaseOn(d("2026-11-29"))).isNull()
        assertThat(o.phaseOn(d("2026-12-04"))).isEqualTo(CyclePhase.Period)
        assertThat(o.phaseOn(d("2026-12-06"))).isEqualTo(CyclePhase.Follicular)
        assertThat(o.phaseOn(d("2026-12-12"))).isEqualTo(CyclePhase.Fertile)
        assertThat(o.phaseOn(d("2026-12-20"))).isEqualTo(CyclePhase.Luteal)
        assertThat(o.phaseOn(d("2026-12-30"))).isEqualTo(CyclePhase.Late)
        assertThat(o.expectedOn(d("2026-12-29"))).isTrue()
        assertThat(o.expectedOn(d("2027-01-02"))).isTrue()
        assertThat(o.expectedOn(d("2027-01-03"))).isFalse()
        // And the cycle after.
        assertThat(o.expectedOn(d("2027-01-27"))).isTrue()
    }

    @Test
    fun `setup marks the period days up to today`() {
        assertThat(CycleMath.setupDays(d("2026-12-06"), 5, d("2026-12-08")))
            .containsExactly(d("2026-12-06"), d("2026-12-07"), d("2026-12-08")).inOrder()
    }

    @Test
    fun rangeDaysMarksStartToEndAndStopsAtToday() {
        val today = LocalDate.of(2026, 12, 8)
        assertThat(CycleMath.rangeDays(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4), today))
            .containsExactly(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4)).inOrder()
        // Still going: up to today.
        assertThat(CycleMath.rangeDays(LocalDate.of(2026, 12, 6), null, today)).hasSize(3)
        // An end before the start: just the start.
        assertThat(CycleMath.rangeDays(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 2), today)).containsExactly(LocalDate.of(2026, 12, 6))
        // Never more than 14 days.
        assertThat(CycleMath.rangeDays(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), today)).hasSize(CycleMath.MAX_PERIOD)
    }

    @Test
    fun reminderComesTwoDaysBeforeTheNextStart() {
        val next = LocalDate.of(2026, 12, 29)
        assertThat(CycleMath.reminderDay(next, 29, LocalDate.of(2026, 12, 8))).isEqualTo(LocalDate.of(2026, 12, 27))
        // On the day itself it still counts.
        assertThat(CycleMath.reminderDay(next, 29, LocalDate.of(2026, 12, 27))).isEqualTo(LocalDate.of(2026, 12, 27))
        // Too late for this one (or she's late): the period after.
        assertThat(CycleMath.reminderDay(next, 29, LocalDate.of(2026, 12, 28))).isEqualTo(LocalDate.of(2027, 1, 25))
        assertThat(CycleMath.reminderDay(next, 29, LocalDate.of(2027, 1, 3))).isEqualTo(LocalDate.of(2027, 1, 25))
    }
}
