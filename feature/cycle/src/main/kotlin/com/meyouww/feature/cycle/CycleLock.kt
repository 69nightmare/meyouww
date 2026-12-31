package com.meyouww.feature.cycle

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.designsystem.component.CrayonCard

/** Her cycle behind the phone's own lock: finger, face or PIN. Open until the app has been away for a minute. */
internal object CycleLock {
    private const val KEY = "locked"
    private const val AWAY_MS = 60_000L
    private var open by mutableStateOf(false)
    private var left = 0L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(CycleRepository.PREFS, Context.MODE_PRIVATE)
    fun on(context: Context) = prefs(context).getBoolean(KEY, false)

    /** Only a phone with a lock of its own can lock anything. */
    fun possible(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    fun set(context: Context, on: Boolean) { prefs(context).edit().putBoolean(KEY, on).apply(); open = true }
    fun shut(context: Context) = on(context) && !open && possible(context)
    fun away() { left = SystemClock.elapsedRealtime() }
    fun back() { if (left > 0 && SystemClock.elapsedRealtime() - left > AWAY_MS) open = false; left = 0 }

    fun ask(context: Context, title: String, then: (() -> Unit)? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val prompt = BiometricPrompt.Builder(context).setTitle(title)
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> prompt.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> @Suppress("DEPRECATION") prompt.setDeviceCredentialAllowed(true)
            else -> prompt.setNegativeButton(context.getString(R.string.cycle_cancel), context.mainExecutor) { _, _ -> }
        }
        runCatching {
            prompt.build().authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    open = true
                    then?.invoke()
                }
            })
        }
    }
}

/** Shows [content] only when it is unlocked. */
@Composable
internal fun Locked(content: @Composable () -> Unit) {
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { CycleLock.away() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { CycleLock.back() }
    if (!CycleLock.shut(context)) {
        content()
        return
    }
    val title = stringResource(R.string.lock_title)
    LaunchedEffect(Unit) { CycleLock.ask(context, title) }
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            WhityArt("whity_not_today", Modifier.size(150.dp))
            Text(title, style = CycleType.big, textAlign = TextAlign.Center)
            Text(stringResource(R.string.lock_body), style = CycleType.body, textAlign = TextAlign.Center)
            CycleButton(stringResource(R.string.lock_open), onClick = { CycleLock.ask(context, title) }, block = true)
        }
    }
}
