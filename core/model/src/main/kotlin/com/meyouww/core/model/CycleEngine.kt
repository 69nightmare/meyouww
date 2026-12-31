package com.meyouww.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The cycle engine: everything the tracker works out beyond the dates in [CycleMath]. It runs on the phone from what she
 * marked and wrote, needs no network, and says how sure it is. Nothing here diagnoses anything or is birth control.
 */

/** How likely something is on one date, from 0 to 1. */
data class DayChance(val date: LocalDate, val chance: Double)

enum class Sureness { Low, Medium, High }

/** When the next period may start: a chance for each day, the days that hold 80 % of it, and how sure that is. */
data class StartForecast(val days: List<DayChance>, val from: LocalDate, val to: LocalDate, val sureness: Sureness, val cycles: Int)

/** One symptom or feeling over the coming days. [seen] of [cycles] earlier cycles had it around the likeliest day. */
data class FeltForecast(val name: String, val days: List<DayChance>, val seen: Int, val cycles: Int) {
    val peak: DayChance get() = days.maxBy { it.chance }
}

enum class Stands { Usual, Shorter, Longer }

/** One of the last cycles next to her own middle. [outside]: also outside the 24 to 38 days doctors call regular. */
data class TrendPoint(val cycle: CycleRecord, val from: Int, val stands: Stands, val outside: Boolean)
data class CycleTrend(val points: List<TrendPoint>, val middle: Double, val spread: Int, val periodMiddle: Double)

object CycleForecast {
    /** Why ovulation and fertile days are not shown. */
    enum class Hidden { Hormones, Length }

    /**
     * Ovulation is only worth guessing without hormones and with a cycle of a plausible length.
     */
    fun hidden(o: CycleOutlook): Hidden? = when {
        o.hormonal -> Hidden.Hormones
        o.cycleDays < 20 || o.cycleDays > 60 -> Hidden.Length
        else -> null
    }

    /** How far starts usually scatter around the expected day, in days. Few cycles count with what is usual for most (3). */
    fun scatter(o: CycleOutlook): Double {
        if (o.ovulationSeen) return 1.2
        val lengths = CycleInsights.usual(o.recentCycles)
        val prior = 3.0
        if (lengths.size < 2) return prior + 0.5
        val mean = lengths.average()
        val sum = lengths.sumOf { (it - mean) * (it - mean) }
        // Two cycles' worth of what is usual, so three equal months don't promise the exact day.
        return sqrt((sum + 2 * prior * prior) / (lengths.size - 1 + 2)).coerceIn(1.0, 9.0)
    }

    /** The chance of a start on each day from [today] on. A day that passed without one no longer takes part. */
    fun start(o: CycleOutlook, today: LocalDate): StartForecast {
        val sd = scatter(o)
        val reach = (sd * 3).roundToInt().coerceAtLeast(3)
        val first = maxOf(o.nextStart.minusDays(reach.toLong()), if (o.lateBy > 0) today else minOf(today, o.nextStart))
        val last = maxOf(o.nextStart.plusDays(reach.toLong()), first.plusDays(6))
        val raw = generateSequence(maxOf(first, today)) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.map { d ->
            val z = ChronoUnit.DAYS.between(o.nextStart, d) / sd
            // Late starts are more common than early ones: the far side falls off more slowly.
            DayChance(d, exp(-0.5 * z * z * if (z > 0) 0.8 else 1.0))
        }.toList()
        val all = raw.sumOf { it.chance }
        val days = raw.map { it.copy(chance = it.chance / all) }
        // The shortest run of days that holds 80 %.
        var best = 0 to days.lastIndex
        for (a in days.indices) {
            var sum = 0.0
            for (b in a..days.lastIndex) {
                sum += days[b].chance
                if (sum >= 0.8) {
                    if (b - a < best.second - best.first) best = a to b
                    break
                }
            }
        }
        val sureness = when {
            o.ovulationSeen || (o.recentCycles.size >= 4 && sd <= 2.5) -> Sureness.High
            o.learned && sd <= 4.5 -> Sureness.Medium
            else -> Sureness.Low
        }
        return StartForecast(days, days[best.first].date, days[best.second].date, sureness, o.recentCycles.size)
    }

