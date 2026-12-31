package com.meyouww.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToInt

class CycleEngineTest {
    private val first = LocalDate.of(2026, 1, 5)
    private fun starts(vararg lengths: Int) = lengths.runningFold(first) { d, n -> d.plusDays(n.toLong()) }
    private fun days(starts: List<LocalDate>, period: Int = 5) = starts.flatMap { s -> (0L until period).map(s::plusDays) }
    private fun outlook(starts: List<LocalDate>, today: LocalDate = starts.last().plusDays(10), logs: List<CycleLog> = emptyList()) =
        checkNotNull(CycleMath.outlook(days(starts).filter { !it.isAfter(today) }, 28, 5, today, logs))

    @Test
    fun `the chances of a start add up, sit around the expected day, and narrow with even cycles`() {
        val even = starts(28, 28, 29, 28, 28, 28)
        val uneven = starts(24, 33, 28, 36, 25, 31)
        val a = outlook(even).let { CycleForecast.start(it, even.last().plusDays(10)) to it }
        val b = outlook(uneven).let { CycleForecast.start(it, uneven.last().plusDays(10)) to it }
        for ((f, o) in listOf(a, b)) {
            assertThat(f.days.sumOf { it.chance }).isWithin(1e-9).of(1.0)
            assertThat(abs(ChronoUnit.DAYS.between(f.days.maxBy { it.chance }.date, o.nextStart))).isAtMost(1)
            assertThat(f.days.filter { it.date in f.from..f.to }.sumOf { it.chance }).isAtLeast(0.8)
        }
        assertThat(ChronoUnit.DAYS.between(a.first.from, a.first.to)).isLessThan(ChronoUnit.DAYS.between(b.first.from, b.first.to))
        assertThat(a.first.sureness).isEqualTo(Sureness.High)
        assertThat(b.first.sureness).isNotEqualTo(Sureness.High)
        assertThat(CycleForecast.start(outlook(listOf(first)), first.plusDays(10)).sureness).isEqualTo(Sureness.Low)
    }

    @Test
    fun `days that passed without a period no longer count`() {
        val s = starts(28, 28, 28, 28)
        val today = s.last().plusDays(31)
        val f = CycleForecast.start(outlook(s, today), today)
        assertThat(f.days.first().date).isEqualTo(today)
        assertThat(f.days.sumOf { it.chance }).isWithin(1e-9).of(1.0)
    }

    @Test
    fun `fertile days are seven when cycles are known, up to fourteen when not, and hidden with hormones`() {
        fun length(o: CycleOutlook) = CycleForecast.fertile(o)?.let { ChronoUnit.DAYS.between(it.start, it.endInclusive) + 1 }
        assertThat(length(outlook(starts(28, 28, 28, 28, 28, 28)))).isEqualTo(7)
        assertThat(length(outlook(listOf(first)))).isEqualTo(13)
        val o = outlook(starts(28, 28, 28))
        assertThat(CycleForecast.fertile(o.copy(hormonal = true))).isNull()
        assertThat(CycleForecast.conception(o.copy(hormonal = true), o.ovulation)).isNull()
        assertThat(CycleForecast.hidden(o.copy(cycleDays = 19))).isEqualTo(CycleForecast.Hidden.Length)
    }

    @Test
    fun `the chance to conceive is highest just before ovulation and nothing a week after`() {
        val o = outlook(starts(28, 28, 28, 28, 28, 28))
        val by = (-10L..10L).associateWith { CycleForecast.conception(o, o.ovulation.plusDays(it))!! }
        assertThat(by.maxBy { it.value }.key).isIn(listOf(-2L, -1L, 0L))
        assertThat(by.getValue(-1)).isIn(20..33)
        assertThat(by.getValue(9)).isEqualTo(0)
        assertThat(by.getValue(-10)).isAtMost(3)
    }

