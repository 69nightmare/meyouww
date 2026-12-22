package com.meyouww.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * Opening the sketch pad spills ink over the screen, as on the web (spill.mjs): a ragged blot spreads from the
 * tap with a few drops ahead of it, the screen changes underneath, and a ragged hole opens from the middle.
 */

private const val FLOOD_MS = 850
private const val RAGGED = 0.6f
private val Ink = Color(0xFF0B0B0D)
private const val TAU = (2 * PI).toFloat()

internal class Wave(val k: Int, val phase: Float, val size: Float, val drift: Float)
internal class Drop(val angle: Float, val far: Float, val size: Float)

private fun waves() = List(6) { Wave(3 + it * 2 + Random.nextInt(3), Random.nextFloat() * TAU, 0.11f / (it + 1) * RAGGED, (Random.nextFloat() - 0.5f) * 3f) }

/** Adds a blot whose edge wobbles by a few slow waves that drift as it grows, so it seems to bleed. */
private fun Path.blot(at: Offset, r: Float, t: Float, waves: List<Wave>) {
    if (r <= 0f) return
    for (i in 0..120) {
        val a = i / 120f * TAU
        var m = 1f
        for (w in waves) m += sin(a * w.k + w.phase + t * w.drift) * w.size
        val x = at.x + cos(a) * r * m
        val y = at.y + sin(a) * r * m
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun farthest(from: Offset, size: Size) = listOf(0f, size.width).maxOf { x -> listOf(0f, size.height).maxOf { y -> hypot(x - from.x, y - from.y) } } * 1.35f

@Stable
class InkSpillState internal constructor(private val reduced: () -> Boolean) {
    internal var tap = Offset.Unspecified
    internal var from by mutableStateOf<Offset?>(null)
    internal var opening by mutableStateOf(false)
    internal val clock = Animatable(0f)
    internal var shape: List<Wave> = emptyList()
    internal var drops: List<Drop> = emptyList()

    /** Runs [swap] while the screen is covered. Without motion, or during another spill, it just runs it. */
    suspend fun run(swap: () -> Unit) {
        if (reduced() || from != null) return swap()
        shape = waves()
        drops = List(7) { Drop(Random.nextFloat() * TAU, 0.25f + Random.nextFloat() * 0.45f, 0.02f + Random.nextFloat() * 0.035f) }
        var swapped = false
        try {
            clock.snapTo(0f)
            opening = false
            from = tap
            clock.animateTo(1f, tween(FLOOD_MS, easing = LinearEasing))
            swapped = true
            swap()
            // The new screen gets a few frames to draw itself first.
            repeat(4) { withFrameNanos { } }
            shape = waves()
            clock.snapTo(0f)
            opening = true
            clock.animateTo(1f, tween((FLOOD_MS * 1.1f).toInt(), easing = LinearEasing))
        } finally {
            from = null
            if (!swapped) swap()
        }
    }
}

@Composable
fun rememberInkSpill(): InkSpillState {
    val reduced = LocalReducedMotion.current
    return remember(reduced) { InkSpillState { reduced } }
}

/** The app with room for ink over it. */
@Composable
fun InkSpillBox(state: InkSpillState, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxSize().pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { state.tap = it.position }
                }
            }
        },
    ) {
        content()
        val from = state.from ?: return@Box
        Canvas(
            Modifier.fillMaxSize().clearAndSetSemantics { }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        ) {
            val t = state.clock.value
            val start = if (from.x.isNaN() || from.y.isNaN()) center else from
            if (!state.opening) {
                val full = farthest(start, size)
                val path = Path()
                path.blot(start, t.pow(2.2f) * full, t * 2f, state.shape)
                drawPath(path, Ink)
                for (d in state.drops) {
                    val drop = Path()
                    drop.blot(Offset(start.x + cos(d.angle) * d.far * full * 0.6f, start.y + sin(d.angle) * d.far * full * 0.6f), d.size * full * minOf(1f, t * 2.2f) * (0.4f + t), t * 3f + d.angle, state.shape)
                    drawPath(drop, Ink)
                }
            } else {
                val e = if (t < 0.5f) 4f * t.pow(3) else 1f - (-2f * t + 2f).pow(3) / 2f
                val hole = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    blot(center, e * farthest(center, size), t * 2f, state.shape)
                }
                drawPath(hole, Ink)
            }
        }
    }
}
