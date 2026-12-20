package com.meyouww.core.chat

import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WebPairingTest {
    private val key = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair().public.encoded
    private val qr = "meyouww:web1:" + "a".repeat(32) + ":121000:" + Base64.getEncoder().encodeToString(key)

    @Test fun onlyCurrentWebCodes() {
        assertEquals(true, WebPairing(qr.replace("web1", "web2"), 1000).full)
        assertEquals(false, WebPairing(qr, 1000).full)
        assertThrows(IllegalArgumentException::class.java) { WebPairing(qr, 121000) }
        assertThrows(IllegalArgumentException::class.java) { WebPairing(qr.replace("web1", "add"), 1000) }
        assertThrows(IllegalArgumentException::class.java) { WebPairing(qr.replace("121000", "999999"), 1000) }
    }

    @Test fun freshKeysAndDirectionalFrames() {
        val phone = WebPairing(qr, 1000)
        assertNotEquals(phone.publicKey, WebPairing(qr, 1000).publicKey)
        val one = phone.seal("Hello")
        val two = phone.seal("Hello")
        assertEquals(1L, one.number)
        assertEquals(2L, two.number)
        assertNotEquals(one.iv, two.iv)
        assertThrows(IllegalArgumentException::class.java) { phone.open(two) }
        assertThrows(java.security.GeneralSecurityException::class.java) { phone.open(one) }
    }
}