    @Test
    fun `what she may feel comes from the same point of earlier cycles, and silence is not a no`() {
        val s = starts(28, 30, 27, 29)
        val cramps = s.flatMap { listOf(it, it.plusDays(1)) }.map { CycleLog(it.toString(), symptoms = listOf("cramps")) }
        val sad = s.drop(1).map { CycleLog(it.minusDays(3).toString(), feelings = listOf("sad")) }
        val today = s.last().plusDays(20)
        val o = outlook(s, today)
        val f = CycleForecast.felt(days(s), cramps + sad, o, today)
        assertThat(f.map { it.name }).containsExactly("cramps", "sad")
        assertThat(abs(ChronoUnit.DAYS.between(f.first { it.name == "sad" }.peak.date, o.nextStart.minusDays(3)))).isAtMost(1)
        assertThat(f.first { it.name == "cramps" }.peak.chance).isAtLeast(0.7)
        // Pages saying she felt fine lower it. No pages at all don't.
        val fine = s.drop(1).take(2).map { CycleLog(it.minusDays(3).toString(), symptoms = listOf("fine")) }
        fun sadness(logs: List<CycleLog>) = CycleForecast.felt(days(s), logs, o, today).single { it.name == "sad" }.peak.chance
        assertThat(sadness(sad.drop(2) + fine)).isLessThan(sadness(sad.drop(2)) - 0.2)
        assertThat(CycleForecast.felt(days(s.take(2)), sad, outlook(s.take(2)), s[1].plusDays(3))).isEmpty()
    }

    @Test
    fun `a trend shows the one that stands out`() {
        val s = starts(28, 29, 28, 40, 28, 27, 29)
        val t = checkNotNull(CycleForecast.trend(CycleInsights.history(days(s), emptyList(), s.last().plusDays(3))))
        assertThat(t.points).hasSize(6)
        assertThat(t.points.single { it.stands != Stands.Usual }.cycle.length).isEqualTo(40)
        assertThat(t.points.count { it.outside }).isEqualTo(1)
        assertThat(CycleForecast.trend(emptyList())).isNull()
    }

    @Test
    fun `the checks follow the published rules and never read silence as no`() {
        fun check(c: Condition, vararg yes: String, no: List<String> = emptyList(), noticed: Set<String> = emptySet(), hormonal: Boolean = false) =
            CycleChecks.result(c, noticed, yes.associateWith { Answer.Yes } + no.associateWith { Answer.No }, hormonal)
        for (c in Condition.entries) assertThat(check(c).match).isEqualTo(Match.None)
        for (c in Condition.entries) assertThat(check(c, no = c.signs).match).isEqualTo(Match.No)
        // Two of the three Rotterdam criteria. Three signs of the same one are still one.
        assertThat(check(Condition.Pcos, "extra_hair", "acne_lasting", "hair_thinning").match).isEqualTo(Match.Some)
        assertThat(check(Condition.Pcos, "extra_hair", noticed = setOf("irregular")).match).isEqualTo(Match.Strong)
        assertThat(check(Condition.Pcos, "extra_hair", noticed = setOf("irregular"), hormonal = true).match).isEqualTo(Match.Some)
        assertThat(check(Condition.Endometriosis, "period_pain_stops_me").match).isEqualTo(Match.Some)
        assertThat(check(Condition.Endometriosis, "period_pain_stops_me", "pain_bowel").match).isEqualTo(Match.Strong)
        assertThat(check(Condition.Fibroids, "heavy", "pee_often").match).isEqualTo(Match.Strong)
        assertThat(check(Condition.Pmdd, "mood_before", "gone_after").match).isEqualTo(Match.Some)
        assertThat(check(Condition.Pmdd, *Condition.Pmdd.signs.toTypedArray()).match).isEqualTo(Match.Strong)
        assertThat(check(Condition.HeavyPeriods, "soaks_hourly").soon).isTrue()
        // Her answer wins over what the pages seem to show.
        assertThat(check(Condition.Pcos, no = listOf("irregular"), noticed = setOf("irregular")).signs["irregular"]).isEqualTo(SignState.Rejected)
    }

