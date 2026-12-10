package com.meyouww.core.chat

import kotlinx.serialization.Serializable

/** Points use thousandths of the chat viewport. The anchor keeps the mark with its message when scrolling. */
@Serializable
data class ChatPoint(val x: Int, val y: Int)

@Serializable
data class ChatArt(
    val points: List<ChatPoint>,
    val sticker: String? = null,
    val anchor: String? = null,
    /** Vertical location of the first point relative to the anchor's top, in thousandths of viewport height. */
    val offset: Int = 0,
    val color: Int = DEFAULT_INK,
    val width: Int = 3,
    /** Row-relative origin and source height / width (thousandths); absent on v0.30 marks. */
    val rowY: Int? = null,
    val aspect: Int? = null,
    val eraser: Boolean = false,
    val stickerSize: Int = 60,
    val rotation: Int = 0,
) {
    fun valid(): Boolean = points.size in 1..MAX_POINTS && points.all { it.x in 0..1000 && it.y in 0..1000 } &&
        (anchor == null || anchor.length in 1..80) && offset in -10000..10000 &&
        width in 1..12 && color.ushr(24) == 255 && (aspect == null || aspect in 1..20000) &&
        (rowY == null || rowY in -100000..100000) && stickerSize in 24..240 && rotation in 0..359 && (!eraser || sticker == null) &&
        (sticker == null || (points.size == 1 && stickerKey.matches(sticker)))

    fun segments(): List<ChatArt> {
        if (points.size <= MAX_POINTS) return listOf(this)
        return (0 until points.lastIndex step (MAX_POINTS - 1)).map { start ->
            copy(points = points.subList(start, minOf(start + MAX_POINTS, points.size)).toList())
        }
    }

    fun encode(): String = ChatJson.encodeToString(serializer(), this)

    companion object {
        const val DEFAULT_INK = 0xFFBE326C.toInt()
        const val MAX_POINTS = 192
        private val stickerKey = Regex("whity:[A-Za-z0-9_]{1,56}")
        fun decode(value: String?): ChatArt? = value?.let {
            runCatching { ChatJson.decodeFromString(serializer(), it) }.getOrNull()?.takeIf(ChatArt::valid)
        }
    }
}

/** A Send is one message with its own ID. Adding ink over an earlier drawing creates a separate layer. */
@Serializable
data class ChatDrawing(val marks: List<ChatArt>) {
    fun valid() = marks.size in 1..MAX_MARKS && marks.all(ChatArt::valid)
    fun encode(): String = ChatJson.encodeToString(serializer(), this)

    companion object {
        const val MAX_MARKS = 24
        fun decode(raw: String?): ChatDrawing? = raw?.let {
            runCatching { ChatJson.decodeFromString(serializer(), it) }.getOrNull()?.takeIf(ChatDrawing::valid)
                ?: ChatArt.decode(it)?.let { mark -> ChatDrawing(listOf(mark)) }
        }
    }
}

@Serializable
data class GroupMentions(val users: Map<String, String> = emptyMap()) {
    fun encode(): String? = if (users.isEmpty()) null else ChatJson.encodeToString(serializer(), this)

    companion object {
        // A dot between handle characters belongs to the handle. A sentence-ending dot does not.
        val token = Regex("""(?<![\w@./])@([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z0-9_]+)*)(?![\w@])""")
        val query = Regex("""(?<![\w@./])@([a-zA-Z0-9._]*)$""")

        fun resolve(text: String, members: Map<String, String>): GroupMentions {
            val handles = token.findAll(text).map { it.groupValues[1].lowercase() }.toSet()
            return GroupMentions(members.filter { (handle, id) -> handle.length in 3..20 && id.length in 1..64 && handle in handles })
        }

        fun decode(value: String?): GroupMentions = value?.let {
            runCatching { ChatJson.decodeFromString(serializer(), it) }.getOrNull()
        } ?: GroupMentions()
    }
}
