package com.meyouww.core.designsystem.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.collection.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** What throws shadows through the light of the 3D sky, or null where there is no such sky. */
internal val LocalSkyShade = staticCompositionLocalOf<SkyShade?> { null }

/** The list of chats: on a phone the sun and moon stand beside the title, as on the website (beside() in web/sky.mjs). */
@Composable
fun SkyBesideTitle() {
    val shade = LocalSkyShade.current ?: return
    if (LocalConfiguration.current.screenWidthDp > 800) return
    DisposableEffect(shade) {
        shade.titles++
        onDispose { shade.titles-- }
    }
}

/** One thing in the light's way. */
private class Caster(var corner: Dp, var picture: Int, var paint: ((Canvas, Paint) -> Unit)?) {
    var at: LayoutCoordinates? = null
}

/**
 * Everything on the screen that the light of the sun or moon can't pass: cards, bubbles, buttons,
 * stickers and drawings. They sign up while they are shown ([skyCaster]); a few times a second they
 * are painted black into a small picture that the 3D sky marches its light through.
 */
internal class SkyShade {
    private val casters = LinkedHashSet<Caster>()

    /** The sky's own place on the screen. Things in other windows (dialogs, sheets) have another root and are left out. */
    var frame: LayoutCoordinates? = null

    /** Where a chat's messages are: the sun and moon stand in it, so their light falls past the bubbles. */
    var stage: LayoutCoordinates? = null

    /** Shown while a page keeps the sun and moon beside its title, never behind it ([SkyBesideTitle]). */
    var titles = 0

    /** How many opaque pages lie over the sky. It needn't move behind them. */
    var covers = 0

    private var last = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()

    private fun add(c: Caster) { casters += c }
    private fun drop(c: Caster) { casters -= c }

    /** The [stage] as fractions of the sky's width and height, or null without one. */
    fun stagePlace(): Rect? {
        val sky = frame?.takeIf { it.isAttached } ?: return null
        val s = stage?.takeIf { it.isAttached } ?: return null
        val r = runCatching { sky.localBoundingBoxOf(s) }.getOrNull() ?: return null
        val w = sky.size.width.toFloat()
        val h = sky.size.height.toFloat()
        if (w <= 0f || h <= 0f || r.width < w * 0.3f || r.height < h * 0.2f) return null
        return Rect(r.left / w, r.top / h, r.right / w, r.bottom / h)
    }

    /** Paints what is in the way into [into], if anything moved since the last time. Main thread only. */
    fun paint(context: Context, density: Float, into: () -> Bitmap): Bitmap? {
        val sky = frame?.takeIf { it.isAttached } ?: return null
        val root = sky.findRootCoordinates()
        val home = sky.boundsInRoot()
        if (home.width <= 0f || home.height <= 0f) return null
        val seen = ArrayList<Triple<Caster, Rect, Rect>>()
        var key = 17
        for (c in casters) {
            val at = c.at ?: continue
            if (!at.isAttached || at.findRootCoordinates() !== root) continue
            val shown = at.boundsInRoot()
            if (shown.width < 2f || shown.height < 2f || !shown.overlaps(home)) continue
            val whole = root.localBoundingBoxOf(at, clipBounds = false)
            seen += Triple(c, shown, whole)
            for (v in floatArrayOf(shown.left, shown.top, shown.right, shown.bottom, whole.top, whole.left)) key = key * 31 + v.roundToInt()
            key = key * 31 + (c.paint?.let(System::identityHashCode) ?: c.picture)
            if (seen.size == MOST) break
        }
        if (key == last) return null
        last = key
        val picture = into()
        val canvas = Canvas(picture)
        picture.eraseColor(0)
        canvas.scale(picture.width / home.width, picture.height / home.height)
        canvas.translate(-home.left, -home.top)
        paint.color = android.graphics.Color.BLACK
        for ((c, shown, whole) in seen) {
            canvas.save()
            // Rows scrolled out of their list are hidden behind its edge.
            canvas.clipRect(shown.left, shown.top, shown.right, shown.bottom)
            box.set(whole.left, whole.top, whole.right, whole.bottom)
            val draw = c.paint
            when {
                draw != null -> {
                    canvas.translate(whole.left, whole.top)
                    draw(canvas, paint)
                }
                c.picture != 0 -> SkyCutouts.of(context, c.picture)?.let { b ->
                    // The picture keeps its shape inside its box.
                    val k = minOf(box.width() / b.width, box.height() / b.height)
                    val w = b.width * k / 2
                    val h = b.height * k / 2
                    box.set(box.centerX() - w, box.centerY() - h, box.centerX() + w, box.centerY() + h)
                    canvas.drawBitmap(b, null, box, paint)
                }
                else -> {
                    val r = minOf(c.corner.value * density, box.width() / 2, box.height() / 2)
                    canvas.drawRoundRect(box, r, r, paint)
                }
            }
            canvas.restore()
        }
        return picture
    }

