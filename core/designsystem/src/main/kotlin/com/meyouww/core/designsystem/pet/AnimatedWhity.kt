package com.meyouww.core.designsystem.pet

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.meyouww.core.designsystem.R
import com.meyouww.core.designsystem.scene.skyCaster
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Whity's animated reactions (made by scripts/whity_reactions.py from her peeking sticker),
 * each with a still pose for when animations are off. The pictures keep her head still; how
 * her whole face moves is in [WhityTracks], played here in step, so her outfit moves with her.
 */
enum class WhityReaction(@param:RawRes val animation: Int, @param:DrawableRes val still: Int) {
    /** Idle: her eyes look left, right and up, with a blink. */
    Watch(R.raw.whity_react_watch, R.drawable.whity_react_watch_still),

    /** A tap: a happy squash-and-bounce with closed smiling eyes and hearts. */
    Tap(R.raw.whity_react_tap, R.drawable.whity_react_tap_still),

    /** Being stroked: eyes shut, a little sway, blushing, lots of hearts. */
    Pet(R.raw.whity_react_pet, R.drawable.whity_react_pet_still),

    /** A treat: it flies in, nom nom, then heart eyes. */
    Treat(R.raw.whity_react_treat, R.drawable.whity_react_treat_still),

    /** Too many taps at once: spiral eyes and circling stars. */
    Dizzy(R.raw.whity_react_dizzy, R.drawable.whity_react_dizzy_still),

    /** Night, or a low mood: she dozes with floating Zzz. */
    Sleepy(R.raw.whity_react_sleepy, R.drawable.whity_react_sleepy_still),

    /** Something lovely (new messages): heart eyes and rising hearts. */
    Love(R.raw.whity_react_love, R.drawable.whity_react_love_still),
}

/** Width over height of every reaction's picture. */
const val WHITY_ASPECT = 330f / 247f

/** How long a still pose stands in for a one-off reaction when animations are off. */
private const val STILL_HOLD_MS = 1_400L

/** The treat's picture is this many times its radius across (it has a little room round it). */
private const val TREAT_SPAN = 2.3f

/**
 * Plays [reaction]: over and over when [loop], otherwise once and then [onFinished]. Changing
 * [playKey] replays it from the start. She wears [outfit], and the treat reaction feeds her
 * [treat]. Shows the still pose while the animation loads, when the phone's animations are off,
 * and on Android 8 (which can't play animated WebP).
 */