    /** The fertile days to colour: seven when her cycles are known and even, up to fourteen when they aren't. */
    fun fertile(o: CycleOutlook): ClosedRange<LocalDate>? {
        if (hidden(o) != null) return null
        val extra = if (o.ovulationSeen) 0L else (if (o.learned) (scatter(o) - 2.5).roundToInt() else 3).coerceIn(0, 3).toLong()
        val earliest = o.lastStart.plusDays(o.periodDays.toLong())
        return maxOf(o.ovulation.minusDays(5 + extra), earliest)..maxOf(o.ovulation.plusDays(1 + extra), earliest)
    }

    /**
     * The chance of a pregnancy from unprotected sex on [date], in percent: what a large study of couples who were trying
     * found for each day before ovulation (Wilcox, 1995), smoothed by how unsure the day of ovulation is.
     */
    fun conception(o: CycleOutlook, date: LocalDate): Int? {
        if (hidden(o) != null) return null
        val sd = if (o.ovulationSeen) 0.7 else (scatter(o) * 0.8).coerceIn(1.0, 5.0)
        var sum = 0.0
        var weight = 0.0
        for (off in -12..12) {
            val w = exp(-0.5 * (off / sd) * (off / sd))
            val before = ChronoUnit.DAYS.between(date, o.ovulation.plusDays(off.toLong())).toInt()
            sum += w * (STUDY[before] ?: 0.0)
            weight += w
        }
        return (sum / weight * 100).roundToInt()
    }

    private val STUDY = mapOf(5 to 0.10, 4 to 0.16, 3 to 0.14, 2 to 0.27, 1 to 0.31, 0 to 0.33)

    /**
     * What she may feel over the next [ahead] days, likeliest first. Each earlier cycle says yes or no only for days she
     * wrote something around: a day without a page is unknown, not "nothing". Newer cycles count more.
     */
    fun felt(days: Collection<LocalDate>, logs: List<CycleLog>, o: CycleOutlook, today: LocalDate, ahead: Int = 14): List<FeltForecast> {
        val starts = CycleMath.periods(days).map { it.start }
        val past = starts.zipWithNext().filter { (a, b) -> ChronoUnit.DAYS.between(a, b).toInt() in CycleMath.MIN_CYCLE..CycleMath.MAX_CYCLE }.takeLast(CycleMath.HISTORY)
        if (past.size < 2) return emptyList()
        val pages = logs.mapNotNull { l -> l.date?.let { it to (l.symptoms + l.feelings).filterNot { w -> w == "fine" || w == "calm" }.toSet() } }.toMap()
        val names = pages.values.flatten().groupingBy { it }.eachCount().filterValues { it >= 2 }.keys
        val dates = (0 until ahead).map { today.plusDays(it.toLong()) }
        return names.mapNotNull { name ->
            var seenMost = 0
            var of = 0
            val chances = dates.map { date ->
                val since = ChronoUnit.DAYS.between(o.lastStart, date)
                val left = ChronoUnit.DAYS.between(date, o.nextStart)
                var yes = 0.0
                var known = 0.0
                var seen = 0
                var counted = 0
                past.forEachIndexed { i, (a, b) ->
                    // The second half of a cycle follows the next period, the first half the last one.
                    val at = if (left in 0..13) b.minusDays(left) else if (left < 0) b.plusDays(-left) else a.plusDays(since)
                    val near = (-1L..1L).mapNotNull { d -> pages[at.plusDays(d)]?.let { d to (name in it) } }
                    if (near.isEmpty()) return@forEachIndexed
                    val weight = 1.0 + 0.25 * i
                    val hit = near.maxOf { (d, felt) -> if (felt) (if (d == 0L) 1.0 else 0.75) else 0.0 }
                    yes += weight * hit
                    known += weight
                    counted++
                    if (hit > 0) seen++
                }
                if (seen > seenMost) { seenMost = seen; of = counted }
                // One quiet cycle's worth of doubt keeps a few pages from sounding certain.
                DayChance(date, if (counted == 0) 0.0 else yes / (known + 1.0))
            }
            FeltForecast(name, chances, seenMost, of).takeIf { it.seen >= 2 && it.peak.chance >= 0.35 }
        }.sortedWith(compareByDescending<FeltForecast> { it.peak.chance }.thenBy { it.name })
    }

