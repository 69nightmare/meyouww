package com.meyouww.feature.cycle

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.model.CycleContent

/** What there is to read, once from the app's own file. */
internal object CycleShelf {
    @Volatile private var read: CycleContent? = null

    fun of(context: Context): CycleContent = read ?: synchronized(this) {
        read ?: context.applicationContext.assets.open("cycle/content.json").bufferedReader().use { CycleContent.read(it.readText()) }.also { read = it }
    }
}

@Composable
internal fun rememberContent(): CycleContent {
    val context = LocalContext.current
    return remember { CycleShelf.of(context) }
}

internal fun toneOf(name: String): SkyTone = SkyTone.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SkyTone.Pink

/** One of Whity's pictures by its name in the content file. */
internal fun artOf(name: String): Int = when (name) {
    "whity_burrito" -> com.meyouww.core.designsystem.R.drawable.whity_burrito
    "whity_peek" -> com.meyouww.core.designsystem.R.drawable.whity_peek
    "whity_confused" -> com.meyouww.core.designsystem.R.drawable.whity_confused
    "whity_treat_cookie" -> com.meyouww.core.designsystem.R.drawable.whity_treat_cookie
    "whity_treat_laddoo" -> com.meyouww.core.designsystem.R.drawable.whity_treat_laddoo
    "whity_treat_momo" -> com.meyouww.core.designsystem.R.drawable.whity_treat_momo
    "whity_sleepy" -> com.meyouww.core.designsystem.R.drawable.whity_sleepy
    "whity_cheeks" -> com.meyouww.core.designsystem.R.drawable.whity_cheeks
    "whity_teddy" -> com.meyouww.core.designsystem.R.drawable.whity_teddy
    "whity_tired" -> com.meyouww.core.designsystem.R.drawable.whity_tired
    "whity_love" -> com.meyouww.core.designsystem.R.drawable.whity_love
    "whity_hoodie" -> com.meyouww.core.designsystem.R.drawable.whity_hoodie
    "whity_frog" -> com.meyouww.core.designsystem.R.drawable.whity_frog
    "whity_cool" -> com.meyouww.core.designsystem.R.drawable.whity_cool
    "whity_react_dizzy_still" -> com.meyouww.core.designsystem.R.drawable.whity_react_dizzy_still
    "whity_flowers" -> com.meyouww.core.designsystem.R.drawable.whity_flowers
    "whity_wink" -> com.meyouww.core.designsystem.R.drawable.whity_wink
    "whity_love_you" -> com.meyouww.core.designsystem.R.drawable.whity_love_you
    "whity_not_today" -> com.meyouww.core.designsystem.R.drawable.whity_not_today
    else -> com.meyouww.core.designsystem.R.drawable.whity_hi
}

@Composable
internal fun WhityArt(name: String, modifier: Modifier) = Image(painterResource(artOf(name)), contentDescription = null, modifier = modifier)

/** A page of its own over the tab, with a way back. [colours]: its sky, from top to bottom. */
@Composable
internal fun CyclePage(title: String, onBack: () -> Unit, colours: List<Color>? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val sky = LocalSky.current?.colors
        val above = colours ?: sky?.let { listOf(Color(it.top), Color(it.middle), Color(it.bottom)) } ?: listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
        // On its own colours the words are dark; on the sky they follow the hour.
        val ink = if (colours != null) CycleColors.ink else if (sky != null) SkyInk.onSky else MaterialTheme.colorScheme.onBackground
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(above))) {
            Column(
                Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 620.dp).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    SkyIconButton(SkyIcons.Back, contentDescription = stringResource(R.string.cycle_back), onClick = onBack, size = SkyIconSize.Small)
                    Text(title, style = CycleType.big, color = ink, modifier = Modifier.weight(1f).semantics { heading() })
                    trailing?.invoke()
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
            }
        }
    }
}

/** A pastel card; at night a dark one with light words. */
@Composable
internal fun ToneCard(tone: SkyTone, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CrayonCard(modifier = modifier.fillMaxWidth(), fill = tone.fill(), contentColor = CycleColors.onTone, level = CardLevel.Flat, content = content)

/** A bar that says how likely something is. */
@Composable
internal fun Meter(picture: String, name: String, value: Double, color: Color) {
    val percent = (value * 100).toInt()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name, $percent %" }) {
        Text("$picture $name", style = CycleType.label, modifier = Modifier.weight(1.1f), maxLines = 1)
        Box(Modifier.weight(1.6f).height(12.dp).background(MeyouwwTheme.crayon.line.copy(alpha = 0.55f), CircleShape)) {
            Box(Modifier.fillMaxWidth(value.toFloat().coerceIn(0.03f, 1f)).height(12.dp).background(color, CircleShape))
        }
        Text("$percent%", style = CycleType.label, modifier = Modifier.widthIn(min = 40.dp))
    }
}

/** A soft hill over some days. [mark]: the day to point at. */
@Composable
internal fun Curve(values: List<Double>, color: Color, modifier: Modifier, top: Double = values.maxOrNull() ?: 1.0, floor: Double = 0.0, mark: Int? = null) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val pad = 4.dp.toPx()
        val high = (top - floor).takeIf { it > 0 } ?: 1.0
        fun at(i: Int) = Offset(size.width * i / (values.size - 1), pad + (size.height - 2 * pad) * (1f - ((values[i] - floor) / high).toFloat().coerceIn(0f, 1f)))
        val line = Path().apply {
            moveTo(at(0).x, at(0).y)
            for (i in 1 until values.size) {
                val a = at(i - 1)
                val b = at(i)
                val mid = (a.x + b.x) / 2
                cubicTo(mid, a.y, mid, b.y, b.x, b.y)
            }
        }
        val hill = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(hill, Brush.verticalGradient(listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.10f))))
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (mark != null && mark in values.indices) {
            drawCircle(Color.White, 7.dp.toPx(), at(mark))
            drawCircle(color, 5.dp.toPx(), at(mark))
        }
    }
}

/** The colours a feeling's bar and hill are drawn in, by turns. */
internal val feltColours = listOf(Color(0xFFE5547D), Color(0xFFF0A05A), Color(0xFFA58BE8), Color(0xFF4FA3E0), Color(0xFF3DA27E))
