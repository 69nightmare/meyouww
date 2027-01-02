package com.meyouww.core.data.common

import com.meyouww.core.data.di.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Shared JSON settings for reading function replies. */
internal val RpcJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

/**
 * Calls a Postgres function and returns the raw JSON body. Right after the app opens, an expired sign-in is still being
 * renewed: what is asked before that is done goes out as nobody's, and is refused. So it waits, but never for long.
 */
internal suspend fun SupabaseProvider.rpcBody(function: String, params: JsonObject = buildJsonObject { }): String {
    val client = client()
    if (client.auth.sessionStatus.value is SessionStatus.Initializing) withTimeoutOrNull(SIGN_IN_WAIT_MS) { client.auth.awaitInitialization() }
    return client.postgrest.rpc(function, params).data
}

private const val SIGN_IN_WAIT_MS = 5_000L

/** Reads `status` from a `{ "status": ... }` reply. */
internal fun statusOf(body: String): String? =
    runCatching { RpcJson.parseToJsonElement(body).jsonObject["status"]?.jsonPrimitive?.content }.getOrNull()
