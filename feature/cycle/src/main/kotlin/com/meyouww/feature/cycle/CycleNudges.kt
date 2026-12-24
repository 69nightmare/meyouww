package com.meyouww.feature.cycle

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.model.CycleOutlook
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
    fun remember(context: Context, outlook: CycleOutlook?, writtenToday: Boolean) {
        prefs(context).edit()
            .putString("nudge_fertile", outlook?.fertileFrom?.toString()).putString("nudge_next", outlook?.nextStart?.toString())
            .putInt("nudge_cycle", outlook?.cycleDays ?: 0)
            .apply { if (writtenToday) putString("nudge_written", LocalDate.now().toString()) }
            .apply()
        on(context).forEach { book(context, it) }
    }

    private fun day(context: Context, key: String) = prefs(context).getString(key, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** The next day this one is for, on or after [from]; null when there is none to wait for. */
    internal fun next(nudge: CycleNudge, fertile: LocalDate?, next: LocalDate?, cycle: Int, from: LocalDate): LocalDate? = when (nudge) {
        CycleNudge.Log, CycleNudge.Pill -> from
        // Once, the day after it was due: a new period moves the date on.
        CycleNudge.Late -> next?.plusDays(1)?.takeIf { !it.isBefore(from) }
        CycleNudge.Fertile -> fertile?.let { first -> if (cycle < 18) first.takeIf { !it.isBefore(from) } else generateSequence(first) { it.plusDays(cycle.toLong()) }.first { !it.isBefore(from) } }
    }

    internal fun book(context: Context, nudge: CycleNudge) {
        val manager = WorkManager.getInstance(context)
        val at = LocalTime.of(nudge.hour, 0)
        val now = LocalDateTime.now()
        val from = if (now.toLocalTime().isBefore(at)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val day = next(nudge, day(context, "nudge_fertile"), day(context, "nudge_next"), prefs(context).getInt("nudge_cycle", 0), from)
        if (day == null) {
            manager.cancelUniqueWork(work(nudge))
            return
        }
        manager.enqueueUniqueWork(
            work(nudge), ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<CycleNudgeWorker>().setInitialDelay(Duration.between(now, day.atTime(at))).setInputData(workDataOf(KIND to nudge.name)).build(),
        )
    }

    /** Signing out: none of them stays. */
    fun forget(context: Context) = CycleNudge.entries.forEach { runCatching { WorkManager.getInstance(context).cancelUniqueWork(work(it)) } }

    internal fun ring(context: Context, name: String?) {
        val nudge = CycleNudge.entries.firstOrNull { it.name == name } ?: return
        if (nudge !in on(context)) return
        // Already written today: no need to ask.
        if (nudge != CycleNudge.Log || day(context, "nudge_written") != LocalDate.now()) {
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
