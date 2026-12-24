package com.meyouww.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.meyouww.core.designsystem.R
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.MeyouwwFonts
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** The day Whity greets everyone who opens the app. */
internal fun isKusurimas(day: LocalDate): Boolean = day.monthValue == 12 && day.dayOfMonth == 25

/** It snows all over the app from Christmas Eve to New Year's Day. */
internal fun isSnowSeason(day: LocalDate): Boolean = day.monthValue == 12 && day.dayOfMonth >= 24 || day.dayOfYear == 1

/** A snowflake of the greeting: how far down (0 to 1) and across it is, [seconds] in. The same flake every time. */
internal fun snowAt(flake: Int, seconds: Float): Offset {
    val near = flake % 3
    val fall = seconds * (0.07f + near * 0.045f) + flake * 0.6180340f
    val drift = sin(seconds * (0.7f + flake % 5 * 0.13f) + flake) * (0.012f + near * 0.008f)
    return Offset(((flake * 0.7548777f) % 1f) + drift, fall % 1f)
}

/** Whity springs up from the snow and settles: 0 is out of sight, 1 is in place, a little over 1 on the way. */
internal fun popUp(seconds: Float): Float {
    val t = (seconds - 0.12f).coerceAtLeast(0f)
    return if (t == 0f) 0f else 1f - exp(-5.4f * t) * kotlin.math.cos(9.5f * t)
}

private val Lights = listOf(Color(0xFFFF6F91), Color(0xFFFFD25E), Color(0xFF7FE3B0), Color(0xFF8CC8FF))

/** Christmas morning's greeting: Whity in her Santa hat, falling snow and fairy lights (as on the web). */
@Composable
fun KusurimasGreeting(modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    var seconds by remember { mutableFloatStateOf(if (reduced) 9f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) seconds = withFrameNanos { (it - start) / 1e9f }
    }
    val wish = stringResource(R.string.kusurimas_wish)
    // Only drawing reads the clock, so each frame is cheap.
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0A24), Color(0xFF251E5C), Color(0xFF6B4A8E))))
                drawCircle(Brush.radialGradient(listOf(Color(0x66FFD9A8), Color.Transparent), Offset(size.width / 2, size.height * 0.5f), size.minDimension * 0.75f), size.minDimension * 0.75f, Offset(size.width / 2, size.height * 0.5f))
                snow(seconds, 0..1)
                hill(size.height * 0.86f, 0.04f, 0.4f, Color(0xFFB9C4F0))
                hill(size.height * 0.91f, 0.03f, 2.6f, Color(0xFFF3F6FF))
                lights(seconds)
            }
            .clearAndSetSemantics { contentDescription = wish },
        contentAlignment = Alignment.Center,
    ) {
        // On a phone held sideways she leaves room for the words.
        val widest = min(300.dp, maxHeight * 0.6f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = maxHeight * 0.06f)) {
            Text(
                wish,
                style = TextStyle(fontFamily = MeyouwwFonts.Pop, fontSize = 38.sp, lineHeight = 48.sp, textAlign = TextAlign.Center, color = Color(0xFFFFF6E6)),
                modifier = Modifier.graphicsLayer {
                    val p = ((seconds - 0.35f) / 0.45f).coerceIn(0f, 1f)
                    alpha = p
                    translationY = (1f - p) * 18.dp.toPx()
                },
            )
            Image(
                painterResource(R.drawable.whity_p22_07),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = widest).fillMaxWidth().aspectRatio(384f / 259f).graphicsLayer {
                    val p = popUp(seconds)
                    alpha = (p * 3f).coerceIn(0f, 1f)
                    scaleX = 0.6f + 0.4f * p
                    scaleY = scaleX
                    translationY = (1f - p) * 150.dp.toPx() - if (reduced) 0f else sin(seconds * 2.4f) * 4.dp.toPx()
                    rotationZ = if (reduced) 0f else sin(seconds * 2.1f) * 2f
                },
            )
            Text(
                stringResource(R.string.kusurimas_from),
                style = TextStyle(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, color = Color(0xFFFFE3EC)),
                modifier = Modifier.graphicsLayer { alpha = ((seconds - 0.8f) / 0.4f).coerceIn(0f, 1f) },
            )
        }
        // The nearest flakes fall in front of her.
        Box(Modifier.fillMaxSize().drawBehind { snow(seconds, 2..2) })
    }
}

