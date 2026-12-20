package com.meyouww.core.chat

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The QR carries only the browser's ephemeral public key, a random room and an expiry. */
internal class WebPairing(qr: String, now: Long = System.currentTimeMillis()) {
    val full: Boolean
    val topic: String
    val publicKey: String
    val expires: Long
    private val secret: SecretKeySpec
    private val random = SecureRandom()
    val code = (100000 + random.nextInt(900000)).toString()
    private var sent = 0L
    private var received = 0L

    init {
        require(qr.length < 240)
        val parts = qr.split(':')
        require(parts.size == 5 && parts[0] == "meyouww" && parts[1] in setOf("web1", "web2"))
        full = parts[1] == "web2"
        require(parts[2].matches(Regex("[a-f0-9]{32}")))
        topic = "realtime:mw-" + parts[2]
        expires = parts[3].toLong()
        require(expires in (now + 1)..(now + 150_000))
        val browser = KeyFactory.getInstance("EC").generatePublic(
            X509EncodedKeySpec(Base64.getDecoder().decode(parts[4])),
        )
        val ephemeral = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        publicKey = Base64.getEncoder().encodeToString(ephemeral.public.encoded)
        val shared = KeyAgreement.getInstance("ECDH").apply {
            init(ephemeral.private)
            doPhase(browser, true)
        }.generateSecret()
        // RFC 5869 HKDF-SHA256, one 32-byte output block. Matches crypto.subtle.deriveKey.
        val hkdf = Mac.getInstance("HmacSHA256")
        hkdf.init(SecretKeySpec(topic.toByteArray(), "HmacSHA256"))
        val prk = hkdf.doFinal(shared)
        hkdf.init(SecretKeySpec(prk, "HmacSHA256"))
        secret = SecretKeySpec(hkdf.doFinal((if (full) "meyouww-web-v2" else "meyouww-web-v1").toByteArray() + byteArrayOf(1)), "AES")
        shared.fill(0)
        prk.fill(0)
    }

    data class Frame(val number: Long, val iv: String, val ciphertext: String)

    fun seal(body: String): Frame {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val n = ++sent
        cipher.updateAAD("$topic:phone:$n".toByteArray())
        val encoder = Base64.getEncoder()
        return Frame(n, encoder.encodeToString(cipher.iv), encoder.encodeToString(cipher.doFinal(body.toByteArray())))
    }

    fun open(frame: Frame): String {
        require(frame.number == received + 1)
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(frame.iv)
        require(iv.size == 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, iv))
        cipher.updateAAD("$topic:web:${frame.number}".toByteArray())
        val bytes = cipher.doFinal(decoder.decode(frame.ciphertext))
        received = frame.number
        return String(bytes, Charsets.UTF_8)
    }
}
