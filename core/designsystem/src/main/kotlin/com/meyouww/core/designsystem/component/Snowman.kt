package com.meyouww.core.designsystem.component

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sin
import kotlin.math.sqrt

/** How much snow one swept column gives, and how small and big a ball can be. All lengths are dp, as on the web (snowman.mjs). */
internal const val BALL_PER_COLUMN = 8f
internal const val BALL_MIN = 9f
internal const val BALL_MAX = 32f

/** Snow swept off the cards, rolled under a finger. [start]: how big it already is, when a ball that lay there is pushed on. */
internal class Rolling(start: Float = 0f) {
    private var snow = start * start
    var turn = 0f
        private set
    val r: Float get() = sqrt(snow).coerceAtMost(BALL_MAX)
    val big: Boolean get() = r >= BALL_MIN

    fun add(columns: Float) { snow += columns * BALL_PER_COLUMN }

    /** Rolls [distance] along the ground. */
    fun roll(distance: Float) { if (r > 1f) turn += distance / r }
}

/** The snowman you two make: up to three balls, the biggest at the bottom, and what he wears. */
data class Snowman(val balls: List<Float> = emptyList(), val hat: SnowHat = SnowHat.TopHat, val scarf: SnowScarf = SnowScarf.Pink) {
    val done: Boolean get() = balls.size == 3

    /** One more ball. A whole snowman gets rounder from it, where he is thinnest. */
    internal fun with(ball: Float): Snowman {
        val b = ball.coerceIn(BALL_MIN, BALL_MAX)
        if (!done) return copy(balls = (balls + b).sortedDescending())
        val i = balls.indexOfFirst { it < BALL_MAX - 0.5f }
        if (i < 0) return this
        return copy(balls = balls.toMutableList().also { it[i] = sqrt(it[i] * it[i] + b * b / 2).coerceAtMost(BALL_MAX) }.sortedDescending())
    }

    /** Before he has a belly he is a secret: a snowball that says nothing. */
    internal val secret: Boolean get() = balls.size < 2

    /** From the ground to the top of his hat. */
    internal val tall: Float get() = if (balls.isEmpty()) 0f else heights.last() + radii.last() * if (done) 2.8f else 1f

    /** How big they are where they stand: a head is smaller than a belly, whatever was rolled first. */
    internal val radii: List<Float> get() = balls.mapIndexed { i, b -> b.coerceIn(17f, BALL_MAX) * STEPS[i] }

    /** The middle of each ball above the ground. */
    internal val heights: List<Float> get() {
        var y = 0f
        return radii.mapIndexed { i, r ->
            y += if (i == 0) r * 0.90f else (radii[i - 1] + r) * 0.80f
            y
        }
    }

    internal companion object { val STEPS = floatArrayOf(1f, 0.77f, 0.62f) }
}

/** A snowman on the snowy edge called [place], [x] dp from its left end, there since [at]. */
internal data class Standing(val place: String, val x: Float, val man: Snowman, val at: Long) {
    fun line() = listOf(place, x, man.balls.joinToString(","), man.hat.name, man.scarf.name, at).joinToString("|")

    companion object {
        fun of(line: String): Standing? = runCatching {
            val (place, x, balls, hat, scarf, at) = line.split('|')
            Standing(
                place, x.toFloat(),
                Snowman(balls.split(',').map(String::toFloat).filter { it.isFinite() }.take(3).sortedDescending(), SnowHat.valueOf(hat), SnowScarf.valueOf(scarf)),
                at.toLong(),
            ).takeIf { it.man.balls.isNotEmpty() && it.x.isFinite() }
        }.getOrNull()

        private operator fun <T> List<T>.component6(): T = get(5)
    }
}

/** One more [ball] for the snowman at [place], or the first of a new one. The oldest melts when there are too many. */
internal fun List<Standing>.with(place: String, x: Float, ball: Float, now: Long): List<Standing> =
    if (any { it.place == place }) map { if (it.place == place) it.copy(man = it.man.with(ball)) else it }
    else (this + Standing(place, x, Snowman().with(ball), now)).takeLast(MOST_MEN)

/** A lone ball nobody comes back to melts after half a day. */
internal fun List<Standing>.settled(now: Long): List<Standing> = filterNot { it.man.secret && now - it.at > 12 * 3_600_000L }

private const val MOST_MEN = 12

/** Where the snowmen live: on this phone only. */
internal object SnowmanStore {
    private const val FILE = "meyouww_snowman"
    private var flow: MutableStateFlow<List<Standing>>? = null

    @Synchronized
    private fun holder(context: Context): MutableStateFlow<List<Standing>> =
        flow ?: MutableStateFlow(prefs(context).getString("men", null).orEmpty().lines().mapNotNull(Standing::of).settled(System.currentTimeMillis())).also { flow = it }

    fun state(context: Context): StateFlow<List<Standing>> = holder(context).asStateFlow()

    fun add(context: Context, place: String, x: Float, ball: Float) = keep(context) { it.with(place, x, ball, System.currentTimeMillis()) }

    fun dress(context: Context, place: String, change: (Snowman) -> Snowman) = keep(context) { all -> all.map { if (it.place == place) it.copy(man = change(it.man)) else it } }

    fun remove(context: Context, place: String) = keep(context) { all -> all.filterNot { it.place == place } }

