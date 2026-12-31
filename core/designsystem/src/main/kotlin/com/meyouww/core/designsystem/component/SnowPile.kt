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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meyouww.core.designsystem.R
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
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
    val width: Float get() = (snow.size - 1) * PILE_STEP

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

internal class Ledge(val pile: Pile, val place: String, val corner: Float) {
    var at: LayoutCoordinates? = null
    var version by mutableIntStateOf(0)

    /** The nearest place to [x] where a snowman has room, off the round corners. */
    fun stand(x: Float): Float = (maxOf(26f, corner * 0.8f)).let { side -> if (pile.width < side * 2) pile.width / 2 else x.coerceIn(side, pile.width - side) }
}

/** A ball on its way down to an edge: to [place], [x] dp along it, or out of the page when that is null. Points in dp from the page's corner. */
internal class Flight(val from: Offset, val to: Offset, val r: Float, val turn: Float, val born: Long, val place: String? = null, val x: Float = 0f) {
    /** The further it falls, the longer it takes and the higher it hops. */
    private val far = (abs(to.y - from.y) / 300f).coerceAtMost(1f)
    val seconds = 0.4f + 0.55f * far

    /** Down with a hop, and still rolling. [t] from 0 to 1. */
    fun at(t: Float): Offset {
        val x = from.x + (to.x - from.x) * t
        if (t < FALL) return Offset(x, from.y + (to.y - from.y) * (t / FALL) * (t / FALL))
        val hop = (t - FALL) / (1f - FALL)
        return Offset(x, to.y - (6f + 16f * far) * 4f * hop * (1f - hop))
    }

    fun turnAt(t: Float) = turn + (at(t).x - from.x) / r
    private companion object { const val FALL = 0.64f }
}

/** A snowman moves for a while, from [since]: something landed on him, or he was tapped. */
internal class Lively(val place: String, val since: Long)

internal class Puff(val x: Float, val y: Float, val vx: Float, val vy: Float, val r: Float, val born: Long)

internal class SnowGround {
    private val ledges = mutableListOf<Ledge>()
    private val puffs = mutableStateListOf<Puff>()
    var root: LayoutCoordinates? = null
    var now by mutableLongStateOf(0L)
    val flying get() = puffs.isNotEmpty() || flight != null

    /** What is swept off, rolled into a ball under the finger; and where that ball is, in dp from the page's corner. */
    private var rolling: Rolling? = null
    var ballAt by mutableStateOf<Offset?>(null)
        private set
    var flight by mutableStateOf<Flight?>(null)
        private set

    var lively by mutableStateOf<Lively?>(null)

    /** Seconds since then. */
    var beat by mutableFloatStateOf(0f)
    fun liven(place: String) { lively = Lively(place, System.nanoTime()) }

    // Edges are counted page by page, so that a snowman is found again on the same one.
    private val counted = WeakHashMap<Any, HashMap<String, Int>>()
    fun next(owner: Any, page: String): Int = counted.getOrPut(owner) { HashMap() }.let { all -> (all[page] ?: 0).also { all[page] = it + 1 } }

    /** [order] is taken, also when it was restored and not counted here. */
    fun taken(owner: Any, page: String, order: Int) { counted.getOrPut(owner) { HashMap() }.let { it[page] = maxOf(it[page] ?: 0, order + 1) } }

    val ballR get() = rolling?.r ?: 0f
    val ballTurn get() = rolling?.turn ?: 0f

    internal fun add(ledge: Ledge) { ledges += ledge }
    internal fun remove(ledge: Ledge) { ledges -= ledge }

    /** Opens the page of the snowman at a place. */
    var visit: (String) -> Unit = {}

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

    private fun puff(x: Float, y: Float, push: Float, many: Int) {
        if (puffs.size < 60) repeat(many) { n ->
            val spread = sin(n * 2.4f + x)
            puffs += Puff(x + spread * 14f, y, push * 7f + spread * 46f, -70f - 34f * abs(sin(n * 1.7f + x)), 1.6f + abs(spread) * 2.2f, System.nanoTime())
        }
    }

