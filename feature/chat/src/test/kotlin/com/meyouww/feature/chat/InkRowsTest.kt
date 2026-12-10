package com.meyouww.feature.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class InkRowsTest {
    @Test fun visibleTailOfStrokeFollowsItsOffscreenAnchorInBothDirections() {
        val keys = listOf("day", "heart", "sticker")
        val heights = mutableMapOf<String, Int>()
        inkRows(keys, mapOf("day" to InkRow(-20, 40), "heart" to InkRow(20, 80),
            "sticker" to InkRow(100, 120)), heights, 0, 2, 400)
        val down = inkRows(keys, mapOf("sticker" to InkRow(-10, 120)), heights, 2, 2, 400)
        assertThat(down["heart"]).isEqualTo(InkRow(-90, 80))
        val up = inkRows(keys, mapOf("day" to InkRow(30, 40)), heights, 0, 0, 400)
        assertThat(up["heart"]).isEqualTo(InkRow(70, 80))
    }
}
