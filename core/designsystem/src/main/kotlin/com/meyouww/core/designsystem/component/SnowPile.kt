package com.meyouww.core.designsystem.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** How far apart the columns of a pile stand, how wide a finger wipes, and how long bare wood takes to fill again. */
internal const val PILE_STEP = 5f
internal const val WIPE_REACH = 26f
private const val REFILL_S = 100f
private const val TICK_S = 1.2f

/** The snow on one card's top edge. All lengths are dp, so it is the same on every phone (and on the web, snow.mjs). */
internal class Pile(val seed: Int, val height: Float) {
    var snow = FloatArray(0)
        private set

    /** Fits it to a card [width] wide. A new card has had some snow already. */
    fun fit(width: Float) {
        val count = (width / PILE_STEP).roundToInt() + 1
        if (count == snow.size || count < 3) return
        val old = snow
        snow = FloatArray(count) { if (old.isEmpty()) 0.62f else old[(it * (old.size - 1) / (count - 1f)).roundToInt()] }
    }

    fun grow(seconds: Float): Boolean {
        var changed = false
        for (i in snow.indices) if (snow[i] < 1f) { snow[i] = minOf(1f, snow[i] + seconds / REFILL_S); changed = true }
        return changed
    }

    /** Clears what a finger going from [from] to [to] passes. Returns how much came off. */
    fun wipe(from: Float, to: Float): Float {
        var off = 0f
        val a = minOf(from, to)
        val b = maxOf(from, to)
        for (i in snow.indices) {
            val x = i * PILE_STEP
            val away = maxOf(a - x, x - b, 0f)
            if (away >= WIPE_REACH) continue
            val left = minOf(snow[i], ((away - WIPE_REACH * 0.55f) / (WIPE_REACH * 0.45f)).coerceIn(0f, 1f))
            off += snow[i] - left
            snow[i] = left
        }
        return off
    }

    fun around(x: Float): Float = snow.getOrElse((x / PILE_STEP).roundToInt()) { 0f }

    /** How high it stands at column [i]: soft bumps that die out at the card's round corners. */
    fun top(i: Int): Float {
        val x = i * PILE_STEP
        val end = minOf(x, (snow.size - 1 - i) * PILE_STEP)
        val bumps = 0.66f + 0.2f * sin(x * 0.041f + seed) + 0.14f * sin(x * 0.097f + seed * 2.3f)
        val ease = (snow[i] * (2f - snow[i])).coerceIn(0f, 1f)
        return height * bumps * ease * (end / 26f).coerceIn(0f, 1f)
    }

    /** Where the card's own edge is at column [i], for corners of [corner]. */
    fun edge(i: Int, corner: Float): Float {
        val end = minOf(i, snow.size - 1 - i) * PILE_STEP
        if (end >= corner) return 0f
        val d = corner - end
        return corner - sqrt(corner * corner - d * d)
    }
}

internal class Ledge(val pile: Pile) {
    var at: LayoutCoordinates? = null
    var version by mutableIntStateOf(0)
}

internal class Puff(val x: Float, val y: Float, val vx: Float, val vy: Float, val r: Float, val born: Long)

internal class SnowGround {
    private val ledges = mutableListOf<Ledge>()
    private val puffs = mutableStateListOf<Puff>()
    var root: LayoutCoordinates? = null
    var now by mutableLongStateOf(0L)
    val flying get() = puffs.isNotEmpty()

    internal fun add(ledge: Ledge) { ledges += ledge }
    internal fun remove(ledge: Ledge) { ledges -= ledge }

    fun grow(seconds: Float) = ledges.forEach { if (it.pile.grow(seconds)) it.version++ }

    /** The place of [point] on a ledge, or null when that ledge isn't on this page. */
    private fun Ledge.local(point: Offset): Offset? {
        val from = root?.takeIf { it.isAttached } ?: return null
        val to = at?.takeIf { it.isAttached } ?: return null
        return runCatching { to.localPositionOf(from, point) }.getOrNull()
    }

    /** Is there snow under the finger? Then a sideways swipe is for the snow and not for the page. */
    fun snowy(point: Offset, density: Float): Boolean = ledges.any {
        val p = it.local(point) ?: return@any false
        val x = p.x / density
        val y = p.y / density
        y in -30f..26f && x in 0f..(it.pile.snow.size * PILE_STEP) && maxOf(it.pile.around(x - 14f), it.pile.around(x), it.pile.around(x + 14f)) > 0.25f
    }

