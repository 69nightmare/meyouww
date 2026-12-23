package com.meyouww.core.calls

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The same rules as the web's string (scripts/test_web.mjs). */
class CallStringTest {
    private val a=Offset(0f,0f)
    private val b=Offset(300f,0f)

    @Test fun `the string ends at both cups whatever happens`() {
        for(phase in Phase.entries) for(t in listOf(0f,.4f,1.7f,9f)) {
            val p=CallString.points(a,b,phase,t,CallString.sag(phase,t),.4f,1f)
            assertThat((p.first()-a).getDistance()).isLessThan(.01f)
            assertThat((p.last()-b).getDistance()).isLessThan(.01f)
        }
    }

    @Test fun `it is tight once connected and sags with the signal`() {
        val live=CallString.sag(Phase.Live,1f)
        assertThat(live).isLessThan(CallString.sag(Phase.Ringing,1f))
        assertThat(live).isLessThan(CallString.sag(Phase.Weak,1f))
        assertThat(CallString.sag(Phase.Weak,1f)).isLessThan(CallString.sag(Phase.Lost,1f))
    }

    @Test fun `voices move it, and nothing does without motion`() {
        assertThat(CallString.tremble(Phase.Live,1f,0f)).isEqualTo(0f)
        assertThat(CallString.tremble(Phase.Live,1f,.3f)).isGreaterThan(CallString.tremble(Phase.Live,1f,.1f))
        assertThat(CallString.tremble(Phase.Ringing,.5f,0f)).isGreaterThan(5f)
        assertThat(CallString.tremble(Phase.Ringing,2f,0f)).isEqualTo(0f)
        assertThat(CallString.points(a,b,Phase.Live,1f,0f,1f,1f,still=true).all { it.y==0f }).isTrue()
    }

    @Test fun `each stage of a call has its phase`() {
        val call=CallUi(id="1",status="Calling…")
        assertThat(call.phase).isEqualTo(Phase.Ringing)
        assertThat(call.copy(incoming=true).phase).isEqualTo(Phase.Incoming)
        assertThat(call.copy(status="Connecting…").phase).isEqualTo(Phase.Connecting)
        assertThat(call.copy(since=5,status="Connected").phase).isEqualTo(Phase.Live)
        assertThat(call.copy(since=5,status="Connected",poor=true).phase).isEqualTo(Phase.Weak)
        assertThat(call.copy(since=5,status="Reconnecting…",poor=true).phase).isEqualTo(Phase.Lost)
        assertThat(call.copy(finished=true,status="Call ended").phase).isEqualTo(Phase.Over)
    }
}
