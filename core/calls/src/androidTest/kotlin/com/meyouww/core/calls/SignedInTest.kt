package com.meyouww.core.calls

import androidx.activity.ComponentActivity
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
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.*
import org.junit.runner.RunWith

/**
 * A call checks that its person is still signed in. Once a sign-in has been renewed (about hourly), the sign-in
 * library's own habit is to forget it while no screen is showing, which ended the call of anyone who opened another app.
 */
@RunWith(AndroidJUnit4::class)
class SignedInTest {
    private val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    private val me="11111111-1111-4111-8111-111111111111"
    private val manager=EncryptedSessionManager(ctx,AeadProvider(ctx))

    // Nothing is sent anywhere with it: it is only read back.
    private fun session(token:String)=UserSession(accessToken=token,refreshToken=token,expiresIn=86400,tokenType="bearer",user=UserInfo(aud="authenticated",id=me))
    @Before fun signIn() = runBlocking { manager.saveSession(session("first")) }
    @After fun signOut() = runBlocking { manager.deleteSession() }

    private fun whileAway(check:(String)->Unit) = ActivityScenario.launch(ComponentActivity::class.java).use {
        Thread.sleep(500)
        check("open")
        Leaving.home()
        repeat(6) { Thread.sleep(500);check("away") }
        Leaving.back()
        Thread.sleep(500)
        check("back")
    }

    @Test fun someoneInACallStaysSignedInWhileAnotherAppIsOpen() {
        val provider=SupabaseProvider(manager);val auth=AuthRepository(provider)
        runBlocking { check(auth.ensureFreshSession());provider.client().auth.importSession(session("renewed")) }
        whileAway { at->
            check(auth.currentUserId()==me) { "Signed out while $at" }
            check(auth.isStillSignedInAs(me))
            check(!auth.isStillSignedInAs("22222222-2222-4222-8222-222222222222"))
            // A push that arrives now asks this first: it must not wait for the app to be opened.
            check(runBlocking { withTimeoutOrNull(1000) { auth.ensureFreshSession() } }==true) { "No answer while $at" }
        }
    }

    /** The habit itself. If this fails, the library has changed and `enableLifecycleCallbacks = false` may not be needed. */
    @Test fun theLibraryForgetsByItself() {
        val client=createSupabaseClient(BackendConfig.supabaseUrl,BackendConfig.supabasePublishableKey) { install(Auth) { sessionManager=manager } }
        runBlocking { client.auth.awaitInitialization();client.auth.importSession(session("renewed")) }
        var forgot=false;var waits=false
        whileAway { at->
            if(at!="away" || client.auth.currentUserOrNull()!=null) return@whileAway
            forgot=true
            if(!waits) waits=runBlocking { withTimeoutOrNull(1000) { client.auth.awaitInitialization();true } }==null
        }
        check(forgot && waits) { "forgot $forgot, waits $waits" }
    }
}