    /** Her last [last] whole cycles next to her own middle: more than a week from it stands out. */
    fun trend(cycles: List<CycleRecord>, last: Int = 6): CycleTrend? {
        val whole = cycles.filter { it.length != null }.takeLast(last)
        if (whole.size < 2) return null
        val lengths = whole.map { it.length!! }
        val middle = middle(lengths)
        return CycleTrend(
            whole.map { c ->
                val off = c.length!! - middle
                TrendPoint(c, off.roundToInt(), if (off > 7) Stands.Longer else if (off < -7) Stands.Shorter else Stands.Usual, c.length !in 24..38)
            },
            middle, lengths.max() - lengths.min(), middle(whole.map { it.period }),
        )
    }

    internal fun middle(values: List<Int>): Double = values.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0 }
}

// ------------------------------------------------------------------------------------------------ self-checks

/** An answer to a question of a check. Not answering is not a no. */
enum class Answer { Yes, No, Unsure }

/** Where a sign comes from: what she wrote, or what she answered. */
enum class SignState { Noticed, Confirmed, Rejected, Unknown }

/** [None]: not enough answered. A match is a reason to talk to a doctor, never a diagnosis, and no match rules nothing out. */
enum class Match { None, No, Some, Strong }

enum class Condition(val signs: List<String>, val wire: String) {
    Pcos(listOf("irregular", "extra_hair", "acne_lasting", "hair_thinning", "scan_ovaries"), "pcos"),
    Endometriosis(listOf("period_pain_stops_me", "pelvic_pain_long", "pain_sex", "pain_bowel", "pain_bladder", "trying_long"), "endometriosis"),
    Fibroids(listOf("heavy", "long_period", "pressure_belly", "pee_often", "back_or_bowel", "told_fibroids"), "fibroids"),
    Pmdd(listOf("mood_before", "mood_strong", "body_before", "gone_after", "gets_in_way", "most_cycles"), "pmdd"),
    HeavyPeriods(listOf("heavy", "clots_large", "soaks_hourly", "long_period", "worn_out", "breathless"), "heavy_periods"),
}

data class CheckResult(val condition: Condition, val match: Match, val signs: Map<String, SignState>, val answered: Int, val soon: Boolean)

/**
 * Self-checks with rules anyone can read, not a hidden score. They follow what doctors go by: the Rotterdam criteria for
 * PCOS, NICE NG73 for endometriosis, NICE NG88 for heavy periods and fibroids, and DSM-5 for PMDD.
 */
object CycleChecks {
    /** What her pages and dates already show, before any question is asked. */
    fun noticed(cycles: List<CycleRecord>, logs: List<CycleLog>, today: LocalDate): Set<String> = buildSet {
        val lengths = cycles.mapNotNull { it.length }.takeLast(6)
        if (lengths.size >= 3 && (lengths.count { it > 35 || it < 21 } >= 2 || lengths.max() - lengths.min() > 9)) add("irregular")
        if (cycles.takeLast(6).count { it.length != null && it.period > 7 } >= 2) add("long_period")
        val recent = logs.filter { l -> l.date?.let { ChronoUnit.DAYS.between(it, today) in 0..180 } == true }
        fun months(test: (CycleLog) -> Boolean) = recent.filter(test).mapNotNull { it.date?.let(YearMonth::from) }.toSet().size
        if (months { it.flow == "heavy" } >= 3) add("heavy")
        if (months { "acne" in it.symptoms } >= 4) add("acne_lasting")
        if (recent.count { "tired" in it.symptoms || "low_energy" in it.feelings } >= 20) add("worn_out")
        // Low moods in the week before a period and hardly any in the week after it began, in two cycles at least.
        val low = setOf("sad", "anxious", "irritable", "mood_swings")
        fun lowDays(from: LocalDate) = logs.count { l -> l.date?.let { ChronoUnit.DAYS.between(from, it) in 0..6 } == true && l.feelings.any(low::contains) }
        val starts = cycles.map { it.start }.takeLast(4)
        if (starts.drop(1).count { s -> lowDays(s.minusDays(7)) >= 3 && lowDays(s.plusDays(3)) <= 1 } >= 2) {
            add("mood_before")
            add("gone_after")
        }
    }

