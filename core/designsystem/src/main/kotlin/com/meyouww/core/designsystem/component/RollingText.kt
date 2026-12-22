package com.meyouww.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.meyouww.core.designsystem.theme.LocalReducedMotion

private const val LETTER_MS = 250
private const val STAGGER_MS = 25
private const val LONGEST_MS = 320

/** When each letter starts, so a long label takes no longer than a short one. */
internal fun rollStagger(letters: Int): Float = minOf(STAGGER_MS.toFloat(), LONGEST_MS / letters.coerceAtLeast(1).toFloat())

/** How far letter [index] has rolled, 0..1, [ms] after the press. */
internal fun rollOf(index: Int, letters: Int, ms: Float): Float = ((ms - index * rollStagger(letters)) / LETTER_MS).coerceIn(0f, 1f)

/**
 * A button's label. On a press its letters roll up one after another and the same word comes in from
 * below (as on the web, roll.mjs). It is one text all the time, so its spacing, joined scripts and
 * what a screen reader says stay as they are; reduced motion turns the roll off.
 */
@Composable
fun RollingText(
    text: String,
    interaction: InteractionSource,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 2,
) {
    val reduced = LocalReducedMotion.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val clock = remember { Animatable(0f) }
    val total = LETTER_MS + text.length * rollStagger(text.length)
    LaunchedEffect(interaction, reduced, text) {
        if (reduced) return@LaunchedEffect
        interaction.interactions.collect { event ->
            if (event is PressInteraction.Press) {
                clock.snapTo(0f)
                clock.animateTo(total, tween(total.toInt(), easing = LinearEasing))
                clock.snapTo(0f)
            }
        }
    }
    Text(
        text, style = style, color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            val now = clock.value
            val l = layout
            if (now <= 0f || l == null || l.layoutInput.text.text != text) {
                drawContent()
                return@drawWithContent
            }
            for (line in 0 until l.lineCount) {
                val top = l.getLineTop(line)
                val height = l.getLineBottom(line) - top
                var i = l.getLineStart(line)
                val end = l.getLineEnd(line, visibleEnd = true)
                while (i < end) {
                    // Letters that are drawn together (accents, joined scripts, emoji) roll together.
                    var next = i + 1
                    var box: Rect = l.getBoundingBox(i)
                    while (next < end && (box.width <= 0f || Character.isLowSurrogate(text[next]) || Character.getType(text[next]) == Character.NON_SPACING_MARK.toInt() || l.getBoundingBox(next).width <= 0f)) {
                        val b = l.getBoundingBox(next)
                        box = Rect(minOf(box.left, b.left), top, maxOf(box.right, b.right), top + height)
                        next++
                    }
                    val p = FastOutSlowInEasing.transform(rollOf(i, text.length, now))
                    clipRect(box.left, top, box.right, top + height) {
                        translate(top = -p * height) { this@drawWithContent.drawContent() }
                        translate(top = (1f - p) * height) { this@drawWithContent.drawContent() }
                    }
                    i = next
                }
            }
        },
    )
}
