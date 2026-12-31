package com.meyouww.core.designsystem.component

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as PictureCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.meyouww.core.designsystem.R
import com.meyouww.core.designsystem.pet.WhityBubble
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File
import kotlin.math.sin

/** How big he is on a card, next to his real size on his own page. */
internal const val STANDING = 0.86f
internal const val HINT_MS = 3_800L

/** What he says, over his head at [tip] (dp from the page's corner). */
@Composable
internal fun SnowmanSays(words: Int, tip: Offset) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // Kept on the screen next to an edge of it.
    val left = (tip.x - 125f).coerceIn(0f, maxOf(0f, maxWidth.value - 250f))
    Box(Modifier.offset(left.dp, (tip.y - 126f).coerceAtLeast(0f).dp).size(250.dp, 126.dp), contentAlignment = Alignment.BottomCenter) { WhityBubble(stringResource(words)) }
}

/** He in his field of snow. Also the picture that is shared. */
internal fun DrawScope.snowScene(man: Snowman, time: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8FC3F5), Color(0xFFCFE6FF), Color(0xFFFFEFF4))))
    fun hill(y: Float, rise: Float, colour: Color, shade: Color) = drawPath(
        Path().apply {
            moveTo(0f, h * y)
            cubicTo(w * 0.3f, h * (y - rise), w * 0.6f, h * (y + rise), w, h * (y - rise * 0.4f))
            lineTo(w, h)
            lineTo(0f, h)
            close()
        },
        Brush.verticalGradient(listOf(colour, shade), startY = h * (y - rise), endY = h),
    )
    hill(0.66f, 0.07f, Color(0xFFE3EFFF), Color(0xFFC9DDF8))
    hill(0.78f, -0.05f, Color.White, Color(0xFFD6E5FA))
    // As big as fits, however much snow is in him.
    val unit = h * 0.74f / maxOf(man.tall, 70f)
    val flake = h / 232f
    if (man.balls.isNotEmpty()) snowman(man, Offset(w / 2, h * 0.90f), unit, time, waving = man.done && sin(time * 0.7f) > 0.2f)
    for (i in 0 until 34) {
        val near = i % 3
        val y = ((time * (0.05f + near * 0.03f) + i * 0.6180340f) % 1f) * 1.1f - 0.05f
        val x = ((i * 0.7548777f) % 1f) + sin(time * 0.8f + i) * 0.012f
        drawCircle(Color.White, (1.2f + near * 0.9f) * flake, Offset(x * w, y * h), alpha = 0.95f)
    }
}

/** His own page: look at him, dress him, show him to somebody, or let him melt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnowmanSheet(place: String, man: Snowman, onDismiss: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (crayon.living) crayon.card else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp))) },
    ) {
        SnowmanPage(place, man, onDismiss)
    }
}

@Composable
internal fun SnowmanPage(place: String, man: Snowman, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val crayon = MeyouwwTheme.crayon
    val scope = rememberCoroutineScope()
    val still = LocalReducedMotion.current
    var time by remember { mutableFloatStateOf(0f) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.snowman_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Canvas(Modifier.fillMaxWidth().height(290.dp).clip(RoundedCornerShape(28.dp))) { snowScene(man, time) }
            if (!man.done) {
                Text(stringResource(R.string.snowman_how), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnowHat.entries.forEach { hat ->
                        val name = stringResource(hat.label)
                        val on = man.hat == hat
                        Canvas(
                            Modifier.size(66.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFCFE6FF))
                                .border(3.dp, if (on) crayon.red else Color.Transparent, RoundedCornerShape(20.dp))
                                .selectable(on, role = Role.RadioButton) { SnowmanStore.dress(context, place) { it.copy(hat = hat) } }
                                .semantics { contentDescription = name },
                        ) { headOf(man.copy(hat = hat)) }
                    }
                }
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.snowman_scarf), style = MaterialTheme.typography.titleSmall)
                    SnowScarf.entries.forEach { scarf ->
                        val name = stringResource(scarf.label)
                        val on = man.scarf == scarf
                        Box(
                            Modifier.size(44.dp).selectable(on, role = Role.RadioButton) { SnowmanStore.dress(context, place) { it.copy(scarf = scarf) } }
                                .semantics { contentDescription = name }.border(3.dp, if (on) crayon.red else Color.Transparent, CircleShape).padding(6.dp)
                                .background(Color(scarf.cloth), CircleShape),
                        )
                    }
                }
                SkyButton(stringResource(R.string.snowman_share), { scope.launch { share(context, man) } }, modifier = Modifier.fillMaxWidth())
            }
            SkyButton(
                stringResource(R.string.snowman_melt),
                {
                    SnowmanStore.remove(context, place)
                    onDismiss()
                },
                tone = SkyButtonTone.Quiet, modifier = Modifier.fillMaxWidth(),
            )
        }
}

/** Only his head, for choosing a hat. */
private fun DrawScope.headOf(man: Snowman) {
    val unit = size.width / 2f / 40f
    snowman(man.copy(balls = listOf(BALL_MAX, BALL_MAX, BALL_MAX)), Offset(size.width / 2, size.height * 0.98f + 82f * unit), unit)
}

private val SnowHat.label get() = when (this) {
    SnowHat.None -> R.string.snowman_hat_none
    SnowHat.TopHat -> R.string.snowman_hat_top
    SnowHat.Beanie -> R.string.snowman_hat_beanie
    SnowHat.Santa -> R.string.snowman_hat_santa
    SnowHat.Whity -> R.string.snowman_hat_whity
}

private val SnowScarf.label get() = when (this) {
    SnowScarf.Pink -> R.string.snowman_scarf_pink
    SnowScarf.Blue -> R.string.snowman_scarf_blue
    SnowScarf.Green -> R.string.snowman_scarf_green
    SnowScarf.Yellow -> R.string.snowman_scarf_yellow
}

/** A picture of him, 1080 by 1200. */
internal fun picture(man: Snowman): Bitmap {
    val image = ImageBitmap(1080, 1200)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, PictureCanvas(image), Size(1080f, 1200f)) { snowScene(man, 1.2f) }
    return image.asAndroidBitmap()
}

/** To any app that takes pictures. Meyouww is one: it asks which chat. */
private suspend fun share(context: Context, man: Snowman) {
    val uri = withContext(Dispatchers.IO) {
        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "snowman.png")
        file.outputStream().use { picture(man).compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.snowman_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
