package com.meyouww.core.designsystem.scene

import androidx.compose.ui.geometry.Rect
import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.wordRoll
import org.junit.Test
import java.io.File

class SkySceneTest {
    @Test
    fun `every shader the scene asks for is in the copied text`() {
        val shaders = parseShaders(File("src/main/res/raw/sky_shaders.txt").readText())
        assertThat(shaders.keys).containsExactly("sky", "moon", "ground", "grass", "flower", "gtao", "rays", "finish")
        shaders.values.forEach { (vertex, fragment) ->
            assertThat(vertex).startsWith("#version 300 es")
            assertThat(fragment).startsWith("#version 300 es")
        }
    }

    @Test
    fun `the moon's map has craters, repeats, and is the same every time`() {
        val a = skyMaterial()
        assertThat(a.size).isEqualTo(256 * 256 * 4)
        assertThat(a).isEqualTo(skyMaterial())
        val heights = (0 until 256 * 256).map { a[it * 4].toInt() and 0xFF }
        assertThat(heights.max() - heights.min()).isAtLeast(90)
        // No seam: the far edge goes on where the near edge starts.
        val jumps = (0 until 256).map { y -> kotlin.math.abs(heights[y * 256 + 255] - heights[y * 256]) }
        assertThat(jumps.average()).isLessThan(8.0)
    }

    @Test
    fun `meshes only point at corners they have`() {
        val ball = skySphere(72, 112)
        assertThat(ball.index.size).isEqualTo(72 * 112 * 6)
        assertThat(ball.index.maxOf { it.toInt() and 0xFFFF }).isEqualTo(ball.points.size / 3 - 1)
        val floor = skyFloor(110, 34)
        assertThat(floor.index.maxOf { it.toInt() and 0xFFFF }).isEqualTo(floor.points.size / 2 - 1)
    }

    @Test
    fun `a phone that keeps up keeps everything, a slow one draws less and in the end nothing`() {
        val quick = SkyPace()
        repeat(2_000) { assertThat(quick.took(9f)).isFalse() }
        assertThat(quick.level).isEqualTo(3)
        val slow = SkyPace()
        val steps = (1..2_000).asSequence().takeWhile { slow.level >= 0 }.count { slow.took(60f) }
        assertThat(steps).isEqualTo(4)
        assertThat(slow.level).isEqualTo(-1)
        // One hiccup is nothing, and the lightest version may take a little longer.
        val hiccup = SkyPace()
        repeat(100) { hiccup.took(8f) }
        assertThat(hiccup.took(90f)).isFalse()
        val light = SkyPace(level = 0)
        repeat(500) { assertThat(light.took(24f)).isFalse() }
    }

    @Test
    fun `in a chat the sun stands among the messages`() {
        val home = onStage(0.5f, 0.09f, null, 390f, 844f, 1f)
        assertThat(home.y).isEqualTo(0.09f)
        val chat = onStage(0.5f, 0.09f, Rect(0f, 0.15f, 1f, 0.9f), 390f, 844f, 1f)
        assertThat(chat.x).isWithin(0.001f).of(0.5f)
        // Below the top of the messages, clear of the header.
        assertThat(chat.y * 390f).isWithin(0.1f).of(0.15f * 844f + 46f)
        assertThat(onStage(0f, 0.6f, Rect(0f, 0.15f, 1f, 0.9f), 390f, 844f, 1f).x).isWithin(0.001f).of(0.1f)
    }

    @Test
    fun `the name's letters roll one after another and come to rest`() {
        assertThat(wordRoll(0, 0f)).isEqualTo(0f)
        assertThat(wordRoll(0, 0.45f)).isGreaterThan(wordRoll(3, 0.45f))
        assertThat(wordRoll(6, 0.2f)).isEqualTo(0f)
        assertThat(wordRoll(0, 1.2f)).isEqualTo(1f)
        // A full turn shows the same letter again, so starting over can't be seen.
        assertThat(wordRoll(0, 1.95f)).isEqualTo(0f)
    }
}
