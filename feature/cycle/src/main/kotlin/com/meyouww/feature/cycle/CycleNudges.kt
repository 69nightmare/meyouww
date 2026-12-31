package com.meyouww.feature.cycle

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.model.CycleMethods
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePlan
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The reminders she can add to the one before her period. All off until she turns them on, and on this phone only. */
enum class CycleNudge(val title: Int, val detail: Int, internal val words: Int, internal val body: Int, internal val hour: Int) {
    Fertile(R.string.nudge_fertile, R.string.nudge_fertile_detail, R.string.nudge_fertile_title, R.string.nudge_open, 9),
    Late(R.string.nudge_late, R.string.nudge_late_detail, R.string.nudge_late_title, R.string.nudge_open, 9),
    Log(R.string.nudge_log, R.string.nudge_log_detail, R.string.nudge_log_title, R.string.nudge_open, 20),
    Pill(R.string.nudge_pill, R.string.nudge_pill_detail, R.string.nudge_pill_title, R.string.nudge_pill_body, 21),
    Water(R.string.nudge_water, R.string.nudge_water_detail, R.string.nudge_water_title, R.string.nudge_water_body, 10),
}

object CycleNudges {
    private const val KIND = "kind"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(CycleRepository.PREFS, Context.MODE_PRIVATE)
    private fun work(nudge: CycleNudge) = "cycle-nudge-" + nudge.name.lowercase()

    fun on(context: Context): Set<CycleNudge> = CycleNudge.entries.filterTo(LinkedHashSet()) { prefs(context).getBoolean("nudge_" + it.name, false) }

    fun set(context: Context, nudge: CycleNudge, on: Boolean) {
        prefs(context).edit().putBoolean("nudge_" + nudge.name, on).apply()
        if (on) book(context, nudge) else WorkManager.getInstance(context).cancelUniqueWork(work(nudge))
    }

    /** Remembers the dates the reminders need, whenever they change. [outlook] null: none (nothing marked, or pregnant). */
    fun remember(context: Context, outlook: CycleOutlook?, writtenToday: Boolean, takenToday: Boolean = false, plan: CyclePlan? = null) {
        prefs(context).edit()
            .putString("nudge_fertile", outlook?.fertileFrom?.toString()).putString("nudge_next", outlook?.nextStart?.toString())
            .putInt("nudge_cycle", outlook?.cycleDays ?: 0)
            .apply { if (writtenToday) putString("nudge_written", LocalDate.now().toString()) }
            .putString("nudge_taken", if (takenToday) LocalDate.now().toString() else null)
            .putString("plan", plan?.let { it.type + "|" + it.start + "|" + it.at })
            .apply()
        on(context).forEach { book(context, it) }
    }

    private fun day(context: Context, key: String) = prefs(context).getString(key, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** The next day this one is for, on or after [from]; null when there is none to wait for. */
    internal fun next(nudge: CycleNudge, fertile: LocalDate?, next: LocalDate?, cycle: Int, from: LocalDate): LocalDate? = when (nudge) {
        CycleNudge.Log, CycleNudge.Pill, CycleNudge.Water -> from
        // Once, the day after it was due: a new period moves the date on.
        CycleNudge.Late -> next?.plusDays(1)?.takeIf { !it.isBefore(from) }
        CycleNudge.Fertile -> fertile?.let { first -> if (cycle < 18) first.takeIf { !it.isBefore(from) } else generateSequence(first) { it.plusDays(cycle.toLong()) }.first { !it.isBefore(from) } }
    }

    /** Every two hours from ten in the morning until eight in the evening. */
    internal fun nextWater(now: LocalDateTime): LocalDateTime =
        (10..20 step 2).map { now.toLocalDate().atTime(it, 0) }.firstOrNull { it.isAfter(now) } ?: now.toLocalDate().plusDays(1).atTime(10, 0)

    /**
     * The next time to remind her of her pill, ring or patch: on days it is due, at her time, and once more half an hour
     * later while a pill isn't ticked off. Without a plan: every day at nine in the evening.
     */
    internal fun nextPill(plan: CyclePlan?, taken: LocalDate?, now: LocalDateTime): LocalDateTime {
        val at = plan?.time ?: LocalTime.of(21, 0)
        val method = plan?.method
        val start = plan?.from
        fun due(d: LocalDate) = if (method == null || start == null) true else CycleMethods.day(method, start, d)?.let { if (method.daily) !it.resting else it.changeToday } == true
        return generateSequence(now.toLocalDate()) { it.plusDays(1) }.take(400).filter(::due)
            .flatMap { d -> if (d == taken) emptyList() else if (method?.daily != false) listOf(d.atTime(at), d.atTime(at).plusMinutes(30)) else listOf(d.atTime(at)) }
            .firstOrNull { it.isAfter(now) } ?: now.plusDays(1)
    }

    private fun plan(context: Context): CyclePlan? = prefs(context).getString("plan", null)?.split('|')?.takeIf { it.size == 3 }?.let { (type, start, at) -> CyclePlan(type, start, at) }

    internal fun book(context: Context, nudge: CycleNudge) {
        val manager = WorkManager.getInstance(context)
        val at = LocalTime.of(nudge.hour, 0)
        val now = LocalDateTime.now()
        val time = when (nudge) {
            CycleNudge.Water -> nextWater(now)
            CycleNudge.Pill -> nextPill(plan(context), day(context, "nudge_taken"), now)
            else -> {
                val from = if (now.toLocalTime().isBefore(at)) now.toLocalDate() else now.toLocalDate().plusDays(1)
                next(nudge, day(context, "nudge_fertile"), day(context, "nudge_next"), prefs(context).getInt("nudge_cycle", 0), from)?.atTime(at)
            }
        }
        if (time == null) {
            manager.cancelUniqueWork(work(nudge))
            return
        }
        manager.enqueueUniqueWork(
            work(nudge), ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<CycleNudgeWorker>().setInitialDelay(Duration.between(now, time)).setInputData(workDataOf(KIND to nudge.name)).build(),
        )
    }

    /** Signing out: none of them stays. */
    fun forget(context: Context) = CycleNudge.entries.forEach { runCatching { WorkManager.getInstance(context).cancelUniqueWork(work(it)) } }

    internal fun ring(context: Context, name: String?) {
        val nudge = CycleNudge.entries.firstOrNull { it.name == name } ?: return
        if (nudge !in on(context)) return
        // Already written today: no need to ask.
        val done = nudge == CycleNudge.Log && day(context, "nudge_written") == LocalDate.now() || nudge == CycleNudge.Pill && day(context, "nudge_taken") == LocalDate.now()
        if (!done) {
            CycleReminders.notify(context, 73071 + nudge.ordinal, context.getString(nudge.words), context.getString(nudge.body))
        }
        book(context, nudge)
    }

    internal fun kind(data: androidx.work.Data) = data.getString(KIND)
}

class CycleNudgeWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        CycleNudges.ring(applicationContext, CycleNudges.kind(inputData))
        return Result.success()
    }
}
