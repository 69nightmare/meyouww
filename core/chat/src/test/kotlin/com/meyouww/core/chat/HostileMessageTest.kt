package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.security.GeneralSecurityException

/** What a friend's browser writes may be anything. A message that makes no sense is left out; the app and the chat go on. */
class HostileMessageTest {
    private fun inside(levels: Int): JsonObject {
        var marks = JsonArray(emptyList())
        repeat(levels) { marks = JsonArray(listOf(marks)) }
        return JsonObject(mapOf("drawing" to JsonObject(mapOf("marks" to marks))))
    }

    @Test
    fun `brackets inside brackets don't close the app`() {
        val deep = inside(200_000)
        // Without the net this is what would have happened.
        assertThrows(StackOverflowError::class.java) { deep["drawing"].toString() }
        assertThat(understood { ChatDrawing.decode(deep["drawing"]?.toString()) }).isNull()
        assertThat(understood { ChatDrawing.decode(inside(50)["drawing"]?.toString()) }).isNull()
    }

    @Test
    fun `fields of the wrong kind are left out`() {
        val options = JsonArray(listOf(JsonObject(mapOf("a" to JsonPrimitive(1)))))
        assertThat(understood { options.map { it.jsonPrimitive.content } }).isNull()
        assertThat(understood { JsonPrimitive("x").jsonObject }).isNull()
        assertThat(understood { JsonObject(emptyMap()).getValue("box") }).isNull()
        assertThat(understood { "words" }).isEqualTo("words")
    }

    @Test
    fun `a full phone or a key that fails is not the message's fault`() {
        assertThrows(IOException::class.java) { understood<String> { throw IOException("No room") } }
        assertThrows(GeneralSecurityException::class.java) { understood<String> { throw GeneralSecurityException("key") } }
        assertThrows(IllegalStateException::class.java) { understood<String> { error("Someone else signed in") } }
    }
}
