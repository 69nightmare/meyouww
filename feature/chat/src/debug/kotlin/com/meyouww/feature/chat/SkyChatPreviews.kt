package com.meyouww.feature.chat

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.meyouww.core.chat.ChatConversation
import com.meyouww.core.chat.ChatGroupMember
import com.meyouww.core.chat.ChatMessage
import com.meyouww.core.chat.ChatRepository
import com.meyouww.core.chat.MemberReceipt
import com.meyouww.core.chat.PollState
import com.meyouww.core.designsystem.component.kasukabeBackdrop
import com.meyouww.core.designsystem.theme.MeyouwwLook
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.designsystem.theme.SkyPhase
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel

/** Debug-only: People and the chat in the Living Sky look with sample data, to compare with their design boards. */
@Preview(name = "Living Sky · People · golden hour", widthDp = 390, heightDp = 844, apiLevel = 37)
@Composable
fun SkyPeopleGoldPreview() = SkySample(SkyPhase.Gold) {
    val now = System.currentTimeMillis()
    val friends = listOf(
        Friend("riya", "riya.sun", "Riya", level = RelationshipLevel.Partner.wire, label = "Girlfriend"),
        Friend("meera", "meera", "Meera", level = RelationshipLevel.BestFriend.wire),
        Friend("arjun", "arjun", "Arjun"),
        Friend("kabir", "kabir", "Kabir"),
    )
    val chats = listOf(
        ChatConversation("c1", "riya", "Riya", "Did you see the sky today?", "text", false, now - 60_000, unread = 2, muted = false, pinned = true),
        ChatConversation("c2", "meera", "Meera", null, "sticker", false, now - 100 * 60_000, unread = 1, muted = false),
        ChatConversation("c3", "goa", "Goa trip", "Kabir: Which beach first?", "text", false, now - 3 * 86_400_000L, unread = 1, muted = true, isGroup = true),
        ChatConversation("c4", "arjun", "Arjun", "see you at 6", "text", true, now - 4 * 86_400_000L, unread = 0, muted = false),
    )
    SkyPeopleScreen(chats, friends, online = setOf("riya", "meera", "kabir"), "", {}, {}, {}, {}, {}, {})
}

@Preview(name = "Living Sky · chat · dusk", widthDp = 390, heightDp = 844, apiLevel = 37)
@Composable
fun SkyChatDuskPreview() = SkySample(SkyPhase.Dusk) { ChatDesignSample(RelationshipLevel.Partner, wallpaper = null) }

/**
 * A group at night: runs of bubbles, the faces of who has seen my messages, and a poll whose
 * timer has run out (an open one ticks every 30 s, which the preview renderer waits on forever).
 */
@Preview(name = "Living Sky · group chat · night", widthDp = 390, heightDp = 844, apiLevel = 37)
@Composable
fun SkyGroupChatNightPreview() = SkySample(SkyPhase.Night) {
    val now = System.currentTimeMillis()
    val members = listOf(
        ChatGroupMember("me", "Ayush", null, null, admin = true),
        ChatGroupMember("riya", "Riya", null, null, admin = false),
        ChatGroupMember("kabir", "Kabir", null, null, admin = false),
        ChatGroupMember("meera", "Meera", null, null, admin = false),
    )
    fun mine(id: String, text: String, min: Long, receipts: Map<String, MemberReceipt>, status: String) = TimelineItem.Message(
        ChatMessage(id, true, "text", text, null, null, status, now - min * 60_000, false, false, emptyMap(), senderId = "me", receipts = receipts),
    )
    fun theirs(id: String, from: String, text: String, min: Long) = TimelineItem.Message(
        ChatMessage(id, false, "text", text, null, null, "seen", now - min * 60_000, false, false, emptyMap(), senderId = from),
    )
    val read = MemberReceipt(ChatRepository.STATUS_READ, now - 50 * 60_000, now - 40 * 60_000)
    val got = MemberReceipt(ChatRepository.STATUS_DELIVERED, now - 50 * 60_000)
    val timeline = listOf(
        theirs("1", "riya", "Shivam to mna kr diya", 60),
        theirs("2", "riya", "Wo sb miniso se lere the", 59),
        theirs("3", "riya", "1000 ya 1500 tk", 59),
        mine("4", "Okay", 58, mapOf("riya" to read, "kabir" to read, "meera" to got), ChatRepository.STATUS_DELIVERED),
        theirs("5", "kabir", "Interview dene gye the, pata h na??", 30),
        TimelineItem.Message(
            ChatMessage(
                "6", true, "poll", "kya kal time pr milenge", null, null, ChatRepository.STATUS_READ, now - 20 * 60_000, false, false, emptyMap(),
                senderId = "me",
                poll = PollState(listOf("yusss!!", "noo"), votes = mapOf("riya" to listOf(1), "kabir" to listOf(1)), endsAt = now - 60_000L),
                receipts = mapOf("riya" to read, "kabir" to read, "meera" to read),
            ),
        ),
        mine("7", "Call pr baat krte h, sab free ho toh batao", 2, mapOf("riya" to read, "kabir" to got, "meera" to MemberReceipt()), ChatRepository.STATUS_SENT),
    )
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        ChatTimeline(
            timeline = timeline,
            name = "Modi Paglu!!",
            mood = chatMood(RelationshipLevel.Friend),
            onOpenSafety = {},
            onReact = { _, _ -> },
            onReply = {},
            onEdit = {},
            onDelete = {},
            onRetry = {},
            onSave = {},
            group = true,
            senderNames = members.associate { it.userId to it.name },
            myId = "me",
            people = members.associateBy { it.userId },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SkySample(phase: SkyPhase, content: @Composable () -> Unit) {
    MeyouwwTheme(look = MeyouwwLook.Sky, skyPhase = phase) {
        Surface(Modifier.fillMaxSize().kasukabeBackdrop(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { content() }
    }
}
