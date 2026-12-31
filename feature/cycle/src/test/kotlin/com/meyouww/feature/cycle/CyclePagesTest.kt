package com.meyouww.feature.cycle

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleMark
import com.meyouww.core.model.CyclePlan
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.random.Random

class CyclePagesTest {
    private fun at(text: String) = LocalDateTime.parse(text)

    @Test
    fun `the pill reminder comes at her time, once more half an hour later, and not on days without`() {
        val plan = CyclePlan("pill21", "2026-12-10", "21:30")
        assertThat(CycleNudges.nextPill(plan, null, at("2026-12-12T08:00"))).isEqualTo(at("2026-12-12T21:30"))
        assertThat(CycleNudges.nextPill(plan, null, at("2026-12-12T21:30:05"))).isEqualTo(at("2026-12-12T22:00"))
        assertThat(CycleNudges.nextPill(plan, null, at("2026-12-12T22:00:05"))).isEqualTo(at("2026-12-13T21:30"))
        // Ticked off: nothing more today.
        assertThat(CycleNudges.nextPill(plan, LocalDate.of(2026, 12, 12), at("2026-12-12T08:00"))).isEqualTo(at("2026-12-13T21:30"))
        // Day 21 is the last one; then seven days of quiet.
        assertThat(CycleNudges.nextPill(plan, LocalDate.of(2026, 12, 30), at("2026-12-30T22:30"))).isEqualTo(at("2027-01-07T21:30"))
        // A ring only on the days it changes, and without a plan every evening at nine.
        assertThat(CycleNudges.nextPill(CyclePlan("ring", "2026-12-10", "09:00"), null, at("2026-12-10T10:00"))).isEqualTo(at("2026-12-31T09:00"))
        assertThat(CycleNudges.nextPill(null, null, at("2026-12-10T10:00"))).isEqualTo(at("2026-12-10T21:00"))
    }

    @Test
    fun `water by day only`() {
        assertThat(CycleNudges.nextWater(at("2026-12-10T10:00"))).isEqualTo(at("2026-12-10T12:00"))
        assertThat(CycleNudges.nextWater(at("2026-12-10T20:00"))).isEqualTo(at("2026-12-11T10:00"))
        assertThat(CycleNudges.nextWater(at("2026-12-10T03:00"))).isEqualTo(at("2026-12-10T10:00"))
    }

    @Test
    fun `breathing goes round without a jump`() {
        for (steps in listOf(listOf(4, 0, 6, 0), listOf(4, 4, 4, 4), listOf(4, 7, 8, 0))) {
            var before = breathAt(steps, 0.0).third
            for (i in 1..4000) {
                val (step, left, size) = breathAt(steps, i / 100.0)
                assertThat(abs(size - before)).isLessThan(0.01f)
                assertThat(left).isIn(1..steps[step])
                before = size
            }
        }
        assertThat(breathAt(listOf(4, 0, 6, 0), 3.9).first).isEqualTo(0)
        assertThat(breathAt(listOf(4, 0, 6, 0), 4.0)).isEqualTo(Triple(2, 6, 1f))
    }

    @Test
    fun `every sound can be heard, never clips and starts softly`() {
        for (kind in listOf("rain", "waves", "wind", "heart", "hush")) {
            val sound = CalmSound(kind, Random(7))
            val all = DoubleArray(CalmSound.RATE * 12) { sound.next() }
            assertThat(all.take(200).maxOf { abs(it) }).isLessThan(0.03)
            val loud = kotlin.math.sqrt(all.drop(CalmSound.RATE * 2).sumOf { it * it } / (CalmSound.RATE * 10))
            assertThat(loud).isGreaterThan(0.02)
            assertThat(loud).isLessThan(0.45)
            assertThat(all.count { abs(it) >= 1.0 }).isLessThan(all.size / 500)
        }
    }

    @Test
    fun `the table holds everything, and a note can't become a formula`() {
        val info = CycleInfo(status = "ok", mine = true, setUp = true, days = listOf(CycleMark("2026-12-01"), CycleMark("2026-12-02")))
        val diary = CycleDiary(logs = listOf(CycleLog("2026-12-02", flow = "light", symptoms = listOf("cramps", "tired"), sleep = 7.5, note = "=1+1, \"ok\""), CycleLog("2026-12-05", pill = true)))
        val rows = CycleExport.table(info, diary).trim().split("\r\n")
        assertThat(rows).hasSize(4)
        assertThat(rows[1]).startsWith("2026-12-01,yes,")
        assertThat(rows[2]).isEqualTo("2026-12-02,yes,light,cramps tired,,,,,,,,,,7.5,,,\"'=1+1, \"\"ok\"\"\"")
        assertThat(rows[3]).startsWith("2026-12-05,,")
        assertThat(rows.map { it.count { c -> c == ',' } }.minOf { it }).isAtLeast(16)
    }
}
