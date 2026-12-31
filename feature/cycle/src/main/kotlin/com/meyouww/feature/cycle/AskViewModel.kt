package com.meyouww.feature.cycle

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.AppError
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.model.CycleAsk
import com.meyouww.core.model.Said
import com.meyouww.core.model.WhityAnswer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** [agreed]: she said yes to asking on this phone. [talk] is only here, and gone when the page closes. [next]: null for the first ideas. */
data class AskState(
    val agreed: Boolean = false,
    val dates: Boolean = true,
    val felt: Boolean = false,
    val name: String = "",
    val talk: List<Said> = emptyList(),
    val next: List<String>? = null,
    val busy: Boolean = false,
)

/** Why there is no answer. She says it herself, with the sticker that goes with it. */
internal enum class NoAnswer(val words: Int, val mood: String) {
    Limited(R.string.ask_limited, "sleepy"),
    Busy(R.string.ask_busy, "puzzled"),
    Off(R.string.ask_off, "sleepy"),
    Lost(R.string.ask_lost, "puzzled"),
}

internal fun noAnswer(outcome: Outcome<WhityAnswer>): NoAnswer? = when (outcome) {
    is Outcome.Failure -> if (outcome.error == AppError.Network) NoAnswer.Lost else NoAnswer.Busy
    is Outcome.Success -> when (outcome.value.status) {
        "ok" -> null
        "limited" -> NoAnswer.Limited
        "off" -> NoAnswer.Off
        else -> NoAnswer.Busy
    }
}

/** The talk after [question] was answered, or wasn't. [words]: what she says instead. */
internal fun AskState.answered(question: String, outcome: Outcome<WhityAnswer>, words: (NoAnswer) -> String): AskState {
    val why = noAnswer(outcome)
    val got = (outcome as? Outcome.Success)?.value
    // What went wrong, and what only the card answered, is not told again.
    val aside = why != null || got?.text == null
    val before = if (aside) talk.dropLast(1) + talk.takeLast(1).map { it.copy(aside = true) } else talk
    val said = if (why == null) Said(false, got?.text, got?.mood.orEmpty(), got?.warning, aside) else Said(false, words(why), why.mood, got?.warning, aside = true)
    return copy(talk = before + said, busy = false, next = when (why) { null -> got?.next.orEmpty().take(3); NoAnswer.Limited, NoAnswer.Off -> emptyList(); else -> listOf(question) })
}

@HiltViewModel
class AskViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cycles: CycleRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    // Signing out clears these with her other choices on this phone (CycleRepository.forgetOnPhone).
    private val prefs = context.getSharedPreferences(CycleRepository.PREFS, Context.MODE_PRIVATE)
    private val local = MutableStateFlow(AskState(prefs.getBoolean("ask_ok", false), prefs.getBoolean("ask_dates", true), prefs.getBoolean("ask_felt", false)))
    private var asking: Job? = null
    val state: StateFlow<AskState> = combine(local, profiles.profile) { l, p -> l.copy(name = p?.displayName.orEmpty().trim().substringBefore(' ')) }.stateIn(viewModelScope, SharingStarted.Eagerly, local.value)

    fun agree() = keep("ask_ok", true) { it.copy(agreed = true) }
    fun dates(on: Boolean) = keep("ask_dates", on) { it.copy(dates = on) }
    fun felt(on: Boolean) = keep("ask_felt", on) { it.copy(felt = on) }

    fun leave() {
        close()
        prefs.edit().remove("ask_ok").remove("ask_dates").remove("ask_felt").apply()
        local.value = AskState()
    }

    fun send(question: String, facts: List<String>) {
        val words = question.trim().take(CycleAsk.LONGEST)
        val now = local.value
        if (words.isEmpty() || now.busy || !now.agreed) return
        local.value = now.copy(talk = now.talk + Said(true, words), busy = true)
        asking = viewModelScope.launch {
            val outcome = cycles.ask(words, CycleAsk.turns(now.talk), facts)
            local.update { it.answered(words, outcome) { why -> context.getString(why.words) } }
        }
    }

    /** The page is gone, and the talk with it. */
    fun close() {
        asking?.cancel()
        local.update { it.copy(talk = emptyList(), next = null, busy = false) }
    }

    private fun keep(key: String, on: Boolean, change: (AskState) -> AskState) {
        prefs.edit().putBoolean(key, on).apply()
        local.update(change)
    }
}
