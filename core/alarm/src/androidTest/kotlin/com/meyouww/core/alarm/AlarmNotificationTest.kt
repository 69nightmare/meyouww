package com.meyouww.core.alarm

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.meyouww.core.model.ChannelIds
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmNotificationTest {
    private val device = InstrumentationRegistry.getInstrumentation()
    private val context = device.targetContext
    private val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
    private val notifier = AlarmNotifier(context)
    private val alarm = LocalAlarm("Aa", "Wake up", firstRingMs = 0, localTime = "08:00")

    @Test fun onlyRingingAlarmsRequestFullScreen() {
        val exact = notifier.ringing(alarm)
        val fallback = notifier.fallbackRing(alarm)
        check(exact.channelId == AlarmNotifier.RINGING_CHANNEL)
        check(manager.getNotificationChannel(exact.channelId).importance == NotificationManager.IMPORTANCE_HIGH)
        check(fallback.channelId == ChannelIds.ALARMS && fallback.flags and Notification.FLAG_INSISTENT != 0)
        for (notification in listOf(exact, fallback)) {
            check(notification.category == Notification.CATEGORY_ALARM)
            check(notification.fullScreenIntent != null && notification.contentIntent == notification.fullScreenIntent)
            check(notification.actions.size == 2)
        }
        check(exact.fullScreenIntent != fallback.fullScreenIntent)
        // Different IDs with the same String.hashCode must not overwrite each other's extras.
        val other = notifier.ringing(alarm.copy(id = "BB", dismiss = "hold"))
        check(other.fullScreenIntent != exact.fullScreenIntent && other.actions.size == 1)
        check(notifier.fallbackRing(alarm.copy(dismiss = "hold")).actions.size == 1)
        val missed = notifier.missed(alarm)
        check(missed.fullScreenIntent == null && missed.contentIntent != exact.contentIntent)
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(device.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    @Test @SdkSuppress(minSdkVersion = 34)
    fun scheduledAlarmWakesDisplayAndSnoozes() {
        val power = checkNotNull(context.getSystemService(PowerManager::class.java))
        val scheduler = AlarmScheduler(context)
        val monitor = device.addMonitor(AlarmActivity::class.java.name, null, false)
        try {
            shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
            shell("appops set ${context.packageName} USE_FULL_SCREEN_INTENT allow")
            check(manager.areNotificationsEnabled() && manager.canUseFullScreenIntent() && scheduler.canExact())
            scheduler.replaceAll(listOf(alarm.copy(firstRingMs = System.currentTimeMillis() + 10_000)))
            shell("input keyevent KEYCODE_SLEEP")
            SystemClock.sleep(1500)
            check(!power.isInteractive) { "Display did not sleep" }
            val screen = checkNotNull(device.waitForMonitorWithTimeout(monitor, 30_000)) { "No alarm activity" }
            device.waitForIdleSync()
            check(power.isInteractive && screen.intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) == alarm.id)
            val ringing = manager.activeNotifications.single { it.id == AlarmService.NOTIFICATION_ID }
            ringing.notification.actions.first().actionIntent.send()
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (SystemClock.elapsedRealtime() < deadline && !screen.isFinishing) SystemClock.sleep(100)
            check(screen.isFinishing && checkNotNull(scheduler.get(alarm.id)?.snoozeUntilMs) > System.currentTimeMillis())
        } finally {
            device.removeMonitor(monitor)
            context.stopService(Intent(context, AlarmService::class.java))
            scheduler.clearAll()
            shell("input keyevent KEYCODE_WAKEUP")
        }
    }
}
