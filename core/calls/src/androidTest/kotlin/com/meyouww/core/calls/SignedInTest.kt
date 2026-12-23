package com.meyouww.core.calls

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meyouww.core.data.BackendConfig
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.di.SupabaseProvider
import com.meyouww.core.data.session.AeadProvider
import com.meyouww.core.data.session.EncryptedSessionManager
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

/**
 * A call checks that its person is still signed in. The sign-in library's own habit is to forget that while no screen
 * is showing, which ended every call whose person opened another app.
 */
@RunWith(AndroidJUnit4::class)
class SignedInTest {
    private val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    private val me="11111111-1111-4111-8111-111111111111"
    private val manager=EncryptedSessionManager(ctx,AeadProvider(ctx))

    @Before fun signIn() = runBlocking {
        // Nothing is sent anywhere with it: it is only read back.
        manager.saveSession(UserSession(accessToken="test",refreshToken="test",expiresIn=86400,tokenType="bearer",user=UserInfo(aud="authenticated",id=me)))
    }
    @After fun signOut() = runBlocking { manager.deleteSession() }

    private fun whileAway(check:(String)->Unit) = ActivityScenario.launch(ComponentActivity::class.java).use { scenario->
        Thread.sleep(500)
        check("open")
        scenario.moveToState(Lifecycle.State.CREATED)
        // The app as a whole counts as left a moment after its last screen.
        repeat(6) { Thread.sleep(500);check("away") }
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(500)
        check("back")
    }

    @Test fun someoneInACallStaysSignedInWhileAnotherAppIsOpen() {
        val auth=AuthRepository(SupabaseProvider(manager))
        runBlocking { check(auth.ensureFreshSession()) }
        whileAway { at->
            check(auth.currentUserId()==me) { "Signed out while $at" }
            check(auth.isStillSignedInAs(me))
            check(!auth.isStillSignedInAs("22222222-2222-4222-8222-222222222222"))
        }
        // Waiting for the sign-in must not wait for the app to be opened.
        runBlocking { check(auth.ensureFreshSession()) }
    }

    /** The habit itself. If this fails, the library has changed and `enableLifecycleCallbacks = false` may not be needed. */
    @Test fun theLibraryForgetsByItself() {
        val client=createSupabaseClient(BackendConfig.supabaseUrl,BackendConfig.supabasePublishableKey) { install(Auth) { sessionManager=manager } }
        runBlocking { client.auth.awaitInitialization() }
        var forgot=false
        whileAway { at-> if(at=="away" && client.auth.currentUserOrNull()==null) forgot=true }
        check(forgot)
    }
}
