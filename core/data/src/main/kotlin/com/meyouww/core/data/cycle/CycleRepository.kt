package com.meyouww.core.data.cycle

import android.content.Context
import androidx.work.WorkManager
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.RpcJson
import com.meyouww.core.data.common.outcomeOf
import com.meyouww.core.data.common.rpcBody
import com.meyouww.core.data.common.statusOf
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.model.CycleInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The period tracker in Space. Only dates are kept; Postgres decides who may see or mark them:
 * the woman herself, and her boyfriend only while she shares it with him.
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

    /** Deletes everything about my cycle. */
    suspend fun forget(): Outcome<Boolean> = outcomeOf {
        statusOf(supabase.rpcBody("cycle_forget")) == "ok"
    }.also { if (it is Outcome.Success) refreshMine() }

    /** Signing out: nothing of hers stays in memory. */
    fun clear() {
        mineState.value = null
        sharedState.value = null
    }

    companion object {
        /** The reminder's WorkManager name and the phone's cycle settings (feature/cycle CycleReminders uses them). */
        const val REMINDER_WORK = "cycle-reminder"
        const val PREFS = "meyouww_cycle"

        /** Signing out: no reminder of hers stays booked, and her choices on this phone go. */
        fun forgetOnPhone(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(REMINDER_WORK) }
            runCatching { context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
        }
    }
}