    private fun keep(context: Context, change: (List<Standing>) -> List<Standing>) {
        val next = change(holder(context).value)
        holder(context).value = next
        prefs(context).edit().putString("men", next.joinToString("\n") { it.line() }).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

private val paths = HashMap<String, Path>()
private fun pathOf(d: String): Path = synchronized(paths) { paths.getOrPut(d) { PathParser().parsePathString(d).toPath() } }
private val EDGE = Color(0xFF7F9FD0)

/** One ball of snow, [r] pixels round its middle at [at]. [turn] rolls its dents along. */
internal fun DrawScope.snowball(at: Offset, r: Float, turn: Float = 0f) {
    if (r < 1f) return
    drawCircle(Brush.radialGradient(0f to Color.White, 0.55f to Color(0xFFF7FAFF), 1f to Color(0xFFC4D6F1), center = at + Offset(-r * 0.32f, -r * 0.38f), radius = r * 1.45f), r, at)
    for (i in DENTS.indices step 3) {
        // Only on the side that faces us, and thinner towards the rim.
        val a = DENTS[i] + turn
        val x = sin(a) * DENTS[i + 1]
        val y = -sin(a + 1.5708f) * DENTS[i + 1]
        val w = r * DENTS[i + 2]
        drawOval(Color(0xFFB4C9EA), at + Offset(x * r - w, y * r - w * 0.6f), Size(w * 2, w * 1.2f), alpha = 0.55f)
    }
    drawCircle(EDGE, r, at, alpha = 0.6f, style = Stroke((r * 0.045f).coerceAtLeast(1f)))
}

private val DENTS = floatArrayOf(0.4f, 0.55f, 0.10f, 1.7f, 0.70f, 0.08f, 2.9f, 0.42f, 0.12f, 4.1f, 0.66f, 0.09f, 5.3f, 0.60f, 0.07f)

/**
 * The snowman, standing on [ground] (the middle under his feet), [unit] pixels to a dp. [time] in seconds moves his scarf and
 * the arm he waves with; [squash] presses him together for a moment when a ball lands.
 */
internal fun DrawScope.snowman(man: Snowman, ground: Offset, unit: Float, time: Float = 0f, squash: Float = 0f, waving: Boolean = false) {
    val radii = man.radii
    if (radii.isEmpty()) return
    val heights = man.heights
    // A soft shadow where he stands.
    drawOval(Color(0xFF35507E), ground + Offset(-radii[0] * 1.05f * unit, -radii[0] * 0.16f * unit), Size(radii[0] * 2.1f * unit, radii[0] * 0.32f * unit), alpha = 0.22f)
    withTransform({ scale(1f + squash * 0.10f, 1f - squash * 0.14f, ground) }) {
        fun middle(i: Int) = ground + Offset(0f, -heights[i] * unit)
        fun piece(d: String, at: Offset, k: Float, fill: Long = 0, line: Long = 0, width: Float = 0f, turn: Float = 0f, pivot: Offset = Offset.Zero) = withTransform({
            translate(at.x, at.y)
            scale(k, k, Offset.Zero)
            if (turn != 0f) rotate(turn, pivot)
        }) {
            if (fill != 0L) drawPath(pathOf(d), Color(fill))
            if (line != 0L) drawPath(pathOf(d), Color(line), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (man.done) {
            val k = radii[1] * unit / 100f
            piece(SnowmanArt.ARM_LEFT, middle(1), k, line = SnowmanArt.WOOD, width = 10f, turn = sin(time * 1.3f) * 2f, pivot = Offset(-84f, -14f))
            piece(SnowmanArt.ARM_RIGHT, middle(1), k, line = SnowmanArt.WOOD, width = 10f, turn = if (waving) -16f + sin(time * 9f) * 13f else sin(time * 1.3f + 1f) * 2f, pivot = Offset(84f, -14f))
        }
        snowball(middle(0), radii[0] * unit)
        if (radii.size > 1) snowball(middle(1), radii[1] * unit, 1.9f)
        if (!man.done) return@withTransform
        val b = radii[1] * unit
        for (y in listOf(0.02f, 0.42f)) drawCircle(Color(SnowmanArt.COAL), b * 0.085f, middle(1) + Offset(b * 0.04f, b * y))
        drawCircle(Color(SnowmanArt.COAL), b * 0.09f, middle(0) + Offset(0f, -radii[0] * unit * 0.42f))
        val head = middle(2)
        val k = radii[2] * unit / 100f
        man.hat.behind.forEach { piece(it.path, head, k, it.fill, it.line, it.width) }
        snowball(head, radii[2] * unit, 3.4f)
        SnowmanArt.face.forEach { piece(it.path, head, k, it.fill, it.line, it.width) }
        val wind = sin(time * 1.9f) * 5f
        piece(SnowmanArt.SCARF_END, head, k, man.scarf.fold, turn = wind, pivot = Offset(44f, 94f))
        piece(SnowmanArt.SCARF_FRINGE, head, k, line = man.scarf.fold, width = 7f, turn = wind, pivot = Offset(44f, 94f))
        piece(SnowmanArt.SCARF, head, k, man.scarf.cloth)
        piece(SnowmanArt.SCARF_FOLD, head, k, line = man.scarf.fold, width = 6f)
        man.hat.pieces.forEach { piece(it.path, head + Offset(0f, -man.hat.up * k), k, it.fill, it.line, it.width) }
    }
}
