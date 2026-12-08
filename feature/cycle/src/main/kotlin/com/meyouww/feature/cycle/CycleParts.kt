package com.meyouww.feature.cycle

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.SkyButton
import com.meyouww.core.designsystem.component.SkyButtonTone
import com.meyouww.core.designsystem.theme.MeyouwwTheme

/** The two icons the cycle boards add to the Living Sky set, drawn the same way (2 dp round lines, 24 dp grid). */
internal object CycleIcons {
    /** A drop: periods. */
    val Drop by lazy { line("Drop", "M12 3.5c3 4 5.5 7 5.5 10a5.5 5.5 0 0 1-11 0c0-3 2.5-6 5.5-10z") }

    /** Two sliders: the cycle's settings. */
    val Sliders by lazy {
        line("Sliders", "M4 7h10M18 7h2M4 17h4M12 17h8M14 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M8 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0")
    }

    private fun line(name: String, path: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}

internal enum class CycleButtonKind { Accent, Pink, Quiet, Danger }

/**
 * A button as the boards draw it: in Living Sky the squishy 3D button (54 dp, small 46 dp, on a
 * 6 dp base); in the other looks the look's own button.
 */
@Composable
internal fun CycleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: CycleButtonKind = CycleButtonKind.Accent,
    icon: ImageVector? = null,
    small: Boolean = false,
    block: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    if (MeyouwwTheme.crayon.living) {
        SkyButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            tone = when (kind) {
                CycleButtonKind.Accent -> SkyButtonTone.Accent
                CycleButtonKind.Pink -> SkyButtonTone.Pink
                CycleButtonKind.Quiet -> SkyButtonTone.Quiet
                CycleButtonKind.Danger -> SkyButtonTone.Danger
            },
            small = small,
            block = block,
            icon = icon,
            enabled = enabled,
            loading = loading,
        )
    } else {
        CrayonButton(
            text = text,
            onClick = onClick,
            modifier = if (block) modifier.fillMaxWidth() else modifier,
            kind = when (kind) {
                CycleButtonKind.Accent -> ButtonKind.Primary
                CycleButtonKind.Pink -> ButtonKind.Secondary
                CycleButtonKind.Quiet -> ButtonKind.Quiet
                CycleButtonKind.Danger -> ButtonKind.Danger
            },
            icon = icon,
            enabled = enabled,
            loading = loading,
        )
    }
}
