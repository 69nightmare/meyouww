package com.meyouww.core.designsystem.scene

import android.graphics.Bitmap
import android.opengl.GLES30 as GL
import android.opengl.GLUtils
import com.meyouww.core.designsystem.theme.MoonShape
import com.meyouww.core.designsystem.theme.SkyColors
import com.meyouww.core.designsystem.theme.SkyOrb
import com.meyouww.core.designsystem.theme.SkyPalette
import com.meyouww.core.designsystem.theme.SkyPhase
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Everything one picture of the sky needs. Lengths are dp; [sun] and [moon] are as in SkyMath. */
internal class SkyFrame(
    val width: Float,
    val height: Float,
    val seconds: Float,
    /** How strongly each phase's sky shows, in the order of [SkyPhase]. */
    val on: FloatArray,
    val phase: SkyPhase,
    val sun: SkyOrb,
    val moon: SkyOrb,
    val shape: MoonShape,
    /** Days since 1970, for the moon's slow rocking. */
    val day: Double,
    /** How far the night has gone (SkyMath.deep): black, starry and lit by the moon alone. */
    val deep: Float = 0f,
    /** A moonless night (SkyMath.gone): nothing but black and the stars. */
    val gone: Float = 0f,
) {
    /** One design unit: a phone's width, growing a little on big screens. */
    val unit: Float get() = (width / 390f).coerceIn(0.8f, 1.7f)
}

/** The garden's colours for a phase: roots, tips, soil, and the colour and strength of the sun or moon. */
private class Green(root: Long, tip: Long, soil: Long, lamp: Long, val strength: Float) {
    val root = rgbOf(root)
    val tip = rgbOf(tip)
    val soil = rgbOf(soil)
    val lamp = rgbOf(lamp)
}

// As in web/garden.mjs. scripts/test_web.mjs compares them.
private val GREENS = listOf(
    Green(0x3F7D5C, 0xD6D98C, 0x6F9F76, 0xFFD2B0, 2.2f),
    Green(0x2F8A52, 0xB4E678, 0x5FAE66, 0xFFF1CF, 2.7f),
    Green(0x5F7F3A, 0xFFD873, 0x8C9549, 0xFFB873, 2.9f),
    Green(0x3F4C86, 0xA596DC, 0x56609C, 0xD9A4E0, 0.9f),
    Green(0x2A4A5E, 0x93BDB8, 0x38556A, 0xD3DEFF, 0.95f),
)
private val BEAMS = listOf(0xFFF0DC, 0xFFFFFF, 0xFFF0C4, 0xFFD9EC, 0xCFD8FF).map { rgbOf(it.toLong()) }
private val SUN_POWER = floatArrayOf(0.2f, 0.17f, 0.24f, 0.18f, 0.1f)
private val SUN_FACE = listOf(0xFFE9B8, 0xFFF3B0, 0xFFD27A, 0xFFB48A, 0xFFF0C9).map { rgbOf(it.toLong()) }
private val SUN_GLOW = listOf(0xFFDCAA to 0x8C, 0xFFF6BE to 0xB3, 0xFFBE6E to 0x99, 0xFF9682 to 0x80, 0xFFF0C9 to 0x33)
    .map { (colour, alpha) -> rgbOf(colour.toLong()) + (alpha / 255f) }

private const val BLADES = 11_000
private const val FLOWERS = 230
private const val SHADE_W = 2048
private const val SHADE_H = 1024
private const val FOV = 0.62f

internal class SkySceneException(message: String) : Exception(message)

/** The shaders by name, from the text that scripts/sky_shaders.mjs copies from web/garden.mjs. */
internal fun parseShaders(text: String): Map<String, Pair<String, String>> {
    val parts = text.split("//@ ").filter { it.isNotBlank() }.associate { part ->
        val line = part.indexOf('\n')
        part.substring(0, line).trim() to part.substring(line + 1)
    }
    return parts.keys.map { it.substringBefore(' ') }.distinct().associateWith { parts.getValue("$it vertex") to parts.getValue("$it fragment") }
}

