package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** What a friend who only uses the web is sent. Anything else in the queue must not hold up the messages behind it. */
class WebOnlyFriendTest {
    private fun of(kind: String) = ChatPayload(id = "a", kind = kind, target = "b", sentAt = 1)

    @Test
    fun `a read tick has nowhere to go in a browser`() {
        for (kind in listOf(ChatPayload.KIND_RECEIPT, ChatPayload.KIND_POLL_END, ChatPayload.KIND_LINK_PREVIEW, ChatPayload.KIND_GROUP_META)) {
            assertThat(webOp(of(kind), signalDelivered = false)).isNull()
            assertThat(webOp(of(kind), signalDelivered = true)).isNull()
        }
    }

    @Test
    fun `messages are sent, or copied when the phone already has them`() {
        for (kind in listOf(ChatPayload.KIND_TEXT, ChatPayload.KIND_STICKER, ChatPayload.KIND_FILE, ChatPayload.KIND_POLL, ChatPayload.KIND_CANVAS)) {
            assertThat(webOp(of(kind), signalDelivered = false)).isEqualTo("send")
            assertThat(webOp(of(kind), signalDelivered = true)).isEqualTo("copy")
        }
    }

    @Test
    fun `changes to a message reach the browser too`() {
        val ops = listOf(ChatPayload.KIND_DELETE, ChatPayload.KIND_REACTION, ChatPayload.KIND_VOTE, ChatPayload.KIND_EDIT, ChatPayload.KIND_SAVE).map { webOp(of(it), signalDelivered = false) }
        assertThat(ops).containsExactly("delete", "react", "vote", "edit", "pin").inOrder()
    }

    @Test
    fun `a change to a message that is gone is let go, a busy server is asked again`() {
        assertThat(refusedForGood("Message unavailable")).isTrue()
        assertThat(refusedForGood("Please slow down")).isFalse()
        assertThat(refusedForGood("timeout")).isFalse()
        assertThat(refusedForGood(null)).isFalse()
    }
}
