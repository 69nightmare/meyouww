package com.meyouww.core.data.di

import com.meyouww.core.data.BackendConfig
import com.meyouww.core.data.common.BackendNotConfiguredException
import com.meyouww.core.data.session.EncryptedSessionManager
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the single Supabase client. It is created lazily so that a push that
 * cold-starts the process does not pay for it unless a worker needs it.
 */
@Singleton
class SupabaseProvider @Inject constructor(
    private val sessionManager: EncryptedSessionManager,
) {
    val isConfigured: Boolean get() = BackendConfig.isSupabaseConfigured

    private val lazyClient: SupabaseClient? by lazy {
        if (!isConfigured) {
            null
        } else {
            createSupabaseClient(
                supabaseUrl = BackendConfig.supabaseUrl,
                supabaseKey = BackendConfig.supabasePublishableKey,
            ) {
                install(Auth) {
                    sessionManager = this@SupabaseProvider.sessionManager
                    autoLoadFromStorage = true
                    alwaysAutoRefresh = true
                    // Otherwise, once a session has been renewed, the library forgets who is signed in while no
                    // screen of ours is showing: a call was dropped the moment its person opened another app, and
                    // work in the background waited for the app to be opened again.
                    enableLifecycleCallbacks = false
                }
                install(Postgrest)
                install(Functions)
                install(Storage)
            }
        }
    }

    /** The client, or [BackendNotConfiguredException] if this build has no backend settings. */
    fun client(): SupabaseClient = lazyClient ?: throw BackendNotConfiguredException()

    fun clientOrNull(): SupabaseClient? = lazyClient
}
