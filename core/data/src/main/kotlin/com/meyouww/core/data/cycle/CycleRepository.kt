package com.meyouww.core.data.cycle

import android.content.Context
import androidx.work.WorkManager
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.RpcJson
import com.meyouww.core.data.common.outcomeOf
import com.meyouww.core.data.common.rpcBody
import com.meyouww.core.data.common.statusOf
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleExtras
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.WhityAnswer
import io.github.jan.supabase.functions.functions
import io.ktor.client.plugins.timeout
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The period tracker in Space. Postgres decides who may see or mark the dates: the woman herself, and her boyfriend
 * only while she shares them with him. The diary ([diary]) is hers alone, always.
 */
@Singleton
class CycleRepository @Inject constructor(
    private val supabase: SupabaseProvider,
) {
    private val mineState = MutableStateFlow<CycleInfo?>(null)
    private val sharedState = MutableStateFlow<List<CycleInfo>?>(null)

    /** My own tracker, as last loaded. */
    val mine: StateFlow<CycleInfo?> = mineState.asStateFlow()

    /** The trackers shared with me (my girlfriend's), as last loaded. */
    val shared: StateFlow<List<CycleInfo>?> = sharedState.asStateFlow()

    private val diaryState = MutableStateFlow<CycleDiary?>(null)

    /** What she wrote down day by day, and what she tracks for. Null until loaded. Never shared. */
    val diary: StateFlow<CycleDiary?> = diaryState.asStateFlow()

    suspend fun refreshDiary(): Outcome<CycleDiary> = outcomeOf {
        RpcJson.decodeFromString<CycleDiary>(supabase.rpcBody("cycle_diary"))
    }.also { if (it is Outcome.Success) diaryState.value = it.value }

    /** Keeps one day's page as it is now; an empty one goes. Bleeding also marks the day, so the dates are read again. */
    suspend fun write(log: CycleLog): Outcome<Boolean> = outcomeOf {
        val page = buildJsonObject { DiaryJson.encodeToJsonElement(CycleLog.serializer(), log).jsonObject.forEach { (k, v) -> if (k != "day") put(k, v) } }
        statusOf(supabase.rpcBody("cycle_write", buildJsonObject { put("p_day", log.day); put("p_data", page) })) == "ok"
    }.also { if (it is Outcome.Success && it.value) { refreshDiary(); refreshMine() } }

    suspend fun goal(goal: String, since: LocalDate?): Outcome<Boolean> = outcomeOf {
        statusOf(supabase.rpcBody("cycle_goal", buildJsonObject { put("p_goal", goal); put("p_since", since?.toString()) })) == "ok"
    }.also { if (it is Outcome.Success) refreshDiary() }

    /** Keeps one part of [CycleExtras], whole; null takes it away. Shown at once, and taken back if it doesn't go through. */
    suspend fun keep(key: String, value: JsonElement?, shown: (CycleExtras) -> CycleExtras): Outcome<Boolean> {
        val before = diaryState.value
        diaryState.value = before?.copy(extras = shown(before.extras))
        val result = outcomeOf { statusOf(supabase.rpcBody("cycle_keep", buildJsonObject { put("p_key", key); put("p_value", value ?: JsonNull) })) == "ok" }
        if (!(result is Outcome.Success && result.value)) diaryState.value = diaryState.value?.copy(extras = before?.extras ?: CycleExtras())
        return result
    }

    suspend fun refreshMine(): Outcome<CycleInfo> = outcomeOf {
        RpcJson.decodeFromString<CycleInfo>(supabase.rpcBody("cycle_get", buildJsonObject { put("p_owner", null as String?) }))
    }.also { if (it is Outcome.Success) mineState.value = it.value }

    suspend fun refreshShared(): Outcome<List<CycleInfo>> = outcomeOf {
        RpcJson.decodeFromString<List<CycleInfo>>(supabase.rpcBody("cycle_shared_with_me"))
    }.also { if (it is Outcome.Success) sharedState.value = it.value }

    /** Starts (or changes) my own tracker. */
    suspend fun setup(cycleDays: Int, periodDays: Int): Outcome<Boolean> = outcomeOf {
        statusOf(
            supabase.rpcBody(
                "cycle_setup",
                buildJsonObject {
                    put("p_cycle_days", cycleDays)
                    put("p_period_days", periodDays)
                },
            ),
        ) == "ok"
    }

    /** Marks ([on]) or unmarks [days]: mine ([ownerId] null), or my girlfriend's when she shares hers. */
    suspend fun mark(ownerId: String?, days: List<LocalDate>, on: Boolean): Outcome<Boolean> = outcomeOf {
        val ok = days.isEmpty() || days.distinct().chunked(31).all { chunk ->
            statusOf(
                supabase.rpcBody(
                    "cycle_mark",
                    buildJsonObject {
                        put("p_owner", ownerId)
                        put("p_days", JsonArray(chunk.map { JsonPrimitive(it.toString()) }))
                        put("p_on", on)
                    },
                ),
            ) == "ok"
        }
        ok
    }.also { if (it is Outcome.Success) if (ownerId == null) refreshMine() else refreshShared() }

    /** Shares my tracker with my partner, or stops sharing ([partnerId] null). */
    suspend fun share(partnerId: String?, allowEdit: Boolean = false): Outcome<Boolean> = outcomeOf {
        statusOf(supabase.rpcBody("cycle_share_access", buildJsonObject { put("p_partner", partnerId); put("p_allow_edit", allowEdit) })) == "ok"
    }.also { if (it is Outcome.Success) refreshMine() }

    /**
     * Asks Whity. The question goes to our server and from there to OpenAI, without her name or account; nothing of it is
     * kept here or there. [facts]: only what she switched on.
     */
    suspend fun ask(question: String, turns: List<Pair<String, String>>, facts: List<String>): Outcome<WhityAnswer> = outcomeOf {
        val body = buildJsonObject {
            put("question", question)
            put("turns", JsonArray(turns.map { (who, text) -> buildJsonObject { put("who", who); put("text", text) } }))
            put("facts", JsonArray(facts.map(::JsonPrimitive)))
        }
        // An answer takes its time: longer than the client waits for everything else.
        RpcJson.decodeFromString<WhityAnswer>(supabase.client().functions.invoke("ask-whity") { setBody(body); contentType(ContentType.Application.Json); timeout { requestTimeoutMillis = 45_000; socketTimeoutMillis = 45_000 } }.bodyAsText())
    }

    /** Deletes everything about my cycle. */
    suspend fun forget(): Outcome<Boolean> = outcomeOf {
        statusOf(supabase.rpcBody("cycle_forget")) == "ok"
    }.also { if (it is Outcome.Success) { refreshMine(); refreshDiary() } }

    /** Signing out: nothing of hers stays in memory. */
    fun clear() {
        mineState.value = null
        diaryState.value = null
        sharedState.value = null
    }

    companion object {
        /** Only what she wrote: nothing empty is sent. */
        private val DiaryJson = Json { encodeDefaults = false }

        /** The reminder's WorkManager name and the phone's cycle settings (feature/cycle CycleReminders uses them). */
        const val REMINDER_WORK = "cycle-reminder"
        const val PREFS = "meyouww_cycle"

        /** Signing out: no reminder of hers stays booked, and her choices on this phone go. */
        fun forgetOnPhone(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(REMINDER_WORK) }
            for (kind in listOf("fertile", "late", "log", "pill", "water")) runCatching { WorkManager.getInstance(context).cancelUniqueWork("cycle-nudge-$kind") }
            runCatching { context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
        }
    }
}
