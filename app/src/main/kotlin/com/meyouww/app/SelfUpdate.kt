package com.meyouww.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meyouww.core.notifications.channels.MeyouwwChannels
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** Only meyouww's own release files, whatever a release says its files are. */
internal fun isReleaseFile(url: String?): Boolean =
    url != null && url.startsWith("https://github.com/69nightmare/meyouww/releases/download/v") && ".." !in url

/** The checksum in a `.sha256` file ("<64 hex>  name"), or null. */
internal fun checksumIn(text: String?): String? =
    text?.trim()?.substringBefore(' ')?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

/**
 * meyouww updates itself, for people who allow it in Android's own settings ("Install unknown apps"). Until then nothing
 * here runs, and updates go through the browser.
 *
 * A new version is taken from GitHub on Wi-Fi, must carry this app's name and its signing key, and is installed while
 * nobody is using the app. Android 12 and later do that without a question, most of the time; otherwise it asks once.
 */
@Singleton
class SelfUpdate @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val packages: PackageManager get() = context.packageManager

    /** Whether its person lets meyouww install its updates. */
    fun allowed(): Boolean = packages.canRequestPackageInstalls()

    /** Android's own switch for it. */
    fun openSwitch(from: Context) {
        val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
        runCatching { from.startActivity(page) }.recoverCatching { from.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
    }

    /** Looks for updates now and then, or stops looking. Call when the app opens and when the switch may have changed. */
    fun schedule() {
        val work = WorkManager.getInstance(context)
        if (!allowed()) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<SelfUpdateWorker>(Duration.ofHours(6))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, Duration.ofMinutes(20))
            .build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    internal suspend fun releases(): JsonArray? = withContext(Dispatchers.IO) {
        runCatching { text(UpdateViewModel.LIST)?.let { Json.parseToJsonElement(it).jsonArray } }.getOrNull()
    }

    internal fun installedVersion(): String? = runCatching { packages.getPackageInfo(context.packageName, 0).versionName }.getOrNull()

    /** The checked file of [version], from the last time or fetched now. [progress] goes from 0 to 1. */
    internal suspend fun fetch(version: NewVersion, progress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val apk = version.apkUrl
        val sum = version.sha256Url
        if (!isReleaseFile(apk) || !isReleaseFile(sum)) throw IOException("Not a meyouww release")
        val expected = checksumIn(text(sum!!)) ?: throw IOException("No checksum")
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(folder, "meyouww-" + version.version.filter { it.isDigit() || it == '.' } + ".apk")
        folder.listFiles()?.filter { it != file }?.forEach { it.delete() }
        if (!file.exists() || sha256(file) != expected) {
            val part = File(folder, file.name + ".part")
            val connection = open(apk!!)
            try {
                if (connection.responseCode != 200) throw IOException("HTTP " + connection.responseCode)
                val size = connection.contentLengthLong
                if (size > MOST_BYTES) throw IOException("Too big")
                connection.inputStream.use { from ->
                    part.outputStream().use { to ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = from.read(buffer)
                            if (n < 0) break
                            coroutineContext.ensureActive()
                            done += n
                            if (done > MOST_BYTES) throw IOException("Too big")
                            to.write(buffer, 0, n)
                            if (size > 0) progress(done.toFloat() / size)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (sha256(part) != expected) {
                part.delete()
                throw IOException("The download was damaged")
            }
            if (!part.renameTo(file)) throw IOException("No room for the update")
        }
        file
    }

    /**
     * Whether [file] is meyouww itself, signed with the same key, and [newer] than this one. Android checks the key again
     * when it installs; this keeps anything else from even being offered.
     */
    internal fun isOurs(file: File, newer: Boolean = true): Boolean {
        val theirs = packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        val ours = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        fun keys(info: PackageInfo) = info.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        return theirs.packageName == context.packageName && keys(theirs).isNotEmpty() && keys(theirs) == keys(ours) &&
            (!newer || theirs.longVersionCode > ours.longVersionCode)
    }

    /**
     * Nobody would notice the app closing for a moment: it has been off the screen for [away], so its person isn't just
     * fetching a picture from another app, and there is no call. Android's own install constraints are no help here:
     * they only work for apps that this app installed itself, which a copy from the browser isn't.
     */
    internal fun unused(away: Duration = Duration.ofMinutes(5)): Boolean =
        (leftAt == 0L || SystemClock.elapsedRealtime() - leftAt >= away.toMillis()) && !ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
            context.getSystemService(AudioManager::class.java)?.mode == AudioManager.MODE_NORMAL

    /** Hands [file] to Android, which closes this app and replaces it. */
    internal suspend fun install(file: File) = withContext(Dispatchers.IO) {
        val installer = packages.packageInstaller
        // One at a time: an earlier try that is still waiting makes room.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("meyouww", 0, file.length()).use { to ->
                    file.inputStream().use { it.copyTo(to) }
                    session.fsync(to)
                }
                session.commit(answerTo(id))
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun answerTo(session: Int): IntentSender {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, session, Intent(context, SelfUpdateReceiver::class.java), flags).intentSender
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { from ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = from.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        instanceFollowRedirects = true
    }

    private fun text(url: String): String? {
        val connection = open(url)
        try {
            if (connection.responseCode != 200) return null
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val WORK = "self-update"

        /** Counts the times Android did not install an update, for the screen that is waiting for it. */
        internal val refused = MutableStateFlow(0)
        /** When the app last left the screen (SystemClock.elapsedRealtime), 0 if it hasn't since it started. */
        @Volatile internal var leftAt = 0L
        private const val MOST_BYTES = 300L * 1024 * 1024
    }
}

/** Every few hours on Wi-Fi: is there a newer meyouww? Then fetch it, and install it once the app isn't in use. */
@HiltWorker
class SelfUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val updates: SelfUpdate,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!updates.allowed()) return Result.success()
        return try {
            val installed = updates.installedVersion() ?: return Result.success()
            val newest = newestRelease(updates.releases() ?: return Result.retry(), installed) ?: return Result.success()
            val file = updates.fetch(newest)
            if (!updates.isOurs(file)) {
                file.delete()
                return Result.success()
            }
            // In use: look again in a while, for some hours, and then at the next round.
            if (!updates.unused()) return if (runAttemptCount < 10) Result.retry() else Result.success()
            updates.install(file)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SelfUpdate", "Later, then: ${e.message}")
            if (runAttemptCount < 4) Result.retry() else Result.success()
        }
    }
}

/** What Android says about the update. When it goes well this app is closed and replaced, so mostly it speaks when it has a question. */
class SelfUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Log.i("SelfUpdate", "Android answered $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (status != PackageInstaller.STATUS_SUCCESS) SelfUpdate.refused.value++
            return
        }
        val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
        question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            runCatching { context.startActivity(question) }
            return
        }
        // Not on the screen: a note to tap when it suits them.
        val tap = PendingIntent.getActivity(context, 0, question, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val note = NotificationCompat.Builder(context, MeyouwwChannels.DELIVERY_STATUS)
            .setSmallIcon(com.meyouww.core.notifications.R.drawable.ic_stat_meyouww)
            .setContentTitle(context.getString(R.string.update_ready))
            .setContentText(context.getString(R.string.update_ready_tap))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java)?.notify("self-update", 1, note) }
    }
}
