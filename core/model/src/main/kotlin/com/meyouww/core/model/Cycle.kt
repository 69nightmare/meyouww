package com.meyouww.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * One person's period tracker as the server returns it: hers, or her girlfriend's when she
 * shares it. [status] is "ok", "not_set_up" (nothing yet) or "not_shared" (not, or no longer,
 * shared with you).
 */
@Serializable
data class CycleInfo(
    val status: String = "ok",
    val mine: Boolean = true,
    val owner: PersonCard? = null,
    @SerialName("set_up") val setUp: Boolean = false,
    /** What she said when she started: days from one period to the next, and how long one lasts. */
    @SerialName("cycle_days") val cycleDays: Int = CycleMath.DEFAULT_CYCLE,
    @SerialName("period_days") val periodDays: Int = CycleMath.DEFAULT_PERIOD,
    val days: List<CycleMark> = emptyList(),
    /** The boyfriend she shares it with, if she does (only on her own). */
    @SerialName("shared_with") val sharedWith: PersonCard? = null,
    @SerialName("partner_edits") val partnerEdits: Boolean = false,
) {
    val dates: Set<LocalDate> get() = days.mapNotNullTo(HashSet()) { it.date }
}

/** A day marked as a period day, and who marked it (her, or her boyfriend for her). */
@Serializable
data class CycleMark(
    val day: String,
    @SerialName("by_owner") val byOwner: Boolean = true,
    @SerialName("marked_by") val markedBy: PersonCard? = null,
) {
    val date: LocalDate? get() = runCatching { LocalDate.parse(day) }.getOrNull()
}

/** Where in the cycle a day falls. [Late] is after the expected start with no period marked yet. */
enum class CyclePhase { Period, Follicular, Fertile, Luteal, Late }

/** What the marked days say about now and next. */
data class CycleOutlook(
    /** The first day of the latest period. */
    val lastStart: LocalDate,
    /** Days from one period to the next, as used for the dates below. */
    val cycleDays: Int,
    /** How long a period lasts, as used for the dates below. */
    val periodDays: Int,
    /** True once there are [CycleMath.LEARN_AFTER] cycles to learn from: the numbers are hers, not the setup's. */
    val learned: Boolean,
    /** Her recent cycle lengths, oldest first (at most [CycleMath.HISTORY]). */
    val recentCycles: List<Int>,
    /** Today's day of the cycle, from 1. */
    val day: Int,
    val phase: CyclePhase,
    val nextStart: LocalDate,
    val nextEnd: LocalDate,
    /** Days until [nextStart]; 0 or less once it's due. */
    val daysUntil: Int,
    /** Days past [nextStart] with no period marked (0 when not late). */
    val lateBy: Int,
    val ovulation: LocalDate,
    val fertileFrom: LocalDate,
    val fertileTo: LocalDate,
    /** The next period may come this many days earlier or later than [nextStart]. */
    val spread: Int = 3,
    /** Ovulation was seen this cycle, in a test or the temperature: the dates after it follow from that. */
    val ovulationSeen: Boolean = false,
    /** Days from ovulation to the period: hers where it is known, else the usual 14. */
    val luteal: Int = CycleMath.LUTEAL,
    /** On hormonal birth control there is usually no ovulation: only bleeding, and the days between. */
    val hormonal: Boolean = false,
) {
    /** Day of the cycle on which the fertile window starts and ovulation falls (for the ring). */
    val fertileFromDay: Int get() = ChronoUnit.DAYS.between(lastStart, fertileFrom).toInt() + 1
    /** How long this cycle is expected to be. Not always [cycleDays]: ovulation seen early or late moves its end. */
    val thisCycle: Int get() = ChronoUnit.DAYS.between(lastStart, nextStart).toInt()
    val ovulationDay: Int get() = ChronoUnit.DAYS.between(lastStart, ovulation).toInt() + 1

    /** Where [date] falls in this cycle (before [lastStart] counts as unknown: null). */
    fun phaseOn(date: LocalDate): CyclePhase? {
        if (date.isBefore(lastStart)) return null
        val k = ChronoUnit.DAYS.between(lastStart, date).toInt() + 1
        return when {
            k <= periodDays -> CyclePhase.Period
            hormonal -> if (date.isBefore(nextStart)) CyclePhase.Follicular else CyclePhase.Late
            !date.isBefore(fertileFrom) && !date.isAfter(fertileTo) -> CyclePhase.Fertile
            date.isBefore(fertileFrom) -> CyclePhase.Follicular
            date.isBefore(nextStart) -> CyclePhase.Luteal
            else -> CyclePhase.Late
        }
    }

    /** The same dates for someone on hormonal birth control. */
    fun hormonal(today: LocalDate): CycleOutlook = copy(hormonal = true).let { it.copy(phase = if (phase == CyclePhase.Period) phase else it.phaseOn(today) ?: phase) }

    /** Is [date] one of the days the next period is expected (this cycle's or the one after)? */
    fun expectedOn(date: LocalDate): Boolean {
        var start = nextStart
        repeat(2) {
            val end = start.plusDays((periodDays - 1).toLong())
            if (!date.isBefore(start) && !date.isAfter(end)) return true
            start = start.plusDays(cycleDays.toLong())
        }
        return false
    }
}

