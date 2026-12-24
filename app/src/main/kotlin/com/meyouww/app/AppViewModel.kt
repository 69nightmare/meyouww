package com.meyouww.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.auth.AccountSession
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.auth.SessionState
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.prefs.AppPreferences
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.model.OnboardingStep
import com.meyouww.core.model.Profile
import com.meyouww.core.notifications.push.CatchUp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which part of the app to show. */
enum class AppPhase { Loading, SignedOut, NeedsAgeGate, NeedsProfile, NeedsPermissions, Ready }

/** Pure mapping, unit-tested. A profile that can't be loaded (offline) still lets a signed-in person in. */
internal fun phaseFor(profile: Profile?, loadFailed: Boolean): AppPhase {
    if (loadFailed && profile == null) return AppPhase.Ready
    return when (OnboardingStep.from(signedIn = true, profile = profile)) {
        OnboardingStep.AGE_GATE -> AppPhase.NeedsAgeGate
        OnboardingStep.PROFILE -> AppPhase.NeedsProfile
        else -> AppPhase.Ready
    }
}

@HiltViewModel
class AppViewModel @Inject constructor(
    private val auth: AuthRepository,
    @param:dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    private val profiles: ProfileRepository,
    private val account: AccountSession,
    private val catchUp: CatchUp,
    private val prefs: AppPreferences,
    whity: WhityTogether,
) : ViewModel() {

    private val network = context.getSystemService(android.net.ConnectivityManager::class.java)
    private val recheckTick = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val phase: StateFlow<AppPhase> = combine(auth.sessionState.distinctUntilChanged(), recheckTick) { session, _ -> session }
        .transformLatest { session ->
            when (session) {
                SessionState.Loading -> emit(AppPhase.Loading)
                SessionState.SignedOut, SessionState.NotConfigured -> {
                    account.clearOffline()
                    emit(AppPhase.SignedOut)
                }
                is SessionState.SignedIn -> {
                    account.restoreOffline(session.userId)
                    if (profiles.profile.value?.isComplete == true && prefs.permissionsAsked.first()) emit(AppPhase.Ready)
                    emit(resolveSignedIn())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPhase.Loading)

    init {
        viewModelScope.launch { phase.map { it == AppPhase.Ready }.distinctUntilChanged().collectLatest { if (it) whity.keep() } }
    }

    private suspend fun resolveSignedIn(): AppPhase {
        if (network?.getNetworkCapabilities(network.activeNetwork)
                ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true) {
            catchUp.start()
            return withPermissions(phaseFor(profiles.profile.value, loadFailed = true))
        }
        auth.awaitInitialization()
        // Signed out from another device since? Then sign out here.
        if (!account.stillThisPhone()) {
            account.signOutReplaced()
            return AppPhase.SignedOut
        }
        // Records any age-gate answers given before sign-in and registers this phone,
        // before the profile is read, so the age gate is never asked twice.
        account.afterSignIn()
        // Shows anything a lost push missed and keeps checking in the background.
        catchUp.start()
        val phase = when (val outcome = profiles.refresh()) {
            is Outcome.Success -> phaseFor(outcome.value, loadFailed = false)
            is Outcome.Failure -> phaseFor(profiles.profile.value, loadFailed = true)
        }
        return withPermissions(phase)
    }

    private suspend fun withPermissions(phase: AppPhase): AppPhase {
        // Once per phone, right before the app opens: everything Android needs, in one go.
        return if (phase == AppPhase.Ready && !prefs.permissionsAsked.first()) AppPhase.NeedsPermissions else phase
    }

    /** The first-launch permission step is done (or put off): never shown again on this phone. */
    fun permissionsDone() {
        viewModelScope.launch {
            prefs.setPermissionsAsked()
            recheck()
        }
    }

    /** Coming back to the app: still this account's phone? */
    fun checkThisPhone() {
        if (phase.value != AppPhase.Ready) return
        viewModelScope.launch {
            // A phone that slept for hours comes back with an old sign-in: renew it once, before every screen asks.
            auth.ensureFreshSession()
            if (!account.stillThisPhone()) account.signOutReplaced()
        }
    }

    /** Called after the age gate or profile setup completes. */
    fun recheck() {
        recheckTick.value++
    }
}
