package com.meyouww.feature.cycle

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.model.ChannelIds
import com.meyouww.core.model.CycleMath
import com.meyouww.core.notifications.push.AndroidPushNotifications
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Her reminder two days before a period is due: a quiet notification at 9 in the morning. Each
 * one books the next a cycle later, so it keeps coming even if she doesn't open the app; opening
 * My cycle re-books it from her latest dates. On this phone only; it can be turned off.
 */
object CycleReminders {
    private const val WORK = CycleRepository.REMINDER_WORK
    private const val PREFS = CycleRepository.PREFS
    private const val KEY_ON = "remind_before"
    private const val KEY_SETUP_V2 = "setup_v2_done"
    internal const val KEY_START = "start"
    internal const val KEY_CYCLE = "cycle"
    private val AT: LocalTime = LocalTime.of(9, 0)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
        if (!on) cancel(context)
    }

    /** Quiet: reminders only say it is time for her, also on an open phone. */
    fun quiet(context: Context): Boolean = prefs(context).getBoolean("quiet", false)
    fun setQuiet(context: Context, on: Boolean) = prefs(context).edit().putBoolean("quiet", on).apply()

    /** True once she has answered the setup that asks for her last period's start and end (here). */
    fun setupV2Done(context: Context): Boolean = prefs(context).getBoolean(KEY_SETUP_V2, false)

    fun markSetupV2Done(context: Context) = prefs(context).edit().putBoolean(KEY_SETUP_V2, true).apply()

    /** Books the reminder for the period expected on [nextStart] (or the first one after, if that's too soon). */
    fun schedule(context: Context, nextStart: LocalDate, cycleDays: Int) {
        if (!enabled(context)) {
            cancel(context)
            return
        }
        val now = LocalDateTime.now()
        val notBefore = if (now.toLocalTime().isBefore(AT)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val day = CycleMath.reminderDay(nextStart, cycleDays, notBefore)
        val delay = Duration.between(now, day.atTime(AT)).coerceAtLeast(Duration.ZERO)
        val request = OneTimeWorkRequestBuilder<CycleReminderWorker>()
            .setInitialDelay(delay)
            .setInputData(workDataOf(KEY_START to day.plusDays(CycleMath.REMIND_BEFORE.toLong()).toString(), KEY_CYCLE to cycleDays))
            .addTag(WORK)
            .build()
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request) }
    }

    fun cancel(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    }

    internal fun show(context: Context, start: LocalDate) {
        val date = start.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        notify(context, NOTIFICATION_ID, context.getString(R.string.cycle_remind_title), context.getString(R.string.cycle_remind_body, date))
    }

    internal fun notify(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(AndroidPushNotifications.EXTRA_DESTINATION, "tab:create")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val tap = open?.let { PendingIntent.getActivity(context, 7307, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        // On the lock screen it only says it's a reminder; the words show once the phone is unlocked.
        val public = NotificationCompat.Builder(context, ChannelIds.REMINDERS)
            .setSmallIcon(com.meyouww.core.notifications.R.drawable.ic_stat_meyouww)
            .setContentTitle(context.getString(R.string.cycle_remind_public))
            .build()
        val notification = NotificationCompat.Builder(context, ChannelIds.REMINDERS)
            .setSmallIcon(com.meyouww.core.notifications.R.drawable.ic_stat_meyouww)
            .setContentTitle(if (quiet(context)) context.getString(R.string.quiet_title) else title)
            .setContentText(if (quiet(context)) null else body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .apply { if (tap != null) setContentIntent(tap) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private const val NOTIFICATION_ID = 73070

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Shows the reminder, then books the next one a cycle later. */
class CycleReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val start = inputData.getString(CycleReminders.KEY_START)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return Result.success()
        val cycle = inputData.getInt(CycleReminders.KEY_CYCLE, CycleMath.DEFAULT_CYCLE)
        if (!CycleReminders.enabled(applicationContext)) return Result.success()
        CycleReminders.show(applicationContext, start)
        CycleReminders.schedule(applicationContext, start.plusDays(cycle.toLong()), cycle)
        return Result.success()
    }
}
