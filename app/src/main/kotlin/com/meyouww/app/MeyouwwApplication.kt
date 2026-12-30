package com.meyouww.app

import android.app.Application
import android.os.SystemClock
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.meyouww.core.data.common.CrashLog
import com.meyouww.core.notifications.channels.MeyouwwChannels
import com.meyouww.core.notifications.push.FirebaseBootstrap
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Kept deliberately light: a push can cold-start the process while the app is
 * closed, and onMessageReceived only has a few seconds. Heavy setup (the
 * Supabase client, Tink) is created lazily on first use.
 */
@HiltAndroidApp
class MeyouwwApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        MeyouwwChannels.createAll(this)
        com.meyouww.core.designsystem.pet.WhitySweet.today = com.meyouww.feature.cycle.WhityCare::sweet
        FirebaseBootstrap.initialize(this)
        // An update waits until the app has been left for a while. Opening it counts as using it, and so does the moment
        // before: the process may have been started for that.
        SelfUpdate.leftAt = SystemClock.elapsedRealtime()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) SelfUpdate.touchedAt = SystemClock.elapsedRealtime()
                if (event == Lifecycle.Event.ON_STOP) SelfUpdate.leftAt = SystemClock.elapsedRealtime()
            },
        )
    }
}
