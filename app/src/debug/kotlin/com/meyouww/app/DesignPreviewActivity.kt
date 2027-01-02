package com.meyouww.app

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.meyouww.core.data.calendar.CalendarRepository
import com.meyouww.core.data.common.OfflineSnapshots
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.data.session.AeadProvider
import com.meyouww.core.data.session.EncryptedSessionManager
import com.meyouww.core.model.EventInfo
import com.meyouww.feature.home.OfflineHomeSample
import java.time.LocalDate
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.meyouww.core.designsystem.scene.SkyBackdrop
import com.meyouww.core.designsystem.scene.SkySceneSwitch
import com.meyouww.core.designsystem.theme.SkyPhase
import com.meyouww.core.designsystem.theme.SkyStore
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.RelationshipLevel
import com.meyouww.feature.chat.ChatDesignSample
import java.io.File
import kotlinx.coroutines.launch

/**
 * Debug only. Shows screens with made-up data so CI can screenshot them:
 * adb shell am start -n com.meyouww.app/.DesignPreviewActivity --es level partner
 */
class DesignPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            // Light only: dark status and navigation bar icons on the sky, even in dark mode.
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        // --es selfupdate now|away|fetch: installs this very app over itself, at once or when it has been left, as an
        // update would be; or fetches a real release, which must be refused here: it has another key.
        intent.getStringExtra("selfupdate")?.let { how ->
            val self = SelfUpdate(applicationContext)
            val file = File(applicationInfo.sourceDir)
            check(self.allowed() && self.isOurs(file, newer = false) && !self.isOurs(file))
            kotlinx.coroutines.MainScope().launch {
                if (how == "fetch") {
                    // A download may break off: SelfUpdateWorker tries again a little later, and so does this.
                    var left = 3
                    suspend fun tryIt(): Pair<NewVersion, File> = try {
                        val release = self.newest("0.0.1") ?: throw java.io.IOException("No release seen")
                        release to self.fetch(release)
                    } catch (e: java.io.IOException) {
                        if (--left == 0) throw e
                        android.util.Log.w("SelfUpdate", "Later, then: ${e.message}")
                        kotlinx.coroutines.delay(5_000)
                        tryIt()
                    }
                    val (release, fetched) = tryIt()
                    check(fetched.length() > 1_000_000 && !self.isOurs(fetched, newer = false))
                    android.util.Log.i("SelfUpdate", "Fetched ${release.version} and refused it")
                    return@launch
                }
                while (how == "away" && !self.unused(3_000)) kotlinx.coroutines.delay(500)
                self.install(file)
            }
        }
        val level = RelationshipLevel.fromWire(intent.getStringExtra("level") ?: "partner")
        val wallpaper = sampleWallpaper()
        // --es sky Night: that hour's sky, in 3D even on an emulator without a graphics chip.
        intent.getStringExtra("sky")?.let { name ->
            SkySceneSwitch.forced = true
            SkyPhase.entries.firstOrNull { it.name == name }?.let { held -> SkyStore.update(this) { it.copy(followTime = false, held = held) } }
        }
        val look = com.meyouww.core.designsystem.theme.MeyouwwLook.entries.firstOrNull { it.name == intent.getStringExtra("look") }
        setContent {
            MeyouwwTheme(look = look) {
                // Like the app's root: the Surface gives text its theme colour (dark mode).
                SkyBackdrop(Modifier.fillMaxSize()) { Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
                    val fixture = intent.getStringExtra("calendar_fixture")
                    if (fixture == null) ChatDesignSample(level, wallpaper)
                    else {
                        val events by produceState<List<EventInfo>?>(null, fixture) {
                            value = offlineCalendar(seed = fixture == "seed")
                        }
                        events?.let { OfflineHomeSample(it) }
                    }
                } }
            }
        }
    }

    private suspend fun offlineCalendar(seed: Boolean): List<EventInfo> {
        val isolated = object : ContextWrapper(applicationContext) {
            override fun getSharedPreferences(name: String, mode: Int) =
                baseContext.getSharedPreferences("preview_$name", mode)
        }
        val keys = AeadProvider(isolated)
        val snapshots = OfflineSnapshots(isolated, keys)
        val repo = CalendarRepository(SupabaseProvider(EncryptedSessionManager(isolated, keys)), snapshots)
        val owner = snapshots.activate("calendar-preview")
        if (seed) {
            val today = LocalDate.now()
            snapshots.write(owner, "calendar", """[{"id":"sample","mine":true,"owner":{"id":"me"},"my_status":"going",
                "title":"Offline calendar check","starts_at":"${java.time.Instant.now()}","local_date":"$today","all_day":true}]""")
        }
        repo.restore(owner)
        return repo.events.value.orEmpty()
    }

    /** A sunset gradient with a sun, standing in for a sent wallpaper. */
    private fun sampleWallpaper(): File? = runCatching {
        val file = File(cacheDir, "design_preview_wallpaper.png")
        if (!file.isFile) {
            val bitmap = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val sky = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, 960f, intArrayOf(0xFF6F5BD8.toInt(), 0xFFF8A5BF.toInt(), 0xFFFFC72C.toInt()), null, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, 540f, 960f, sky)
            canvas.drawCircle(270f, 640f, 120f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF4E6.toInt() })
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        file
    }.getOrNull()
}