    @Test
    fun `her pages point to signs before she is asked`() {
        val s = starts(45, 24, 50, 39)
        val cycles = CycleInsights.history(days(s, 8), emptyList(), s.last().plusDays(5))
        val moods = s.drop(1).flatMap { d -> (1L..4L).map { CycleLog(d.minusDays(it).toString(), feelings = listOf("irritable")) } }
        assertThat(CycleChecks.noticed(cycles, moods, s.last().plusDays(12))).containsAtLeast("irregular", "long_period", "mood_before", "gone_after")
        assertThat(CycleChecks.noticed(CycleInsights.history(days(starts(28, 28, 29)), emptyList(), first.plusDays(90)), emptyList(), first.plusDays(90))).isEmpty()
    }

    @Test
    fun `pills, rings and patches keep their own calendar`() {
        assertThat(CycleMethods.day(Method.Pill21, first, first.plusDays(21))).isEqualTo(MethodDay(22, true, first.plusDays(28), false))
        assertThat(CycleMethods.day(Method.Pill91, first, first.plusDays(83))!!.resting).isFalse()
        assertThat(CycleMethods.day(Method.Pill91, first, first.plusDays(84))!!.resting).isTrue()
        assertThat((0L..27L).count { CycleMethods.day(Method.Patch, first, first.plusDays(it))!!.changeToday }).isEqualTo(4)
        assertThat(CycleMethods.day(Method.Ring, first, first.minusDays(1))).isNull()
        assertThat(CycleMethods.missed(Method.Pill21, 20, 2, true)).containsExactly(MissedStep.TakeNow)
        assertThat(CycleMethods.missed(Method.Pill21, 50, 3, false)).containsExactly(MissedStep.TakeNow, MissedStep.TakeNowAndBackup, MissedStep.SkipBreak)
        assertThat(CycleMethods.missed(Method.Pill21, 50, 1, true)).contains(MissedStep.AskAboutEmergency)
        assertThat(CycleMethods.missed(Method.MiniPill, 4, 2, false)).contains(MissedStep.TakeNowAndBackup)
        assertThat(CycleMethods.missed(Method.Ring, 90, 1, true)).isEmpty()
    }

