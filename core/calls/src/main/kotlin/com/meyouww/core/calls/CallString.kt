package com.meyouww.core.calls

import androidx.compose.ui.geometry.Offset
import kotlin.math.*

/** Where a call stands, as its string shows it. */
internal enum class Phase { Incoming,Ringing,Connecting,Live,Weak,Lost,Over }

internal val CallUi.phase get()=when {
    finished->Phase.Over
    incoming->Phase.Incoming
    since==0L->if(status=="Connecting…")Phase.Connecting else Phase.Ringing
    status=="Reconnecting…"->Phase.Lost
    poor->Phase.Weak
    else->Phase.Live
}

/**
 * The string between two paper cups: it swings while a call rings, is tugged while it connects, pulls tight once
 * connected and sags when the signal is weak. The web draws the same one (web/callstring.mjs, the same numbers).
 */
internal object CallString {
    private const val STEPS=30
    /** How far the string hangs, as a part of its length. */
    fun sag(phase:Phase,t:Float)=when(phase) {
        Phase.Live->.03f
        Phase.Weak->.17f+.02f*sin(t*1.3f)
        Phase.Lost->.3f+.03f*sin(t*1.1f)
        Phase.Over->.34f
        Phase.Connecting->.13f+.07f*sin(t*3.2f)
        else->.2f+.035f*sin(t*1.6f)
    }
    /** How strongly it trembles, in dp: in bursts while it rings, with the voices once connected. */
    fun tremble(phase:Phase,t:Float,voice:Float):Float=when(phase) {
        Phase.Live,Phase.Weak->min(1f,voice*2.4f)*15f
        Phase.Incoming,Phase.Ringing->{
            val at=t%2.6f
            if(at<1.1f) 7f*sin(at/1.1f*PI.toFloat()) else 0f
        }
        else->0f
    }
    /** The string from [a] to [b]. [dp] is one dp in pixels; the waves run from [a], who speaks, to [b]. */
    fun points(a:Offset,b:Offset,phase:Phase,t:Float,sag:Float,voice:Float,dp:Float,still:Boolean=false):List<Offset> {
        val d=b-a
        val l=max(1f,d.getDistance())
        val normal=Offset(-d.y/l,d.x/l)
        val amp=if(still)0f else tremble(phase,t,voice)*dp
        return List(STEPS+1) { i->
            val u=i/STEPS.toFloat()
            val w=amp*sin(PI.toFloat()*u)*sin(2*PI.toFloat()*(l/(90*dp)*u-t*2.4f))
            a+d*u+normal*w+Offset(0f,sag*l*4*u*(1-u))
        }
    }
}
