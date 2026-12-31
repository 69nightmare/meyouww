package com.meyouww.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What she wrote down for one day. All of it is hers: a partner she shares her dates with never gets any of this.
 * The words are the ones in [CycleWords], the same on the website (web/cycle-log.mjs).
 */
@Serializable
data class CycleLog(
    val day: String,
    /** How strong: spotting (not a period day), light, medium or heavy. */
    val flow: String? = null,
    val feelings: List<String> = emptyList(),
    val symptoms: List<String> = emptyList(),
    val discharge: String? = null,
    val sex: List<String> = emptyList(),
    /** Test strips: positive or negative; a pregnancy test may be faint. */
    val ovulation: String? = null,
    val pregnancy: String? = null,
    val pill: Boolean = false,
    val activity: List<String> = emptyList(),
    val life: List<String> = emptyList(),
    /** Glasses of water, hours of sleep, waking temperature in °C and weight in kg. */
    val water: Int? = null,
    val sleep: Double? = null,
    val temperature: Double? = null,
    val weight: Double? = null,
    val note: String? = null,
) {
    val date: LocalDate? get() = runCatching { LocalDate.parse(day) }.getOrNull()
    val isEmpty: Boolean get() = this == CycleLog(day)
}

/** What can be written down, in the order it is shown. */
object CycleWords {
    val flow = listOf("spotting", "light", "medium", "heavy")
    val feelings = listOf("calm", "happy", "energetic", "playful", "loved", "sad", "anxious", "irritable", "mood_swings", "low_energy", "foggy", "confident", "angry", "lonely", "numb")
    val symptoms = listOf(
        "fine", "cramps", "headache", "backache", "tender_breasts", "bloating", "acne", "tired", "nausea", "cravings", "poor_sleep", "dizzy",
        "hot_flushes", "constipation", "diarrhoea", "pelvic_pain", "joint_pain", "night_sweats", "swollen_legs", "heartburn", "itching", "dry",
    )
    val discharge = listOf("none", "sticky", "creamy", "watery", "egg_white", "unusual")
    val sex = listOf("none", "protected", "unprotected", "high_drive", "low_drive")
    val ovulation = listOf("positive", "negative")
    val pregnancy = listOf("positive", "faint", "negative")
    val activity = listOf("rest", "walk", "yoga", "gym", "run", "dance", "swim", "cycling")
    val life = listOf("travel", "stress", "ill", "alcohol", "meditation", "smoking", "late_night")
    val goals = listOf("track", "conceive", "contraception", "pregnant")
}

/** Her pill, ring or patch: which one, the day this round began and the time she wants to be reminded at. */
@Serializable
data class CyclePlan(val type: String, val start: String, val at: String = "21:00") {
    val method: Method? get() = Method.entries.firstOrNull { it.wire == type }
    val from: LocalDate? get() = runCatching { LocalDate.parse(start) }.getOrNull()
    val time: LocalTime get() = runCatching { LocalTime.parse(at) }.getOrDefault(LocalTime.of(21, 0))
}

/** What the cycle pages keep besides the diary. Hers alone, too. */
@Serializable
data class CycleExtras(
    val method: CyclePlan? = null,
    /** Her answers in the self-checks: yes, no or unsure for each sign. */
    val checks: Map<String, String> = emptyMap(),
    /** The day she read a story last. */
    val read: Map<String, String> = emptyMap(),
    val saved: List<String> = emptyList(),
    /** When she finished the sessions of a course, on her clock. */
    val journeys: Map<String, List<String>> = emptyMap(),
    /** Parts of the page she doesn't want to see. */
    val hidden: List<String> = emptyList(),
) {
    val answers: Map<String, Answer> get() = checks.mapNotNull { (k, v) -> Answer.entries.firstOrNull { it.name.lowercase() == v }?.let { k to it } }.toMap()
    val lastRead: Map<String, LocalDate> get() = read.mapNotNull { (k, v) -> runCatching { k to LocalDate.parse(v) }.getOrNull() }.toMap()
    fun finished(journey: String): List<LocalDateTime> = journeys[journey].orEmpty().mapNotNull { runCatching { LocalDateTime.parse(it) }.getOrNull() }
}

