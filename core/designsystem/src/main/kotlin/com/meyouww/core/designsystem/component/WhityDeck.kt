package com.meyouww.core.designsystem.component

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.meyouww.core.designsystem.R
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.MeyouwwFonts
import com.meyouww.core.designsystem.theme.SkyPalette
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.random.Random

private class DeckCard(val sticker: WhitySticker, val title: Int, val color: Color)

private val deck = listOf(
    DeckCard(WhitySticker.Burrito, R.string.deck_snuggling, Color(0xFFFDE047)),
    DeckCard(WhitySticker.Cool, R.string.deck_cool, Color(0xFF93C5FD)),
    DeckCard(WhitySticker.Frog, R.string.deck_ribbiting, Color(0xFF86EFAC)),
    DeckCard(WhitySticker.Flowers, R.string.deck_sniffing, Color(0xFFFCA5A5)),
    DeckCard(WhitySticker.Hi, R.string.deck_hi, Color(0xFFD8B4FE)),
)

/** One card's place in the pile. Lengths are dp. */
internal data class DeckPose(val x: Float, val y: Float, val turn: Float, val scale: Float, val alpha: Float, val order: Float)

private const val STEP_S = 1.1f
private const val MOVE = 0.45f
private val Spring = CubicBezierEasing(0.3f, 1.45f, 0.5f, 1f)
private val Throw = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private fun resting(place: Int) = DeckPose(place * 3f, place * 8f, if (place % 2 == 0) place * 2f else -place * 2f, 1f - place * 0.04f, 1f, 5f - place)

private fun between(a: DeckPose, b: DeckPose, t: Float) =
    DeckPose(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.turn + (b.turn - a.turn) * t, a.scale + (b.scale - a.scale) * t, a.alpha + (b.alpha - a.alpha) * t, b.order)

/** Card [index] after [steps] throws (with a fraction): the top one flies aside and is dealt in again at the back. */
internal fun deckPose(index: Int, steps: Float): DeckPose {
    val whole = steps.toInt()
    // The first part of a step moves, the rest of it rests.
    val p = ((steps - whole) / MOVE).coerceIn(0f, 1f)
    val place = Math.floorMod(index - whole, 5)
    if (whole == 0 && place == index && steps == 0f) return resting(place)
    if (place == 4) {
        val out = DeckPose(200f, -40f, 20f, 0.9f, 0f, 6f)
        val dealt = DeckPose(0f, -90f, 0f, 0.8f, 0f, 0f)
        return if (p < 0.5f) between(resting(0), out, Throw.transform(p * 2f)).copy(order = 6f) else between(dealt, resting(4), Spring.transform(p * 2f - 1f)).copy(order = 0f)
    }
    return between(resting(place + 1), resting(place), Spring.transform(p))
}

/** The loading screen: a deck of cards that shuffles itself, with Whity on every card (as on the web). */
@Composable
fun WhityDeck(modifier: Modifier = Modifier, done: Boolean = false) {
    val reduced = LocalReducedMotion.current
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) seconds = withFrameNanos { (it - start) / 1e9f }
    }
    // The first card goes after a moment, so the first thing seen is a whole deck.
    val steps = ((seconds - 0.44f) / STEP_S + 1f).let { if (seconds < 0.44f) 0f else it }
    // It only shows that something is happening.
    val percent = if (done) 100 else ((seconds / (STEP_S * 5)) % 1f * 100).toInt()
    val label = stringResource(R.string.deck_label)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, color = Color.Black)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF4F4F5))
            .drawBehind {
                val gap = 20.dp.toPx()
                var y = gap / 2
                while (y < size.height) {
                    var x = gap / 2
                    while (x < size.width) { drawCircle(Color(0xFFCCCCCC), 1.dp.toPx(), Offset(x, y)); x += gap }
                    y += gap
                }
            }
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Box(Modifier.size(width = 256.dp, height = 320.dp)) {
            deck.forEachIndexed { i, card ->
                val pose = deckPose(i, steps)
                Box(
                    Modifier
                        .zIndex(pose.order)
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = pose.x.dp.toPx()
                            translationY = pose.y.dp.toPx()
                            rotationZ = pose.turn
                            scaleX = pose.scale
                            scaleY = pose.scale
                            alpha = pose.alpha
                        }
                        .drawBehind { drawRect(Color.Black, Offset(8.dp.toPx(), 8.dp.toPx())) }
                        .background(card.color)
                        .border(3.dp, Color.Black)
                        .padding(18.dp),
                ) {
                    Box(Modifier.size(28.dp).background(Color.White, CircleShape).border(2.dp, Color.Black, CircleShape), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp).background(Color.Black, CircleShape)) }
                    Text(
                        "STEP 0" + (i + 1), style = mono,
                        modifier = Modifier.align(Alignment.TopEnd).drawBehind { drawRect(Color.Black, Offset(2.dp.toPx(), 2.dp.toPx())) }.background(Color.White).border(2.dp, Color.Black).padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.Center)) {
                        Box {
                            Image(painterResource(card.sticker.drawable), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(width = 150.dp, height = 118.dp))
                            Box(Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 2.dp).size(34.dp).background(Color.Black, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(SkyIcons.FlipCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = seconds * 120f })
                            }
                        }
                        Text(stringResource(card.title).uppercase(), style = TextStyle(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, lineHeight = 26.sp, color = Color.Black), maxLines = 1)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.align(Alignment.BottomCenter)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("STATUS", style = mono)
                            Text("$percent%", style = mono)
                        }
                        Box(Modifier.fillMaxWidth().height(16.dp).drawBehind { drawRect(Color.Black, Offset(2.dp.toPx(), 2.dp.toPx())) }.background(Color.White).border(2.dp, Color.Black).padding(4.dp)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(percent / 100f).background(Color.Black))
                        }
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.drawBehind { drawRect(Color.Black.copy(alpha = 0.25f), Offset(4.dp.toPx(), 4.dp.toPx())) }.background(Color.Black).padding(horizontal = 20.dp, vertical = 11.dp),
        ) {
            Box(Modifier.size(16.dp).graphicsLayer { rotationZ = seconds * 360f }.drawBehind { drawArc(Color(0xFFFDE047), 0f, 270f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx())) })
            Text(stringResource(R.string.deck_fetching).uppercase(), style = mono.copy(color = Color.White, fontSize = 12.sp))
        }
    }
}

