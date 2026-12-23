package com.meyouww.core.designsystem.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/*
 * The numbers behind the 3D sky, the same as in web/garden.mjs: its textures, its meshes, where the
 * grass grows and the camera. No Android here, so they are tested on the JVM.
 */

/** The same row of "random" numbers every time, so the garden never changes shape. */
internal class Dice(private var seed: Long) {
    fun roll(): Double {
        seed = seed * 16807 % 2147483647
        return seed / 2147483647.0
    }
}

internal const val MATERIAL_SIZE = 256

/** Repeating noise, RGBA: the moon's height with craters, its dark seas, hills, and a fine grain. */
internal fun skyMaterial(): ByteArray {
    val size = MATERIAL_SIZE
    val dice = Dice(7)
    val lattice = DoubleArray(4096) { dice.roll() }
    fun smooth(t: Double) = t * t * (3 - 2 * t)
    fun noise(x: Int, y: Int, period: Int, salt: Int): Double {
        val gx = x.toDouble() * period / size
        val gy = y.toDouble() * period / size
        val i = floor(gx).toInt()
        val j = floor(gy).toInt()
        val u = smooth(gx - i)
        val v = smooth(gy - j)
        fun at(a: Int, b: Int) = lattice[((a % period) * 71 + (b % period) * 157 + salt * 911) and 4095]
        return (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v
    }
    fun cloud(x: Int, y: Int, first: Int, salt: Int, octaves: Int): Double {
        var sum = 0.0
        var part = 0.5
        var all = 0.0
        for (o in 0 until octaves) {
            sum += noise(x, y, first shl o, salt + o) * part
            all += part
            part *= 0.5
        }
        return sum / all
    }
    val height = FloatArray(size * size)
    for (y in 0 until size) for (x in 0 until size) height[y * size + x] = (0.5 + (cloud(x, y, 8, 3, 4) - 0.5) * 0.35).toFloat()
    repeat(70) {
        val cx = dice.roll() * size
        val cy = dice.roll() * size
        val r = 3 + 22 * dice.roll().pow(3)
        val reach = ceil(r * 1.6).toInt()
        val deep = 0.1 + 0.16 * min(1.0, r / 14)
        for (dy in -reach..reach) for (dx in -reach..reach) {
            val d = hypot(dx.toDouble(), dy.toDouble()) / r
            if (d > 1.6) continue
            // A bowl, a raised rim, and thrown-out dust fading away.
            val shape = if (d < 1) -deep * (1 - d * d) + deep * 0.45 * d.pow(6) else deep * 0.45 * (1 - (d - 1) / 0.6).pow(2)
            val at = ((cy + dy + size).toInt() % size) * size + (cx + dx + size).toInt() % size
            height[at] = (height[at] + shape).toFloat()
        }
    }
    val data = ByteArray(size * size * 4)
    fun byte(v: Double) = (v * 255).coerceIn(0.0, 255.0).toInt().toByte()
    var i = 0
    for (y in 0 until size) for (x in 0 until size) {
        val sea = cloud(x, y, 3, 20, 3)
        data[i * 4] = byte(height[i].toDouble())
        data[i * 4 + 1] = byte(smooth(((sea - 0.42) / 0.2).coerceIn(0.0, 1.0)))
        data[i * 4 + 2] = byte(cloud(x, y, 4, 40, 4))
        data[i * 4 + 3] = byte(noise(x, y, 64, 60) * 0.6 + noise(x, y, 128, 61) * 0.4)
        i++
    }
    return data
}

/** Corners and the triangles between them. */
internal class SkyMesh(val points: FloatArray, val index: ShortArray)

private fun quads(rows: Int, cols: Int): ShortArray {
    val index = ShortArray(rows * cols * 6)
    var k = 0
    for (j in 0 until rows) for (i in 0 until cols) {
        val a = j * (cols + 1) + i
        val b = a + cols + 1
        for (v in intArrayOf(a, a + 1, b, b, a + 1, b + 1)) index[k++] = v.toShort()
    }
    return index
}

internal fun skySphere(rows: Int, cols: Int): SkyMesh {
    val at = FloatArray((rows + 1) * (cols + 1) * 3)
    var k = 0
    for (j in 0..rows) for (i in 0..cols) {
        val a = PI * j / rows
        val b = 2 * PI * i / cols
        at[k++] = (sin(a) * cos(b)).toFloat()
        at[k++] = cos(a).toFloat()
        at[k++] = (sin(a) * sin(b)).toFloat()
    }
    return SkyMesh(at, quads(rows, cols))
}

internal fun skyFloor(cols: Int, rows: Int): SkyMesh {
    val at = FloatArray((rows + 1) * (cols + 1) * 2)
    var k = 0
    for (j in 0..rows) for (i in 0..cols) {
        at[k++] = i.toFloat() / cols * 2 - 1
        at[k++] = (j.toDouble() / rows).pow(1.4).toFloat()
    }
    return SkyMesh(at, quads(rows, cols))
}

/** Where everything grows: across, away, how tall, and a number of its own. Shuffled, so drawing fewer thins the field evenly. */
internal fun skySpots(dice: Dice, count: Int, tall: Double, vary: Double): FloatArray {
    val a = FloatArray(count * 4)
    for (i in 0 until count) {
        a[i * 4] = (dice.roll() * 2 - 1).toFloat()
        a[i * 4 + 1] = (3.7 - dice.roll().pow(0.72) * 9.6).toFloat()
        a[i * 4 + 2] = (tall + vary * dice.roll()).toFloat()
        a[i * 4 + 3] = dice.roll().toFloat()
    }
    return a
}

internal typealias Vec = FloatArray

internal fun vec(vararg v: Float): Vec = v
internal fun vec(vararg v: Double): Vec = FloatArray(v.size) { v[it].toFloat() }
internal fun Vec.mix(to: Vec, k: Float): Vec = FloatArray(size) { this[it] + (to[it] - this[it]) * k }
internal fun Vec.times(k: Float): Vec = FloatArray(size) { this[it] * k }
internal fun Vec.linear(): Vec = FloatArray(size) { this[it].toDouble().pow(2.2).toFloat() }
internal fun Vec.unit(): Vec = times(1f / sqrt(sumOf { (it * it).toDouble() }).toFloat())
internal fun cross(a: Vec, b: Vec): Vec = vec(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

/** Red, green and blue (0 to 1) of an ARGB colour. */
internal fun rgbOf(argb: Long): Vec = vec(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f)

internal const val SKY_NEAR = 0.1f
internal const val SKY_FAR = 40f

/** Column by column, projection times view, for an eye looking slightly down the field. */
internal fun skyCamera(aspect: Float, eye: Vec, pitch: Float, fov: Float): Vec {
    val f = 1f / tan(fov / 2f)
    val c = cos(pitch)
    val s = sin(pitch)
    val view = vec(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, -eye[0], -(c * eye[1] - s * eye[2]), -(s * eye[1] + c * eye[2]), 1f)
    val near = SKY_NEAR
    val far = SKY_FAR
    val lens = vec(f / aspect, 0f, 0f, 0f, 0f, f, 0f, 0f, 0f, 0f, (far + near) / (near - far), -1f, 0f, 0f, 2f * far * near / (near - far), 0f)
    val out = FloatArray(16)
    for (i in 0 until 4) for (j in 0 until 4) for (k in 0 until 4) out[i * 4 + j] += lens[k * 4 + j] * view[i * 4 + k]
    return out
}

/** The light's own view of the near field, for its shadow map. */
internal fun skyLightView(light: Vec, wide: Float): Vec {
    val right = cross(vec(0f, 0f, 1f), light).unit()
    val up = cross(light, right)
    val axes = listOf(right, up, light.times(-1f))
    val reach = vec(wide, 5.4f, 7f)
    val centre = vec(0f, 0.1f, 0.4f)
    val out = FloatArray(16)
    axes.forEachIndexed { r, axis ->
        for (c in 0 until 3) out[c * 4 + r] = axis[c] / reach[r]
        out[12 + r] = -(axis[0] * centre[0] + axis[1] * centre[1] + axis[2] * centre[2]) / reach[r]
    }
    out[15] = 1f
    return out
}

internal const val AROUND_W = 64
internal const val AROUND_H = 32

/** The hour's sky as a small picture all around, brighter than white where the light is. */
internal fun skyAround(top: Vec, middle: Vec, bottom: Vec, soil: Vec, light: Vec, lamp: Vec): ByteArray {
    val data = ByteArray(AROUND_W * AROUND_H * 4)
    val dark = soil.times(0.5f)
    var i = 0
    for (y in 0 until AROUND_H) for (x in 0 until AROUND_W) {
        val a = PI * (y + 0.5) / AROUND_H
        val b = ((x + 0.5) / AROUND_W - 0.5) * 2 * PI
        val dx = sin(a) * sin(b)
        val up = cos(a).toFloat()
        val dz = -sin(a) * cos(b)
        val c = when {
            up < 0f -> bottom.mix(dark, min(1f, -up * 4))
            up < 0.35f -> bottom.mix(middle, up / 0.35f)
            else -> middle.mix(top, (up - 0.35f) / 0.65f)
        }
        val near = max(0.0, dx * light[0] + up * light[1] + dz * light[2])
        val glow = near.pow(48) * 2.2 + near.pow(6) * 0.12
        for (k in 0 until 3) data[i++] = min(255.0, sqrt((c[k] + lamp[k] * glow) / 8) * 255).toInt().toByte()
        data[i++] = -1
    }
    return data
}

/** Eases a place towards where it should be, and jumps when it only has to turn up. */
internal fun ease(from: Float, to: Float, k: Float): Float = if (abs(to - from) < 0.0005f) to else from + (to - from) * k
