package com.meyouww.feature.cycle

import com.google.common.truth.Truth.assertThat
import com.meyouww.core.data.common.AppError
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.model.CycleAsk
import com.meyouww.core.model.Said
import com.meyouww.core.model.WhityAnswer
import com.meyouww.core.model.WhityWarning
import org.junit.Test

class AskTest {
    private val asked = AskState(agreed = true, talk = listOf(Said(true, "Why?")), busy = true)
    private fun after(outcome: Outcome<WhityAnswer>) = asked.answered("Why?", outcome) { it.name }

    @Test
    fun `her reply joins the talk with its sticker and what comes next`() {
        val state = after(Outcome.Success(WhityAnswer("ok", mood = "love", text = "Because.", next = listOf("a", "b", "c", "d"))))
        assertThat(state.busy).isFalse()
        assertThat(state.talk.last()).isEqualTo(Said(false, "Because.", "love"))
        assertThat(state.next).containsExactly("a", "b", "c").inOrder()
        assertThat(CycleAsk.turns(state.talk)).hasSize(2)
    }

    @Test
    fun `a card alone, and the question that brought it, stay here`() {
        val card = WhityWarning("crisis", "You are not alone", "Talk to someone.")
        val state = after(Outcome.Success(WhityAnswer("ok", card, "comfort")))
        assertThat(state.talk.last()).isEqualTo(Said(false, null, "comfort", card, aside = true))
        assertThat(CycleAsk.turns(state.talk)).isEmpty()
        assertThat(numbersFor("crisis")).containsExactly("112", "14416").inOrder()
        assertThat(numbersFor("bleeding")).containsExactly("112")
    }

    @Test
    fun `no answer is said kindly, keeps the warning, and can be tried again`() {
        val card = WhityWarning("bleeding", "Very heavy bleeding needs a doctor", "Today.")
        val busy = after(Outcome.Success(WhityAnswer("busy", card)))
        assertThat(busy.talk.last()).isEqualTo(Said(false, "Busy", "puzzled", card, aside = true))
        assertThat(busy.next).containsExactly("Why?")
        assertThat(CycleAsk.turns(busy.talk)).isEmpty()
        assertThat(after(Outcome.Failure(AppError.Network)).talk.last().text).isEqualTo("Lost")
        assertThat(after(Outcome.Failure(AppError.Unknown)).talk.last().text).isEqualTo("Busy")
        assertThat(after(Outcome.Success(WhityAnswer("limited"))).next).isEmpty()
        assertThat(after(Outcome.Success(WhityAnswer("off"))).talk.last().text).isEqualTo("Off")
    }
}