/** How far letter [index] of the name has rolled, 0 to 1, [seconds] into the loading screen: a turn, a rest, and again. */
internal fun wordRoll(index: Int, seconds: Float): Float {
    val t = seconds - index * 0.075f
    if (t < 0f) return 0f
    val p = (t % WORD_S) / WORD_S
    return EaseInOut.transform(((p - 0.12f) / 0.26f).coerceIn(0f, 1f))
}

private const val WORD_S = 1.9f
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** The other loading screen: the name rolling its letters under the icon, over the sky of the hour (as on the web). */
@Composable
fun WordScreen(modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) seconds = withFrameNanos { (it - start) / 1e9f }
    }
    val sky = LocalSky.current?.colors ?: SkyPalette.day
    val label = stringResource(R.string.deck_label)
    val style = TextStyle(fontFamily = MeyouwwFonts.Pop, fontSize = 40.sp, lineHeight = 54.sp, color = Color(sky.onSky))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to Color(sky.top), 0.5f to Color(sky.middle), 1f to Color(sky.bottom)))
                // Puffs along its lower edge, seen when it lifts away.
                val r = 51.dp.toPx()
                clipRect(top = size.height, bottom = size.height + r) {
                    var x = 0f
                    while (x < size.width + r) {
                        drawCircle(Color(sky.bottom), r, Offset(x, size.height))
                        x += r * 1.45f
                    }
                }
            }
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Image(
            painterResource(R.drawable.load_icon),
            contentDescription = null,
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer {
                    translationY = -5.dp.toPx() * pingPong((seconds * 1000).toLong(), 2_600L)
                    shadowElevation = 14.dp.toPx()
                    shape = RoundedCornerShape(27.dp)
                    clip = true
                },
        )
        Row {
            "meyouww".forEachIndexed { i, c ->
                Text(
                    c.toString(), style = style,
                    modifier = Modifier.drawWithContent {
                        val p = wordRoll(i, seconds)
                        clipRect(left = -size.width, right = size.width * 2) {
                            translate(top = -p * size.height) { this@drawWithContent.drawContent() }
                            if (p > 0f) translate(top = (1f - p) * size.height) { this@drawWithContent.drawContent() }
                        }
                    },
                )
            }
        }
    }
}

/**
 * The deck over the app while it starts: it stays at least until one card was thrown, then lifts away once
 * there is something behind it ([loading] false). [hurry]: a call, a chat or a share is waiting, so it goes at once.
 *
 * On Christmas Day Whity greets you instead, for three seconds: whenever the app starts, and once when it comes back
 * to the screen after being left open overnight.
 */
@Composable
fun WhityDeckCurtain(loading: Boolean, hurry: () -> Boolean = { false }) {
    val greeted = LocalContext.current.getSharedPreferences("greeting", Context.MODE_PRIVATE)
    var over by rememberSaveable { mutableStateOf(false) }
    var festive by rememberSaveable { mutableStateOf(!hurry() && isKusurimas(LocalDate.now())) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val today = LocalDate.now()
        if (over && isKusurimas(today) && !hurry() && greeted.getString("day", "") != today.toString()) {
            festive = true
            over = false
        }
    }
    if (over) return
    val reduced = LocalReducedMotion.current
    val lift = remember { Animatable(0f) }
    val since = remember { System.nanoTime() }
    val quick = remember { hurry() }
    // Two loading screens take turns at random: Whity's cards, or the name rolling its letters.
    val word = rememberSaveable { Random.nextBoolean() }
    LaunchedEffect(loading) {
        if (loading) return@LaunchedEffect
        if (festive || !quick && !reduced) {
            delay(((if (festive) GREETING_MS else LEAST_MS) - (System.nanoTime() - since) / 1_000_000).coerceAtLeast(0))
            if (festive) greeted.edit().putString("day", LocalDate.now().toString()).apply()
            if (!reduced) lift.animateTo(1f, tween(620, easing = CubicBezierEasing(0.65f, 0f, 0.3f, 1f)))
        }
        over = true
    }
    val curtain = Modifier
        .graphicsLayer { translationY = -lift.value * (size.height + (if (word && !festive) 60 else 6).dp.toPx()) }
        // Nothing behind it can be tapped by accident.
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
    when {
        festive -> KusurimasGreeting(curtain)
        word -> WordScreen(curtain)
        else -> WhityDeck(done = !loading, modifier = curtain)
    }
}

private const val LEAST_MS = 1150L
private const val GREETING_MS = 3000L