    /** [hormonal]: with a pill, ring or patch the bleeding says nothing about her own cycle. */
    fun result(condition: Condition, noticed: Set<String>, answers: Map<String, Answer>, hormonal: Boolean = false): CheckResult {
        val signs = condition.signs.associateWith { sign ->
            when (answers[sign]) {
                Answer.Yes -> SignState.Confirmed
                Answer.No -> SignState.Rejected
                else -> if (sign in noticed && !(hormonal && sign == "irregular")) SignState.Noticed else SignState.Unknown
            }
        }
        fun has(sign: String) = signs[sign] == SignState.Confirmed || signs[sign] == SignState.Noticed
        fun count(vararg names: String) = names.count(::has)
        val answered = signs.values.count { it != SignState.Unknown }
        val match = when (condition) {
            Condition.Pcos -> {
                // Two of three: irregular cycles, signs of more androgens, ovaries seen on a scan.
                val of = listOf(has("irregular"), count("extra_hair", "acne_lasting", "hair_thinning") > 0, has("scan_ovaries")).count { it }
                if (of >= 2) Match.Strong else if (of == 1) Match.Some else Match.No
            }
            Condition.Endometriosis -> {
                val pain = count("period_pain_stops_me", "pelvic_pain_long", "pain_sex", "pain_bowel", "pain_bladder")
                if (pain >= 2 || (pain == 1 && has("trying_long"))) Match.Strong else if (pain == 1) Match.Some else Match.No
            }
            Condition.Fibroids -> {
                val bleeding = count("heavy", "long_period") > 0
                val pressing = count("pressure_belly", "pee_often", "back_or_bowel")
                if (has("told_fibroids") || (bleeding && pressing >= 1) || pressing >= 3) Match.Strong
                else if (bleeding || pressing >= 1) Match.Some else Match.No
            }
            Condition.Pmdd -> {
                val timed = has("mood_before") && has("gone_after")
                if (timed && has("mood_strong") && has("gets_in_way") && has("most_cycles") && has("body_before")) Match.Strong
                else if (timed || (has("mood_before") && has("gets_in_way"))) Match.Some else Match.No
            }
            Condition.HeavyPeriods -> {
                val much = count("heavy", "clots_large", "soaks_hourly", "long_period")
                if (has("soaks_hourly") || much >= 2) Match.Strong else if (much == 1) Match.Some else Match.No
            }
        }
        // "No" needs most of it answered. Silence is not a no.
        val enough = answered * 2 >= condition.signs.size
        val shown = if (match == Match.No && !enough) Match.None else match
        val soon = has("soaks_hourly") || (condition == Condition.HeavyPeriods && has("breathless"))
        return CheckResult(condition, shown, signs, answered, soon)
    }
}

// ------------------------------------------------------------------------------------------------ contraception

/** Something taken or worn on a schedule. [on] days with it and [off] days without make one round. */
enum class Method(val on: Int, val off: Int) {
    Pill21(21, 7), Pill24(24, 4), Pill28(28, 0), Pill91(84, 7), MiniPill(28, 0), Ring(21, 7), Patch(21, 7), Injection(91, 0);

    /** Its name on the server and the website. */
    val wire: String get() = if (this == MiniPill) "mini_pill" else name.lowercase()
    val round: Int get() = on + off
    val daily: Boolean get() = name.startsWith("Pill") || this == MiniPill
}

data class MethodDay(val day: Int, val resting: Boolean, val nextRound: LocalDate, val changeToday: Boolean)

/** Pills left out in a row, how many hours that makes, in which week of the pack, and whether it is still going on. */
data class MissedPills(val days: List<LocalDate>, val late: Int, val week: Int, val now: Boolean)
enum class MissedStep { TakeNow, TakeNowAndBackup, SkipBreak, AskAboutEmergency }

object CycleMethods {
    /** Where [today] is in the round that began on [start]. Null before it. */
    fun day(method: Method, start: LocalDate, today: LocalDate): MethodDay? {
        val n = ChronoUnit.DAYS.between(start, today).toInt()
        if (n < 0) return null
        val at = n % method.round
        val change = when (method) {
            Method.Patch -> at == 0 || at == 7 || at == 14 || at == 21
            Method.Ring -> at == 0 || at == 21
            Method.Injection -> at == 0
            else -> at == 0
        }
        return MethodDay(at + 1, at >= method.on, today.plusDays((method.round - at).toLong()), change)
    }