    /** Returns whether snow came off. */
    fun sweep(from: Offset, to: Offset, density: Float): Boolean {
        var any = false
        for (it in ledges) {
                val a = it.local(from) ?: continue
            val b = it.local(to) ?: continue
            if (maxOf(a.y, b.y) / density < -34f || minOf(a.y, b.y) / density > 46f) continue
            val off = it.pile.wipe(a.x / density, b.x / density)
            if (off < 0.15f) continue
            it.version++
            any = true
            // Some of it flies off the way the finger goes.
            val push = ((to.x - from.x) / density).coerceIn(-18f, 18f)
            if (puffs.size < 60) repeat((off * 1.4f).roundToInt().coerceIn(1, 5)) { n ->
                val spread = sin(n * 2.4f + from.x)
                puffs += Puff(to.x / density + spread * 14f, (to.y - b.y) / density - 5f, push * 7f + spread * 46f, -70f - 34f * abs(sin(n * 1.7f + to.x)), 1.6f + abs(spread) * 2.2f, System.nanoTime())
            }
        }
        return any
    }

    fun frame(t: Long) {
        now = t
        puffs.removeAll { (t - it.born) / 1e9f > PUFF_S }
    }

    fun forEachPuff(draw: (Offset, Float, Float) -> Unit) = puffs.forEach {
        val t = ((now - it.born) / 1e9f).coerceIn(0f, PUFF_S)
        draw(Offset(it.x + it.vx * t, it.y + it.vy * t + 210f * t * t), it.r, 1f - t / PUFF_S)
    }
}

private const val PUFF_S = 0.75f

internal val LocalSnowGround = staticCompositionLocalOf<SnowGround?> { null }

/**
 * Snow lies on the top edge of this while it snows, and a finger wipes it off. [corner] is how round the edge is.
 * It is drawn by the card itself, so it moves with it, and never catches a tap.
 */
@Composable
fun Modifier.snowLedge(corner: Dp, height: Float = 13f): Modifier {
    val ground = LocalSnowGround.current ?: return this
    val density = LocalDensity.current.density
    val ledge = remember { Ledge(Pile((Math.random() * 60).toInt(), height)) }
    DisposableEffect(ground) {
        ground.add(ledge)
        onDispose { ground.remove(ledge) }
    }
    val path = remember { Path() }
    return onPlaced { ledge.at = it }.drawWithContent {
        drawContent()
        if (ledge.version < 0) return@drawWithContent
        val pile = ledge.pile
        pile.fit(size.width / density)
        if (pile.snow.size < 3) return@drawWithContent
        val round = minOf(corner.value, size.height / density / 2)
        path.rewind()
        // Along the top, softly, and back under the edge where it rests on the card.
        val last = pile.snow.size - 1
        fun x(i: Int) = i * PILE_STEP * density
        fun y(i: Int) = (pile.edge(i, round) - pile.top(i)) * density
        path.moveTo(0f, y(0))
        for (i in 1..last) path.quadraticTo(x(i - 1), y(i - 1), (x(i - 1) + x(i)) / 2, (y(i - 1) + y(i)) / 2)
        path.lineTo(x(last), y(last))
        for (i in last downTo 0) path.lineTo(x(i), (pile.edge(i, round) + minOf(4.5f, pile.top(i) * 0.5f)) * density)
        path.close()
        drawPath(path, Brush.verticalGradient(0f to Color.White, 0.6f to Color(0xFFF4F8FF), 1f to Color(0xFFC3D5F2), startY = -height * density, endY = 5f * density))
    }
}

/** A page of the app in the snow: it falls in front of [content], lies on the cards and is swept off with a finger. */
@Composable
fun SnowyPage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = SnowyPage(snowing(), modifier, content)

@Composable
internal fun SnowyPage(on: Boolean, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val ground = remember { SnowGround() }
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current
    if (on) LaunchedEffect(ground) {
        while (true) {
            delay((TICK_S * 1000).toLong())
            ground.grow(TICK_S)
        }
    }
    LaunchedEffect(ground.flying) { while (ground.flying) withFrameNanos { ground.frame(System.nanoTime()) } }
    Box(
        modifier.fillMaxSize().onPlaced { ground.root = it }.then(if (!on) Modifier else Modifier.pointerInput(density) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val snowy = ground.snowy(down.position, density)
                var before = down.position
                var mine: Boolean? = if (snowy) null else false
                var felt = 0L
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val moved = change.position - down.position
                    // Decided before the page would start to turn or scroll.
                    if (mine == null && moved.getDistance() > 5.dp.toPx()) mine = abs(moved.x) > abs(moved.y) * 1.2f
                    if (change.position != before && moved.getDistance() > 5.dp.toPx() && ground.sweep(before, change.position, density) && change.uptimeMillis - felt > 70) {
                        felt = change.uptimeMillis
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    before = change.position
                    if (mine == true) change.consume()
                    if (!change.pressed) break
                }
            }
        }),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalSnowGround provides ground.takeIf { on }) { content() }
        if (on) {
            Snow()
            Box(Modifier.fillMaxSize().graphicsLayer().drawBehind {
                if (ground.now >= 0) ground.forEachPuff { at, r, alpha ->
                    drawCircle(Color(0xFF5B86C4), (r + 0.7f) * density, at * density, alpha = alpha * 0.4f)
                    drawCircle(Color.White, r * density, at * density, alpha = alpha)
                }
            })
        }
    }
}
