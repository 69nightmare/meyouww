package com.meyouww.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.deckPose
import com.meyouww.core.designsystem.component.rollOf
import org.junit.Test

class WhityDeckTest {
    @Test
    fun `every throw puts the next card on top and the old one at the back`() {
        for (step in 0..9) {
            // Resting, just before the next throw.
            val poses = (0 until 5).map { deckPose(it, if (step == 0) 0f else step + 0.9f) }
            assertThat(poses.indices.maxByOrNull { poses[it].order }).isEqualTo(step % 5)
            assertThat(poses[step % 5].x).isWithin(0.01f).of(0f)
            assertThat(poses.all { it.alpha > 0.99f }).isTrue()
            assertThat(poses.map { it.y }.toSet()).hasSize(5)
        }
    }

    @Test
    fun `the thrown card stays above the others until it is gone`() {
        val poses = (0 until 5).map { deckPose(it, 1.1f) }
        assertThat(poses[0].order).isGreaterThan(poses[1].order)
        assertThat(poses[0].x).isGreaterThan(20f)
    }

    @Test
    fun `letters roll in turn and all arrive`() {
        val word = 14
        assertThat(rollOf(0, word, 100f)).isGreaterThan(rollOf(5, word, 100f))
        assertThat((0 until word).all { rollOf(it, word, 250f + 25f * word) == 1f }).isTrue()
        assertThat(rollOf(59, 60, 570f)).isEqualTo(1f)
    }
}