    /**
     * The last time pills were left out, if it still matters: since yesterday and not made up for, or so many that extra
     * protection goes on until seven (a mini-pill: two) were taken in a row. One forgotten pill, then the next on time,
     * needs nothing. Null too while she hasn't ticked any off: a diary without ticks isn't a pack of missed pills.
     */
    fun trouble(method: Method, start: LocalDate, taken: Set<LocalDate>, today: LocalDate): MissedPills? {
        if (!method.daily) return null
        val due = (21L downTo 1L).map { today.minusDays(it) }.filter { it >= start && day(method, start, it)?.resting == false }
        val from = due.indexOfFirst { it in taken }
        if (from < 0) return null
        val end = due.indexOfLast { it !in taken }
        if (end < from) return null
        var first = end
        while (first > from + 1 && due[first - 1] !in taken) first--
        val days = due.subList(first, end + 1)
        val since = due.size - 1 - end + if (today in taken) 1 else 0
        val now = since == 0
        // Every pill left out makes the gap a day longer.
        val late = days.size * 24
        val matters = now || (if (method == Method.MiniPill) since < 2 else days.size >= 2 && since < 7)
        return if (matters) MissedPills(days, late, ((day(method, start, days.first())?.day ?: 1) - 1) / 7 + 1, now) else null
    }

    /**
     * What to do about a daily pill that is [late] hours late, in week [week] of the pack, following the FSRH's rules. The
     * leaflet of her own pill comes first, and the screen says so.
     */
    fun missed(method: Method, late: Int, week: Int, sexLast5Days: Boolean): Set<MissedStep> = buildSet {
        if (!method.daily) return@buildSet
        add(MissedStep.TakeNow)
        if (method == Method.MiniPill) {
            if (late >= 3) {
                add(MissedStep.TakeNowAndBackup)
                if (sexLast5Days) add(MissedStep.AskAboutEmergency)
            }
        } else if (late >= 48) {
            add(MissedStep.TakeNowAndBackup)
            if (week >= 3) add(MissedStep.SkipBreak)
            if (week <= 1 && sexLast5Days) add(MissedStep.AskAboutEmergency)
        }
    }
}

// ------------------------------------------------------------------------------------------------ pregnancy

data class Contraction(val start: Instant, val seconds: Int)
data class LabourPattern(val every: Duration, val lasting: Int, val time: Boolean)

object PregnancyTools {
    /** About how long (cm) and heavy (g) a baby is in a week: head to bottom until 19, head to heel from 20. */
    fun size(week: Int): Pair<Double, Int>? = SIZES[week]

    private val SIZES = mapOf(
        6 to (0.5 to 1), 7 to (1.0 to 1), 8 to (1.6 to 1), 9 to (2.3 to 2), 10 to (3.1 to 4), 11 to (4.1 to 7), 12 to (5.4 to 14), 13 to (7.4 to 23),
        14 to (8.7 to 43), 15 to (10.1 to 70), 16 to (11.6 to 100), 17 to (13.0 to 140), 18 to (14.2 to 190), 19 to (15.3 to 240),
        20 to (25.6 to 300), 21 to (26.7 to 360), 22 to (27.8 to 430), 23 to (28.9 to 500), 24 to (30.0 to 600), 25 to (34.6 to 660),
        26 to (35.6 to 760), 27 to (36.6 to 875), 28 to (37.6 to 1005), 29 to (38.6 to 1153), 30 to (39.9 to 1319), 31 to (41.1 to 1502),
        32 to (42.4 to 1702), 33 to (43.7 to 1918), 34 to (45.0 to 2146), 35 to (46.2 to 2383), 36 to (47.4 to 2622), 37 to (48.6 to 2859),
        38 to (49.8 to 3083), 39 to (50.7 to 3288), 40 to (51.2 to 3462), 41 to (51.7 to 3597), 42 to (52.0 to 3685),
    )

    /** From dates to the first day of the last period: a due date, or the day of the transfer of an embryo of [age] days. */
    fun fromDue(due: LocalDate): LocalDate = due.minusDays(280)
    fun fromTransfer(day: LocalDate, age: Int): LocalDate = day.minusDays(14L + age)

    /** From the last hour: about every five minutes, a minute long, for an hour is when most clinics want a call. */
    fun labour(all: List<Contraction>, now: Instant): LabourPattern? {
        val list = all.filter { Duration.between(it.start, now) in Duration.ZERO..Duration.ofMinutes(75) }.sortedBy { it.start }
        if (list.size < 3) return null
        val gaps = list.zipWithNext { a, b -> Duration.between(a.start, b.start).seconds }
        val every = Duration.ofSeconds(gaps.average().toLong())
        val lasting = list.map { it.seconds }.average().roundToInt()
        val span = Duration.between(list.first().start, list.last().start)
        return LabourPattern(every, lasting, every <= Duration.ofMinutes(5).plusSeconds(30) && lasting >= 50 && span >= Duration.ofMinutes(55))
    }