/**
 * Snow over every page of the app, in its season. It takes no touches, and rests with motion on Calm or Off and in
 * battery saver. The web has the same (sky.mjs).
 */
@Composable
fun Snowfall(modifier: Modifier = Modifier) {
    if (snowing()) Snow(modifier)
}

@Composable
internal fun snowing(): Boolean {
    val moving = !LocalReducedMotion.current && LocalSky.current?.ambient != false && !LocalInspectionMode.current
    var season by remember { mutableStateOf(isSnowSeason(LocalDate.now())) }
    LifecycleResumeEffect(Unit) {
        season = isSnowSeason(LocalDate.now())
        onPauseOrDispose { }
    }
    return moving && season
}

@Composable
internal fun Snow(modifier: Modifier = Modifier) {
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        // Slow flakes look the same at 60 frames as at 120, and the phone stays cooler.
        while (true) withFrameNanos { now -> ((now - start) / 1e9f).let { if (it - seconds > 0.0125f) seconds = it } }
    }
    // A layer of its own: only the flakes are drawn again, not the page under them.
    Box(modifier.fillMaxSize().graphicsLayer().drawBehind {
        for (i in 0 until SNOWFLAKES) {
            val at = snowAt(i, seconds * 0.62f)
            val r = (1.6f + i % 3 * 1.15f + i % 4 * 0.3f).dp.toPx()
            val place = Offset(at.x * size.width, at.y * (size.height + 4 * r) - 2 * r)
            // The faint blue edge keeps them visible over white cards and a bright sky.
            drawCircle(Color(0xFF5B86C4), r + 0.7.dp.toPx(), place, alpha = 0.4f)
            drawCircle(Color.White, r, place, alpha = 0.72f + i % 3 * 0.12f)
        }
    })
}

private const val SNOWFLAKES = 42

private fun DrawScope.snow(seconds: Float, near: IntRange) {
    for (i in 0 until 78) {
        if (i % 3 !in near) continue
        val at = snowAt(i, seconds)
        val r = (1.5f + i % 3 * 1.3f + i % 4 * 0.35f).dp.toPx()
        drawCircle(Color.White, r, Offset(at.x * size.width, at.y * (size.height + 4 * r) - 2 * r), alpha = 0.5f + i % 3 * 0.17f)
    }
}

private fun DrawScope.hill(top: Float, height: Float, shift: Float, color: Color) {
    val path = Path().apply {
        moveTo(0f, size.height)
        for (i in 0..24) {
            val x = i / 24f
            lineTo(x * size.width, top + sin(x * PI.toFloat() * 1.7f + shift) * height * size.height)
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.lights(seconds: Float) {
    val gap = size.width / 3f
    val top = minOf(64.dp.toPx(), size.height * 0.07f)
    val sag = 30.dp.toPx()
    val wire = Path().apply {
        moveTo(0f, top)
        for (i in 0 until 3) quadraticTo(gap * (i + 0.5f), top + sag * 2, gap * (i + 1), top)
    }
    drawPath(wire, Color(0xFF120E30), style = Stroke(2.dp.toPx()))
    for (i in 0 until 12) {
        val t = (i % 4 + 0.5f) / 4f
        val at = Offset(gap * (i / 4 + t), top + sag * 4 * t * (1 - t) + 7.dp.toPx())
        val glow = 0.55f + 0.45f * abs(sin(seconds * 2.2f + i * 1.9f))
        val color = Lights[i % Lights.size]
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * glow), Color.Transparent), at, 20.dp.toPx()), 20.dp.toPx(), at)
        drawOval(color, Offset(at.x - 4.5.dp.toPx(), at.y - 6.dp.toPx()), Size(9.dp.toPx(), 13.dp.toPx()), alpha = 0.6f + 0.4f * glow)
    }
}
