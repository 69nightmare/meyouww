package com.meyouww.core.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A poll's choices and everyone's votes (user ID -> chosen option indexes). Kept on the phone.
 * [endsAt] (epoch ms, the creator's clock) is when voting closes; null keeps it open.
 */
@Serializable
data class PollState(
    val options: List<String>,
    val multi: Boolean = false,
    val votes: Map<String, List<Int>> = emptyMap(),
    @SerialName("ends") val endsAt: Long? = null,
) {
    /** How many people chose each option. */
    fun counts(): List<Int> = options.indices.map { i -> votes.values.count { i in it } }

    /** Who chose option [index], in the order they voted. */
    fun voters(index: Int): List<String> = votes.filterValues { index in it }.keys.toList()

    /** Voting is still open at [now] (epoch ms). */
    fun isOpen(now: Long): Boolean = endsAt == null || now < endsAt

    fun encode(): String = ChatJson.encodeToString(serializer(), this)

    companion object {
        const val MAX_OPTIONS = 8
        const val MAX_OPTION_CHARS = 80

        fun decode(json: String?): PollState? = json?.let { runCatching { ChatJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** A reminder for everyone in a chat; [added] once it is in this phone's calendar. */
@Serializable
data class ReminderState(
    /** Local date-time, e.g. "2026-11-20T18:30". */
    val start: String,
    val added: Boolean = false,
    /** The calendar event it became on this phone (cancelled if the reminder is deleted). */
    val eventId: String? = null,
) {
    fun encode(): String = ChatJson.encodeToString(serializer(), this)

    companion object {
        fun decode(json: String?): ReminderState? = json?.let { runCatching { ChatJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** What creating a group, adding, removing or leaving came to. */
sealed interface GroupChange {
    data class Done(val conversation: ChatConversation) : GroupChange

    /**
     * The server's reason: not_friends, invalid, full, not_admin, not_member, rate_limited, or
     * needs_update ([users] are on a version without groups and must update first).
     */
    data class Refused(val reason: String, val users: List<String> = emptyList()) : GroupChange
}

/** Someone in a group, as the UI shows them. */
data class ChatGroupMember(
    val userId: String,
    val name: String,
    val username: String?,
    val avatar: String?,
    val admin: Boolean,
)

/**
 * One person's furthest receipt for one of my messages: sent, delivered or read, and when it
 * reached their phone and when they saw it (their phone's clock; null if not known, as for
 * receipts from before the times were kept).
 */
@Serializable
data class MemberReceipt(
    @SerialName("s") val status: String = ChatRepository.STATUS_SENT,
    @SerialName("d") val deliveredAt: Long? = null,
    @SerialName("r") val readAt: Long? = null,
) {
    val read: Boolean get() = status == ChatRepository.STATUS_READ
    val delivered: Boolean get() = status == ChatRepository.STATUS_DELIVERED || read
}

/**
 * Receipts for one of my messages: who it went to (each member of a group; the other person in a
 * 1:1 chat), each with their furthest receipt and its times. In a group the message counts as
 * delivered once it reached all of their phones and read once all of them have seen it. People
 * added later don't hold it back.
 */
object GroupReceipts {
    private val RANK = mapOf(ChatRepository.STATUS_DELIVERED to 1, ChatRepository.STATUS_READ to 2)

    /** Reads both forms: the old one (user ID -> status) and the new one with times. */
    fun decode(json: String?): Map<String, MemberReceipt> {
        if (json.isNullOrBlank()) return emptyMap()
        val obj = runCatching { ChatJson.parseToJsonElement(json) as? kotlinx.serialization.json.JsonObject }.getOrNull() ?: return emptyMap()
        return obj.mapNotNull { (user, value) ->
            val receipt = when (value) {
                is kotlinx.serialization.json.JsonPrimitive -> value.takeIf { it.isString }?.let { MemberReceipt(it.content) }
                is kotlinx.serialization.json.JsonObject -> runCatching { ChatJson.decodeFromJsonElement(MemberReceipt.serializer(), value) }.getOrNull()
                else -> null
            }
            receipt?.let { user to it }
        }.toMap()
    }

    fun encode(map: Map<String, MemberReceipt>): String = ChatJson.encodeToString(map)

    /** Who a message went to: [reached], keeping any receipt already in [before]. */
    fun audience(before: Map<String, MemberReceipt>, reached: Collection<String>): Map<String, MemberReceipt> =
        reached.associateWith { before[it] ?: MemberReceipt() }

    /**
     * [current] with [from]'s receipt moved forward (never back) at [at]; ignored if it didn't go
     * to them. A read also counts as delivered, at the same time if that wasn't known.
     */
    fun advance(current: Map<String, MemberReceipt>, from: String, status: String, at: Long? = null): Map<String, MemberReceipt> {
        val mine = current[from] ?: return current
        val before = RANK[mine.status] ?: 0
        val after = RANK[status] ?: return current
        if (after <= before) return current
        val next = MemberReceipt(
            status = status,
            // Delivered at [at] only if this is when it got there (an older "delivered" has no time).
            deliveredAt = mine.deliveredAt ?: at.takeIf { before == 0 },
            readAt = if (status == ChatRepository.STATUS_READ) at else mine.readAt,
        )
        return current + (from to next)
    }

    /** The message's status once these receipts are in ([fallback] until everyone has it). */
    fun status(receipts: Map<String, MemberReceipt>, fallback: String): String {
        if (receipts.isEmpty()) return fallback
        val ranks = receipts.values.map { RANK[it.status] ?: 0 }
        return when {
            ranks.all { it >= 2 } -> ChatRepository.STATUS_READ
            ranks.all { it >= 1 } -> ChatRepository.STATUS_DELIVERED
            else -> fallback
        }
    }
}

/** One group from list_my_groups. */
@Serializable
internal data class RemoteGroup(
    @SerialName("group_id") val groupId: String,
    @SerialName("created_by") val createdBy: String? = null,
    val members: List<RemoteMember> = emptyList(),
)

@Serializable
internal data class RemoteMember(
    @SerialName("user_id") val userId: String,
    val role: String = "member",
    val name: String = "",
    val username: String? = null,
    val avatar: String? = null,
)
