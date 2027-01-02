package com.meyouww.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.cos

class TogetherTest {
    private val key = ByteArray(32) { it.toByte() }
    private val slot = 1_998_000

    private fun close(lat: Double, lon: Double, north: Double, east: Double, friendSlot: Int = slot, friendKey: ByteArray = key): Boolean {
        val me = checkNotNull(TogetherGrid.spot(lat, lon))
        val friend = checkNotNull(TogetherGrid.spot(lat + north / 111_320, lon + east / (111_320 * cos(Math.toRadians(lat)))))
        return TogetherGrid.tag(friendKey, friendSlot, friend).take(TogetherGrid.START) in TogetherGrid.near(key, slot, me)
    }

    @Test
    fun `within fifty metres is together, anywhere`() {
        // Delhi, London, Quito, Sydney, Reykjavik, and either side of Greenwich.
        for ((lat, lon) in listOf(28.6139 to 77.2090, 51.5007 to 0.0001, -0.1807 to -78.4678, -33.8568 to 151.2153, 64.1466 to -21.9426)) {
            for (turn in 0 until 36) {
                val angle = Math.toRadians(turn * 10.0)
                fun at(metres: Double) = close(lat, lon, metres * kotlin.math.sin(angle), metres * cos(angle))
                assertThat(at(0.0)).isTrue()
                assertThat(at(40.0)).isTrue()
                assertThat(at(61.0)).isFalse()
                assertThat(at(500.0)).isFalse()
            }
        }
    }

    @Test
    fun `a tag is good for its quarter of an hour and the next, and for the two of them`() {
        assertThat(close(28.6, 77.2, 5.0, 5.0, friendSlot = slot - 1)).isTrue()
        assertThat(close(28.6, 77.2, 5.0, 5.0, friendSlot = slot - 2)).isFalse()
        assertThat(close(28.6, 77.2, 0.0, 0.0, friendKey = ByteArray(32))).isFalse()
        val here = checkNotNull(TogetherGrid.spot(28.6, 77.2))
        assertThat(TogetherGrid.tag(key, slot, here)).matches("[A-Za-z0-9_-]{22}")
        assertThat(TogetherGrid.tag(key, slot, here)).isNotEqualTo(TogetherGrid.tag(key, slot + 1, here))
    }

    @Test
    fun `what is sent stays within what the server takes`() {
        for (lat in listOf(0.0, 28.6, 60.0, 71.9)) assertThat(TogetherGrid.near(key, slot, checkNotNull(TogetherGrid.spot(lat, 10.0))).size).isAtMost(1200)
        assertThat(TogetherGrid.spot(80.0, 10.0)).isNull()
        assertThat(TogetherGrid.spot(Double.NaN, 10.0)).isNull()
    }

    @Test
    fun `a night belongs to both dates, in the phone's own time`() {
        val state = TogetherState(
            mine = true, theirs = true,
            times = listOf(
                listOf("2026-12-24T17:30:00+00:00", "2026-12-24T20:30:00+00:00"),
                listOf("2026-11-30T05:00:00.123+00:00", "2026-11-30T06:30:00.123+00:00"),
                listOf("2026-11-30T05:00:00+00:00", "2026-11-30T05:00:00+00:00"),
                listOf("broken"),
            ),
        )
        val summary = TogetherSummary(state.spans, ZoneId.of("Asia/Kolkata"))
        assertThat(summary.days.keys).containsExactly(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 25)).inOrder()
        assertThat(summary.days.getValue(LocalDate.of(2026, 12, 24)).total).isEqualTo(Duration.ofHours(1))
        assertThat(summary.days.getValue(LocalDate.of(2026, 12, 25)).total).isEqualTo(Duration.ofHours(2))
        assertThat(summary.total).isEqualTo(Duration.ofMinutes(270))
        assertThat(summary.monthTotal(YearMonth.of(2026, 12))).isEqualTo(Duration.ofHours(3))
        assertThat(summary.month(YearMonth.of(2026, 12)).map { it.date.dayOfMonth }).containsExactly(25, 24).inOrder()
        assertThat(summary.longestDay?.date).isEqualTo(LocalDate.of(2026, 12, 25))
        assertThat(TogetherSummary(emptyList(), ZoneId.of("UTC")).longestDay).isNull()
        assertThat(TogetherGrid.slot(Instant.ofEpochSecond(1800))).isEqualTo(2)
    }

    @Test
    fun `the next round number is always ahead`() {
        fun at(minutes: Long) = TogetherSummary(listOf(TogetherSpan(Instant.EPOCH, Instant.EPOCH.plusSeconds(minutes * 60))), ZoneOffset.UTC).milestone
        assertThat(TogetherSummary(emptyList(), ZoneOffset.UTC).milestone).isEqualTo(Milestone(1, Duration.ofHours(1), 0f))
        assertThat(at(30).part).isWithin(0.001f).of(0.5f)
        assertThat(at(60).hours).isEqualTo(5)
        assertThat(at(126 * 60 + 24).let { it.hours to it.left }).isEqualTo(150L to Duration.ofMinutes(23 * 60 + 36))
        assertThat(at(1000 * 60).let { Triple(it.hours, it.left, it.part) }).isEqualTo(Triple(1500L, Duration.ofHours(500), 0f))
        assertThat(at(1750 * 60).let { it.hours to it.part }).isEqualTo(2000L to 0.5f)
    }

    @Test
    fun `a week ends today`() {
        val today = LocalDate.of(2027, 1, 2)
        val noon = today.minusDays(1).atTime(12, 0).toInstant(ZoneOffset.UTC)
        val week = TogetherSummary(listOf(TogetherSpan(noon, noon.plusSeconds(5400))), ZoneOffset.UTC).week(today)
        assertThat(week.map { it.first }).isEqualTo((6L downTo 0L).map { today.minusDays(it) })
        assertThat(week[5].second).isEqualTo(Duration.ofMinutes(90))
        assertThat(week[6].second).isEqualTo(Duration.ZERO)
    }
}
