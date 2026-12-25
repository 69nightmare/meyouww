package com.meyouww.core.chat

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.atomic.AtomicInteger
import android.content.Context
import androidx.room.withTransaction
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.data.wallpaper.WallpaperRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Everything a backup holds besides the files: the chats, as they are stored on the phone. */
@Serializable
internal data class BackupManifest(
    val v: Int = 1,
    /** The meyouww account the chats belong to: a backup is only restored into the same one. */
    val owner: String,
    val createdAt: Long,
    val conversations: List<ConversationRow>,
    val messages: List<MessageRow>,
    val members: List<GroupMemberRow> = emptyList(),
)

/** The backup that is in Google Drive right now. */
data class BackupInfo(val at: Long, val bytes: Long, val files: Int)

sealed interface BackupResult {
    data class Done(val messages: Int, val files: Int) : BackupResult

    /** Google Drive refused: the permission was taken away. Ask again from the screen. */
    data object DriveDenied : BackupResult

    /** No connection, or Google Drive or meyouww could not be reached. Try later. */
    data object Offline : BackupResult

    data object Failed : BackupResult
}

sealed interface RestoreResult {
    /** [messages] were added; [filesWaiting] photos, videos and documents still have to come down. */
    data class Done(val messages: Int, val filesWaiting: Int) : RestoreResult

    data object NoBackup : RestoreResult

    /** The backup in this Drive belongs to another meyouww account. */
    data object WrongAccount : RestoreResult

    data object DriveDenied : RestoreResult

    data object Offline : RestoreResult

    data object Failed : RestoreResult
}

data class BackupState(
    /** Back up every night. */
    val nightly: Boolean = false,
    val includeMedia: Boolean = true,
    val wifiOnly: Boolean = true,
    /** When the last backup from this phone finished (0: never). */
    val lastAt: Long = 0,
    val running: Boolean = false,
    /** While running: how far it is, e.g. files done and files in all. */
    val done: Int = 0,
    val total: Int = 0,
)

/**
 * Chat backup in the person's own Google Drive, the way WhatsApp does it but with nothing to
 * remember: everything is encrypted on the phone (AES-256-GCM) with a key that only meyouww's
 * server keeps for this account, then stored in a hidden app folder of their Drive. Google has
 * the data without the key; the server has the key without the data.
 *
 * What goes in: conversations, messages (with pins, stars and nicknames), group members, and,
 * if wanted, the photos, videos and documents. What never goes in: the Signal keys and
 * sessions. A new phone makes new keys; the backup only brings the history.
 */
