package com.meyouww.core.data.together

import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.RpcJson
import com.meyouww.core.data.common.outcomeOf
import com.meyouww.core.data.common.rpcBody
import com.meyouww.core.data.common.statusOf
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.data.prefs.AppPreferences
import com.meyouww.core.model.TogetherAll
import com.meyouww.core.model.TogetherState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import javax.inject.Inject
import javax.inject.Singleton

/** A friend this phone looks out for, and the public key of the phone they carry. */
@Serializable
data class TogetherFriend(val id: String, val key: String)

@Serializable
data class TogetherFriends(val on: Boolean = false, val friends: List<TogetherFriend> = emptyList())

/** What one look says about one friend: this phone's square and those around it, as tags only the two can make. */
class TogetherLook(val friendId: String, val tag: String, val near: List<String>)

/** Time together: everyone who said yes counts with each friend who did too. Phones look every 15 minutes, and the server keeps when, never where. */
@Singleton
class TogetherRepository @Inject constructor(
    private val supabase: SupabaseProvider,
    private val prefs: AppPreferences,
) {
    suspend fun state(friendId: String): Outcome<TogetherState> = outcomeOf {
        RpcJson.decodeFromString<TogetherState>(supabase.rpcBody("together_state", withPhone(friendId)))
            .also { check(it.status == "ok") { it.status } }
    }

    /** Every friend at a glance. */
    suspend fun all(): Outcome<TogetherAll> = outcomeOf {
        RpcJson.decodeFromString<TogetherAll>(supabase.rpcBody("together_all", buildJsonObject { put("p_installation_id", prefs.installationId()) }))
            .also { check(it.status == "ok") { it.status } }
    }

    /** One yes (or no) for all friends, those to come included. Those left out with [set] stay left out. */
    suspend fun everyone(on: Boolean): Outcome<Boolean> = outcomeOf {
        val params = buildJsonObject {
            put("p_on", on)
            put("p_installation_id", prefs.installationId())
        }
        statusOf(supabase.rpcBody("together_everyone", params)) == "ok"
    }

    /** Leaves one friend out, or takes them in again. They aren't told. */
    suspend fun set(friendId: String, on: Boolean): Outcome<Boolean> = outcomeOf {
        val params = buildJsonObject {
            put("p_friend", friendId)
            put("p_on", on)
            put("p_installation_id", prefs.installationId())
        }
        statusOf(supabase.rpcBody("together_set", params)) == "ok"
    }

    /** Clears the times, for both. */
    suspend fun forget(friendId: String): Outcome<Boolean> = outcomeOf {
        statusOf(supabase.rpcBody("together_forget", buildJsonObject { put("p_friend", friendId) })) == "ok"
    }

    suspend fun friends(): Outcome<TogetherFriends> = outcomeOf {
        RpcJson.decodeFromString<TogetherFriends>(supabase.rpcBody("together_friends", buildJsonObject { put("p_installation_id", prefs.installationId()) }))
    }

    suspend fun look(slot: Int, stillSince: Long, looks: List<TogetherLook>): Outcome<Boolean> = outcomeOf {
        val params = buildJsonObject {
            put("p_installation_id", prefs.installationId())
            put("p_slot", slot)
            put("p_still_since", stillSince)
            put(
                "p_friends",
                buildJsonArray {
                    looks.forEach { look ->
                        addJsonObject {
                            put("id", look.friendId)
                            put("tag", look.tag)
                            putJsonArray("near") { look.near.forEach { add(it) } }
                        }
                    }
                },
            )
        }
        statusOf(supabase.rpcBody("together_ping", params)) == "ok"
    }

    private suspend fun withPhone(friendId: String) = buildJsonObject {
        put("p_friend", friendId)
        put("p_installation_id", prefs.installationId())
    }
}
