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

    @Test
    fun `photos come back newest first, and the open chat's before all others`() {
        val queue = MediaQueue(listOf("new", "b", "c", "old", "video"))
        assertThat(queue.next()).isEqualTo("new")
        assertThat(queue.next(listOf("gone", "old", "c"))).isEqualTo("old")
        assertThat(queue.next(listOf("gone", "old", "c"))).isEqualTo("c")
        assertThat(generateSequence { queue.next() }.toList()).containsExactly("b", "video").inOrder()
        // Several take from it at once: nothing twice, nothing left behind.
        val many = MediaQueue((1..2000).map { "f$it" })
        val taken = java.util.concurrent.ConcurrentLinkedQueue<String>()
        List(8) { Thread { while (true) taken += many.next(listOf("f1500", "f7")) ?: break }.apply { start() } }.forEach { it.join() }
        assertThat(taken).hasSize(2000)
        assertThat(taken.toSet()).hasSize(2000)
    }

    @Test
    fun `a second phone leaves the copy alone while the first keeps it up to date`() {
        val hour = 3_600_000L
        val now = 1_000 * hour
        fun turn(saved: Long?, mine: Long) = ChatBackup.othersTurn(saved, mine, now)
        assertThat(turn(null, 0)).isFalse() // Nothing there yet.
        assertThat(turn(now - 5 * hour, 0)).isTrue() // Another phone saved this morning.
        assertThat(turn(now - 5 * hour, now - 5 * hour - 60_000)).isFalse() // That was this one.
        assertThat(turn(now - 40 * hour, 0)).isFalse() // The other one stopped: this one takes over.
    }

    private fun snapshot(id: String, second: Int) =
        DriveClient.Entry(id, ChatBackup.MANIFEST, 100, "2026-12-30T00:00:0${second}Z")

    @Test
    fun `a message deleted for everyone on one device is deleted on the others too`() {
        val here = row("m1", 5, attachment = "{}")
        val gone = here.copy(deleted = true, text = null, attachment = null)
        val news = ChatBackup.newFrom(listOf(gone), mapOf("m1" to here), emptyMap())
        assertThat(news.add).isEmpty()
        assertThat(news.better.single().deleted).isTrue()
        assertThat(news.better.single().attachment).isNull()
        // Never the other way round, and only by whoever wrote it.
        assertThat(ChatBackup.newFrom(listOf(here), mapOf("m1" to gone), emptyMap()).better).isEmpty()
        assertThat(ChatBackup.newFrom(listOf(gone.copy(senderId = "someone")), mapOf("m1" to here), emptyMap()).better).isEmpty()
    }

    @Test
    fun `cleanup requires the exact confirmed upload and no other changes`() {
        val first = snapshot("initial", 1)
        val phone = snapshot("phone", 2)
        val tablet = snapshot("tablet", 3)
        val media = DriveClient.Entry("media", "m-photo", 900, null)
        val before = listOf(first)
        assertThat(ChatBackup.canReplace(before, listOf(first, phone, media), phone.id)).isTrue()
        assertThat(ChatBackup.canReplace(before, listOf(first, tablet), phone.id)).isFalse()
        assertThat(ChatBackup.canReplace(before, listOf(first, phone, tablet), phone.id)).isFalse()
        assertThat(ChatBackup.canReplace(before, listOf(phone), phone.id)).isFalse()
        assertThat(ChatBackup.canReplace(before, before, first.id)).isFalse()
    }

    @Test
    fun `a retry reads both concurrent snapshots before replacing them`() {
        val phone = snapshot("phone", 2)
        val tablet = snapshot("tablet", 3)
        val merged = snapshot("merged", 4)
        val before = listOf(phone, tablet, DriveClient.Entry("photo", "m-photo", 900, null))
        assertThat(ChatBackup.manifests(before)).containsExactly(tablet, phone).inOrder()
        assertThat(ChatBackup.canReplace(before, before + merged, merged.id)).isTrue()
    }

    private fun row(id: String, at: Long, attachment: String? = null, status: String = "read", chat: String = "c1") =
        message.copy(id = id, sentAt = at, attachment = attachment, status = status, conversationId = chat, kind = if (attachment == null) "text" else "file")

    private fun file(local: String) = StoredAttachment(Attachment("me/c1/x", "", "", "image/jpeg", "p.jpg", 9), local).encode()

    @Test
    fun `another device's messages are added, and nothing here is lost`() {
        val mine = listOf(row("a", 10), row("b", 20)).associateBy { it.id }
        val news = ChatBackup.newFrom(listOf(row("b", 20).copy(text = "changed there"), row("c", 30), row("d", 40, status = "sending")), mine, emptyMap())
        assertThat(news.add.map { it.id }).containsExactly("c", "d").inOrder()
        assertThat(news.add.last().status).isEqualTo(ChatRepository.STATUS_FAILED)
        assertThat(news.better).isEmpty()
    }

    @Test
    fun `a cleared chat doesn't come back by itself`() {
        val theirs = listOf(row("a", 10), row("b", 50), row("c", 10, chat = "c2"))
        assertThat(ChatBackup.newFrom(theirs, emptyMap(), mapOf("c1" to 20L)).add.map { it.id }).containsExactly("b", "c")
        assertThat(ChatBackup.newFrom(theirs, emptyMap(), emptyMap()).add).hasSize(3)
    }

    @Test
    fun `the photo itself takes the place of the small copy, never the other way round`() {
        val small = row("a", 10, file("shared-a.jpeg"))
        val whole = row("a", 10, file("a.jpg"))
        val better = ChatBackup.newFrom(listOf(whole), mapOf("a" to small), emptyMap()).better.single()
        assertThat(StoredAttachment.decode(better.attachment)?.local).isEqualTo("a.jpg")
        assertThat(ChatBackup.newFrom(listOf(small), mapOf("a" to whole), emptyMap()).better).isEmpty()
        assertThat(ChatBackup.newFrom(listOf(whole), mapOf("a" to small.copy(deleted = true)), emptyMap()).better).isEmpty()
    }
}