/**
 * The 3D part of the Living Sky, in OpenGL ES 3: the sky, a textured moon in
 * tonight's real shape, and a little garden along the bottom. It is web/garden.mjs with the same shaders:
 * displaced meshes with one map projected from three sides, instanced grass and flowers in the wind, light
 * from the hour's sky and a filmic curve, soft shadows, ambient occlusion (GTAO), and shafts of light that
 * cards, bubbles, stickers and drawings throw shadows through.
 *
 * Every call needs the thread with the GL context. Throws [SkySceneException] when the phone can't draw it.
 */
internal class SkyScene(shaders: Map<String, Pair<String, String>>, private var way: Int = 0) {
    private class Program(val id: Int) {
        private val where = HashMap<String, Int>()
        private fun at(name: String) = where.getOrPut(name) { GL.glGetUniformLocation(id, name) }
        fun set(name: String, v: Float) = GL.glUniform1f(at(name), v)
        fun unit(name: String, i: Int) = GL.glUniform1i(at(name), i)
        fun set(name: String, v: Vec) = when (v.size) {
            2 -> GL.glUniform2fv(at(name), 1, v, 0)
            3 -> GL.glUniform3fv(at(name), 1, v, 0)
            4 -> GL.glUniform4fv(at(name), 1, v, 0)
            else -> GL.glUniformMatrix4fv(at(name), 1, false, v, 0)
        }
    }

    private class Shape(val vao: Int, val count: Int)

    private val programs = shaders.mapValues { (name, text) -> build(name, text.first, text.second) }

    /** One way of drawing the garden: with colours brighter than white, and with smooth edges. */
    private class Way(val hdr: Boolean, val smoothEdges: Boolean)

    // The best first. Graphics drivers differ, and some leave the garden empty without saying anything is wrong.
    private val ways: List<Way> = GL.glGetString(GL.GL_EXTENSIONS).orEmpty().let { can ->
        val half = "EXT_color_buffer_float" in can || "EXT_color_buffer_half_float" in can
        listOf(Way(true, true), Way(false, true), Way(true, false), Way(false, false)).filter { half || !it.hdr }
    }
    private var proven = false

    /** No way of drawing it left anything in the garden. */
    var bare = false
        private set

    /** Whether the garden's depth can be read, which the shade between the blades needs. */
    private var deep = true

