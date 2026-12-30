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
import com.meyouww.core.data.prefs.AppPreferences
import com.meyouww.core.data.wallpaper.WallpaperRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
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
    /** Which phone made it, as a random word. Older backups don't say. */
    val device: String? = null,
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
    private val app: AppPreferences,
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
                val drive = DriveClient(token)
                val existing = drive.list()
                // What another device saved meanwhile first comes here. Without this, a tablet with few chats would save over
                // everything the phone had put there.
                val copies = manifests(existing)
                // Two uploads can finish together. Only what is in this phone's chats, or came from them, may be replaced.
                val known = known()
                val hidden = vanishing()
                val settled = mutableListOf<DriveClient.Entry>()
                var merged = false
                for (entry in copies) {
                    if (entry.id in known) {
                        settled += entry
                        continue
                    }
                    drive.download(entry.id, manifestBlob)
                    // Another account's, or damaged: not ours to read, so not ours to replace. It must not stop our own backup.
                    val copy = open(manifestBlob, KeyManager.b64(key))?.takeIf { it.owner == owner } ?: continue
                    if (hidden) {
                        // What has gone here must not come back from another device, whose copy stays as it is.
                        if (!madeHere(copy, entry.at())) continue
                    } else {
                        takeIn(copy, all = false)
                        moreHere(copy)
                        merged = true
                    }
                    settled += entry
                    remember(known + settled.map { it.id })
                }
                if (merged) prefs.edit().putBoolean(K_MEDIA_WAITING, filesWaiting() > 0 || missingWallpapers(existing).isNotEmpty()).apply()
                // Two phones, one Drive: whoever saves keeps saving. This one takes over when the other stops.
                val saved = copies.mapNotNull { it.at() }.maxOrNull()
                // A retry must be allowed to consolidate competing copies, even when one was just saved.
                if (scheduled && copies.size == 1 && settled.size == 1 && !hasMore() && othersTurn(saved, state.value.lastAt, System.currentTimeMillis())) {
                    return@withLock BackupResult.Done(0, 0)
                }
                val messages = dao.allMessages()
                val manifest = BackupManifest(
                    owner = owner,
                    createdAt = System.currentTimeMillis(),
                    conversations = dao.allConversations(),
                    messages = messages,
                    members = dao.allGroupMembers(),
                    device = device(),
                )
                val json = ChatJson.encodeToString(BackupManifest.serializer(), manifest).toByteArray(Charsets.UTF_8)
                manifestBlob.outputStream().buffered().use { MediaCrypto.encrypt(json.inputStream(), it, key) }

                var files = 0
                var drop = emptyList<DriveClient.Entry>()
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
                    // Another device uploads its media before its manifest. Leave those newer files alone.
                    val spare = have.filter { (name, entry) ->
                        // Nor what a copy that stays may still point to.
                        settled.size == copies.size && name !in wanted && saved != null && (entry.at() ?: Long.MAX_VALUE) < saved
                    }
                    drop = spare.filterKeys { !WALLPAPER_IN_DRIVE.matches(it) }.values +
                        wallpapersToDrop(spare.values.filter { WALLPAPER_IN_DRIVE.matches(it.name.removePrefix(MEDIA_PREFIX)) }, removed, walls.size)
                }
                // Only the upload response identifies our copy. Leave concurrent writes for the next merge.
                val mine = drive.upload(MANIFEST, manifestBlob)
                // At once: if the network goes now, this phone must still know its own copy the next time.
                remember(settled.map { it.id } + mine)
                if (!canReplace(copies, drive.list(), mine)) return@withLock BackupResult.Offline
                settled.forEach { runCatching { drive.delete(it.id) } }
                drop.forEach { runCatching { drive.delete(it.id) } }

                val at = System.currentTimeMillis()
                prefs.edit().putLong(K_LAST, at).apply()
                db.crypto().putKv(KvRow(KV_MORE, byteArrayOf(0)))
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
     * with [restoreMedia] (they can be big). [quiet]: by itself, to follow the person's other devices.
     */
    suspend fun restore(token: String, quiet: Boolean = false): RestoreResult = withContext(Dispatchers.IO) {
        lock.withLock {
            // A queued follow can run long after the person switched on disappearing chats.
            if (quiet && !follows()) return@withLock RestoreResult.Done(0, 0)
            _state.update { it.copy(running = true, done = 0, total = 0) }
            val blob = File(context.cacheDir, "restore-manifest.bin")
            try {
                val key = backupKey()
                val owner = keys.ownerId() ?: return@withLock RestoreResult.Failed
                val drive = DriveClient(token)
                val inDrive = drive.list()
                val copies = manifests(inDrive)
                if (copies.isEmpty()) return@withLock RestoreResult.NoBackup
                val known = known()
                val read = mutableListOf<String>()
                var foreign = false
                var added = 0
                for (entry in copies) {
                    if (quiet && entry.id in known) {
                        read += entry.id
                        continue
                    }
                    drive.download(entry.id, blob)
                    // One that can't be opened doesn't keep back the others.
                    val manifest = open(blob, KeyManager.b64(key)) ?: continue
                    if (manifest.owner != owner) {
                        foreign = true
                        continue
                    }
                    if (quiet && vanishing()) return@withLock RestoreResult.Done(added, 0)
                    added += takeIn(manifest, all = !quiet)
                    moreHere(manifest)
                    read += entry.id
                    remember(known + read)
                }
                if (read.isEmpty()) return@withLock if (foreign) RestoreResult.WrongAccount else RestoreResult.Failed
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

    /** Adds what [manifest] has and this phone doesn't. Nothing here is removed or replaced, except a preview by its photo. */
    private suspend fun takeIn(manifest: BackupManifest, all: Boolean): Int = db.withTransaction {
        // A chat that already exists here (same ID, or the same person) keeps its row.
        val idHere = mutableMapOf<String, String>()
        for (c in manifest.conversations) {
            val local = dao.conversation(c.id) ?: dao.conversationWith(c.peerId)
            if (local == null) dao.putConversation(c.copy(unread = 0))
            idHere[c.id] = local?.id ?: c.id
        }
        val cleared = if (all) emptyMap() else idHere.values.toSet().mapNotNull { id -> clearedAt(db.crypto(), id)?.let { id to it } }.toMap()
        val theirs = manifest.messages.mapNotNull { m ->
            val conversation = idHere[m.conversationId] ?: return@mapNotNull null
            if (m.kind == ChatRepository.KIND_ART && dao.drawingRemoved(conversation, m.id)) return@mapNotNull null
            m.copy(conversationId = conversation)
        }
        val news = newFrom(theirs, dao.allMessages().associateBy { it.id }, cleared)
        var added = 0
        news.add.chunked(400).forEach { chunk -> added += dao.insertMessagesIfNew(chunk).count { it != -1L } }
        news.better.forEach { dao.putMessage(it) }
        for ((group, members) in manifest.members.groupBy { it.groupId }) {
            if (dao.groupMembers(group).isEmpty()) dao.putGroupMembers(members)
        }
        // The list shows the newest message, wherever it came from.
        for (id in news.add.map { it.conversationId }.toSet()) {
            val chat = dao.conversation(id) ?: continue
            val last = dao.newest(id)?.takeIf { it.sentAt > chat.lastAt } ?: continue
            val text = if (last.kind == ChatPayload.KIND_FILE) StoredAttachment.decode(last.attachment)?.meta?.kind?.wire else last.text
            dao.touch(id, text.takeIf { !last.deleted }, if (last.deleted) "deleted" else last.kind, last.fromMe, last.sentAt, 0)
        }
        added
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
            .take(MAX_IN_DRIVE)
    }

    /** Files that messages point to but that aren't on this phone. */
    private suspend fun missingFiles(): List<String> =
        dao.liveAttachments().mapNotNull { StoredAttachment.decode(it)?.local }.distinct().filter { !media.media(it).exists() }

    private suspend fun filesWaiting(): Int = missingFiles().size

    /** The list of chats in [blob], or null when it is damaged or was made with another key. */
    private fun open(blob: File, key: String): BackupManifest? = try {
        val plain = ByteArrayOutputStream()
        MediaCrypto.decrypt(blob, key, MediaCrypto.sha256Of(blob), plain)
        ChatJson.decodeFromString(BackupManifest.serializer(), plain.toString(Charsets.UTF_8.name()))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** With disappearing chats on, what has gone here must not come back from another device. */
    private suspend fun vanishing(): Boolean = app.disappearingChats.first()

    /**
     * Whether this phone may follow the person's other devices through Drive: it has used Drive before, and keeps its chats.
     * A new phone whose Drive was still empty the first time belongs here too: the old one may have saved since.
     */
    suspend fun follows(): Boolean = (prefs.getBoolean(K_OFFERED, false) || state.value.nightly || state.value.lastAt > 0) && !vanishing()

    /** A new phone that never got its chats may ask Google once more; before, one early look was all it ever had. */
    suspend fun mayAskAgain(): Boolean = withContext(Dispatchers.IO) {
        if (known().isNotEmpty() || !prefs.getBoolean(K_NEW_PHONE, false) || prefs.getBoolean(K_ASKED_AGAIN, false)) return@withContext false
        prefs.edit().putBoolean(K_ASKED_AGAIN, true).apply()
        true
    }

    /**
     * The copies in Drive whose chats are in this phone's database. Kept in that database on purpose: when the chats go,
     * because another account signed in or the phone lost its key, this goes with them, and the next backup reads the
     * copy in Drive first instead of replacing it with an empty one.
     */
    private fun known(): Set<String> = word(KV_KNOWN)?.split(' ')?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    /** Few at a time: only those still in Drive matter. */
    private fun remember(ids: Collection<String>) = db.crypto().putKv(KvRow(KV_KNOWN, ids.toSet().toList().takeLast(12).joinToString(" ").toByteArray()))

    private fun word(key: String) = db.crypto().kv(key)?.toString(Charsets.UTF_8)

    /** This phone, for its own backups only. Random, and new whenever the chats start empty. */
    private fun device(): String = word(KV_DEVICE) ?: java.util.UUID.randomUUID().toString().also { db.crypto().putKv(KvRow(KV_DEVICE, it.toByteArray())) }

    /** Made by this phone. Copies from versions that didn't say: when it was saved just when this phone last did. */
    private fun madeHere(copy: BackupManifest, at: Long?): Boolean =
        if (copy.device != null) copy.device == word(KV_DEVICE) else at != null && state.value.lastAt > 0 && abs(at - state.value.lastAt) < 10 * 60_000

    /** Whether this phone has messages that [copy] lacks. Then it must not leave the saving to the other one. */
    private suspend fun moreHere(copy: BackupManifest) {
        val there = copy.messages.mapTo(HashSet()) { it.id }
        db.crypto().putKv(KvRow(KV_MORE, byteArrayOf(if (dao.allMessages().any { it.id !in there }) 1 else 0)))
    }

    private fun hasMore(): Boolean = db.crypto().kv(KV_MORE)?.firstOrNull() == 1.toByte()

    /** This account's backup key from the server (the same one every time). */
    private suspend fun backupKey(): ByteArray {
        val reply = supabase.call("backup_key", buildJsonObject { }).jsonObject
        val key = (reply["key"] as? JsonPrimitive)?.content ?: throw IOException("no backup key")
        return KeyManager.unb64(key).also { check(it.size == 32) { "bad backup key" } }
    }

    internal companion object {
        const val MANIFEST = "meyouww-chats-v1"
        const val MEDIA_PREFIX = "m-"

        fun manifests(entries: List<DriveClient.Entry>) =
            entries.filter { it.name == MANIFEST }.sortedByDescending { it.modifiedTime.orEmpty() }

        fun canReplace(before: List<DriveClient.Entry>, after: List<DriveClient.Entry>, mine: String): Boolean {
            val expected = manifests(before).map { it.id }.toSet()
            return mine !in expected && manifests(after).map { it.id }.toSet() == expected + mine
        }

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

        const val KV_KNOWN = "backup:known"
        const val KV_DEVICE = "backup:device"
        const val KV_MORE = "backup:more"
        const val K_ASKED_AGAIN = "asked_again"

        /** When a chat was cleared on this phone: its older messages don't come back by themselves. */
        fun markCleared(dao: CryptoDao, conversation: String, at: Long) = dao.putKv(KvRow("cleared:$conversation", at.toString().toByteArray()))
        fun clearedAt(dao: CryptoDao, conversation: String): Long? = dao.kv("cleared:$conversation")?.toString(Charsets.UTF_8)?.toLongOrNull()

        class News(val add: List<MessageRow>, val better: List<MessageRow>)

        /** What of [theirs] is new next to [mine], and where they have the photo itself and this phone only a small copy. */
        fun newFrom(theirs: List<MessageRow>, mine: Map<String, MessageRow>, cleared: Map<String, Long>): News {
            val add = mutableListOf<MessageRow>()
            val better = mutableListOf<MessageRow>()
            for (m in theirs) {
                val here = mine[m.id]
                if (here == null) {
                    if (m.sentAt <= (cleared[m.conversationId] ?: 0L)) continue
                    // Something that was still on its way out when the copy was made never left.
                    val stuck = m.status == ChatRepository.STATUS_SENDING || m.status == ChatRepository.STATUS_WAITING
                    add += if (stuck) m.copy(status = ChatRepository.STATUS_FAILED) else m
                } else if (m.deleted && !here.deleted && here.conversationId == m.conversationId && here.senderId == m.senderId && here.kind != ChatRepository.KIND_ART) {
                    // Deleted for everyone while this phone wasn't there to hear it.
                    better += here.copy(deleted = true, text = null, sticker = null, attachment = null, mentions = null, extra = null)
                } else if (!here.deleted && !m.deleted && here.conversationId == m.conversationId && here.senderId == m.senderId && isCopy(here.attachment) && !isCopy(m.attachment) && m.attachment != null) {
                    better += here.copy(kind = m.kind, text = m.text, attachment = m.attachment)
                }
            }
            return News(add, better)
        }

        /** A photo or voice note that came through the shared envelope, made small to fit (PlatformSync). */
        private fun isCopy(attachment: String?): Boolean = StoredAttachment.decode(attachment)?.local?.startsWith("shared-") == true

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