@Singleton
class ChatBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: ChatDatabase,
    private val supabase: SupabaseProvider,
    private val media: ChatMediaFiles,
    private val keys: KeyManager,
    private val wallpapers: WallpaperRepository,
) {
    private val dao = db.messages()
    private val prefs = context.getSharedPreferences("chat_backup", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private val _state = MutableStateFlow(
        BackupState(
            nightly = prefs.getBoolean(K_NIGHTLY, false),
            includeMedia = prefs.getBoolean(K_MEDIA, true),
            wifiOnly = prefs.getBoolean(K_WIFI, true),
            lastAt = prefs.getLong(K_LAST, 0),
        ),
    )
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun setNightly(on: Boolean) {
        prefs.edit().putBoolean(K_NIGHTLY, on).apply()
        _state.update { it.copy(nightly = on) }
    }

    fun setIncludeMedia(on: Boolean) {
        prefs.edit().putBoolean(K_MEDIA, on).apply()
        _state.update { it.copy(includeMedia = on) }
    }

    fun setWifiOnly(on: Boolean) {
        prefs.edit().putBoolean(K_WIFI, on).apply()
        _state.update { it.copy(wifiOnly = on) }
    }

    /** True once, on a phone with no chats yet: a good moment to offer bringing them back. */
    suspend fun shouldOfferRestore(): Boolean = withContext(Dispatchers.IO) {
        if (prefs.getBoolean(K_OFFERED, false)) return@withContext false
        // Once new, it stays so until the chats are back: a message may arrive before Drive could be asked.
        if (!prefs.getBoolean(K_NEW_PHONE, false) && dao.conversationCount() == 0) prefs.edit().putBoolean(K_NEW_PHONE, true).apply()
        prefs.getBoolean(K_NEW_PHONE, false)
    }

    fun restoreOffered() {
        prefs.edit().putBoolean(K_OFFERED, true).apply()
    }

    /** Deletes only meyouww backup objects in the selected account's app folder. A retry
     * also removes orphaned files after an interrupted deletion or backup. */
    suspend fun deleteCloudBackup(token: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            setNightly(false)
            val drive = DriveClient(token)
            val copies = drive.list().filter { it.name == MANIFEST || it.name.startsWith(MEDIA_PREFIX) }
            copies.forEach { drive.delete(it.id) }
            prefs.edit().remove(K_LAST).apply()
            _state.update { it.copy(lastAt = 0) }
        }
    }

    /** What is in Google Drive now, or null if there is no backup (or it can't be reached). */
    suspend fun latest(token: String): BackupInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val files = DriveClient(token).list()
            val manifest = files.filter { it.name == MANIFEST }.maxByOrNull { it.modifiedTime.orEmpty() } ?: return@runCatching null
            BackupInfo(
                at = manifest.modifiedTime?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
                bytes = files.sumOf { it.size },
                files = files.count { it.name.startsWith(MEDIA_PREFIX) },
            )
        }.getOrNull()
    }

    /**
     * Backs up now. Files already in Drive are not sent again, and files deleted on the phone
     * are deleted from the backup, so each night only sends what is new.
     */
    suspend fun backUp(token: String, scheduled: Boolean = false): BackupResult = withContext(Dispatchers.IO) {
        lock.withLock {
            if (scheduled && !state.value.nightly) return@withLock BackupResult.Done(0, 0)
            _state.update { it.copy(running = true, done = 0, total = 0) }
            val manifestBlob = File(context.cacheDir, "backup-manifest.bin")
            val mediaBlob = File(context.cacheDir, "backup-media.bin")
            try {
                val key = backupKey()
                val owner = keys.ownerId() ?: return@withLock BackupResult.Failed
                val messages = dao.allMessages()
                val manifest = BackupManifest(
                    owner = owner,
                    createdAt = System.currentTimeMillis(),
                    conversations = dao.allConversations(),
                    messages = messages,
                    members = dao.allGroupMembers(),
                )
                val json = ChatJson.encodeToString(BackupManifest.serializer(), manifest).toByteArray(Charsets.UTF_8)
                manifestBlob.outputStream().buffered().use { MediaCrypto.encrypt(json.inputStream(), it, key) }

                val drive = DriveClient(token)
                val existing = drive.list()
                // Two phones, one Drive: whoever saves keeps saving. This one takes over when the other stops.
                val saved = existing.filter { it.name == MANIFEST }.mapNotNull { it.at() }.maxOrNull()
                if (scheduled && othersTurn(saved, state.value.lastAt, System.currentTimeMillis())) return@withLock BackupResult.Done(0, 0)
                var files = 0
                if (_state.value.includeMedia) {
                    // Wallpapers in the chats too: the server deletes them once applied, so these are the only copies.
                    wallpapers.refreshFeedback()
                    val removed = wallpapers.feedback.value.filterValues { it.hidden }.keys
                    val walls = wallpaperFiles().filterKeys { wallpaperId(it) !in removed }
                    val wanted = messages.filter { !it.deleted }.mapNotNull { StoredAttachment.decode(it.attachment)?.local }.toSet() + walls.keys
                    val have = existing.filter { it.name.startsWith(MEDIA_PREFIX) }.associateBy { it.name.removePrefix(MEDIA_PREFIX) }
                    val missing = wanted.filter { it !in have && (walls[it] ?: media.media(it)).exists() }
                    files = wanted.count { it in have }
                    _state.update { it.copy(done = 0, total = missing.size) }
                    for (name in missing) {
                        val plain = walls[name] ?: media.media(name)
                        mediaBlob.outputStream().buffered().use { out -> plain.inputStream().buffered().use { MediaCrypto.encrypt(it, out, key) } }
                        drive.upload(MEDIA_PREFIX + name, mediaBlob)
                        files++
                        _state.update { it.copy(done = it.done + 1) }
                    }
                    // Deleted on the phone (or the chat was cleared): out of the backup too.
                    // Not a wallpaper that is only missing here: after a sign-out or on a new phone Drive has the last copy.
                    val spare = have.filterKeys { it !in wanted }
                    val drop = spare.filterKeys { !WALLPAPER_IN_DRIVE.matches(it) }.values +
                        wallpapersToDrop(spare.values.filter { WALLPAPER_IN_DRIVE.matches(it.name.removePrefix(MEDIA_PREFIX)) }, removed, walls.size)
                    drop.forEach { runCatching { drive.delete(it.id) } }
                }
                // The new list of chats goes up last, then the copies it replaces go.
                drive.upload(MANIFEST, manifestBlob)
                existing.filter { it.name == MANIFEST }.forEach { runCatching { drive.delete(it.id) } }

                val at = System.currentTimeMillis()
                prefs.edit().putLong(K_LAST, at).apply()
                _state.update { it.copy(lastAt = at) }
                BackupResult.Done(messages.size, files)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveException) {
                if (e.denied) BackupResult.DriveDenied else BackupResult.Offline
            } catch (e: IOException) {
                BackupResult.Offline
            } catch (e: Exception) {
                BackupResult.Failed
            } finally {
                manifestBlob.delete()
                mediaBlob.delete()
                _state.update { it.copy(running = false) }
            }
        }
    }

    /**
     * Brings the chats in Google Drive onto this phone. What is already here stays: only
     * missing chats and messages are added. Photos, videos and documents come down after,
     * with [restoreMedia] (they can be big).
     */
    suspend fun restore(token: String): RestoreResult = withContext(Dispatchers.IO) {
        lock.withLock {
            _state.update { it.copy(running = true, done = 0, total = 0) }
            val blob = File(context.cacheDir, "restore-manifest.bin")
            try {
                val key = backupKey()
                val owner = keys.ownerId() ?: return@withLock RestoreResult.Failed
                val drive = DriveClient(token)
                val inDrive = drive.list()
                val entry = inDrive.filter { it.name == MANIFEST }.maxByOrNull { it.modifiedTime.orEmpty() }
                    ?: return@withLock RestoreResult.NoBackup
                drive.download(entry.id, blob)
                val plain = ByteArrayOutputStream()
                MediaCrypto.decrypt(blob, KeyManager.b64(key), MediaCrypto.sha256Of(blob), plain)
                val manifest = ChatJson.decodeFromString(BackupManifest.serializer(), plain.toString(Charsets.UTF_8.name()))
                if (manifest.owner != owner) return@withLock RestoreResult.WrongAccount

                var added = 0
                db.withTransaction {
                    // A chat that already exists here (same ID, or the same person) keeps its row.
                    val idHere = mutableMapOf<String, String>()
                    for (c in manifest.conversations) {
                        val local = dao.conversation(c.id) ?: dao.conversationWith(c.peerId)
                        if (local == null) dao.putConversation(c.copy(unread = 0))
                        idHere[c.id] = local?.id ?: c.id
                    }
                    val rows = manifest.messages.mapNotNull { m ->
                        val conversation = idHere[m.conversationId] ?: return@mapNotNull null
                        // Something that was still on its way out when the backup was made never left.
                        val status = if (m.status == ChatRepository.STATUS_SENDING || m.status == ChatRepository.STATUS_WAITING) {
                            ChatRepository.STATUS_FAILED
                        } else {
                            m.status
                        }
                        if (m.kind == ChatRepository.KIND_ART && dao.drawingRemoved(conversation, m.id)) return@mapNotNull null
                        m.copy(conversationId = conversation, status = status)
                    }
                    rows.chunked(400).forEach { chunk -> added += dao.insertMessagesIfNew(chunk).count { it != -1L } }
                    val groupsHere = manifest.members.groupBy { it.groupId }
                    for ((group, members) in groupsHere) {
                        if (dao.groupMembers(group).isEmpty()) dao.putGroupMembers(members)
                    }
                }
                val waiting = filesWaiting() + missingWallpapers(inDrive).size
                prefs.edit().putBoolean(K_MEDIA_WAITING, waiting > 0).apply()
                RestoreResult.Done(added, waiting)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveException) {
                if (e.denied) RestoreResult.DriveDenied else RestoreResult.Offline
            } catch (e: IOException) {
                RestoreResult.Offline
            } catch (e: Exception) {
                // Wrong key or a damaged file: nothing was changed.
                RestoreResult.Failed
            } finally {
                blob.delete()
                _state.update { it.copy(running = false) }
            }
        }
    }

    /** Whether photos and videos are still to come back, for example because the app was closed meanwhile. */
    val mediaWaiting: Boolean get() = prefs.getBoolean(K_MEDIA_WAITING, false)

    /**
     * Downloads the photos, videos and documents that messages here point to: several at a time, newest first, the open
     * chat's before the others. One that is damaged or missing never holds up the rest. Returns how many should be tried again.
     */
    suspend fun restoreMedia(token: String): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            val again = AtomicInteger()
            try {
                val key = KeyManager.b64(backupKey())
                val drive = DriveClient(token)
                val inDrive = drive.list()
                val walls = missingWallpapers(inDrive)
                val have = inDrive.filter { it.name.startsWith(MEDIA_PREFIX) }.associateBy { it.name.removePrefix(MEDIA_PREFIX) }
                val wanted = missingFiles().filter { it in have }
                _state.update { it.copy(running = true, done = 0, total = wanted.size + walls.size) }
                // Small ones first, so a chat fills up quickly; long videos after.
                val (small, big) = wanted.partition { have.getValue(it).size <= SMALL }
                val queue = MediaQueue(small + big)
                val slow = AtomicInteger()
                coroutineScope {
                    repeat(TOGETHER) {
                        launch {
                            while (slow.get() < GIVE_UP) {
                                val name = queue.next(media.first) ?: break
                                if (bringBack(drive, have.getValue(name).id, key, media.media(name), again)) {
                                    slow.set(0)
                                    media.arrived.update { it + 1 }
                                } else {
                                    slow.incrementAndGet()
                                }
                                _state.update { it.copy(done = it.done + 1) }
                            }
                        }
                    }
                }
                // The network is gone: what is left in the queue counts as well.
                while (queue.next() != null) again.incrementAndGet()
                val folder = wallpaperDir().apply { mkdirs() }
                val pictures = MediaQueue(walls.map { it.name })
                val byName = walls.associateBy { it.name }
                coroutineScope {
                    repeat(TOGETHER) {
                        launch {
                            while (again.get() < GIVE_UP) {
                                val entry = byName.getValue(pictures.next() ?: break)
                                val target = File(folder, entry.name.removePrefix(MEDIA_PREFIX).removePrefix(WALLPAPER_PREFIX))
                                // Its age decides which wallpapers later backups keep.
                                bringBack(drive, entry.id, key, target, again, entry.at())
                                _state.update { it.copy(done = it.done + 1) }
                            }
                        }
                    }
                }
                prefs.edit().putBoolean(K_MEDIA_WAITING, again.get() > 0).apply()
                again.get()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // At least one is left, even if it is only a wallpaper: the worker tries again.
                maxOf(1, again.get())
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    /** One file from Drive, checked and opened. False when it didn't come; [again] counts those worth another try. */
    private suspend fun bringBack(drive: DriveClient, id: String, key: String, target: File, again: AtomicInteger, age: Long? = null): Boolean {
        currentCoroutineContext().ensureActive()
        // Not next to the others: unknown files there are cleared away.
        val blob = File.createTempFile("restore", ".bin", context.cacheDir)
        val part = File.createTempFile("restore", ".part", context.cacheDir)
        return try {
            drive.download(id, blob)
            part.outputStream().buffered().use { MediaCrypto.decrypt(blob, key, MediaCrypto.sha256Of(blob), it) }
            age?.let { part.setLastModified(it) }
            if (!part.renameTo(target)) part.copyTo(target, overwrite = true)
            true
        } catch (e: DriveException) {
            // Signed out of Drive. (403 here is Google asking for a little less at once.)
            if (e.code == 401) throw e
            if (e.code == 403 || e.code == 429) delay(2_000)
            if (e.code != 404) again.incrementAndGet()
            false
        } catch (e: IOException) {
            again.incrementAndGet()
            false
        } catch (e: GeneralSecurityException) {
            // Another meyouww account's file in the same Drive, or a damaged one: leave it.
            false
        } finally {
            blob.delete()
            part.delete()
        }
    }

    /** The chat's kept wallpapers (core:notifications WallpaperGallery) by their name in the backup. */
    private fun wallpaperFiles(): Map<String, File> =
        wallpaperDir().listFiles().orEmpty()
            .filter { it.isFile && WALLPAPER_NAME.matches(it.name) }
            .sortedByDescending { it.lastModified() }
            .take(MAX_WALLPAPERS)
            .associateBy { WALLPAPER_PREFIX + it.name }

    private fun wallpaperDir() = File(context.filesDir, WALLPAPERS)

    /** Wallpapers in Drive that this phone has no copy of and that weren't removed from the chat. */
    private fun missingWallpapers(inDrive: List<DriveClient.Entry>): List<DriveClient.Entry> {
        val removed = wallpapers.feedback.value.filterValues { it.hidden }.keys
        return inDrive.filter { it.name.startsWith(MEDIA_PREFIX) }
            .filter { entry ->
                val name = entry.name.removePrefix(MEDIA_PREFIX)
                WALLPAPER_IN_DRIVE.matches(name) && entry.size > MIN_ENCRYPTED && wallpaperId(name) !in removed &&
                    !File(wallpaperDir(), name.removePrefix(WALLPAPER_PREFIX)).isFile
            }
            .sortedByDescending { it.modifiedTime.orEmpty() }
            .take(MAX_WALLPAPERS)
    }

    /** Files that messages point to but that aren't on this phone. */
    private suspend fun missingFiles(): List<String> =
        dao.liveAttachments().mapNotNull { StoredAttachment.decode(it)?.local }.distinct().filter { !media.media(it).exists() }

    private suspend fun filesWaiting(): Int = missingFiles().size

    /** This account's backup key from the server (the same one every time). */
    private suspend fun backupKey(): ByteArray {
        val reply = supabase.call("backup_key", buildJsonObject { }).jsonObject
        val key = (reply["key"] as? JsonPrimitive)?.content ?: throw IOException("no backup key")
        return KeyManager.unb64(key).also { check(it.size == 32) { "bad backup key" } }
    }

    internal companion object {
        const val MANIFEST = "meyouww-chats-v1"
        const val MEDIA_PREFIX = "m-"

        /** After [MEDIA_PREFIX]: a wallpaper's command ID and extension. The web shows these in the chat. */
        const val WALLPAPER_PREFIX = "w-"
        const val WALLPAPERS = "wallpaper_gallery"
        const val MAX_WALLPAPERS = 60
        val WALLPAPER_NAME = Regex("[0-9a-f-]{36}\\.(png|webp|jpg)")
        val WALLPAPER_IN_DRIVE = Regex(WALLPAPER_PREFIX + WALLPAPER_NAME.pattern)

        /** A nonce and a tag: anything this small holds no picture. */
        const val MIN_ENCRYPTED = 28L

        /** Wallpapers kept in Drive, this phone's included. */
        const val MAX_IN_DRIVE = 200

        /** The command ID in a wallpaper's name (w-<id>.png). */
        fun wallpaperId(name: String): String = name.removePrefix(WALLPAPER_PREFIX).substringBefore('.')

        /**
         * Which wallpapers that only Drive has can go: ones removed from the chat, and the
         * oldest beyond [MAX_IN_DRIVE]. [here] is how many this phone keeps there itself.
         */
        fun wallpapersToDrop(onlyInDrive: List<DriveClient.Entry>, removed: Set<String>, here: Int): List<DriveClient.Entry> {
            val (gone, kept) = onlyInDrive.partition { wallpaperId(it.name.removePrefix(MEDIA_PREFIX)) in removed }
            return gone + kept.sortedByDescending { it.modifiedTime.orEmpty() }.drop((MAX_IN_DRIVE - here).coerceAtLeast(0))
        }

        private fun DriveClient.Entry.at(): Long? = modifiedTime?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

        const val K_NIGHTLY = "nightly"
        const val K_MEDIA = "include_media"
        const val K_WIFI = "wifi_only"
        const val K_LAST = "last_at"
        const val K_OFFERED = "restore_offered"
        const val K_NEW_PHONE = "new_phone"
        const val K_MEDIA_WAITING = "media_waiting"

        /** Downloads at the same time, what counts as small, and how many misses in a row mean there is no network. */
        const val TOGETHER = 5
        const val SMALL = 3L * 1024 * 1024
        const val GIVE_UP = 8

        /** Another phone of the same person saves its chats: not older than this, its copy is left alone at night. */
        const val OTHERS_TURN_MS = 30L * 3_600_000

        /** Whether the copy in Drive, saved at [saved], is another phone's and still kept up to date. [mine]: when this phone last saved. */
        fun othersTurn(saved: Long?, mine: Long, now: Long): Boolean = saved != null && saved > mine + 10 * 60_000 && now - saved < OTHERS_TURN_MS
    }
}
