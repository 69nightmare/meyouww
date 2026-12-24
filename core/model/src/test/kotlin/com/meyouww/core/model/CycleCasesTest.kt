package com.meyouww.core.model

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.*
import org.junit.Test

/** The website and the app say the same about the same days: scripts/cycle_cases.mjs wrote down what the website says. */
class CycleCasesTest {
    private val file = Json.parseToJsonElement(File("../../scripts/cycle_cases.json").readText()).jsonObject
    private fun JsonElement.s(key: String) = jsonObject[key]?.jsonPrimitive?.contentOrNull
    private fun JsonElement.n(key: String) = jsonObject.getValue(key).jsonPrimitive.int
    private fun JsonElement.list(key: String) = jsonObject.getValue(key).jsonArray

    @Test
    fun `every case comes out the same`() {
        file.list("cases").forEachIndexed { i, case ->
            val days = case.list("days").map { LocalDate.parse(it.jsonPrimitive.content) }
            val logs = case.list("logs").map { Json.decodeFromJsonElement<CycleLog>(it) }
            val today = LocalDate.parse(case.s("today"))
            val (cycle, period) = case.list("setup").map { it.jsonPrimitive.int }
            val o = CycleMath.outlook(days, cycle, period, today, logs)!!
            val says = case.jsonObject.getValue("says")
            fun same(what: String, got: Any?, want: Any?) = assertWithMessage("case $i: $what").that(got.toString()).isEqualTo(want.toString())
            for ((key, value) in mapOf(
                "lastStart" to o.lastStart, "cycleDays" to o.cycleDays, "periodDays" to o.periodDays, "learned" to o.learned, "day" to o.day,
                "phase" to o.phase.name.lowercase(), "nextStart" to o.nextStart, "nextEnd" to o.nextEnd, "daysUntil" to o.daysUntil, "lateBy" to o.lateBy,
                "ovulation" to o.ovulation, "fertileFrom" to o.fertileFrom, "fertileTo" to o.fertileTo, "spread" to o.spread,
                "ovulationSeen" to o.ovulationSeen, "luteal" to o.luteal,
            )) same(key, value, says.s(key))
            val history = CycleInsights.history(days, logs, today)
            same("history", history.map { listOf(it.start, it.period, it.length, it.ovulation) }, says.list("history").map { listOf(it.s("start"), it.n("period"), it.s("length"), it.s("ovulation")) })
            same("signs", CycleInsights.signs(history, logs, o, today).map { it.wire }, says.list("signs").map { it.jsonPrimitive.content })
            val parts = listOf(CyclePhase.Period, CyclePhase.Follicular, CyclePhase.Fertile, CyclePhase.Luteal)
            same("patterns", CycleInsights.patterns(days, logs, o).map { p -> listOf(p.name, p.total) + parts.map { p.parts[it] ?: 0 } },
                says.list("patterns").map { p -> listOf(p.s("name"), p.n("total")) + parts.map { p.n(it.name.lowercase()) } })
            says.list("days").forEach { d ->
                val date = LocalDate.parse(d.s("day"))
                same("phase on $date", o.phaseOn(date)?.name?.lowercase(), d.s("phase"))
                same("expected on $date", o.expectedOn(date), d.s("expected"))
                same("chance on $date", CycleInsights.chance(o, date).name.lowercase(), d.s("chance"))
                same("feels on $date", CycleInsights.expected(days, logs, o, date).map { listOf(it.name, it.times, it.of) }, d.list("feels").map { listOf(it.s("name"), it.n("times"), it.n("of")) })
            }
        }
        file.list("weeks").forEach { w ->
            val p = CycleInsights.pregnancy(LocalDate.parse(w.s("since")), LocalDate.parse(w.s("today")))
            assertWithMessage(w.toString()).that(listOf(p.week, p.day, p.left, p.trimester, p.due.toString())).isEqualTo(listOf(w.n("week"), w.n("day"), w.n("left"), w.n("trimester"), w.s("due")))
        }
    }

    private fun d(text: String) = LocalDate.parse(text)
    private fun period(start: String, length: Int = 5) = (0 until length).map { d(start).plusDays(it.toLong()) }

    @Test
    fun `a positive ovulation test moves the next period`() {
        val o = CycleMath.outlook(period("2026-12-01"), 28, 5, d("2026-12-19"), listOf(CycleLog("2026-12-18", ovulation = "positive")))!!
        // The calendar said ovulation on the 15th and a period on the 29th.
        assertWithMessage("ovulation").that(o.ovulation).isEqualTo(d("2026-12-19"))
        assertWithMessage("next").that(o.nextStart).isEqualTo(d("2027-01-02"))
        assertWithMessage("chance today").that(CycleInsights.chance(o, d("2026-12-19"))).isEqualTo(PregnancyChance.Peak)
    }

    @Test
    fun `one strange cycle doesn't spoil the next prediction`() {
        // 28, 28, 45 (a skipped month), 28: 28 again, and not 32.
        val days = period("2026-08-01") + period("2026-08-29") + period("2026-09-26") + period("2026-11-10") + period("2026-12-08")
        assertWithMessage("cycle").that(CycleMath.outlook(days, 30, 5, d("2026-12-20"))!!.cycleDays).isEqualTo(28)
    }
}
