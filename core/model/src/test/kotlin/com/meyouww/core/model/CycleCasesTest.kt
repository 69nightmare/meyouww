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

    @Test
    fun `the engine makes the same of them`() {
        val content = CycleContent.read(File("../../feature/cycle/src/main/assets/cycle/content.json").readText())
        fun six(n: Double) = Math.round(n * 1e6)
        file.list("cases").forEachIndexed { i, case ->
            val days = case.list("days").map { LocalDate.parse(it.jsonPrimitive.content) }
            val logs = case.list("logs").map { Json.decodeFromJsonElement<CycleLog>(it) }
            val today = LocalDate.parse(case.s("today"))
            val (cycle, period) = case.list("setup").map { it.jsonPrimitive.int }
            val o = CycleMath.outlook(days, cycle, period, today, logs)!!
            val h = CycleInsights.history(days, logs, today)
            val says = case.jsonObject.getValue("engine").jsonObject
            fun same(what: String, got: List<Any?>) = assertWithMessage("case $i: $what").that(got.map { it?.toString() }).isEqualTo((says.getValue(what) as? JsonArray).orEmpty().map { it.jsonPrimitive.contentOrNull })
            val f = CycleForecast.start(o, today)
            // The last of six digits may round either way.
            assertWithMessage("case $i: start").that(listOf(f.from, f.to, f.sureness.name.lowercase()).map { it.toString() }).isEqualTo(says.list("start").take(3).map { it.jsonPrimitive.content })
            assertWithMessage("case $i: first day").that(six(f.days[0].chance).toDouble()).isWithin(1.0).of(says.list("start")[3].jsonPrimitive.double)
            same("fertile", CycleForecast.fertile(o)?.let { listOf(it.start, it.endInclusive) }.orEmpty())
            same("conception", listOf(-2L, 0L, 1L, 2L, 3L, 5L, 8L, 12L).map { CycleForecast.conception(o, today.plusDays(it)) })
            val felt = CycleForecast.felt(days, logs, o, today)
            assertWithMessage("case $i: felt").that(felt.map { listOf(it.name, it.seen, it.cycles, it.peak.date).joinToString() }).isEqualTo(says.list("felt").map { x -> x.jsonArray.take(4).joinToString { it.jsonPrimitive.content } })
            felt.zip(says.list("felt")).forEach { (a, b) -> assertWithMessage("case $i: ${a.name}").that(six(a.peak.chance).toDouble()).isWithin(1.0).of(b.jsonArray[4].jsonPrimitive.double) }
            val t = CycleForecast.trend(h)
            same("trend", t?.let { listOf((it.middle * 2).toInt(), it.spread, (it.periodMiddle * 2).toInt()) + it.points.map { p -> "${p.from}${p.stands.name.lowercase()}${p.outside}" } }.orEmpty())
            val noticed = CycleChecks.noticed(h, logs, today)
            same("noticed", noticed.toList())
            val answers = mapOf("extra_hair" to Answer.Yes, "mood_strong" to Answer.Yes, "gets_in_way" to Answer.No, "pee_often" to Answer.Yes, "pain_sex" to Answer.Unsure)
            same("checks", Condition.entries.map { c -> CycleChecks.result(c, noticed, answers).let { r -> (listOf(r.match.name.lowercase(), r.answered, r.soon) + r.signs.values.map { it.name.lowercase() }).joinToString(",") } })
            val m = CycleDaily.month(java.time.YearMonth.from(today), days, logs, h)
            same("month", listOf(m.pages, m.periodDays, m.top.joinToString(",") { "${it.first},${it.second}" }, m.feelings.joinToString(",") { "${it.first},${it.second}" }, m.cycle?.start, m.before?.start))
            val read = mapOf("cramps" to today.minusDays(3), "tired" to today, "pcos" to today.minusDays(40))
            same("stories", CycleWords.goals.map { g -> CycleDaily.stories(content.asStories, today, g, o.phase.takeIf { g != "pregnant" }, logs.firstOrNull { it.date == today }, felt, read).joinToString(",") { it.id } })
            same("facts", CycleWords.goals.map { g ->
                val diary = CycleDiary(g, today.minusDays(70).toString(), logs, CycleExtras(method = CyclePlan("pill21", today.minusDays(cycle.toLong()).toString())))
                CycleAsk.facts(diary, h, if (g == "contraception") o.hormonal(today) else o, today, dates = true, felt = true).joinToString("|")
            })
        }
        file.list("packs").forEachIndexed { i, p ->
            val method = Method.entries.first { it.wire == p.s("type") }
            val start = LocalDate.parse(p.s("start"))
            val today = LocalDate.parse(p.s("today"))
            val taken = p.list("taken").map { LocalDate.parse(it.jsonPrimitive.content) }.toSet()
            val at = CycleMethods.day(method, start, today)!!
            val t = CycleMethods.trouble(method, start, taken, today)
            val sex = i % 40 % 2 == 0
            val got = listOf(at.day, at.resting, at.nextRound, at.changeToday) + (t?.let { listOf(it.days.joinToString(","), it.late, it.week, it.now) + CycleMethods.missed(method, it.late, it.week, sex).map { s -> s.name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").lowercase() } }.orEmpty())
            assertWithMessage("pack $i").that(got.joinToString("|")).isEqualTo(p.s("says"))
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
