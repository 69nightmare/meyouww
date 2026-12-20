package com.meyouww.core.chat

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformEnvelopeTest {
    @Test fun browserEnvelopeRoundTrip() {
        val a = PlatformEnvelope.create()
        val b = PlatformEnvelope.create()
        val content = buildJsonObject { put("text", "Hello Whity") }
        val frame = a.seal(content, "message", "owner", mapOf(a.device to a.pub, b.device to b.pub))
        val row = buildJsonObject {
            put("id", "message")
            put("by", "owner")
            put("key", frame.getValue("keys").jsonObject.getValue(b.device))
            put("iv", frame.getValue("iv"))
            put("box", frame.getValue("box"))
        }
        assertEquals(content, PlatformEnvelope.read(b.save()).open(row))
    }
}
