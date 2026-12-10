package com.meyouww.core.data.alarm

import com.meyouww.core.data.common.OfflineSnapshots
import com.meyouww.core.data.common.restore
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.RpcJson
import com.meyouww.core.data.common.outcomeOf
import com.meyouww.core.data.common.rpcBody
import com.meyouww.core.data.common.statusOf
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.model.AlarmInfo
import com.meyouww.core.model.AlarmSendOutcome
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Shared and personal alarms. Every rule (friendship, consent, limits) is checked by Postgres. */
@Singleton
class AlarmRepository @Inject constructor(
    private val supabase: SupabaseProvider,
    private val snapshots: OfflineSnapshots,
) {
    var lastMine: List<AlarmInfo> = emptyList()
        private set
    var lastSent: List<AlarmInfo> = emptyList()
        private set

    suspend fun restore(owner: OfflineSnapshots.Account) {
        val mine = snapshots.restore<List<AlarmInfo>>(owner, "list_my_alarms")
        val sent = snapshots.restore<List<AlarmInfo>>(owner, "list_sent_alarms")
        if (snapshots.account === owner) {
            lastMine = mine.orEmpty()
            lastSent = sent.orEmpty()
        }
    }

    fun clear() {
        lastMine = emptyList()
        lastSent = emptyList()
    }

    /**
     * Asks [recipientId]'s phone to ring at [ringLocal], a wall-clock time in the
     * RECIPIENT's time zone. Use your own ID for an alarm on this phone.
     */
    suspend fun create(
        recipientId: String,
        title: String,
        message: String?,
        ringLocal: LocalDateTime,
        repeatDays: Int,
        snoozeMinutes: Int,
        vibrate: Boolean,
        dismiss: String,
    ): Outcome<AlarmSendOutcome> = outcomeOf {
        val body = supabase.rpcBody(
            "create_alarm",
            buildJsonObject {
                put("p_recipient", recipientId)
                put("p_title", title.trim())
                put("p_message", message?.trim()?.ifBlank { null })
                put("p_ring_local", ringLocal.withSecond(0).withNano(0).toString())
                put("p_repeat_days", repeatDays)
                put("p_snooze_minutes", snoozeMinutes)
                put("p_vibrate", vibrate)
                put("p_sound", "default")
                put("p_dismiss", dismiss)
            },
        )
        AlarmSendOutcome.fromWire(statusOf(body))
    }

    /** Accept or decline a request; declining an automatic alarm is its Undo. */
    suspend fun respond(alarmId: String, accept: Boolean): Outcome<String?> = outcomeOf {
        statusOf(
            supabase.rpcBody(
                "respond_alarm",
                buildJsonObject {
                    put("p_alarm", alarmId)
                    put("p_accept", accept)
                },
            ),
        )
    }

    /** The sender takes it back, or the recipient deletes it. */
    suspend fun cancel(alarmId: String): Outcome<Unit> = outcomeOf {
        supabase.rpcBody("cancel_alarm", buildJsonObject { put("p_alarm", alarmId) })
        Unit
    }

    /** Alarms that belong on this person's phone, and requests waiting for them. */
    suspend fun mine() = readAlarms("list_my_alarms") { lastMine = it }

    suspend fun sent() = readAlarms("list_sent_alarms") { lastSent = it }

    private suspend fun readAlarms(rpc: String, publish: (List<AlarmInfo>) -> Unit): Outcome<List<AlarmInfo>> = outcomeOf {
        val owner = snapshots.account
        val raw = supabase.rpcBody(rpc)
        val list = RpcJson.decodeFromString<List<AlarmInfo>>(raw)
        if (owner != null && owner === snapshots.account) {
            publish(list)
            snapshots.write(owner, rpc, raw)
        }
        list
    }
}