/** Everything she keeps besides the period days, as the server returns it. */
@Serializable
data class CycleDiary(
    /** What she tracks for: see [CycleWords.goals]. */
    val goal: String = "track",
    /** Pregnant: the first day of her last period, which weeks are counted from. */
    val since: String? = null,
    val logs: List<CycleLog> = emptyList(),
    val extras: CycleExtras = CycleExtras(),
) {
    val pregnantSince: LocalDate? get() = since?.takeIf { goal == "pregnant" }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}

/** One cycle, for the history: [length] is null while it is still going. */
data class CycleRecord(val start: LocalDate, val period: Int, val length: Int?, val ovulation: LocalDate?)

/** Something she logged at the same point of [times] of her last [of] cycles. */
data class CycleExpected(val name: String, val times: Int, val of: Int)

/** How often something was logged, in all and in each part of the cycle. */
data class CyclePattern(val name: String, val total: Int, val parts: Map<CyclePhase, Int>)

enum class PregnancyChance { Low, Medium, High, Peak }

/** Things worth asking a doctor about. */
enum class CycleSign(val wire: String) { Short("short"), Long("long"), Varied("varied"), LongPeriod("long_period"), Spotting("spotting"), Late("late") }

data class PregnancyWeek(val week: Int, val day: Int, val due: LocalDate, val left: Int, val trimester: Int)

/** What the days and logs together say. web/cycle.mjs does the same, and scripts/cycle_cases.json checks both. */
object CycleInsights {
    private fun Long.days() = LocalDate.ofEpochDay(this)

    /**
     * Ovulation seen in what was logged from [from] until before [to], or null. A positive test comes about a day before
     * it. Without one, the temperature tells afterwards: three days in a row at least 0.2 above the highest of the six before.
     */
    fun seenOvulation(logs: List<CycleLog>, from: LocalDate, to: LocalDate): LocalDate? {
        val here = logs.mapNotNull { l -> l.date?.takeIf { !it.isBefore(from) && it.isBefore(to) }?.let { it to l } }.sortedBy { it.first }
        here.firstOrNull { it.second.ovulation == "positive" }?.let { return it.first.plusDays(1) }
        val t = here.filter { (it.second.temperature ?: 0.0) > 0 }
        for (i in 6 until t.size - 2) {
            val low = t.subList(i - 6, i).maxOf { it.second.temperature!! }
            val up = t.subList(i, i + 3)
            if (up.all { ((it.second.temperature!! - low) * 100).roundToInt() >= 20 } && ChronoUnit.DAYS.between(up[0].first, up[2].first) <= 3) return up[0].first.minusDays(1)
        }
        return null
    }

    /** Leaves out the odd one: a cycle more than nine days from the middle of the others, once there are four. */
    fun usual(lengths: List<Int>): List<Int> {
        if (lengths.size < 4) return lengths
        val s = lengths.sorted()
        val middle = if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
        return lengths.filter { abs(it - middle) <= 9 }
    }

    /** Each cycle so far, oldest first; the last one is still going. */
    fun history(days: Collection<LocalDate>, logs: List<CycleLog>, today: LocalDate): List<CycleRecord> {
        val runs = CycleMath.periods(days.filter { !it.isAfter(today.plusDays(1)) })
        return runs.mapIndexed { i, run ->
            val next = runs.getOrNull(i + 1)?.start
            CycleRecord(
                run.start,
                ChronoUnit.DAYS.between(run.start, run.endInclusive).toInt() + 1,
                next?.let { ChronoUnit.DAYS.between(run.start, it).toInt() },
                seenOvulation(logs, run.start, next ?: today.plusDays(1)),
            )
        }
    }

    /** The chance of pregnancy on [date], from how many days before ovulation it is. An estimate, never birth control. */
    fun chance(o: CycleOutlook, date: LocalDate): PregnancyChance = when (ChronoUnit.DAYS.between(date, o.ovulation).toInt()) {
        in 0..2 -> PregnancyChance.Peak
        in 3..5 -> PregnancyChance.High
        -1, in 6..8 -> PregnancyChance.Medium
        else -> PregnancyChance.Low
    }

