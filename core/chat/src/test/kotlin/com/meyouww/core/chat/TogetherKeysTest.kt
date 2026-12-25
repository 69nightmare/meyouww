package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.signal.libsignal.protocol.ecc.ECKeyPair

class TogetherKeysTest {
    @Test
    fun `both phones work out the same key, and nobody else's is like it`() {
        val a = ECKeyPair.generate()
        val b = ECKeyPair.generate()
        val c = ECKeyPair.generate()
        val key = TogetherKeys.derive(a.privateKey, b.publicKey, "one", "two")
        assertThat(key).hasLength(32)
        assertThat(TogetherKeys.derive(b.privateKey, a.publicKey, "two", "one")).isEqualTo(key)
        assertThat(TogetherKeys.derive(c.privateKey, a.publicKey, "two", "one")).isNotEqualTo(key)
        assertThat(TogetherKeys.derive(a.privateKey, b.publicKey, "one", "three")).isNotEqualTo(key)
    }
}