/**
 * The cycle maths. For the first months it uses what she said at setup; once she has marked
 * [LEARN_AFTER] whole cycles it uses the average of her own recent ones instead.
 */
object CycleMath {
    const val DEFAULT_CYCLE = 28
    const val DEFAULT_PERIOD = 5
    const val MIN_CYCLE = 18
    const val MAX_CYCLE = 60
    const val MIN_PERIOD = 1
    const val MAX_PERIOD = 14

    /** Whole cycles needed before predictions come from her own data. */
    const val LEARN_AFTER = 3

    /** How many recent cycles the averages look at. */
    const val HISTORY = 6

    /** Ovulation is about this many days before the next period; the fertile window is the 5 days before it and the day itself. */
    const val LUTEAL = 14
    const val FERTILE_BEFORE = 5

    /**
     * Marked days as periods: runs of days, where a single unmarked day inside a run (a day
     * she forgot to tap) doesn't split it.
     */
    fun periods(days: Collection<LocalDate>): List<ClosedRange<LocalDate>> {
        val sorted = days.toSortedSet().toList()
        if (sorted.isEmpty()) return emptyList()
        val runs = mutableListOf<ClosedRange<LocalDate>>()
        var start = sorted.first()
        var end = start
        for (day in sorted.drop(1)) {
            if (ChronoUnit.DAYS.between(end, day) <= 2) {
                end = day
            } else {
                runs += start..end
                start = day
                end = day
            }
        }
        runs += start..end
        return runs
    }

    /** The newer a cycle, the more it says about the next one. */
    private fun recent(lengths: List<Int>): Int {
        val weights = lengths.indices.sumOf { it + 1 }
        return Math.floor(lengths.withIndex().sumOf { (i, n) -> n * (i + 1) }.toDouble() / weights + 0.5).toInt()
    }

