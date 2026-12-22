package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class ChatBackupTest {
    private val conversation = ConversationRow(
        id = "c1", peerId = "sam", peerName = "Sam", lastText = "hi", lastKind = "text", lastFromMe = false,
        lastAt = 10, unread = 2, muted = false, pinnedAt = 5, nickname = "Sammy",
    )
    private val message = MessageRow(
        id = "m1", conversationId = "c1", fromMe = true, senderId = "me", kind = "text", text = "hello", sticker = null,
        replyTo = null, status = "read", seq = 4, sentAt = 9, editedAt = null, deleted = false, reactions = "{}", starred = true,
    )
    private val manifest = BackupManifest(
        owner = "me", createdAt = 123, conversations = listOf(conversation), messages = listOf(message),
        members = listOf(GroupMemberRow("g1", "sam", "Sam", "sam.k", null, "admin")),
    )

    @Test
    fun `a backup keeps chats, pins, nicknames and stars`() {
        val json = ChatJson.encodeToString(BackupManifest.serializer(), manifest)
        val back = ChatJson.decodeFromString(BackupManifest.serializer(), json)
        assertThat(back).isEqualTo(manifest)
        assertThat(back.conversations.single().nickname).isEqualTo("Sammy")
        assertThat(back.messages.single().starred).isTrue()
    }

    @Test
    fun `a backup from an older version still opens`() {
        // Fields added later (pins, stars, nicknames, polls) are simply absent.
        val old = """{"owner":"me","createdAt":1,"conversations":[{"id":"c1","peerId":"sam","peerName":"Sam","lastText":null,
            |"lastKind":null,"lastFromMe":false,"lastAt":1,"unread":0,"muted":false}],"messages":[{"id":"m1","conversationId":"c1",
            |"fromMe":false,"senderId":"sam","kind":"text","text":"hi","sticker":null,"replyTo":null,"status":"seen","seq":1,
            |"sentAt":1,"editedAt":null,"deleted":false,"reactions":"{}","someFutureField":true}]}""".trimMargin()
        val back = ChatJson.decodeFromString(BackupManifest.serializer(), old)
        assertThat(back.conversations.single().pinnedAt).isNull()
        assertThat(back.messages.single().starred).isFalse()
        assertThat(back.members).isEmpty()
    }

    @Test
    fun `the backup is unreadable without this account's key`() {
        val key = MediaCrypto.newKey()
        val json = ChatJson.encodeToString(BackupManifest.serializer(), manifest).toByteArray()
        val blob = File.createTempFile("backup", ".bin")
        try {
            blob.outputStream().use { MediaCrypto.encrypt(json.inputStream(), it, key) }
            assertThat(blob.readBytes().toString(Charsets.ISO_8859_1)).doesNotContain("hello")

            val plain = ByteArrayOutputStream()
            MediaCrypto.decrypt(blob, KeyManager.b64(key), MediaCrypto.sha256Of(blob), plain)
            assertThat(ChatJson.decodeFromString(BackupManifest.serializer(), plain.toString("UTF-8"))).isEqualTo(manifest)

            val other = KeyManager.b64(MediaCrypto.newKey())
            assertThrows(Exception::class.java) { MediaCrypto.decrypt(blob, other, MediaCrypto.sha256Of(blob), ByteArrayOutputStream()) }
        } finally {
            blob.delete()
        }
    }

    @Test
    fun `a wallpaper only Drive has stays, unless it was removed or there are too many`() {
        fun wall(n: Int) = DriveClient.Entry("f$n", "m-w-00000000-0000-4000-8000-%012d.png".format(n), 9, "2026-12-%02dT%02d:00:00Z".format(1 + n / 24, n % 24))
        val walls = (1..210).map(::wall)
        val id = ChatBackup.wallpaperId("w-00000000-0000-4000-8000-000000000003.png")

        // A new phone has none of its own: nothing goes.
        assertThat(ChatBackup.wallpapersToDrop(walls.take(5), emptySet(), here = 0)).isEmpty()
        assertThat(ChatBackup.wallpapersToDrop(walls.take(5), setOf(id), here = 0).map { it.id }).containsExactly("f3")
        // 60 here and 210 more: the oldest 70 go.
        assertThat(ChatBackup.wallpapersToDrop(walls.shuffled(), emptySet(), here = 60).map { it.id }).containsExactlyElementsIn((1..70).map { "f$it" })
        assertThat(ChatBackup.WALLPAPER_IN_DRIVE.matches("w-00000000-0000-4000-8000-000000000003.png")).isTrue()
        assertThat(ChatBackup.WALLPAPER_IN_DRIVE.matches("w-../../evil.png")).isFalse()
    }
}
