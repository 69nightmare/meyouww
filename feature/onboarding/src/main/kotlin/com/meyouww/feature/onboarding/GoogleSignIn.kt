package com.meyouww.feature.onboarding

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.meyouww.core.model.SignInNonce

/** What happened when the person tapped "Continue with Google". */
sealed interface GoogleSignInResult {
    /** [email] is the Google account picked, used to ask that same account for age and gender. */
    data class Token(val idToken: String, val rawNonce: String, val email: String? = null) : GoogleSignInResult

    /** Android can also report cancellation when the provider cannot authorize this app. */
    data object Cancelled : GoogleSignInResult

    /** No Google account on this phone (or Google Play services missing). */
    data object NoAccount : GoogleSignInResult

    data object Failed : GoogleSignInResult
}

/**
 * Shows Google's own account picker through Credential Manager and returns an
 * ID token for meyouww's web OAuth client. Must be called with an Activity
 * context. meyouww never sees the Google password.
 */
object GoogleSignIn {
    suspend fun requestIdToken(activityContext: Context, webClientId: String, alternate: Boolean): GoogleSignInResult {
        val nonce = SignInNonce.create()
        return try {
            // Only switch to the bottom sheet on a separate, explicit user tap.
            val option = if (alternate) {
                GetGoogleIdOption.Builder()
                    .setServerClientId(webClientId)
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .setNonce(nonce.hashed)
                    .build()
            } else {
                GetSignInWithGoogleOption.Builder(webClientId).setNonce(nonce.hashed).build()
            }
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInResult.Token(google.idToken, nonce.raw, google.id)
            } else {
                GoogleSignInResult.Failed
            }
        } catch (e: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            GoogleSignInResult.NoAccount
        } catch (e: GetCredentialException) {
            GoogleSignInResult.Failed
        } catch (e: GoogleIdTokenParsingException) {
            GoogleSignInResult.Failed
        }
    }
}
