package com.meyouww.core.calls

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FloatingTest {
    @Test fun `many copies leave at once and spread over the whole width`() {
        for(seed in 0..40) {
            val all=floaters(seed)
            assertThat(all).hasSize(FLOATERS)
            assertThat(all.minOf { it.wait }).isEqualTo(0f)
            assertThat(all.count { it.x<.36f }).isAtLeast(4)
            assertThat(all.count { it.x>.64f }).isAtLeast(4)
            // Half a second in there is already something to see, and at the end nothing is left over.
            assertThat(all.count { (floatPose(it,.5f)?.scale?:0f)>.5f }).isAtLeast(4)
            assertThat(all.mapNotNull { floatPose(it,floatsFor) }).isEmpty()
        }
    }
    @Test fun `each one only rises, smoothly, and stays on screen`() {
        for(f in floaters(7)) {
            // Frames of a 120 Hz screen, until the last one is gone.
            val path=(0..(floatsFor*120).toInt()).mapNotNull { floatPose(f,it/120f) }
            path.zipWithNext { a,b->
                assertThat(b.y).isLessThan(a.y)
                assertThat(a.y-b.y).isLessThan(.012f)
                assertThat(kotlin.math.abs(a.x-b.x)).isLessThan(.004f)
                assertThat(kotlin.math.abs(a.alpha-b.alpha)).isLessThan(.02f)
            }
            assertThat(path.all { it.x in .02f..0.98f && it.y>0f && it.scale in 0f..1.1f }).isTrue()
            assertThat(path.last().alpha).isLessThan(.05f)
        }
    }
}