    /** Ten movements within two hours, from week 28. Longer than that, or fewer than usual: call, don't wait. */
    fun movementsLow(count: Int, since: Duration): Boolean = count < 10 && since >= Duration.ofHours(2)
}

// ------------------------------------------------------------------------------------------------ month, stories, journeys

data class MonthSummary(
    val month: YearMonth, val pages: Int, val periodDays: Int, val top: List<Pair<String, Int>>, val feelings: List<Pair<String, Int>>,
    val sleep: Double?, val water: Double?, val active: Int, val cycle: CycleRecord?, val before: CycleRecord?,
)

/** Something to read. [for_]: symptoms, feelings, phases or goals it is about. */
data class Story(val id: String, val topics: Set<String>, val goals: Set<String> = emptySet())
data class Journey(val id: String, val sessions: Int)
data class JourneyState(val done: Int, val open: Boolean, val opensAt: LocalDateTime?)

object CycleDaily {
    fun month(month: YearMonth, days: Collection<LocalDate>, logs: List<CycleLog>, cycles: List<CycleRecord>): MonthSummary {
        val pages = logs.filter { l -> l.date?.let { YearMonth.from(it) == month } == true && !l.isEmpty }
        fun most(pick: (CycleLog) -> List<String>) = pages.flatMap(pick).filterNot { it == "fine" }.groupingBy { it }.eachCount().toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).take(5)
        val ended = cycles.filter { c -> c.length != null && YearMonth.from(c.start.plusDays(c.length.toLong())) == month }
        val cycle = ended.lastOrNull()
        return MonthSummary(
            month, pages.size, days.count { YearMonth.from(it) == month }, most { it.symptoms }, most { it.feelings },
            pages.mapNotNull { it.sleep }.takeIf { it.isNotEmpty() }?.average(), pages.mapNotNull { it.water }.takeIf { it.isNotEmpty() }?.average(),
            pages.count { p -> p.activity.any { it != "rest" } }, cycle, cycles.getOrNull(cycles.indexOf(cycle) - 1).takeIf { cycle != null },
        )
    }

    /**
     * Today's stories: about what she wrote today first, then what she may feel, where she is in her cycle and what she
     * tracks for. One she read in the last month waits. The same all day, and new tomorrow.
     */
    fun stories(all: List<Story>, today: LocalDate, goal: String, phase: CyclePhase?, log: CycleLog?, soon: List<FeltForecast>, read: Map<String, LocalDate>, count: Int = 5): List<Story> {
        val now = (log?.symptoms.orEmpty() + log?.feelings.orEmpty()).toSet()
        val likely = soon.filter { it.days.firstOrNull()?.let { d -> d.chance >= 0.35 } == true }.map { it.name }.toSet()
        fun score(s: Story): Int {
            if (s.goals.isNotEmpty() && goal !in s.goals) return -1
            var n = 1
            n += 6 * s.topics.count(now::contains)
            n += 4 * s.topics.count(likely::contains)
            if (phase != null && phase.name.lowercase() in s.topics) n += 3
            if (goal in s.goals) n += 2
            val last = read[s.id]
            if (last != null && last != today && ChronoUnit.DAYS.between(last, today) < 30) n -= 20
            return n
        }
        // A quiet shuffle that depends only on the date, so equal ones take turns.
        fun turn(s: Story) = (s.id + today.toEpochDay()).hashCode() and 0xffff
        return all.map { it to score(it) }.filter { it.second > 0 || it.second in -19..-10 }
            .sortedWith(compareByDescending<Pair<Story, Int>> { it.second }.thenBy { turn(it.first) }).map { it.first }.take(count)
    }

    /** One session a day: the next opens at midnight after the last was finished. */
    fun journey(j: Journey, finished: List<LocalDateTime>, now: LocalDateTime): JourneyState {
        val done = finished.size.coerceAtMost(j.sessions)
        if (done >= j.sessions) return JourneyState(done, open = false, opensAt = null)
        val opens = finished.maxOrNull()?.toLocalDate()?.plusDays(1)?.atStartOfDay()
        return if (opens == null || !now.isBefore(opens)) JourneyState(done, true, null) else JourneyState(done, false, opens)
    }
}