    /** Paints everything again next time, even if nothing moved. */
    fun forget() { last = 0 }

    private class Element(val corner: Dp, val picture: Int, val paint: ((Canvas, Paint) -> Unit)?) : ModifierNodeElement<Node>() {
        override fun create() = Node(Caster(corner, picture, paint))
        override fun update(node: Node) {
            node.caster.corner = corner
            node.caster.picture = picture
            node.caster.paint = paint
        }
        override fun equals(other: Any?) = other is Element && other.corner == corner && other.picture == picture && other.paint === paint
        override fun hashCode() = (corner.hashCode() * 31 + picture) * 31 + System.identityHashCode(paint)
    }

    private class Node(val caster: Caster) : Modifier.Node(), LayoutAwareModifierNode, CompositionLocalConsumerModifierNode, ObserverModifierNode {
        private var shade: SkyShade? = null
        override fun onAttach() = onObservedReadsChanged()

        /** The 3D sky came or went: sign up with the one there is now. */
        override fun onObservedReadsChanged() {
            var now: SkyShade? = null
            observeReads { now = currentValueOf(LocalSkyShade) }
            if (now === shade) return
            shade?.drop(caster)
            shade = now
            now?.add(caster)
        }
        override fun onPlaced(coordinates: LayoutCoordinates) { caster.at = coordinates }
        override fun onDetach() {
            shade?.drop(caster)
            shade = null
            caster.at = null
        }
    }

    internal companion object {
        /** More than this many shadows are only a blur, and cost time. */
        private const val MOST = 90

        fun element(corner: Dp, picture: Int, paint: ((Canvas, Paint) -> Unit)?): Modifier = Element(corner, picture, paint)
    }
}

/** Small copies of the stickers, for their outlines. */
private object SkyCutouts {
    private val copies = LruCache<Int, Bitmap>(24)

    fun of(context: Context, @DrawableRes id: Int): Bitmap? = copies[id] ?: runCatching {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, id, size)
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = max(1, Integer.highestOneBit(max(1, size.outWidth / 64)))
        }
        BitmapFactory.decodeResource(context.resources, id, options)
    }.getOrNull()?.also { copies.put(id, it) }
}

/** A box with round corners that throws a shadow through the light of the 3D sky. */
internal fun Modifier.skyCaster(corner: Dp): Modifier = this.then(SkyShade.element(corner, 0, null))

/** A picture whose outline throws a shadow through the light of the 3D sky. */
internal fun Modifier.skyCaster(@DrawableRes picture: Int): Modifier = this.then(SkyShade.element(0.dp, picture, null))

/** Something that paints its own shadow, in its own pixels (a drawing). Give a new [paint] when it changes. */
fun Modifier.skyCaster(paint: (Canvas, Paint) -> Unit): Modifier = this.then(SkyShade.element(0.dp, 0, paint))

/** Where [place] (as in SkyMath: across, and down in screen widths) goes when the sky has a [stage]. */
internal fun onStage(x: Float, y: Float, stage: Rect?, tall: Float, height: Float, unit: Float): Offset {
    if (stage == null) return Offset(x, y)
    val top = stage.top * height + 46f * unit
    return Offset(stage.left + (stage.right - stage.left) * (0.1f + 0.8f * x), max(y * tall, top) / tall)
}