    /**
     * What [days] say as of [today], with [setupCycle] and [setupPeriod] until there's enough of her own. [logs]: a
     * positive ovulation test or a temperature rise in them moves the dates. Null with no days.
     */
    fun outlook(days: Collection<LocalDate>, setupCycle: Int, setupPeriod: Int, today: LocalDate, logs: List<CycleLog> = emptyList()): CycleOutlook? {
        val runs = periods(days.filter { !it.isAfter(today.plusDays(1)) })
        if (runs.isEmpty()) return null
        val starts = runs.map { it.start }
        val cycles = starts.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
            .filter { it in MIN_CYCLE..MAX_CYCLE }
            .takeLast(HISTORY)
        val learned = cycles.size >= LEARN_AFTER
        // Whole periods only: the latest may still be going on.
        val lengths = runs.dropLast(1).map { ChronoUnit.DAYS.between(it.start, it.endInclusive).toInt() + 1 }
            .filter { it in MIN_PERIOD..MAX_PERIOD }
            .takeLast(HISTORY)
        val cycleDays = (if (learned) recent(CycleInsights.usual(cycles)) else setupCycle).coerceIn(MIN_CYCLE, MAX_CYCLE)
        val periodDays = (if (lengths.size >= LEARN_AFTER) lengths.average().roundToInt() else setupPeriod).coerceIn(MIN_PERIOD, MAX_PERIOD)

        val lastStart = starts.last()
        val day = ChronoUnit.DAYS.between(lastStart, today).toInt() + 1
        // Never before the period has ended, however short the cycle.
        val earliest = lastStart.plusDays(periodDays.toLong())
        // How long after ovulation the period came, where both are known.
        val after = starts.zipWithNext { a, b -> CycleInsights.seenOvulation(logs, a, b)?.let { ChronoUnit.DAYS.between(it, b).toInt() } ?: 0 }
            .filter { it in 9..17 }.takeLast(HISTORY)
        val luteal = if (after.isEmpty()) LUTEAL else after.average().roundToInt()
        val seen = CycleInsights.seenOvulation(logs, lastStart, today.plusDays(1))?.takeIf { !it.isBefore(earliest) }
        // Seen this time: the period follows it, whatever the calendar says.
        val nextStart = seen?.plusDays(luteal.toLong()) ?: lastStart.plusDays(cycleDays.toLong())
        val nextEnd = nextStart.plusDays((periodDays - 1).toLong())
        val daysUntil = ChronoUnit.DAYS.between(today, nextStart).toInt()
        val lateBy = (-daysUntil).coerceAtLeast(0)
        val ovulation = seen ?: maxOf(nextStart.minusDays(luteal.toLong()), earliest)
        val fertileFrom = maxOf(ovulation.minusDays(FERTILE_BEFORE.toLong()), earliest)
        // How far off it may be: what her cycles usually differ by, at least a day; less once ovulation was seen.
        val spread = when {
            seen != null -> 1
            learned -> CycleInsights.usual(cycles).let { (it.max() - it.min() + 1) / 2 }.coerceIn(1, 7)
            else -> 3
        }
        val outlook = CycleOutlook(
            lastStart = lastStart,
            cycleDays = cycleDays,
            periodDays = periodDays,
            learned = learned,
            recentCycles = cycles,
            day = day,
            phase = CyclePhase.Period,
            nextStart = nextStart,
            nextEnd = nextEnd,
            daysUntil = daysUntil,
            lateBy = lateBy,
            ovulation = ovulation,
            fertileFrom = fertileFrom,
            fertileTo = ovulation,
            spread = spread,
            ovulationSeen = seen != null,
            luteal = luteal,
        )
        // Today's phase: a period still being marked counts as the period.
        val inLatestRun = !today.isAfter(runs.last().endInclusive)
        val phase = if (inLatestRun) CyclePhase.Period else outlook.phaseOn(today) ?: CyclePhase.Follicular
        return outlook.copy(phase = phase)
    }

    /** Days before the expected start that the reminder comes. */
    const val REMIND_BEFORE = 2

    /**
     * The days to mark when she tells us her last period ran from [start] to [end] ([end] null:
     * still going): every day between, none after [today], at most [MAX_PERIOD] days.
     */
    fun rangeDays(start: LocalDate, end: LocalDate?, today: LocalDate): List<LocalDate> {
        val last = minOf(end ?: today, today, start.plusDays((MAX_PERIOD - 1).toLong()))
        if (last.isBefore(start)) return listOf(start).filter { !it.isAfter(today) }
        return generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
    }

    /**
     * The day of the next reminder, [REMIND_BEFORE] days before a period: the expected [nextStart],
     * or a later one a whole [cycleDays] on, whichever is the first on or after [notBefore].
     */
    fun reminderDay(nextStart: LocalDate, cycleDays: Int, notBefore: LocalDate): LocalDate {
        val step = cycleDays.coerceIn(MIN_CYCLE, MAX_CYCLE).toLong()
        var start = nextStart
        while (start.minusDays(REMIND_BEFORE.toLong()).isBefore(notBefore)) start = start.plusDays(step)
        return start.minusDays(REMIND_BEFORE.toLong())
    }

    /** The days to mark when she tells us her last period started on [start]: [periodDays] days, none after [today]. */
    fun setupDays(start: LocalDate, periodDays: Int, today: LocalDate): List<LocalDate> =
        (0 until periodDays.coerceIn(MIN_PERIOD, MAX_PERIOD)).map { start.plusDays(it.toLong()) }.filter { !it.isAfter(today) }
}