    /** The corner of [ledge] on this page, in dp. */
    private fun corner(ledge: Ledge, density: Float): Offset? {
        val from = root?.takeIf { it.isAttached } ?: return null
        val to = ledge.at?.takeIf { it.isAttached } ?: return null
        return runCatching { from.localPositionOf(to, Offset.Zero) / density }.getOrNull()
    }

    /** The snowman under the finger. */
    fun manAt(point: Offset, density: Float, men: List<Standing>): Standing? = men.firstOrNull { m ->
        val ledge = ledges.firstOrNull { it.place == m.place } ?: return@firstOrNull false
        val p = ledge.local(point) ?: return@firstOrNull false
        abs(p.x / density - m.standsAt(ledge)) < 28f && p.y / density in -(m.man.tall * STANDING + 8f)..6f
    }

    /** Where the tip of the bubble of the snowman at [place] goes, in dp. */
    fun above(place: String, density: Float, men: List<Standing>): Offset? {
        val ledge = ledges.firstOrNull { it.place == place } ?: return null
        val m = men.firstOrNull { it.place == place } ?: return null
        return corner(ledge, density)?.let { it + Offset(m.standsAt(ledge), -m.man.tall * STANDING - 4f) }
    }

    /** A ball that lay there is under the finger again. */
    fun pickUp(r: Float) { rolling = Rolling(r) }

    /** The snow under the finger becomes a ball, and the ball goes where the finger goes. */
    private fun roll(columns: Float, x: Float, y: Float, distance: Float) {
        val ball = rolling ?: if (columns > 0f) Rolling().also { rolling = it } else return
        ball.add(columns)
        ball.roll(distance)
        if (ball.big) ballAt = Offset(x, y - ball.r)
    }

    /** The finger is up: a real ball drops onto the edge below it, or onto the snowman there. A crumb falls apart. */
    fun letGo(density: Float, page: Size, men: List<Standing>): Boolean {
        val ball = rolling ?: return false
        val at = ballAt
        rolling = null
        ballAt = null
        if (at == null || !ball.big) return false
        // The first edge at or below its foot. Not one so high up that nobody would fit on it.
        val under = ledges.mapNotNull { l -> corner(l, density)?.let { l to it } }.filter { (l, c) ->
            at.x - c.x in 10f..(l.pile.width - 10f) && c.y > maxOf(HEADROOM, at.y + ball.r - 14f) && c.y < page.height / density - 4f
        }.minByOrNull { it.second.y }
        flight = if (under == null) Flight(at, Offset(at.x, page.height / density + 80f), ball.r, ball.turn, System.nanoTime())
        else {
            val (ledge, corner) = under
            val man = men.firstOrNull { it.place == ledge.place }
            val x = man?.standsAt(ledge) ?: ledge.stand(at.x - corner.x)
            Flight(at, corner + Offset(x, -(man?.man?.let { it.heights.last() + it.radii.last() } ?: 0f) * STANDING - ball.r * 0.8f), ball.r, ball.turn, System.nanoTime(), ledge.place, x)
        }
        return true
    }

    /** It has arrived. */
    fun landed() {
        val it = flight ?: return
        flight = null
        if (it.place != null) puff(it.to.x, it.to.y + it.r * 0.4f, 0f, 5)
    }