    private val map = texture(GL.GL_LINEAR, GL.GL_REPEAT).also { image(GL.GL_RGBA, MATERIAL_SIZE, MATERIAL_SIZE, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, bytes(skyMaterial())) }
    private val around = texture(GL.GL_LINEAR, GL.GL_CLAMP_TO_EDGE).also {
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR_MIPMAP_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_S, GL.GL_REPEAT)
    }
    private val mask = texture(GL.GL_LINEAR, GL.GL_CLAMP_TO_EDGE).also { image(GL.GL_RGBA, 1, 1, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, bytes(ByteArray(4))) }
    private val shade = texture(GL.GL_NEAREST, GL.GL_CLAMP_TO_EDGE).also { image(GL.GL_DEPTH_COMPONENT24, SHADE_W, SHADE_H, GL.GL_DEPTH_COMPONENT, GL.GL_UNSIGNED_INT, null) }
    private val casting = target(GL.GL_DEPTH_ATTACHMENT to shade).also {
        GL.glDrawBuffers(1, intArrayOf(GL.GL_NONE), 0)
        GL.glReadBuffer(GL.GL_NONE)
        check("shadow map")
    }

    // Pictures that follow the window's size.
    private var plants = 0
    private var depth = 0
    private var closed = 0
    private var shafts = 0
    private var garden = 0
    private var smooth = 0
    private var shut = 0
    private var air = 0
    private var colourBuffer = 0
    private var depthBuffer = 0
    private var fullW = 0
    private var fullH = 0
    private var gardenH = 0

    private val quad: Shape
    private val ball: Shape
    private val floor: Shape
    private val grass: Shape
    private val stems: Shape
    private val flowers: Shape

    init {
        val corners = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val leaf = floatArrayOf(-1f, 0f, 1f, 0f, -1f, 0.33f, 1f, 0.33f, -1f, 0.66f, 1f, 0.66f, -1f, 1f, 1f, 1f)
        val dice = Dice(11)
        val stalks = skySpots(dice, FLOWERS, 0.34, 0.26)
        val sphere = skySphere(72, 112)
        val ground = skyFloor(110, 34)
        quad = shape(corners, 2)
        ball = shape(sphere.points, 3, sphere.index)
        floor = shape(ground.points, 2, ground.index)
        grass = shape(leaf, 2, null, skySpots(dice, BLADES, 0.17, 0.24))
        stems = shape(leaf, 2, null, stalks)
        flowers = shape(corners, 2, null, stalks)
    }

    /** 3 everything · 2 no ambient occlusion, simpler shadows · 1 fewer plants · 0 fewer still, no shadows or shafts. */
    var level = 3

    private var skyKey: Any? = null

    /** What is on the screen right now, as a small see-through picture. */
    fun occluders(picture: Bitmap) {
        bind(2, mask)
        GLUtils.texImage2D(GL.GL_TEXTURE_2D, 0, picture, 0)
    }

    /** Draws [frame] into framebuffer [screen], [pixelsW] by [pixelsH]. */
    fun draw(frame: SkyFrame, pixelsW: Int, pixelsH: Int, screen: Int = 0) {
        val w = frame.width
        val h = frame.height
        val tall = min(h * 0.34f, 230f)
        val strip = tall / h
        resize(pixelsW, pixelsH, max(8, (pixelsH * strip).roundToInt()))
        val on = frame.on
        val phase = frame.phase.ordinal
        val shape = frame.shape
        val lit = shape.lit.toFloat()
        val time = frame.seconds
        val unit = frame.unit
        fun blend(pick: (Int) -> Vec): Vec {
            var c = pick(4)
            for (i in 0 until 5) if (on[i] > 0.003f) c = c.mix(pick(i), on[i])
            return c
        }
        fun sky(pick: (SkyColors) -> Long) = blend { rgbOf(pick(PALETTES[it])) }
        val dark = 1f - maxOf(on[0], on[1], on[2])
        val nightish = if (on[0] + on[1] + on[2] + on[3] == 0f) 1f else on[4]
        // Towards ten the sky goes out: on an OLED screen those pixels are off.
        val top = (sky { it.top }).times(1f - frame.deep)
        val middle = (sky { it.middle }).times(1f - frame.deep)
        val bottom = (sky { it.bottom }).times(1f - frame.deep)
        val lunar = dark > 0.5f && frame.moon.alpha > 0.01f
        val from = if (lunar) frame.moon else frame.sun
        val high = max(0f, (240f - from.y * 390f) / 206f)
        // The light stands ahead of us in the sky, so blades glow through and shadows fall towards the viewer.
        val light = vec((from.x - 0.5f) * 2.1f, 0.42f + 0.75f * high, -0.62f).unit()
        val strength = blend { vec(GREENS[it].strength) }[0] * (if (lunar) 0.35f + 0.9f * lit else 1f) * (if (from.alpha < 0.01f) 0.35f else 1f)
        val lamp = blend { GREENS[it].lamp }.linear().times(strength)
        val roots = blend { GREENS[it].root }.linear()
        val tips = blend { GREENS[it].tip }.linear()
        val soil = blend { GREENS[it].soil }.linear()
        bind(0, map)
        val key = listOf(phase, (from.x * 60).roundToInt(), (lit * 100).roundToInt(), on.foldIndexed(0f) { i, a, v -> a + v * (i + 1) * 9 }.roundToInt())
        if (key != skyKey) {
            skyKey = key
            bind(1, around)
            image(GL.GL_RGBA, AROUND_W, AROUND_H, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, bytes(skyAround(top.linear(), middle.linear(), bottom.linear(), soil, light, lamp)))
            GL.glGenerateMipmap(GL.GL_TEXTURE_2D)
        }
        bind(1, around)
        val aspect = w / tall
        val eye = vec(0f, 1.05f, 5.6f)
        val lens = vec(tan(FOV / 2) * aspect, tan(FOV / 2))
        val soft = if (level > 2) 2f else if (level > 0) 1f else 0f
        val share = min(1f, w / 1300f) * floatArrayOf(0.35f, 0.6f, 1f, 1f)[level]
        val blades = (BLADES * max(0.1f, share)).roundToInt()
        val blooms = (FLOWERS * max(0.2f, share)).roundToInt()
        val view = skyCamera(aspect, eye, 0.115f, FOV)
        val cast = skyLightView(light, min(12f, lens[0] * 6.6f))
        val haze = bottom.linear()

        fun lit(name: String, casts: Boolean) = use(name).apply {
            unit("around", 1)
            unit("shade", if (casts) 4 else 3)
            set("view", view)
            set("eye", eye)
            set("lens", lens)
            set("time", time)
            set("toLight", cast)
            set("light", light)
            set("lamp", lamp)
            set("soft", soft)
            set("haze", haze)
            set("casting", if (casts) 1f else 0f)
        }
        fun plantsPass(casts: Boolean) {
            if (!casts) {
                lit("ground", false).apply { set("soil", soil); set("tip", tips) }
                elements(floor)
            }
            val blade = lit("grass", casts).apply { set("root", roots); set("tip", tips); set("wide", 0.017f) }
            instances(grass, 8, blades)
            blade.set("wide", 0.011f)
            instances(stems, 8, blooms)
            lit("flower", casts)
            instances(flowers, 4, blooms)
        }
        /** Draws the garden and says whether anything came of it. */
        fun grow(): Boolean {
            GL.glDisable(GL.GL_BLEND)
            GL.glDisable(GL.GL_CULL_FACE)
            GL.glEnable(GL.GL_DEPTH_TEST)
            GL.glDepthMask(true)
            GL.glClearDepthf(1f)
            bind(3, 0)
            bind(4, mask)
            if (soft > 0f) {
                GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, casting)
                GL.glViewport(0, 0, SHADE_W, SHADE_H)
                GL.glClear(GL.GL_DEPTH_BUFFER_BIT)
                plantsPass(true)
            }
            bind(3, shade)
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, garden)
            GL.glViewport(0, 0, fullW, gardenH)
            GL.glClearColor(0f, 0f, 0f, 0f)
            GL.glClear(GL.GL_COLOR_BUFFER_BIT or GL.GL_DEPTH_BUFFER_BIT)
            plantsPass(false)
            if (garden != smooth) {
                if (!proven) errors()
                GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, garden)
                GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, smooth)
                // One at a time: where the depth can't be copied, the colours still are.
                GL.glBlitFramebuffer(0, 0, fullW, gardenH, 0, 0, fullW, gardenH, GL.GL_COLOR_BUFFER_BIT, GL.GL_NEAREST)
                if (!proven) errors()
                if (deep) GL.glBlitFramebuffer(0, 0, fullW, gardenH, 0, 0, fullW, gardenH, GL.GL_DEPTH_BUFFER_BIT, GL.GL_NEAREST)
                if (!proven && errors() > 0) deep = false
                // Phones draw in tiles: this one's samples need not be written out.
                GL.glInvalidateFramebuffer(GL.GL_READ_FRAMEBUFFER, 2, intArrayOf(GL.GL_COLOR_ATTACHMENT0, GL.GL_DEPTH_ATTACHMENT), 0)
            }
            return proven || planted()
        }
        while (!grow()) {
            // The last way is kept even if it is bare: the sky and moon are still worth having.
            if (way >= ways.lastIndex) {
                bare = true
                break
            }
            way++
            deep = true
            build()
        }
        proven = true
        val shaded = level > 2 && deep
        GL.glDisable(GL.GL_DEPTH_TEST)
        if (shaded) {
            bind(5, depth)
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, shut)
            GL.glViewport(0, 0, fullW / 2, gardenH / 2)
            use("gtao").apply {
                unit("depth", 5)
                set("lens", lens)
                set("texel", vec(1f / fullW, 1f / gardenH))
                set("reach", vec((SKY_FAR + SKY_NEAR) / (SKY_NEAR - SKY_FAR), 2 * SKY_FAR * SKY_NEAR / (SKY_NEAR - SKY_FAR)))
                set("slices", 3f)
            }
            fill()
        }
        val beam = blend { BEAMS[it] }
        val shines = 1f - frame.gone
        // Before ten the moon only tints the air. On the black of the night its light comes down in shafts.
        val power = from.alpha * shines * if (lunar) (0.05f + 0.2f * lit) * (1f - frame.deep) + (0.22f + 0.38f * sqrt(lit)) * frame.deep else SUN_POWER[phase]
        val veil = from.alpha * if (lunar) 0.1f + 0.34f * lit else 0.2f
        bind(6, plants)
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, air)
        GL.glViewport(0, 0, max(2, fullW / 4), max(2, fullH / 4))
        if (level > 0) {
            bind(2, mask)
            use("rays").apply {
                unit("mask", 2)
                unit("plants", 6)
                set("size", vec(w, h))
                set("source", vec(from.x, from.y * 390f * unit / h))
                set("strip", strip)
                set("steps", if (level > 2) 40f else 22f)
                set("power", power)
                set("wide", 58f * unit * frame.deep)
                set("deep", frame.deep)
                set("time", time)
            }
            fill()
        } else {
            GL.glClearColor(0f, 0f, 0f, 1f)
            GL.glClear(GL.GL_COLOR_BUFFER_BIT)
        }
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, screen)
        GL.glViewport(0, 0, fullW, fullH)
        bind(7, shafts)
        use("sky").apply {
            unit("shafts", 7)
            set("top", top)
            set("middle", middle)
            set("bottom", bottom)
            set("beam", beam)
            set("veil", veil)
            set("deep", frame.deep)
            set("gone", frame.gone)
            set("sunface", SUN_FACE[phase])
            set("sunglow", SUN_GLOW[phase])
            set("size", vec(w, h))
            set("time", time)
            set("unit", unit)
            set("starry", dark * (0.3f + 0.45f * nightish))
            set("sunat", vec(frame.sun.x * w, frame.sun.y * 390f * unit, 36f * unit, frame.sun.alpha))
            set("moonat", vec(frame.moon.x * w, frame.moon.y * 390f * unit, 34f * unit, frame.moon.alpha * shines * (0.25f + 0.75f * lit)))
        }
        fill()
        GL.glEnable(GL.GL_BLEND)
        GL.glBlendFunc(GL.GL_ONE, GL.GL_ONE_MINUS_SRC_ALPHA)
        if (frame.moon.alpha * shines > 0.01f) {
            // Tonight's phase: the light circles the moon once a month. New moon: from behind. Full: from the front.
            val angle = 2 * PI * shape.age / 29.530588853
            val rock = 0.35 + 0.12 * sin(frame.day / 4.35)
            GL.glEnable(GL.GL_CULL_FACE)
            GL.glCullFace(GL.GL_BACK)
            use("moon").apply {
                set("place", vec(frame.moon.x * w, frame.moon.y * 390f * unit, 34f * unit, frame.moon.alpha * shines))
                set("size", vec(w, h))
                set("light", vec(sin(angle), 0.12, -cos(angle)).unit())
                set("turn", vec(sin(rock), cos(rock)))
                set("time", time)
                set("deep", frame.deep)
            }
            elements(ball)
            GL.glDisable(GL.GL_CULL_FACE)
        }
        bind(4, closed)
        bind(5, depth)
        GL.glViewport(0, 0, fullW, gardenH)
        use("finish").apply {
            unit("plants", 6)
            unit("closed", 4)
            unit("depth", 5)
            unit("shafts", 7)
            set("beam", beam)
            set("strip", strip)
            set("veil", veil)
            set("deep", frame.deep)
            set("gone", frame.gone)
            set("pool", from.x)
            set("occluded", if (shaded) 1f else 0f)
            set("texel", vec(2f / fullW, 2f / gardenH))
        }
        fill()
        GL.glBindVertexArray(0)
    }

    private fun resize(w: Int, h: Int, tall: Int) {
        if (w == fullW && h == fullH && tall == gardenH) return
        fullW = w
        fullH = h
        gardenH = tall
        build()
    }

    /** Makes the pictures for the current [way], or the next one this phone accepts. */
    private fun build() {
        while (true) {
            drop()
            if (make(ways[way])) return
            if (way >= ways.lastIndex) throw SkySceneException("no framebuffer for $fullW x $fullH")
            way++
        }
    }

    /** Which way the garden is drawn, for the log. */
    val how: String get() = "way ${way + 1}: " + (if (ways[way].hdr) "bright colours" else "plain colours") + (if (ways[way].smoothEdges) ", smooth edges" else "") + (if (deep) ", depth" else "") + (if (bare) ", but it stays bare" else "")

    /** Whether the ground is in the finished picture: it always reaches the bottom edge. */
    private fun planted(): Boolean {
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, smooth)
        val spot = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
        return listOf(0.2f, 0.5f, 0.8f).any { x ->
            spot.clear()
            if (ways[way].hdr) {
                GL.glReadPixels((fullW * x).toInt(), 1, 1, 1, GL.GL_RGBA, GL.GL_FLOAT, spot)
                spot.asFloatBuffer().get(3) > 0.5f
            } else {
                GL.glReadPixels((fullW * x).toInt(), 1, 1, 1, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, spot)
                (spot.get(3).toInt() and 0xFF) > 127
            }
        }
    }

    private fun errors(): Int {
        var n = 0
        while (n < 8 && GL.glGetError() != GL.GL_NO_ERROR) n++
        return n
    }

    private fun drop() {
        GL.glDeleteTextures(4, intArrayOf(plants, depth, closed, shafts), 0)
        GL.glDeleteFramebuffers(4, intArrayOf(if (garden == smooth) 0 else garden, smooth, shut, air), 0)
        GL.glDeleteRenderbuffers(2, intArrayOf(colourBuffer, depthBuffer), 0)
    }

    private fun make(way: Way): Boolean {
        val kind = if (way.hdr) GL.GL_RGBA16F else GL.GL_RGBA8
        val type = if (way.hdr) GL.GL_HALF_FLOAT else GL.GL_UNSIGNED_BYTE
        plants = texture(GL.GL_LINEAR, GL.GL_CLAMP_TO_EDGE)
        image(kind, fullW, gardenH, GL.GL_RGBA, type, null)
        depth = texture(GL.GL_NEAREST, GL.GL_CLAMP_TO_EDGE)
        image(GL.GL_DEPTH_COMPONENT24, fullW, gardenH, GL.GL_DEPTH_COMPONENT, GL.GL_UNSIGNED_INT, null)
        closed = texture(GL.GL_LINEAR, GL.GL_CLAMP_TO_EDGE)
        image(GL.GL_RGBA8, max(1, fullW / 2), max(1, gardenH / 2), GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, null)
        shafts = texture(GL.GL_LINEAR, GL.GL_CLAMP_TO_EDGE)
        image(GL.GL_RGBA8, max(2, fullW / 4), max(2, fullH / 4), GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, null)
        smooth = target(GL.GL_COLOR_ATTACHMENT0 to plants, GL.GL_DEPTH_ATTACHMENT to depth)
        var whole = complete()
        shut = target(GL.GL_COLOR_ATTACHMENT0 to closed)
        whole = complete() && whole
        air = target(GL.GL_COLOR_ATTACHMENT0 to shafts)
        whole = complete() && whole
        colourBuffer = 0
        depthBuffer = 0
        if (!way.smoothEdges) {
            garden = smooth
            return errors() == 0 && whole
        }
        val most = IntArray(1).also { GL.glGetIntegerv(GL.GL_MAX_SAMPLES, it, 0) }[0]
        garden = one { GL.glGenFramebuffers(1, it, 0) }
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, garden)
        fun store(format: Int, point: Int): Int {
            val b = one { GL.glGenRenderbuffers(1, it, 0) }
            GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, b)
            GL.glRenderbufferStorageMultisample(GL.GL_RENDERBUFFER, min(4, most), format, fullW, gardenH)
            GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, point, GL.GL_RENDERBUFFER, b)
            return b
        }
        colourBuffer = store(kind, GL.GL_COLOR_ATTACHMENT0)
        depthBuffer = store(GL.GL_DEPTH_COMPONENT24, GL.GL_DEPTH_ATTACHMENT)
        whole = complete() && whole
        return errors() == 0 && whole
    }

    private fun use(name: String): Program = programs.getValue(name).also {
        GL.glUseProgram(it.id)
        it.unit("map", 0)
    }

    private fun fill() {
        GL.glBindVertexArray(quad.vao)
        GL.glDrawArrays(GL.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun elements(shape: Shape) {
        GL.glBindVertexArray(shape.vao)
        GL.glDrawElements(GL.GL_TRIANGLES, shape.count, GL.GL_UNSIGNED_SHORT, 0)
    }

    private fun instances(shape: Shape, corners: Int, many: Int) {
        GL.glBindVertexArray(shape.vao)
        GL.glDrawArraysInstanced(GL.GL_TRIANGLE_STRIP, 0, corners, many)
    }

    private companion object {
        val PALETTES = listOf(SkyPalette.dawn, SkyPalette.day, SkyPalette.gold, SkyPalette.dusk, SkyPalette.night)

        fun one(make: (IntArray) -> Unit): Int = IntArray(1).also(make)[0]

        fun complete() = GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) == GL.GL_FRAMEBUFFER_COMPLETE

        fun check(what: String) {
            if (!complete()) throw SkySceneException("$what isn't supported")
        }

        fun build(name: String, vertex: String, fragment: String): Program {
            val id = GL.glCreateProgram()
            for ((kind, text) in listOf(GL.GL_VERTEX_SHADER to vertex, GL.GL_FRAGMENT_SHADER to fragment)) {
                val s = GL.glCreateShader(kind)
                GL.glShaderSource(s, text)
                GL.glCompileShader(s)
                val ok = one { GL.glGetShaderiv(s, GL.GL_COMPILE_STATUS, it, 0) }
                if (ok == 0) throw SkySceneException("$name: ${GL.glGetShaderInfoLog(s)}")
                GL.glAttachShader(id, s)
                GL.glDeleteShader(s)
            }
            // One vertex layout for all, so a mesh works for drawing and for casting shadows.
            GL.glBindAttribLocation(id, 0, "p")
            GL.glBindAttribLocation(id, 1, "spot")
            GL.glLinkProgram(id)
            if (one { GL.glGetProgramiv(id, GL.GL_LINK_STATUS, it, 0) } == 0) throw SkySceneException("$name: ${GL.glGetProgramInfoLog(id)}")
            return Program(id)
        }

        fun texture(filter: Int, wrap: Int): Int {
            val t = one { GL.glGenTextures(1, it, 0) }
            GL.glBindTexture(GL.GL_TEXTURE_2D, t)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, filter)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, filter)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_S, wrap)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_T, wrap)
            return t
        }

        fun image(kind: Int, w: Int, h: Int, format: Int, type: Int, data: Buffer?) =
            GL.glTexImage2D(GL.GL_TEXTURE_2D, 0, kind, w, h, 0, format, type, data)

        fun target(vararg parts: Pair<Int, Int>): Int {
            val f = one { GL.glGenFramebuffers(1, it, 0) }
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, f)
            for ((point, t) in parts) GL.glFramebufferTexture2D(GL.GL_FRAMEBUFFER, point, GL.GL_TEXTURE_2D, t, 0)
            return f
        }

        fun bind(i: Int, t: Int) {
            GL.glActiveTexture(GL.GL_TEXTURE0 + i)
            GL.glBindTexture(GL.GL_TEXTURE_2D, t)
        }

        fun bytes(data: ByteArray): ByteBuffer = ByteBuffer.allocateDirect(data.size).order(ByteOrder.nativeOrder()).put(data).apply { position(0) }

        fun upload(kind: Int, size: Int, data: Buffer) {
            GL.glBindBuffer(kind, one { GL.glGenBuffers(1, it, 0) })
            GL.glBufferData(kind, size, data, GL.GL_STATIC_DRAW)
        }

        fun floats(a: FloatArray): Buffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(a).apply { position(0) }

        fun attribute(i: Int, n: Int, every: Int) {
            GL.glEnableVertexAttribArray(i)
            GL.glVertexAttribPointer(i, n, GL.GL_FLOAT, false, 0, 0)
            GL.glVertexAttribDivisor(i, every)
        }

        fun shape(points: FloatArray, n: Int, index: ShortArray? = null, spots: FloatArray? = null): Shape {
            val vao = one { GL.glGenVertexArrays(1, it, 0) }
            GL.glBindVertexArray(vao)
            upload(GL.GL_ARRAY_BUFFER, points.size * 4, floats(points))
            attribute(0, n, 0)
            if (spots != null) {
                upload(GL.GL_ARRAY_BUFFER, spots.size * 4, floats(spots))
                attribute(1, 4, 1)
            }
            if (index != null) {
                upload(GL.GL_ELEMENT_ARRAY_BUFFER, index.size * 2, ByteBuffer.allocateDirect(index.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(index).apply { position(0) })
            }
            GL.glBindVertexArray(0)
            return Shape(vao, index?.size ?: (points.size / n))
        }
    }
}
