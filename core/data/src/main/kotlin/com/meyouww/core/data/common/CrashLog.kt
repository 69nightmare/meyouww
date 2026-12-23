package com.meyouww.core.data.common

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Keeps the last crash's stack trace on this phone (never uploaded) so it can be
 * copied from Settings and shared when reporting a bug. Only the trace is kept:
 * exception class names, messages and code locations.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private const val MAX_CHARS = 12_000
    private const val SEEN = "exits_seen"

    /** On screen, in a call or otherwise noticed by the person. Quiet clean-ups in the background are normal. */
    private const val IN_USE = 200
    private val WORDS = Regex("[\\x20-\\x7e]{9,160}")
    private val EXPECTED = setOf(1, 8, 15, 16) // left by itself, permission changed, updated
    private val REASONS = mapOf(
        2 to "stopped by a signal", 3 to "low memory", 4 to "crash", 5 to "native crash", 6 to "not responding", 7 to "failed to start",
        9 to "used too much", 10 to "closed by the person or the phone", 11 to "account stopped", 12 to "something it needs died", 13 to "other", 14 to "frozen",
    )

    private fun prefs(context: Context) = context.getSharedPreferences("crash_log", Context.MODE_PRIVATE)

    fun install(context: Context) {
        val app = context.applicationContext
        val appVersion = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                File(app.filesDir, FILE).writeText(
                    "meyouww $appVersion · ${Instant.now()} · thread ${thread.name}\n${trace.take(MAX_CHARS)}",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? =
        listOfNotNull(File(context.filesDir, FILE).takeIf { it.exists() }?.readText(), closed(context)).joinToString("\n\n").ifEmpty { null }

    /**
     * When the system ended the app while it was in use or in a call, and why. Android keeps this itself; it also
     * covers what no handler sees: crashes in native code, freezes, memory, and phones that close apps to save power.
     */
    private fun closed(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val since = prefs(context).getLong(SEEN, 0)
            context.getSystemService(ActivityManager::class.java)!!
                .getHistoricalProcessExitReasons(null, 0, 12)
                .filter { it.timestamp > since && it.importance <= IN_USE && it.reason !in EXPECTED }
                .take(4).joinToString("\n\n", transform = ::describe).ifEmpty { null }
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun describe(exit: ApplicationExitInfo): String {
        val why = REASONS[exit.reason] ?: "reason ${exit.reason}"
        val head = "closed ${Instant.ofEpochMilli(exit.timestamp)} · $why · in use ${exit.importance} · ${exit.pss / 1024} MB\n${exit.description.orEmpty()}"
        val trace = runCatching { exit.traceInputStream?.use { it.readBytes() } }.getOrNull() ?: return head
        // A freeze is written as text. A native crash is packed: its words are enough to find the place.
        val text = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            String(trace).substringAfter("\"main\"", "").take(2500)
        } else {
            WORDS.findAll(String(trace, Charsets.ISO_8859_1)).map { it.value }.distinct().take(70).joinToString("\n")
        }
        return head + "\n" + text
    }

    fun clear(context: Context) {
        prefs(context).edit().putLong(SEEN, System.currentTimeMillis()).apply()
        File(context.filesDir, FILE).delete()
    }
}
