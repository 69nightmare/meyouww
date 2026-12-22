package com.meyouww.feature.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.skySurface
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme

/** What the pill shows: recording, or a finished recording that can be heard before it is sent. */
internal enum class PillPhase { Recording, Ready, Playing }

/**
 * Recording in one pill, as on the web (voice.mjs): throw away on the left, a turning square that stops, the voice
 * as moving bars, the time, and send. Once stopped it can be listened to first.
 */
@Composable
internal fun RecordingPill(
    phase: PillPhase,
    levels: List<Float>,
    time: String,
    onDiscard: () -> Unit,
    onMiddle: () -> Unit,
    onSend: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val reduced = LocalReducedMotion.current
    val shown = remember { MutableTransitionState(reduced).apply { targetState = true } }
    AnimatedVisibility(shown, enter = fadeIn(tween(200)) + expandHorizontally(tween(400, easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)), expandFrom = Alignment.End)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp)
                .height(56.dp)
                .skySurface(crayon.card, crayon.hardShadow, crayon.shadow, crayon.sunX, cornerRadius = 28.dp, depth = 4.dp, lift = 8.dp, blur = 14.dp, belly = false)
                .padding(horizontal = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Round(stringResource(R.string.chat_voice_cancel), Color.Transparent, onDiscard) { Icon(SkyIcons.Trash, contentDescription = null, tint = crayon.textSoft, modifier = Modifier.size(22.dp)) }
            val middle = stringResource(
                when (phase) {
                    PillPhase.Recording -> R.string.chat_voice_stop
                    PillPhase.Ready -> R.string.chat_voice_listen
                    PillPhase.Playing -> R.string.chat_voice_pause
                },
            )
            Round(middle, crayon.red.copy(alpha = 0.14f), onMiddle) {
                when (phase) {
                    PillPhase.Recording -> {
                        val turn = if (reduced) 0f else rememberInfiniteTransition(label = "voice").animateFloat(0f, 180f, infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "square").value
                        Box(Modifier.size(16.dp).graphicsLayer { rotationZ = turn }.background(crayon.red, RoundedCornerShape(4.dp)))
                    }
                    PillPhase.Ready -> Icon(SkyIcons.Play, contentDescription = null, tint = crayon.red, modifier = Modifier.size(20.dp))
                    PillPhase.Playing -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Box(Modifier.size(width = 4.dp, height = 15.dp).background(crayon.red, RoundedCornerShape(2.dp))) } }
                }
            }
            LiveVoiceWave(levels = levels, color = crayon.red, modifier = Modifier.weight(1f).height(30.dp))
            Text(time, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp))
            Round(stringResource(R.string.chat_voice_send), crayon.red, onSend) { Icon(SkyIcons.Send, contentDescription = null, tint = crayon.onRed, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun Round(label: String, fill: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(46.dp).clip(CircleShape).background(fill).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    ) { content() }
}