@Composable
fun AnimatedWhity(
    reaction: WhityReaction,
    modifier: Modifier = Modifier,
    loop: Boolean = true,
    playKey: Int = 0,
    outfit: WhityOutfit? = null,
    treat: WhityTreat = WhityTreat.Cookie,
    onFinished: () -> Unit = {},
) {
    val moving = !LocalReducedMotion.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    // When this play-through started (System.nanoTime, like the frame clock); -1 until it has.
    var startedAt by remember(reaction, playKey, loop) { mutableLongStateOf(-1L) }
    var elapsedMs by remember(reaction, playKey, loop) { mutableFloatStateOf(0f) }
    val motion = reaction.motion
    val withTreat = reaction == WhityReaction.Treat
    if (moving && (motion != null || withTreat)) {
        LaunchedEffect(startedAt) {
            if (startedAt < 0) return@LaunchedEffect
            val end = maxOf(motion?.totalMs ?: 0f, if (withTreat) Tracks.treatPath.totalMs else 0f)
            while (true) {
                withFrameNanos { now -> elapsedMs = ((now - startedAt).coerceAtLeast(0L)) / 1_000_000f }
                if (!loop && elapsedMs > end) break
            }
        }
    }
    val pose = remember { FloatArray(5) }
    Box(
        modifier = modifier.skyCaster(R.drawable.whity_react_watch_still).graphicsLayer {
            if (motion == null || startedAt < 0) return@graphicsLayer
            motion.at(elapsedMs, loop, pose)
            scaleX = pose[0]
            scaleY = pose[1]
            translationX = pose[2] * size.width
            translationY = pose[3] * size.height
            rotationZ = pose[4]
            transformOrigin = TransformOrigin(WhityTracks.PIVOT_X, WhityTracks.PIVOT_Y)
        },
    ) {
        if (moving) {
            PlayingWhity(reaction, Modifier.fillMaxSize(), loop, playKey, onStarted = { startedAt = it }, onFinished = onFinished)
        } else {
            val finished by rememberUpdatedState(onFinished)
            Image(painterResource(reaction.still), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            if (!loop) {
                LaunchedEffect(reaction, playKey) {
                    delay(STILL_HOLD_MS)
                    finished()
                }
            }
        }
        if (outfit != null) {
            Image(painterResource(outfit.picture), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        if (withTreat) {
            val snack = painterResource(treat.picture)
            val spot = remember { FloatArray(3) }
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    if (moving && startedAt >= 0) {
                        Tracks.treatPath.at(elapsedMs, loop = false, out = spot)
                    } else if (moving) {
                        Tracks.treatPath.frame(0, spot)
                    } else {
                        Tracks.treatPath.frame(WhityTracks.TREAT_STILL_FRAME, spot)
                    }
                    val side = spot[2] * size.width * TREAT_SPAN
                    if (side < 1f) return@drawWithContent
                    translate(spot[0] * size.width - side / 2, spot[1] * size.height - side / 2) {
                        with(snack) { draw(Size(side, side)) }
                    }
                },
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun PlayingWhity(
    reaction: WhityReaction,
    modifier: Modifier,
    loop: Boolean,
    playKey: Int,
    onStarted: (Long) -> Unit,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val started by rememberUpdatedState(onStarted)
    val finished by rememberUpdatedState(onFinished)
    // The painter on screen; the old one stays until the next has loaded, so nothing flickers.
    var shown by remember { mutableStateOf<DrawablePainter?>(null) }
    LaunchedEffect(reaction, playKey, loop) {
        val drawable = withContext(Dispatchers.IO) { runCatching { decode(context, reaction.animation) }.getOrNull() }
        if (drawable !is AnimatedImageDrawable) {
            shown = null
            if (!loop) {
                delay(STILL_HOLD_MS)
                finished()
            }
            return@LaunchedEffect
        }
        drawable.repeatCount = if (loop) AnimatedImageDrawable.REPEAT_INFINITE else 0
        val ended = CompletableDeferred<Unit>()
        val callback = object : Animatable2.AnimationCallback() {
            override fun onAnimationEnd(d: Drawable?) {
                ended.complete(Unit)
            }
        }
        drawable.registerAnimationCallback(callback)
        shown = DrawablePainter(drawable)
        drawable.start()
        started(System.nanoTime())
        try {
            if (!loop) {
                ended.await()
                finished()
            }
            awaitCancellation()
        } finally {
            // Never unregister the callback here. start() and stop() post a notice to the main
            // thread that walks the drawable's callback list; removing the last callback sets that
            // list to null, so a notice still on its way crashed the app (NullPointerException in
            // AnimatedImageDrawable.postOnAnimationStart, seen when opening a chat while Whity
            // switched animations). A late notice now just completes `ended`, which nobody awaits.
            drawable.stop()
        }
    }
    val painter = shown
    if (painter != null) {
        Image(painter, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        Image(painterResource(reaction.still), contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decode(context: Context, @RawRes id: Int): Drawable =
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, id))

/**
 * A picture that moves by itself, over and over: a live sticker, or Whity typing. [still] stands in while it loads and
 * wherever things should hold still.
 */
@Composable
fun LivePicture(@RawRes moving: Int, @DrawableRes still: Int, modifier: Modifier = Modifier) {
    var shown by remember(moving) { mutableStateOf<DrawablePainter?>(null) }
    if (!LocalReducedMotion.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val context = LocalContext.current
        LaunchedEffect(moving) {
            val drawable = withContext(Dispatchers.IO) { runCatching { decode(context, moving) }.getOrNull() } as? AnimatedImageDrawable ?: return@LaunchedEffect
            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            shown = DrawablePainter(drawable)
            drawable.start()
            try {
                awaitCancellation()
            } finally {
                drawable.stop()
            }
        }
    }
    Image(shown ?: painterResource(still), contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
}

/** Draws an Android drawable in Compose and redraws whenever it moves to its next frame. */
private class DrawablePainter(private val drawable: Drawable) : Painter() {
    private var frame by mutableIntStateOf(0)

    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            frame++
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            MAIN.postAtTime(what, `when`)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            MAIN.removeCallbacks(what)
        }
    }

    init {
        drawable.callback = callback
    }

    override val intrinsicSize: Size
        get() = Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())

    override fun DrawScope.onDraw() {
        frame // read, so a new frame redraws
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }

    private companion object {
        val MAIN = Handler(Looper.getMainLooper())
    }
}
