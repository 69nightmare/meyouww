package com.meyouww.core.designsystem.scene

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.meyouww.core.designsystem.component.kasukabeBackdrop
import com.meyouww.core.designsystem.component.livingSkyBackdrop
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.SkyMath
import com.meyouww.core.designsystem.theme.SkyOrb
import com.meyouww.core.designsystem.theme.SkyState
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/** Set by the debug build's design preview, to look at the 3D sky on an emulator too. */
object SkySceneSwitch {
    @Volatile var forced: Boolean = false
}

/**
 * The page behind the whole app. In the Living Sky look it is the 3D sky and garden, with the app's
 * own clouds and hearts over it; phones that can't draw that (or not fast enough) get the flat sky.
 */
@Composable
fun SkyBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val sky = LocalSky.current
    val context = LocalContext.current
    val plain = LocalInspectionMode.current
    val shade = remember { SkyShade() }
    var gone by remember { mutableStateOf(plain || !SkySceneSwitch.forced && !worthTrying(context)) }
    var live by remember { mutableStateOf(false) }
    val touched = remember { longArrayOf(SystemClock.uptimeMillis()) }
    Box(
        modifier = if (sky == null) modifier.kasukabeBackdrop() else modifier
            .onPlaced { shade.frame = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        touched[0] = SystemClock.uptimeMillis()
                    }
                }
            },
        propagateMinConstraints = true,
    ) {
        if (sky != null) {
            if (!gone) SceneView(sky, shade, touched, onReady = { live = true }, onFailed = { live = false; gone = true })
            Box(Modifier.matchParentSize().livingSkyBackdrop(sky, scene = live && !gone, garden = true))
        }
        CompositionLocalProvider(LocalSkyShade provides shade.takeIf { sky != null && !gone }) { content() }
    }
}

/** A chat's messages: over the 3D sky, the sun or moon stands in them while they are shown. */
@Composable
fun Modifier.skyStage(): Modifier {
    val shade = LocalSkyShade.current ?: return this
    val mine = remember { arrayOfNulls<Any>(1) }
    DisposableEffect(shade) { onDispose { if (shade.stage === mine[0]) shade.stage = null } }
    return this.onPlaced {
        mine[0] = it
        shade.stage = it
    }
}

private fun worthTrying(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    manager.deviceConfigurationInfo.reqGlEsVersion >= 0x30000 && !manager.isLowRamDevice && SkyMemory(context).level >= 0
}.getOrDefault(false)

/** The sharpest the sky is drawn, in pixels per dp. More is hard to see behind a chat, and hot. */
private const val SHARP = 2f
private const val MOVING_MS = 41L
private const val STILL_MS = 120L

/** Nobody touched the phone for this long: the scene holds still and the battery rests. */
private const val REST_AFTER_MS = 120_000L

@Composable
private fun BoxScope.SceneView(sky: SkyState, shade: SkyShade, touched: LongArray, onReady: () -> Unit, onFailed: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val now by rememberUpdatedState(sky)
    val ready by rememberUpdatedState(onReady)
    val failed by rememberUpdatedState(onFailed)
    var renderer by remember { mutableStateOf<SkyRenderer?>(null) }
    val view = remember {
        TextureView(context).apply {
            isOpaque = true
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                private var mine: SkyRenderer? = null
                private fun fit(texture: SurfaceTexture, w: Int, h: Int) {
                    val k = (SHARP / density).coerceAtMost(1f)
                    texture.setDefaultBufferSize(max(1, (w * k).roundToInt()), max(1, (h * k).roundToInt()))
                }
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
                    fit(texture, w, h)
                    mine = SkyRenderer(context, SkySceneSwitch.forced, { ready() }, { failed() }).also { it.start(texture) }
                    renderer = mine
                }
                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = fit(texture, w, h)
                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                    renderer = null
                    // Its thread may still be drawing: it lets go of the texture when it is done.
                    mine?.stop { texture.release() } ?: return true
                    mine = null
                    return false
                }
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    LaunchedEffect(renderer, lifecycle) {
        val draws = renderer ?: return@LaunchedEffect
        shade.forget()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var mask: Bitmap? = null
            var seconds = 0f
            var shown = 0
            var drawn = 0L
            var cooled = 0L
            var hot = false
            var sun: Offset? = null
            var moon: Offset? = null
            while (true) {
                val clock = SystemClock.uptimeMillis()
                if (clock - cooled > 5_000) {
                    cooled = clock
                    hot = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (power?.currentThermalStatus ?: 0) >= PowerManager.THERMAL_STATUS_MODERATE
                }
                val state = now
                val moving = state.ambient && !hot && shade.covers == 0 && clock - touched[0] < REST_AFTER_MS
                delay((drawn + (if (moving) MOVING_MS else STILL_MS) - clock - 4).coerceAtLeast(1))
                withFrameNanos { }
                val w = view.width / density
                val h = view.height / density
                if (w < 8f || h < 8f || !draws.idle) continue
                if (moving) seconds = state.millis / 1000f
                val minute = state.minute
                val on = SkyMath.layers(minute)
                val unit = (w / 390f).coerceIn(0.8f, 1.7f)
                val stage = shade.stagePlace()
                fun place(orb: SkyOrb, last: Offset?): Offset {
                    val to = if (shade.titles > 0) Offset(0.585f, orb.y.coerceIn(0.17f, 0.2f)) else onStage(orb.x, orb.y, stage, 390f * unit, h, unit)
                    // It glides over when a chat opens or closes.
                    return if (last == null || !moving) to else Offset(ease(last.x, to.x, 0.14f), ease(last.y, to.y, 0.14f))
                }
                val sunAt = SkyMath.sun(minute)
                val moonAt = SkyMath.moon(minute)
                sun = place(sunAt, sun)
                moon = place(moonAt, moon)
                val changed = if (draws.shadows) {
                    shade.paint(context, density) {
                        val across = max(2, (w / 4).roundToInt())
                        val down = max(2, (h / 4).roundToInt())
                        mask?.takeIf { it.width == across && it.height == down } ?: Bitmap.createBitmap(across, down, Bitmap.Config.ARGB_8888).also { mask = it }
                    }
                } else {
                    null
                }
                // Holding still: only draw again when something is different.
                val key = listOf((minute * 4).roundToInt(), state.phase, w, h, sun, moon).hashCode()
                if (!moving && changed == null && key == shown) {
                    drawn = clock
                    continue
                }
                val frame = SkyFrame(
                    width = w, height = h, seconds = seconds, on = on, phase = state.phase,
                    sun = SkyOrb(sun.x, sun.y, sunAt.alpha), moon = SkyOrb(moon.x, moon.y, moonAt.alpha),
                    shape = state.moon, day = System.currentTimeMillis() / 86_400_000.0,
                    deep = SkyMath.deep(minute), gone = SkyMath.gone(state.moon.lit, SkyMath.deep(minute)),
                )
                if (draws.draw(frame, changed)) shown = key else shade.forget()
                drawn = SystemClock.uptimeMillis()
            }
        }
    }
    AndroidView({ view }, Modifier.matchParentSize().clearAndSetSemantics { })
}
