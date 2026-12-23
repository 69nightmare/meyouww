package com.meyouww.feature.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.component.RollingText
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwFonts

// White text passes 4.5:1 on every part of it.
private val Gradient = listOf(Color(0xFFD6336C), Color(0xFF9B3FD1), Color(0xFF4A5FE0))
private val Edge = Color(0xFF57268F)

/** "Continue with Google": a pink-to-blue pill with Google's mark on a white coin, the same as on the web. */
@Composable
internal fun GoogleButton(onClick: () -> Unit, enabled: Boolean, loading: Boolean, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val push by animateDpAsState(
        if (pressed && !reduced) 4.dp else 0.dp,
        if (reduced) snap() else spring(dampingRatio = 0.55f, stiffness = 1200f),
        label = "google",
    )
    val haptics = LocalHapticFeedback.current
    val busy = stringResource(R.string.signin_google_busy)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(bottom = 6.dp)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                translationY = push.toPx()
                alpha = if (enabled || loading) 1f else 0.5f
            }
            .drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(Edge, Offset(0f, 5.dp.toPx() - push.toPx()), cornerRadius = round)
                drawRoundRect(Brush.linearGradient(Gradient, Offset.Zero, Offset(size.width, size.height)), cornerRadius = round)
                // Light from above.
                drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 0.5f to Color.Transparent), cornerRadius = round)
            }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled && !loading, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .semantics { if (loading) stateDescription = busy },
    ) {
        Box(Modifier.align(Alignment.CenterStart).padding(6.dp).size(44.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(color = Gradient[1], strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            } else {
                Image(painterResource(R.drawable.google_g), contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
        RollingText(
            text = stringResource(R.string.signin_google),
            interaction = interaction,
            style = TextStyle(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 22.sp),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 56.dp, vertical = 8.dp),
        )
    }
}

@Preview
@Composable
private fun GoogleButtonPreview() {
    GoogleButton(onClick = {}, enabled = true, loading = false)
}