    @Test
    fun `pregnancy sizes grow, and labour is told by time, not by feeling`() {
        val sizes = (6..42).map { checkNotNull(PregnancyTools.size(it)) }
        assertThat(sizes.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }).isTrue()
        assertThat(PregnancyTools.size(3)).isNull()
        val since = PregnancyTools.fromDue(LocalDate.of(2027, 5, 1))
        assertThat(CycleInsights.pregnancy(since, LocalDate.of(2027, 5, 1)).week).isEqualTo(40)
        assertThat(PregnancyTools.fromTransfer(LocalDate.of(2027, 1, 20), 5)).isEqualTo(LocalDate.of(2027, 1, 1))
        val now = Instant.parse("2027-04-28T12:00:00Z")
        fun each(minutes: Long, seconds: Int, n: Int) = (0 until n).map { Contraction(now.minusSeconds(it * minutes * 60), seconds) }
        assertThat(PregnancyTools.labour(each(5, 60, 13), now)!!.time).isTrue()
        assertThat(PregnancyTools.labour(each(5, 60, 5), now)!!.time).isFalse()
        assertThat(PregnancyTools.labour(each(12, 60, 6), now)!!.time).isFalse()
        assertThat(PregnancyTools.labour(each(5, 60, 2), now)).isNull()
        assertThat(PregnancyTools.movementsLow(6, Duration.ofHours(2))).isTrue()
    }

    @Test
    fun `a month in one look`() {
        val s = starts(28, 30)
        val logs = listOf(CycleLog("2026-02-02", symptoms = listOf("cramps", "tired"), sleep = 7.0), CycleLog("2026-02-03", symptoms = listOf("cramps"), sleep = 8.0, activity = listOf("walk")), CycleLog("2026-02-04"))
        val m = CycleDaily.month(YearMonth.of(2026, 2), days(s), logs, CycleInsights.history(days(s), logs, s.last().plusDays(3)))
        assertThat(m.pages).isEqualTo(2)
        assertThat(m.periodDays).isEqualTo(5)
        assertThat(m.top.first()).isEqualTo("cramps" to 2)
        assertThat(m.sleep).isEqualTo(7.5)
        assertThat(m.active).isEqualTo(1)
        assertThat(m.cycle?.length).isEqualTo(28)
    }

    @Test
    fun `stories follow the day, wait after reading, and stay the same all day`() {
        val all = listOf(Story("cramps_1", setOf("cramps")), Story("fertile_1", setOf("fertile"), setOf("conceive")), Story("sleep_1", setOf("poor_sleep")), Story("luteal_1", setOf("luteal")), Story("any", emptySet()))
        val log = CycleLog("2026-03-01", symptoms = listOf("cramps"))
        fun pick(read: Map<String, LocalDate> = emptyMap(), goal: String = "track") = CycleDaily.stories(all, first, goal, CyclePhase.Luteal, log, emptyList(), read).map { it.id }
        assertThat(pick().take(2)).containsExactly("cramps_1", "luteal_1").inOrder()
        assertThat(pick()).doesNotContain("fertile_1")
        assertThat(pick(goal = "conceive")).contains("fertile_1")
        assertThat(pick()).isEqualTo(pick())
        assertThat(pick(mapOf("cramps_1" to first.minusDays(3))).first()).isEqualTo("luteal_1")
        val j = Journey("easier", 3)
        val at = LocalDateTime.of(2026, 3, 1, 21, 30)
        assertThat(CycleDaily.journey(j, emptyList(), at).open).isTrue()
        assertThat(CycleDaily.journey(j, listOf(at), at.plusHours(1))).isEqualTo(JourneyState(1, false, LocalDateTime.of(2026, 3, 2, 0, 0)))
        assertThat(CycleDaily.journey(j, listOf(at), at.plusHours(3)).open).isTrue()
        assertThat(CycleDaily.journey(j, List(3) { at.plusDays(it.toLong()) }, at.plusDays(9))).isEqualTo(JourneyState(3, false, null))
    }

    /** Made-up histories, the same every time: how far the predicted start is from the real one, next to a plain average of what lies between 21 and 35 days. */
    @Test
    fun `predictions beat a plain average`() {
        val random = Random(7)
        var ours = 0.0
        var plain = 0.0
        var inside = 0
        var n = 0
        repeat(2500) {
            val mean = (29 + random.nextGaussian() * 3.2).coerceIn(22.0, 42.0)
            val sd = 1.2 + random.nextDouble() * 2.6
            // Cycles drift a little over the months, and now and then one is far off.
            var drift = 0.0
            val lengths = List(9) {
                drift += random.nextGaussian() * 0.5
                (mean + drift + random.nextGaussian() * sd + if (random.nextInt(14) == 0) 12 else 0).roundToInt().coerceIn(18, 60)
            }
            val s = starts(*lengths.dropLast(1).toIntArray())
            val today = s.last().plusDays(6)
            val o = outlook(s, today)
            val real = s.last().plusDays(lengths.last().toLong())
            val recent = lengths.dropLast(1).takeLast(6).filter { it in 21..35 }
            val average = if (recent.isEmpty()) 28 else recent.average().roundToInt()
            ours += abs(ChronoUnit.DAYS.between(o.nextStart, real))
            plain += abs(ChronoUnit.DAYS.between(s.last().plusDays(average.toLong()), real))
            val f = CycleForecast.start(o, today)
            if (real in f.from..f.to) inside++
            n++
        }
        println("off by ${"%.2f".format(ours / n)} days, a plain average by ${"%.2f".format(plain / n)}; ${inside * 100 / n} % started within the days shown")
        assertThat(ours).isLessThan(plain)
        // Promised 80 %.
        assertThat(inside * 100 / n).isIn(74..90)
    }

    @Test
    fun `one forgotten pill needs nothing more once the next was taken, two in a row do`() {
        val start = LocalDate.of(2026, 12, 1)
        fun day(n: Int) = start.plusDays(n - 1L)
        fun trouble(today: Int, vararg gone: Int, method: Method = Method.Pill21) =
            CycleMethods.trouble(method, start, (1 until today).filter { it !in gone.toList() }.map(::day).toSet(), day(today))
        // Yesterday's is missing: it can still be taken.
        trouble(12, 11)!!.let { assertThat(it.now).isTrue(); assertThat(it.late).isEqualTo(24); assertThat(CycleMethods.missed(Method.Pill21, it.late, it.week, true)).containsExactly(MissedStep.TakeNow) }
        // Three days ago, and taken again since: nothing to do.
        assertThat(trouble(12, 9)).isNull()
        // Two in a row: condoms until seven were taken.
        trouble(12, 8, 9)!!.let { assertThat(it.days).containsExactly(day(8), day(9)); assertThat(it.now).isFalse(); assertThat(it.week).isEqualTo(2); assertThat(CycleMethods.missed(Method.Pill21, it.late, it.week, false)).contains(MissedStep.TakeNowAndBackup) }
        assertThat(trouble(18, 8, 9)).isNull()
        // In the third week the break is left out.
        trouble(19, 17, 18)!!.let { assertThat(CycleMethods.missed(Method.Pill21, it.late, it.week, false)).contains(MissedStep.SkipBreak) }
        // The days without are not missed pills, and neither is a diary without ticks.
        assertThat(CycleMethods.trouble(Method.Pill21, start, (1..21).map(::day).toSet(), day(27))).isNull()
        assertThat(CycleMethods.trouble(Method.Pill21, start, emptySet(), day(12))).isNull()
        // Ticking off began later: what was before doesn't count.
        assertThat(CycleMethods.trouble(Method.Pill21, start, setOf(day(10), day(11)), day(12))).isNull()
        // A mini-pill has less room.
        assertThat(trouble(12, 10, method = Method.MiniPill)!!.now).isFalse()
        assertThat(trouble(12, 8, method = Method.MiniPill)).isNull()
        assertThat(CycleMethods.trouble(Method.Ring, start, emptySet(), day(12))).isNull()
    }

    @Test
    fun `everything there is to read fits the engine`() {
        val content = CycleContent.read(java.io.File("../../feature/cycle/src/main/assets/cycle/content.json").readText())
        assertThat(content.checks.keys).containsExactlyElementsIn(Condition.entries.map { it.wire })
        assertThat(content.signs.keys).containsExactlyElementsIn(Condition.entries.flatMap { it.signs }.toSet())
        assertThat(content.methods.keys).containsExactlyElementsIn(Method.entries.map { it.wire })
        assertThat(content.weeks.keys).containsExactlyElementsIn((4..41).map { it.toString() })
        assertThat(content.partner.keys).containsExactlyElementsIn(CyclePhase.entries.map { it.name.lowercase() })
        assertThat(content.stories.map { it.id }).containsNoDuplicates()
        assertThat(content.stories.map { it.shelf }.toSet()).isEqualTo(content.shelves.map { it[0] }.toSet())
        for (s in content.stories) {
            assertThat(s.id).matches("[a-z_]{2,24}")
            assertThat(s.cards).hasSize(3)
            for (c in s.cards) assertThat(c).hasSize(2)
            assertThat(CycleWords.goals).containsAtLeastElementsIn(s.goals)
        }
        for (j in content.journeys) for (x in j.sessions) assertThat(x.words).hasSize(2)
        // Every day has something to read, whatever she tracks for.
        for (goal in CycleWords.goals) assertThat(CycleDaily.stories(content.asStories, LocalDate.of(2026, 12, 31), goal, null, null, emptyList(), emptyMap())).hasSize(5)
    }
}
