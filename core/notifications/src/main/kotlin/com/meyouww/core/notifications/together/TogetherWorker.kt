package com.meyouww.core.notifications.together

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.meyouww.core.chat.TogetherKeys
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.together.TogetherLook
import com.meyouww.core.data.together.TogetherRepository
import com.meyouww.core.model.TogetherGrid
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Looks about every 15 minutes whether a friend is close, for time together. Runs only after its person switched it on,
 * and asks for the place only while at least one friend has said yes too. The place itself goes nowhere: see [TogetherGrid].
 */
@HiltWorker
class TogetherWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val auth: AuthRepository,
    private val together: TogetherRepository,
    private val keys: TogetherKeys,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!auth.ensureFreshSession()) return Result.success()
        val me = auth.currentUserId() ?: return Result.success()
        val list = (together.friends() as? Outcome.Success)?.value ?: return Result.success()
        if (!list.on) {
            stop(applicationContext)
            keys.forgetPlace()
            return Result.success()
        }
        if (list.friends.isEmpty() || !allowed(applicationContext)) return Result.success()

        val location = locate() ?: return Result.success()
        val spot = TogetherGrid.spot(location.latitude, location.longitude) ?: return Result.success()
        val now = Instant.now()
        val slot = TogetherGrid.slot(now)
        val looks = list.friends.mapNotNull { friend ->
            val key = keys.shared(me, friend.id, friend.key) ?: return@mapNotNull null
            TogetherLook(friend.id, TogetherGrid.tag(key, slot, spot), TogetherGrid.near(key, slot, spot))
        }
        if (looks.isNotEmpty()) together.look(slot, keys.stillSince(spot, now), looks)
        return Result.success()
    }

    /** Wi-Fi and cell towers first, which cost no battery; GPS only when those aren't good enough. */
    @SuppressLint("MissingPermission") // checked just before, in [allowed]
    private suspend fun locate(): Location? {
        val client = LocationServices.getFusedLocationProviderClient(applicationContext)
        for (priority in listOf(Priority.PRIORITY_BALANCED_POWER_ACCURACY, Priority.PRIORITY_HIGH_ACCURACY)) {
            val cancel = CancellationTokenSource()
            val found = try {
                withTimeoutOrNull(WAIT_MS + 5_000) {
                    client.getCurrentLocation(
                        CurrentLocationRequest.Builder().setPriority(priority).setMaxUpdateAgeMillis(FRESH_MS).setDurationMillis(WAIT_MS).build(),
                        cancel.token,
                    ).await()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                cancel.cancel()
            }
            // A guess that may be a street off would say "apart" to people in one room, or "together" to neighbours.
            val good = if (priority == Priority.PRIORITY_HIGH_ACCURACY) GOOD_ENOUGH else GOOD
            if (found != null && found.hasAccuracy() && found.accuracy <= good && !isMade(found)) return found
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun isMade(location: Location) = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider

    companion object {
        private const val PERIODIC = "together-periodic"
        private const val NOW = "together-now"
        private const val PREFS = "meyouww_together"
        private const val K_ON = "on"
        private const val WAIT_MS = 25_000L
        private const val FRESH_MS = 60_000L
        private const val GOOD = 25f
        private const val GOOD_ENOUGH = 50f

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Precise place, and also while the app is closed: the only way it can count without being opened. */
        fun allowed(context: Context): Boolean = precise(context) && background(context)

        fun precise(context: Context): Boolean = has(context, Manifest.permission.ACCESS_FINE_LOCATION)

        fun background(context: Context): Boolean = Build.VERSION.SDK_INT < 29 || has(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

        private fun has(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        /** The question after the update is asked once for each account; its answer can change on the Time together page. */
        fun asked(context: Context, account: String): Boolean = ask(context).getBoolean(account, false)

        fun setAsked(context: Context, account: String) = ask(context).edit().putBoolean(account, true).apply()

        private fun ask(context: Context) = context.getSharedPreferences(PREFS + "_asked", Context.MODE_PRIVATE)

        /** Its person switched it on, for one friend at least. */
        fun start(context: Context) {
            prefs(context).edit().putBoolean(K_ON, true).apply()
            resume(context)
        }

        /** With each opening of the app; does nothing for people who never switched it on. */
        fun resume(context: Context) {
            if (!prefs(context).getBoolean(K_ON, false)) return
            val work = WorkManager.getInstance(context)
            work.enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TogetherWorker>(15, TimeUnit.MINUTES).setConstraints(network).build(),
            )
            work.enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<TogetherWorker>().setConstraints(network).build())
        }

        fun stop(context: Context) {
            prefs(context).edit().clear().apply()
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
}
