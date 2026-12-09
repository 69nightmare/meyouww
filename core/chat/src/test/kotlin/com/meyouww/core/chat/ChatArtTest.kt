package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChatArtTest {
    @Test fun placementsSurviveDeliveryAndLocalStorage() {
        val art = ChatArt(listOf(ChatPoint(250, 350)), "whity:Love", "m:abc", -20)
        val message = ChatPayload(id = "mark", kind = "text", text = "Placed a sticker on the chat", art = art, sentAt = 42)
        assertThat(ChatPayload.decode(ChatPayload.encode(message))?.art).isEqualTo(art)
        assertThat(ChatArt.decode(art.encode())).isEqualTo(art)
        assertThat(ChatArt.decode(art.copy(points = emptyList()).encode())).isNull()
        assertThat(art.copy(points = listOf(ChatPoint(0, 1001))).valid()).isFalse()
        assertThat(art.copy(points = List(193) { ChatPoint(1, 2) }, sticker = null).valid()).isFalse()
    }

    @Test fun mentionsMatchWholeHandlesAndKeepMemberIdentity() {
        val members = mapOf("sam.k" to "user-a", "sam" to "user-b", "alice" to "user-c")
        val mentions = GroupMentions.resolve("Hi @Sam.K. Email x@alice.org or ask @unknown.", members)
        assertThat(mentions.users).containsExactly("sam.k", "user-a")
        assertThat(GroupMentions.decode(mentions.encode())).isEqualTo(mentions)
        assertThat(GroupMentions.resolve("edited", members).users).isEmpty()
        assertThat(GroupMentions.query.find("hi @")?.groupValues?.get(1)).isEqualTo("")
        assertThat(GroupMentions.query.find("x@sam")).isNull()
    }
}
