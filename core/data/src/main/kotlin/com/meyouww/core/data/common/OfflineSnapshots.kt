package com.meyouww.core.data.common

import android.content.Context
import android.util.Base64
import com.meyouww.core.data.session.AeadProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Encrypted read-only copies for the signed-in account. Remote writes still require confirmation. */
@Singleton
class OfflineSnapshots @Inject constructor(
    @ApplicationContext context: Context,
    private val crypto: AeadProvider,
) {
    private val prefs = context.getSharedPreferences("offline_snapshots_v1", Context.MODE_PRIVATE)
    class Account(val id: String)
    @Volatile var account: Account? = null
        private set

    @Synchronized fun activate(id: String): Account = account?.takeIf { it.id == id }
        ?: Account(id).also { account = it }

    @Synchronized fun clear() {
        account = null
        prefs.edit().clear().apply()
    }

    suspend fun read(owner: Account, name: String): String? = withContext(Dispatchers.IO) {
        val key = "${owner.id}/$name"
        val data = prefs.getString(key, null) ?: return@withContext null
        runCatching {
            crypto.aead.decrypt(Base64.decode(data, Base64.NO_WRAP), key.encodeToByteArray()).decodeToString()
        }.getOrNull()
    }

    suspend fun write(owner: Account?, name: String, json: String?) = withContext(Dispatchers.IO) {
        if (owner == null || owner !== account) return@withContext
        val key = "${owner.id}/$name"
        val encrypted = json?.let {
            runCatching { Base64.encodeToString(crypto.aead.encrypt(it.encodeToByteArray(), key.encodeToByteArray()), Base64.NO_WRAP) }
                .getOrNull() ?: return@withContext
        }
        synchronized(this@OfflineSnapshots) {
            if (account === owner) prefs.edit().putString(key, encrypted).apply()
        }
    }
}

internal suspend inline fun <reified T> OfflineSnapshots.restore(owner: OfflineSnapshots.Account, name: String): T? =
    read(owner, name)?.let { runCatching { RpcJson.decodeFromString<T>(it) }.getOrNull() }
