package com.meyouww.core.chat

import com.meyouww.core.model.TogetherGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.signal.libsignal.protocol.ecc.ECPrivateKey
import org.signal.libsignal.protocol.ecc.ECPublicKey
import java.nio.ByteBuffer
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What time together needs from the chat's encrypted store: the secret two friends' phones share, and where this phone
 * was at its last look. The place never leaves this store; only [TogetherGrid]'s tags do.
 */
@Singleton
class TogetherKeys @Inject constructor(
    private val store: SignalStore,
    private val dao: CryptoDao,
    private val keys: KeyManager,
) {
    /** The key for tags between [me] and [friend], whose phone has the identity key [theirs]. Null without chat keys. */
    suspend fun shared(me: String, friend: String, theirs: String): ByteArray? = withContext(Dispatchers.IO) {
        // The keys on this phone may still be another account's, until the chats have been opened once.
        if (keys.ownerId() != me || !store.hasIdentity()) return@withContext null
        runCatching { derive(store.identityKeyPair.privateKey, ECPublicKey(KeyManager.unb64(theirs)), me, friend) }.getOrNull()
    }

    /** Since when this phone has been in the spot it is in [now]. */
    suspend fun stillSince(spot: TogetherGrid.Spot, now: Instant): Long = withContext(Dispatchers.IO) {
        val last = dao.kv(K_PLACE)?.takeIf { it.size == PLACE_BYTES }?.let(ByteBuffer::wrap)
        val anchor = last?.let { TogetherGrid.Spot(it.double, it.double, it.double) }
        val since = last?.long
        if (anchor != null && since != null && since <= now.epochSecond && TogetherGrid.metres(anchor, spot) <= STILL_METRES) {
            since
        } else {
            val place = ByteBuffer.allocate(PLACE_BYTES).putDouble(spot.x).putDouble(spot.y).putDouble(spot.scale).putLong(now.epochSecond)
            dao.putKv(KvRow(K_PLACE, place.array()))
            now.epochSecond
        }
    }

    /** Nothing is counted any more: the last place goes too. */
    suspend fun forgetPlace() = withContext(Dispatchers.IO) { dao.putKv(KvRow(K_PLACE, ByteArray(0))) }

    companion object {
        private const val K_PLACE = "together_place"
        private const val PLACE_BYTES = 32
        private const val STILL_METRES = 60.0

        /** X25519 between the two identity keys, then HKDF-SHA256 for this one purpose. The same on both phones. */
        internal fun derive(mine: ECPrivateKey, theirs: ECPublicKey, me: String, friend: String): ByteArray {
            fun hmac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
            val secret = hmac(ByteArray(32), mine.calculateAgreement(theirs))
            val purpose = "meyouww time together 1|" + listOf(me, friend).sorted().joinToString("|")
            return hmac(secret, purpose.toByteArray() + 1)
        }
    }
}