    /** What she may feel on [date]: logged at the same point of at least two earlier cycles, the most frequent first. */
    fun expected(days: Collection<LocalDate>, logs: List<CycleLog>, o: CycleOutlook, date: LocalDate): List<CycleExpected> {
        val starts = CycleMath.periods(days).map { it.start.toEpochDay() }
        val d = date.toEpochDay()
        val k = d - o.lastStart.toEpochDay()
        val left = o.nextStart.toEpochDay() - d
        // Near the end of a cycle, count back from the next period: that is what these feelings follow.
        val end = left in 0..8
        val past = starts.zipWithNext().filter { (a, b) -> b - a in CycleMath.MIN_CYCLE.toLong()..CycleMath.MAX_CYCLE.toLong() }.takeLast(CycleMath.HISTORY)
        if (past.size < 2) return emptyList()
        val seen = HashMap<String, Int>()
        for ((a, b) in past) {
            val at = if (end) b - left else a + k
            logs.filter { l -> l.date?.toEpochDay()?.let { n -> n >= a && n < b + (if (end) 1 else 0) && abs(n - at) <= 1 } == true }
                .flatMap { it.symptoms + it.feelings }.filter { it != "fine" }.toSet()
                .forEach { seen.merge(it, 1, Int::plus) }
        }
        return seen.filter { it.value >= 2 && it.value * 2 >= past.size }.map { CycleExpected(it.key, it.value, past.size) }
            .sortedWith(compareByDescending<CycleExpected> { it.times }.thenBy { it.name }).take(4)
    }

    /** How often something was logged in each part of the cycle, over the cycles so far, the most frequent first. */
    fun patterns(days: Collection<LocalDate>, logs: List<CycleLog>, o: CycleOutlook): List<CyclePattern> {
        val runs = CycleMath.periods(days)
        val count = HashMap<String, MutableMap<CyclePhase, Int>>()
        for (l in logs) {
            val n = l.date ?: continue
            val i = runs.indexOfLast { !it.start.isAfter(n) }
            if (i < 0) continue
            val a = runs[i].start
            val seen = if (i == runs.lastIndex) o.ovulation else runs[i + 1].start.let { b -> seenOvulation(logs, a, b) ?: b.minusDays(o.luteal.toLong()) }
            val part = when {
                !n.isAfter(runs[i].endInclusive) -> CyclePhase.Period
                !n.isBefore(seen.minusDays(CycleMath.FERTILE_BEFORE.toLong())) && !n.isAfter(seen) -> CyclePhase.Fertile
                n.isBefore(seen) -> CyclePhase.Follicular
                else -> CyclePhase.Luteal
            }
            (l.symptoms + l.feelings).filter { it != "fine" }.forEach { count.getOrPut(it) { HashMap() }.merge(part, 1, Int::plus) }
        }
        return count.map { (name, parts) -> CyclePattern(name, parts.values.sum(), parts) }
            .sortedWith(compareByDescending<CyclePattern> { it.total }.thenBy { it.name }).take(6)
    }

    /**
     * Things worth asking a doctor about, from her last six whole cycles. The limits are those gynaecologists use (FIGO):
     * 24 to 38 days from one period to the next, a period of at most 8 days, and cycles that differ by at most 9 days.
     */
    fun signs(cycles: List<CycleRecord>, logs: List<CycleLog>, o: CycleOutlook?, today: LocalDate): List<CycleSign> {
        val lengths = cycles.mapNotNull { it.length }.filter { it <= 90 }.takeLast(CycleMath.HISTORY)
        val between = logs.count { l ->
            val n = l.date
            l.flow == "spotting" && n != null && ChronoUnit.DAYS.between(n, today) <= 90 &&
                cycles.none { c -> ChronoUnit.DAYS.between(c.start, n) in -2L..(c.period + 1L) }
        }
        return buildList {
            if (lengths.count { it < 24 } >= 2) add(CycleSign.Short)
            if (lengths.count { it > 38 } >= 2) add(CycleSign.Long)
            if (lengths.size >= 3 && lengths.max() - lengths.min() > 9) add(CycleSign.Varied)
            if (cycles.takeLast(CycleMath.HISTORY).count { it.period > 8 } >= 2) add(CycleSign.LongPeriod)
            if (between >= 3) add(CycleSign.Spotting)
            if (o != null && o.lateBy >= 7) add(CycleSign.Late)
        }
    }

    /** Pregnancy, counted from the first day of the last period: weeks and days, and the due date 280 days on. */
    fun pregnancy(since: LocalDate, today: LocalDate): PregnancyWeek {
        val n = ChronoUnit.DAYS.between(since, today).toInt()
        val w = Math.floorDiv(n, 7)
        return PregnancyWeek(w, n - w * 7, since.plusDays(280), (280 - n).coerceAtLeast(0), if (w < 13) 1 else if (w < 28) 2 else 3)
    }
}
