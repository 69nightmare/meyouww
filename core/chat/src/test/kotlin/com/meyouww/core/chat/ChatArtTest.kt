package com.meyouww.core.chat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChatArtTest {
    @Test fun placementsSurviveDeliveryAndLocalStorage() {
        val art = ChatArt(listOf(ChatPoint(250, 350)), "whity:Love", "m:abc", -20)
        val message = ChatPayload(id = "mark", kind = "text", text = "Placed a sticker on the chat", art = art, sentAt = 42)
        assertThat(ChatPayload.decode(ChatPayload.encode(message))?.art).isEqualTo(art)
        assertThat(ChatArt.decode(art.encode())).isEqualTo(art)
        assertThat(ChatArt.decode(art.copy(points = emptyList()).encode())).isNull()
        assertThat(art.copy(points = listOf(ChatPoint(0, 1001))).valid()).isFalse()
        assertThat(art.copy(points = List(193) { ChatPoint(1, 2) }, sticker = null).valid()).isFalse()
    }

    @Test fun drawingKeepsStylesAnchorsAndLegacyMessages() {
        val dot = ChatArt(listOf(ChatPoint(350, 400)), anchor = "m:x")
        val blue = dot.copy(color = 0xFF1666CC.toInt(), width = 8, rowY = 500, aspect = 1800)
        val drawing = ChatDrawing(listOf(dot, blue))
        val payload = ChatPayload(id = "art", kind = "text", text = "Drew on the chat", art = dot, drawing = drawing, sentAt = 3)
        assertThat(ChatPayload.decode(ChatPayload.encode(payload))?.drawing).isEqualTo(drawing)
        assertThat(ChatDrawing.decode(drawing.encode())).isEqualTo(drawing)
        assertThat(ChatDrawing.decode(dot.encode())?.marks).containsExactly(dot)
        assertThat(ChatDrawing(listOf(blue.copy(width = 0))).valid()).isFalse()
        assertThat(ChatDrawing(listOf(blue.copy(color = 0))).valid()).isFalse()
        assertThat(ChatDrawing(List(ChatDrawing.MAX_MARKS + 1) { dot }).valid()).isFalse()
    }

    @Test fun eraserAndStickerSizeSurviveStorageAndDelivery() {
        val dot = ChatArt(listOf(ChatPoint(350, 400)))
        val erase = dot.copy(eraser = true)
        val sticker = dot.copy(sticker = "whity:Love", stickerSize = 175, rotation = 315)
        val drawing = ChatDrawing(listOf(dot, erase, sticker))
        val payload = ChatPayload(id = "layer", kind = ChatPayload.KIND_CANVAS, art = dot, layeredDrawing = drawing, sentAt = 1)
        assertThat(ChatPayload.decode(ChatPayload.encode(payload))?.layeredDrawing).isEqualTo(drawing)
        assertThat(ChatDrawing.decode(drawing.encode())).isEqualTo(drawing)
        assertThat(payload.text).isNull()
        assertThat(payload.visible).isTrue()
        assertThat(sticker.copy(rotation = 360).valid()).isFalse()
        assertThat(sticker.copy(stickerSize = 241).valid()).isFalse()
        assertThat(sticker.copy(eraser = true).valid()).isFalse()
        assertThat(ChatArt.decode("""{"points":[{"x":0,"y":0}],"sticker":"whity:Love"}""")?.stickerSize).isEqualTo(60)
    }

    @Test fun largestDrawingFitsExistingEncryptedEnvelope() {
        val stroke = ChatArt(List(ChatArt.MAX_POINTS) { ChatPoint(1000, 1000) }, anchor = "m:" + "a".repeat(78),
            offset = -10000, rowY = -100000, aspect = 20000, width = 12)
        val drawing = ChatDrawing(List(ChatDrawing.MAX_MARKS) { stroke })
        assertThat(drawing.valid()).isTrue()
        val message = ChatPayload(id = "a".repeat(36), group = "g".repeat(36), kind = "text", text = "Drew on the chat",
            art = stroke, drawing = drawing, sentAt = Long.MAX_VALUE)
        // The database permits 200,000 base64 characters per envelope. Reserve 4 KiB for Signal headers.
        val bytes = Padding.pad(ChatPayload.encode(message).toByteArray()).size + 4096
        assertThat(4 * ((bytes + 2) / 3)).isLessThan(200000)
    }

    @Test fun longFillsKeepEveryPointAndOverlapAtSegmentBoundaries() {
        val points = List(841) { ChatPoint(it % 100, (it * 37) % 1000) }
        val segments = ChatArt(points).segments()
        assertThat(segments.all(ChatArt::valid)).isTrue()
        assertThat(segments.first().points + segments.drop(1).flatMap { it.points.drop(1) }).isEqualTo(points)
        assertThat(segments.zipWithNext().all { (a, b) -> a.points.last() == b.points.first() }).isTrue()
    }

    @Test fun drawingRemovalIsSilentAndScopedToADrawing() {
        val control = ChatPayload(id = "d", kind = "delete", group = "g", target = "drawing-id", removeDrawing = true, sentAt = 3)
        assertThat(ChatPayload.decode(ChatPayload.encode(control))).isEqualTo(control)
        assertThat(control.visible).isFalse()
        assertThat(control.copy(removeDrawing = false).removeDrawing).isFalse()
    }

    @Test fun mentionsMatchWholeHandlesAndKeepMemberIdentity() {
        val members = mapOf("sam.k" to "user-a", "sam" to "user-b", "alice" to "user-c")
        val mentions = GroupMentions.resolve("Hi @Sam.K. Email x@alice.org or ask @unknown.", members)
        assertThat(mentions.users).containsExactly("sam.k", "user-a")
        assertThat(GroupMentions.decode(mentions.encode())).isEqualTo(mentions)
        assertThat(GroupMentions.resolve("edited", members).users).isEmpty()
        assertThat(GroupMentions.query.find("hi @")?.groupValues?.get(1)).isEqualTo("")
        assertThat(GroupMentions.query.find("x@sam")).isNull()
    }
}
