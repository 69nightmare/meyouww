package com.meyouww.feature.onboarding

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GoogleSignInTest {
    @Test fun pickerExitExplainsWhatHappenedAndAllowsExplicitRetry() {
        for (exit in listOf(GoogleSignInResult.Cancelled, GoogleSignInResult.NoAccount, GoogleSignInResult.Failed)) {
            val state = SignInUiState(googleBusy = true).afterPickerFailure(exit)
            assertThat(state.googleMessage).isNotNull()
            assertThat(state.offerOtherPicker).isTrue()
            assertThat(state.anyBusy).isFalse()
            assertThat(state.signedIn).isFalse()
        }
    }

    @Test fun tokenWithoutVerifiedAgeCannotCompleteSignIn() {
        val state = SignInUiState(googleBusy = true).afterPickerFailure(GoogleSignInResult.Token("test", "nonce"))
        assertThat(state.signedIn).isFalse()
        assertThat(state.googleMessage).isEqualTo(R.string.signin_google_needs_birthday)
        assertThat(state.offerOtherPicker).isFalse()
    }
}
