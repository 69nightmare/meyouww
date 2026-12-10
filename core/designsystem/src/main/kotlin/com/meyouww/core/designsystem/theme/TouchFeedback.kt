package com.meyouww.core.designsystem.theme

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.launch

/** Add one system-controlled tick to standard clicks while preserving the theme's ripple. */
@Composable
internal fun TouchFeedback(content: @Composable () -> Unit) {
    val indication = LocalIndication.current
    val view = LocalView.current
    val feedback = remember(indication, view) {
        if (indication is IndicationNodeFactory) TouchIndication(indication, view) else indication
    }
    CompositionLocalProvider(LocalIndication provides feedback, content = content)
}

private data class TouchIndication(val visual: IndicationNodeFactory, val view: View) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource) = object : DelegatingNode() {
        init { delegate(visual.create(interactionSource)) }

        override fun onAttach() {
            coroutineScope.launch {
                interactionSource.interactions.collect { interaction ->
                    if (interaction is PressInteraction.Release) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
        }
    }
}