    /** Returns whether snow came off. */
    fun sweep(from: Offset, to: Offset, density: Float): Boolean {
        var edge = Float.NaN
        var all = 0f
        for (it in ledges) {
            val a = it.local(from) ?: continue
            val b = it.local(to) ?: continue
            if (maxOf(a.y, b.y) / density < -34f || minOf(a.y, b.y) / density > 46f) continue
            val off = it.pile.wipe(a.x / density, b.x / density)
            if (off < 0.15f) continue
            it.version++
            all += off
            val top = (to.y - b.y) / density
            if (edge.isNaN() || abs(to.y / density - top) < abs(to.y / density - edge)) edge = top
            // Some of it flies off the way the finger goes.
            puff(to.x / density, (to.y - b.y) / density - 5f, ((to.x - from.x) / density).coerceIn(-18f, 18f), (off * 1.4f).roundToInt().coerceIn(1, 5))
        }
        // It rolls on the edge next to the finger, its foot in the snow. Off the edges it stays above the finger, so it can be seen.
        // Only a sweep along an edge makes a ball, scrolling past it doesn't.
        val along = abs(to.x - from.x) > abs(to.y - from.y)
        roll(if (along) all else 0f, to.x / density, if (edge.isNaN()) to.y / density - 26f else edge + 4f, (to.x - from.x) / density)
        return !edge.isNaN()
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
private const val LIVELY_S = 4.2f
private const val HEADROOM = 64f

internal val LocalSnowGround = staticCompositionLocalOf<SnowGround?> { null }

/** The name of the page a card is on, for finding a snowman again. Set by the app, which knows its own routes. */
val LocalSnowPage = staticCompositionLocalOf<(LifecycleOwner) -> String> { { "" } }

/** One of several pages side by side in the same place. */
val LocalSnowTab = staticCompositionLocalOf { "" }

/** How far along [ledge] he stands. It may have become narrower. */
private fun Standing.standsAt(ledge: Ledge) = ledge.stand(x)

/**
 * Snow lies on the top edge of this while it snows, and a finger wipes it off. [corner] is how round the edge is.
 * It is drawn by the card itself, so it moves with it, and never catches a tap.
 */
@Composable
fun Modifier.snowLedge(corner: Dp, height: Float = 13f, /** For an edge that is the same one on every page. */ name: String? = null): Modifier {
    val ground = LocalSnowGround.current ?: return this
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val page = LocalSnowPage.current(owner) + LocalSnowTab.current
    val order = if (name != null) 0 else rememberSaveable { ground.next(owner, page) }
    val place = name ?: "$page#$order"
    val ledge = remember(place) {
        if (name == null) ground.taken(owner, page, order)
        Ledge(Pile((Math.random() * 60).toInt(), height), place, corner.value)
    }
    val men by remember(context) { SnowmanStore.state(context) }.collectAsState()
    val here = men.firstOrNull { it.place == place }
    DisposableEffect(ground, ledge) {
        ground.add(ledge)
        onDispose { ground.remove(ledge) }
    }
    val path = remember { Path() }
    // For who can't see him to tap him.
    val title = stringResource(R.string.snowman_title)
    val reach = if (here == null || here.man.secret) Modifier else Modifier.semantics { customActions = listOf(CustomAccessibilityAction(title) { ground.visit(place); true }) }
    return onPlaced { ledge.at = it }.then(reach).drawWithContent {
        drawContent()
        if (ledge.version < 0) return@drawWithContent
        val pile = ledge.pile
        pile.fit(size.width / density)
        if (pile.snow.size < 3) return@drawWithContent
        val round = minOf(corner.value, size.height / density / 2)
        // He stands in the snow, so he is drawn first.
        if (here != null) {
            val x = here.standsAt(ledge)
            val t = if (ground.lively?.place == place) ground.beat else -1f
            snowman(
                here.man, Offset(x, pile.edge((x / PILE_STEP).roundToInt().coerceIn(0, pile.snow.size - 1), round) - 1f) * density, STANDING * density,
                time = maxOf(t, 0f), squash = if (t in 0f..0.9f) exp(-t * 6f) * cos(t * 22f) else 0f, waving = t >= 0f && here.man.done,
            )
        }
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
    val context = LocalContext.current
    val store = remember(context) { SnowmanStore.state(context) }
    val men by store.collectAsState()
    // What he says, and where the tip of the bubble goes.
    var hint by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    ground.visit = { open = it }
    LaunchedEffect(ground.flight) {
        val flight = ground.flight ?: return@LaunchedEffect
        delay((flight.seconds * 1000).toLong())
        if (flight.place != null) {
            val whole = store.value.any { it.place == flight.place && it.man.done }
            SnowmanStore.add(context, flight.place, flight.x, flight.r)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            ground.liven(flight.place)
            // An easter egg: not a word before he has a belly.
            val man = store.value.first { it.place == flight.place }.man
            hint = ground.above(flight.place, density, store.value)?.takeIf { !man.secret }
                ?.let { (if (whole) R.string.snowman_more else if (man.done) R.string.snowman_done else R.string.snowman_belly) to it }
        }
        // Last: it ends this effect.
        ground.landed()
    }
    LaunchedEffect(hint) {
        if (hint == null) return@LaunchedEffect
        delay(HINT_MS)
        hint = null
    }
    LaunchedEffect(ground.lively) {
        val it = ground.lively ?: return@LaunchedEffect
        do ground.beat = withFrameNanos { _ -> (System.nanoTime() - it.since) / 1e9f } while (ground.beat < LIVELY_S)
        ground.lively = null
    }
    LaunchedEffect(ground.flying) { while (ground.flying) withFrameNanos { ground.frame(System.nanoTime()) } }
    Box(
        modifier.fillMaxSize().onPlaced { ground.root = it }.then(if (!on) Modifier else Modifier.pointerInput(density) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // He is where he stands, not on the page: what he says goes away with the next touch.
                hint = null
                val man = ground.manAt(down.position, density, store.value)
                val lone = man?.man?.secret == true
                var held = false
                val snowy = lone || man == null && ground.snowy(down.position, density)
                var before = down.position
                var mine: Boolean? = if (snowy) null else false
                var felt = 0L
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val moved = change.position - down.position
                    // Decided before the page would start to turn or scroll.
                    if (mine == null && moved.getDistance() > 5.dp.toPx()) mine = lone || abs(moved.x) > abs(moved.y) * 1.2f
                    // A ball that lies there is pushed on. It grows and can go to another card.
                    if (lone && !held && mine == true) {
                        held = true
                        ground.pickUp(man.man.balls.first())
                        SnowmanStore.remove(context, man.place)
                    }
                    if (change.position != before && moved.getDistance() > 5.dp.toPx() && ground.sweep(before, change.position, density) && change.uptimeMillis - felt > 70) {
                        felt = change.uptimeMillis
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    before = change.position
                    if (mine == true) change.consume()
                    if (!change.pressed) {
                        // A tap on him is for him, not for the card behind him.
                        if (man != null && !held && moved.getDistance() < 8.dp.toPx() && change.uptimeMillis - down.uptimeMillis < 500) {
                            change.consume()
                            if (lone) ground.liven(man.place) else open = man.place
                        }
                        break
                    }
                }
                if (ground.letGo(density, Size(size.width.toFloat(), size.height.toFloat()), store.value)) haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
            }
        }),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalSnowGround provides ground.takeIf { on }) { content() }
        if (on) {
            Snow()
            // In a box of its own: this page stretches what is in it, and only the bubble may catch taps.
            hint?.let { (words, tip) -> Box(Modifier.fillMaxSize()) { SnowmanSays(words, tip) } }
            Box(Modifier.fillMaxSize().graphicsLayer().drawBehind {
                ground.ballAt?.let { snowball(it * density, ground.ballR * density, ground.ballTurn) }
                if (ground.now >= 0) {
                    ground.flight?.let {
                        val t = ((ground.now - it.born) / 1e9f / it.seconds).coerceIn(0f, 1f)
                        snowball(it.at(t) * density, it.r * density, it.turnAt(t))
                    }
                    ground.forEachPuff { at, r, alpha ->
                        drawCircle(Color(0xFF5B86C4), (r + 0.7f) * density, at * density, alpha = alpha * 0.4f)
                        drawCircle(Color.White, r * density, at * density, alpha = alpha)
                    }
                }
            })
        }
    }
    open?.let { place -> men.firstOrNull { it.place == place }?.let { SnowmanSheet(it.place, it.man) { open = null } } }
}
