package com.meyouww.app

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.pet.WhityOutfit
import org.junit.Test

class WhityTogetherTest {
    @Test
    fun `outfits have the website's names`() {
        // web/pet-rules.mjs and the check in sync_whity.
        assertThat(WhityOutfit.forStreaks.map { it.wire }).containsExactly("bow", "party_hat", "flower_crown", "cool_shades", "beanie").inOrder()
    }
}
