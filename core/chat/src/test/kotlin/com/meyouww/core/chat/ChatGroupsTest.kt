package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChatGroupsTest {
    private val sent = ChatRepository.STATUS_SENT
    private val delivered = ChatRepository.STATUS_DELIVERED
    private val read = ChatRepository.STATUS_READ

    @Test
    fun `a group message counts as delivered when everyone has it and read when everyone saw it`() {
        var r = GroupReceipts.audience(emptyMap(), listOf("sam", "tara"))
        r = GroupReceipts.advance(r, "sam", delivered, at = 100)
        assertThat(GroupReceipts.status(r, sent)).isEqualTo(sent)
        r = GroupReceipts.advance(r, "tara", read, at = 200)
        assertThat(GroupReceipts.status(r, sent)).isEqualTo(delivered)
        r = GroupReceipts.advance(r, "sam", read, at = 300)
        assertThat(GroupReceipts.status(r, sent)).isEqualTo(read)
    }

    @Test
    fun `each person's receipt keeps when it arrived and when they saw it`() {
        var r = GroupReceipts.audience(emptyMap(), listOf("sam", "tara"))
        r = GroupReceipts.advance(r, "sam", delivered, at = 100)
        r = GroupReceipts.advance(r, "sam", read, at = 250)
        // Read straight away: it got there when it was seen.
        r = GroupReceipts.advance(r, "tara", read, at = 400)
        assertThat(r["sam"]).isEqualTo(MemberReceipt(read, deliveredAt = 100, readAt = 250))
        assertThat(r["tara"]).isEqualTo(MemberReceipt(read, deliveredAt = 400, readAt = 400))
        assertThat(GroupReceipts.decode(GroupReceipts.encode(r))).isEqualTo(r)
    }

    @Test
    fun `a receipt never moves back and only counts for people it went to`() {
        val r = GroupReceipts.advance(mapOf("sam" to MemberReceipt(read, readAt = 5)), "sam", delivered, at = 9)
        assertThat(r["sam"]).isEqualTo(MemberReceipt(read, readAt = 5))
        assertThat(GroupReceipts.advance(r, "newcomer", read, at = 9)).isEqualTo(r)
        assertThat(GroupReceipts.status(emptyMap(), sent)).isEqualTo(sent)
        // Who it went to again (a retry) keeps what is already known.
        assertThat(GroupReceipts.audience(r, listOf("sam"))).isEqualTo(r)
    }

    @Test
    fun `receipts saved before times were kept still read, with the times unknown`() {
        val old = GroupReceipts.decode("""{"sam":"read","tara":"delivered","kai":"sent"}""")
        assertThat(old).containsExactly(
            "sam", MemberReceipt(read),
            "tara", MemberReceipt(delivered),
            "kai", MemberReceipt(sent),
        )
        // Seen later: the read time is known, when it arrived still isn't.
        assertThat(GroupReceipts.advance(old, "tara", read, at = 70)["tara"]).isEqualTo(MemberReceipt(read, readAt = 70))
        assertThat(GroupReceipts.decode("not json")).isEmpty()
        assertThat(GroupReceipts.decode(null)).isEmpty()
    }

    @Test
    fun `a poll with a timer closes and says who voted for what`() {
        val poll = PollState(listOf("Yes", "No"), votes = mapOf("a" to listOf(1), "b" to listOf(1), "c" to listOf(0)), endsAt = 1_000)
        assertThat(poll.isOpen(999)).isTrue()
        assertThat(poll.isOpen(1_000)).isFalse()
        assertThat(PollState(listOf("Yes", "No")).isOpen(Long.MAX_VALUE)).isTrue()
        assertThat(poll.voters(1)).containsExactly("a", "b").inOrder()
        assertThat(poll.voters(0)).containsExactly("c")
        assertThat(PollState.decode(poll.encode())).isEqualTo(poll)
        // A poll saved before timers has none.
        assertThat(PollState.decode("""{"options":["A","B"]}""")?.endsAt).isNull()
    }

    @Test
    fun `poll counts each person once per option`() {
        val poll = PollState(listOf("Pizza", "Momos", "Both"), multi = true, votes = mapOf("a" to listOf(0, 2), "b" to listOf(2)))
        assertThat(poll.counts()).containsExactly(1, 0, 2).inOrder()
        assertThat(PollState.decode(poll.encode())).isEqualTo(poll)
    }

    @Test
    fun `poll choices are trimmed, distinct and two to eight`() {
        assertThat(ChatRepository.cleanOptions(listOf(" Pizza ", "Pizza", "", "Momos"))).containsExactly("Pizza", "Momos").inOrder()
        assertThat(ChatRepository.cleanOptions(listOf("Only one", " "))).isNull()
        assertThat(ChatRepository.cleanOptions((1..12).map { "Option $it" })).hasSize(PollState.MAX_OPTIONS)
    }

    @Test
    fun `new kinds travel encrypted and only polls and reminders notify`() {
        val poll = ChatPayload(id = "p", kind = ChatPayload.KIND_POLL, text = "Dinner?", options = listOf("A", "B"), group = "g", sentAt = 1)
        assertThat(ChatPayload.decode(ChatPayload.encode(poll))).isEqualTo(poll)
        assertThat(poll.visible).isTrue()
        assertThat(ChatPayload(id = "v", kind = ChatPayload.KIND_VOTE, target = "p", choices = listOf(1), sentAt = 1).visible).isFalse()
        assertThat(ChatPayload(id = "g", kind = ChatPayload.KIND_GROUP_META, text = "Trip", sentAt = 1).visible).isFalse()
        val end = ChatPayload(id = "e", kind = ChatPayload.KIND_POLL_END, target = "p", ends = 5_000, sentAt = 1)
        assertThat(end.visible).isFalse()
        assertThat(ChatPayload.decode(ChatPayload.encode(end))).isEqualTo(end)
        assertThat(ChatPayload(id = "r", kind = ChatPayload.KIND_REMINDER, text = "Movie", start = "2026-11-20T18:30", sentAt = 1).visible).isTrue()
        // A 1:1 message from an older version carries no group.
        assertThat(ChatPayload.decode("""{"id":"t","kind":"text","text":"hi","sent_at":1}""")?.group).isNull()
    }

    @Test
    fun `a reminder remembers its calendar event`() {
        val r = ReminderState("2026-11-20T18:30", added = true, eventId = "e1")
        assertThat(ReminderState.decode(r.encode())).isEqualTo(r)
        assertThat(ReminderState.decode("""{"start":"2026-11-20T18:30"}""")).isEqualTo(ReminderState("2026-11-20T18:30"))
    }
}
