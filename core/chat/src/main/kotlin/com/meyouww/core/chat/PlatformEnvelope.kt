package com.meyouww.core.chat

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Interoperates with web/boxes.mjs. Stored only inside the account's encrypted Room DB.
 * No Signal key material is used or exported for another client. */
internal class PlatformEnvelope private constructor(val device: String, val pub: String, private val secret: PrivateKey) {
    fun save(): ByteArray = listOf(device, pub, encode(secret.encoded)).joinToString("\n").toByteArray()

    fun seal(body: JsonObject, id: String, sender: String, devices: Map<String, String>): JsonObject {
        val aes = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aes)
        cipher.updateAAD(aad(id, sender))
        val encrypted = cipher.doFinal(body.toString().toByteArray())
        return buildJsonObject {
            put("box", encode(encrypted))
            put("iv", encode(cipher.iv))
            put("keys", buildJsonObject {
                devices.forEach { (keyId, spki) ->
                    val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(spki)))
                    val wrap = rsa()
                    wrap.init(Cipher.ENCRYPT_MODE, key, spec)
                    put(keyId, encode(wrap.doFinal(aes.encoded)))
                }
            })
        }
    }

    fun open(row: JsonObject): JsonObject {
        val unwrap = rsa()
        unwrap.init(Cipher.DECRYPT_MODE, secret, spec)
        val key = unwrap.doFinal(decode(row.value("key")))
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, decode(row.value("iv"))))
        key.fill(0)
        aes.updateAAD(aad(row.value("id"), row.value("by")))
        return ChatJson.parseToJsonElement(aes.doFinal(decode(row.value("box"))).toString(Charsets.UTF_8)).jsonObject
    }

    companion object {
        private val spec = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
        private fun rsa() = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
        private fun aad(id: String, sender: String) = ("mw/1/" + id + "/" + sender).toByteArray()
        private fun encode(b: ByteArray) = Base64.getEncoder().encodeToString(b)
        private fun decode(s: String) = Base64.getDecoder().decode(s)
        private fun JsonObject.value(name: String) = getValue(name).jsonPrimitive.content

        fun create(): PlatformEnvelope {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            return PlatformEnvelope(UUID.randomUUID().toString(), encode(pair.public.encoded), pair.private)
        }
        fun read(data: ByteArray): PlatformEnvelope {
            val parts = data.toString(Charsets.UTF_8).split('\n')
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(decode(parts[2])))
            return PlatformEnvelope(parts[0], parts[1], key)
        }
    }
}
