package com.meyouww.feature.chat

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.designsystem.component.WhitySticker
import org.junit.Test

class StickerForTest {
    @Test
    fun `stickers from a phone and from the older web app are both found`() {
        assertThat(stickerFor("whity:MoodWave")).isEqualTo(WhitySticker.MoodWave)
        assertThat(stickerFor("whity:p06_01")).isEqualTo(WhitySticker.MoodWave)
        assertThat(stickerFor("whity:p22_08")).isEqualTo(WhitySticker.DesiJaiDiwali)
        assertThat(stickerFor("whity:PhoneTyping")).isEqualTo(WhitySticker.PhoneTyping)
        assertThat(stickerFor("whity:p24_16")).isEqualTo(WhitySticker.MemeTensionMatLe)
        assertThat(stickerFor("whity:love_you")).isEqualTo(WhitySticker.LoveYou)
        assertThat(stickerFor("whity:hi")).isEqualTo(WhitySticker.Hi)
        assertThat(stickerFor("whity:from_the_future")).isNull()
        assertThat(stickerFor(null)).isNull()
    }
}
