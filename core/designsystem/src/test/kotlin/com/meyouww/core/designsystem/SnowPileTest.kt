package com.meyouww.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.PILE_STEP
import com.meyouww.core.designsystem.component.Pile
import com.meyouww.core.designsystem.component.WIPE_REACH
import org.junit.Test

class SnowPileTest {
    private fun pile() = Pile(7, 13f).apply { fit(340f) }

    @Test
    fun `a new card already has snow, highest in the middle and none at its ends`() {
        val pile = pile()
        val tops = pile.snow.indices.map(pile::top)
        assertThat(tops.first()).isEqualTo(0f)
        assertThat(tops.last()).isEqualTo(0f)
        assertThat(tops.max()).isGreaterThan(6f)
        assertThat(tops.max()).isAtMost(13f)
        assertThat(tops.zipWithNext { a, b -> kotlin.math.abs(a - b) }.max()).isLessThan(3f)
    }

    @Test
    fun `a finger clears what it passes and nothing else`() {
        val pile = pile()
        assertThat(pile.wipe(100f, 180f)).isGreaterThan(5f)
        for (i in pile.snow.indices) {
            val x = i * PILE_STEP
            if (x in 95f..185f) assertThat(pile.snow[i]).isEqualTo(0f)
            if (x < 100f - WIPE_REACH || x > 180f + WIPE_REACH) assertThat(pile.snow[i]).isEqualTo(0.62f)
        }
        // Nothing more comes off the same place.
        assertThat(pile.wipe(180f, 100f)).isEqualTo(0f)
    }

    @Test
    fun `one swipe across cleans a whole card, and it fills again in a while`() {
        val pile = pile()
        for (x in 0..34) pile.wipe(x * 10f, x * 10f + 10f)
        assertThat(pile.snow.max()).isEqualTo(0f)
        pile.grow(10f)
        assertThat(pile.snow.max()).isLessThan(0.2f)
        repeat(20) { pile.grow(6f) }
        assertThat(pile.snow.min()).isEqualTo(1f)
        assertThat(pile.grow(1f)).isFalse()
    }

    @Test
    fun `another width keeps what was wiped`() {
        val pile = pile()
        pile.wipe(0f, 170f)
        pile.fit(680f)
        assertThat(pile.snow.take(60).max()).isEqualTo(0f)
        assertThat(pile.snow.last()).isGreaterThan(0.5f)
    }
}
