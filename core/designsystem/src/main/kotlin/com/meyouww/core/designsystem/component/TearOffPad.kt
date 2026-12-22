package com.meyouww.core.designsystem.component

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.meyouww.core.designsystem.R
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwFonts
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/*
 * The tear-off calendar, as on the web (web/pad.mjs): a pad of months. Pull the sheet sideways and it
 * rips along the perforation and falls; tap a day and it comes closer, with its note pinned to it.
 */

/** The four papers a note comes in. */
enum class PadPaper(val light: Color, val deep: Color, val label: Int) {
    Yellow(Color(0xFFFFF48F), Color(0xFFFFD83D), R.string.pad_yellow),
    Pink(Color(0xFFFFD3E4), Color(0xFFFF9DC3), R.string.pad_pink),
    Mint(Color(0xFFCFF8DC), Color(0xFF8EE5B0), R.string.pad_mint),
    Sky(Color(0xFFD3EAFF), Color(0xFF9BCDFF), R.string.pad_blue),
}

/** Something pinned to a day. [editable]: its words can be changed here. */
@Immutable
data class PadNote(val id: String, val text: String, val paper: PadPaper, val editable: Boolean = false, val removable: Boolean = editable)

enum class PadMark { None, Expected, Fertile }

/** What one day shows. [words] is said (and shown) for the day itself: "Fertile window". */
@Immutable
data class PadDay(
    val notes: List<PadNote> = emptyList(),
    val mark: PadMark = PadMark.None,
    val dots: List<Color> = emptyList(),
    val words: String? = null,
    val canPin: Boolean = false,
)

/** The longest note: an event's title on the server. */
const val PAD_NOTE_MAX = 60

private val Caveat = FontFamily(Font(R.font.caveat_semibold, FontWeight.SemiBold))
private val NoteInk = Color(0xFF3A2E05)
private val Strip = 30.dp
private val TearAt = 36.dp
private val Settle = CubicBezierEasing(0.22f, 0.82f, 0.2f, 1f)

/** Shown once per app start: a small tug, so it is clear that the sheet comes off. */
private var hinted = false

/**
 * @param count said beside the big date on the panel ("3 pinned").
 * @param pinLabel the button on an empty day ("Pin a note", "Log period").
 * @param action the panel's button for the chosen day, or null for none.
 * @param onSave saves a note's words (the last argument is the note it replaces); null when a pin has no words.
 * @param onPin pins at once, without words. Both answer whether it worked.
 */
@Composable
fun TearOffPad(
    month: YearMonth,
    selected: LocalDate,
    day: (LocalDate) -> PadDay,
    onMonth: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
    pinLabel: String,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFE02F42),
    today: LocalDate = LocalDate.now(),
    count: String? = null,
    action: String? = null,
    onSave: (suspend (LocalDate, String, PadPaper, PadNote?) -> Boolean)? = null,
    onPin: suspend (LocalDate) -> Boolean = { false },
    onRemove: suspend (LocalDate, PadNote) -> Boolean = { _, _ -> false },
    onCollapse: (() -> Unit)? = null,
) {
    val crayon = MeyouwwTheme.crayon
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val ink = MaterialTheme.colorScheme.onSurface
    val falling = remember { mutableStateListOf<YearMonth>() }
    val sheets = remember { HashMap<YearMonth, SheetState>() }
    val sheetOf = { m: YearMonth -> sheets.getOrPut(m) { SheetState(m.hashCode()) } }
    var torn by remember { mutableIntStateOf(0) }
    var travelling by remember { mutableStateOf<Job?>(null) }
    var dropped by remember { mutableStateOf<YearMonth?>(null) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var withPen by rememberSaveable { mutableStateOf(false) }
    val now by rememberUpdatedState(month)
    val moveTo by rememberUpdatedState(onMonth)
    val choose by rememberUpdatedState(onSelect)
    // The chosen day always belongs to the month on top.
    fun change(to: YearMonth) {
        moveTo(to)
        choose(if (YearMonth.from(today) == to) today else to.atDay(1))
    }

    fun tornOff(m: YearMonth) {
        if (m != now) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        torn++
        dropped = null
        if (!reduced) falling.add(m)
        change(m.plusMonths(1))
    }
    fun putBack() {
        torn = (torn - 1).coerceAtLeast(0)
        val back = now.minusMonths(1)
        falling.remove(back)
        sheets.remove(back)
        dropped = back
        change(back)
    }
    fun tear(fast: Boolean = false) {
        val m = now
        if (reduced) tornOff(m) else sheetOf(m).tear(scope, if (fast) 170 else 560) { tornOff(m) }
    }
    /** Several months in a row, one sheet after the other; far away it simply opens there. */
    fun travel(to: YearMonth) {
        if (travelling?.isActive == true || to == now) return
        val steps = ChronoUnit.MONTHS.between(now, to)
        if (reduced || abs(steps) > 14) {
            torn = if (steps > 0) torn + 1 else 0
            change(to)
            return
        }
        travelling = scope.launch {
            repeat(abs(steps).toInt()) {
                val before = now
                if (steps > 0) tear(fast = steps > 1) else putBack()
                var waited = 0
                while (now == before && waited < 40) { delay(16); waited++ }
                while (now == before && waited < 90) { delay(16); waited++ }
                delay(60)
            }
        }
    }
    val openDate = open?.let(LocalDate::ofEpochDay)
    BackHandler(enabled = openDate != null) { open = null }
    // An opened day is always on the screen, also when it was opened from the panel above it.
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(open != null) { if (open != null) view.bringIntoView() }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .zIndex(1f)
            .fillMaxWidth()
            .skySurface(
                fill = lerp(crayon.card, ink, 0.06f), edge = lerp(crayon.card, ink, 0.16f), shadow = crayon.shadow, sunX = crayon.sunX,
                cornerRadius = 30.dp, depth = 3.dp, lift = 12.dp, blur = 18.dp, belly = false,
            )
            .padding(10.dp),
    ) {
        Panel(
            month = month, selected = selected, today = today, accent = accent, count = count, action = action,
            onToday = { travel(YearMonth.from(today)) }.takeIf { YearMonth.from(today) != month && openDate == null },
            onAction = {
                withPen = onSave != null
                open = selected.toEpochDay()
                if (onSave == null) scope.launch { onPin(selected) }
            }.takeIf { openDate == null },
            onCollapse = onCollapse,
        )
        Box(Modifier.fillMaxWidth().bringIntoViewRequester(view).padding(end = 7.dp, bottom = 12.dp).height(424.dp)) {
            // The rest of the pad.
            for (i in 4 downTo 1) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 12.dp)
                        .graphicsLayer {
                            translationX = i * 1.9.dp.toPx()
                            translationY = i * 3.dp.toPx()
                            rotationZ = if (i % 2 == 1) 0.22f else -0.16f
                        }
                        .background(crayon.card)
                        .border(1.dp, lerp(crayon.card, ink, 0.14f)),
                )
            }
            val shown = listOf(month.plusMonths(1), month) + falling.filter { it != month && it != month.plusMonths(1) }
            sheets.keys.retainAll(shown.toSet())
            shown.forEach { m ->
                key(m) {
                    val state = remember { sheetOf(m) }
                    val top = m == month
                    Sheet(
                        state = state,
                        enabled = top && openDate == null && travelling?.isActive != true,
                        accent = accent,
                        dropIn = m == dropped && !reduced,
                        onTorn = { tornOff(m) },
                        onFallen = { falling.remove(m) },
                        reduced = reduced,
                        modifier = if (top) {
                            val prev = stringResource(R.string.pad_back)
                            val next = stringResource(R.string.pad_tear)
                            Modifier.semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction(prev) { putBack(); true },
                                    CustomAccessibilityAction(next) { tear(); true },
                                )
                            }
                        } else {
                            Modifier.clearAndSetSemantics { }
                        },
                    ) {
                        MonthFace(
                            month = m, today = today, selected = selected, accent = accent, day = day,
                            open = openDate.takeIf { top },
                            enabled = top && openDate == null,
                            onJump = { travel(YearMonth.of(m.year, it)) },
                            onDay = { date ->
                                withPen = false
                                onSelect(date)
                                open = date.toEpochDay()
                            },
                            opened = { from, height ->
                                OpenDay(
                                    date = openDate ?: selected, info = day(openDate ?: selected), from = from, area = height, accent = accent, pinLabel = pinLabel,
                                    startWriting = withPen, today = today, onSave = onSave, onPin = onPin, onRemove = onRemove, onClose = { open = null },
                                )
                            },
                        )
                    }
                }
            }
            // What is left of the months that were torn off, then the binding over it.
            Stubs(torn.coerceAtMost(3), crayon.card)
            Binding(accent, enabled = openDate == null && travelling?.isActive != true, onBack = ::putBack, onTear = { tear() })
        }
    }
    LaunchedEffect(Unit) {
        if (hinted || reduced) return@LaunchedEffect
        hinted = true
        delay(1100)
        if (open == null) sheetOf(now).nudge(scope)
    }
}

/** The coloured panel: the chosen day in big numbers, and what can be done with it. */
@Composable
private fun Panel(
    month: YearMonth,
    selected: LocalDate,
    today: LocalDate,
    accent: Color,
    count: String?,
    action: String?,
    onToday: (() -> Unit)?,
    onAction: (() -> Unit)?,
    onCollapse: (() -> Unit)?,
) {
    val locale = LocalConfiguration.current.locales[0]
    val reduced = LocalReducedMotion.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(0f to lerp(accent, Color.White, 0.1f), 0.44f to accent, 1f to lerp(accent, Color.Black, 0.24f)))
            .drawBehind { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent), Offset(size.width, -20.dp.toPx()), 130.dp.toPx()), 130.dp.toPx(), Offset(size.width, -20.dp.toPx())) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(32.dp)) {
            Text(
                month.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale).uppercase(locale) + " " + month.year,
                style = SkyType.pill.copy(letterSpacing = 1.6.sp), color = Color.White, modifier = Modifier.weight(1f),
            )
            if (onToday != null) {
                Text(
                    stringResource(R.string.pad_today), style = SkyType.pill.copy(fontSize = 13.sp), color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(role = Role.Button, onClick = onToday).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            if (onCollapse != null) {
                val label = stringResource(R.string.pad_week)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(role = Role.Button, onClickLabel = label, onClick = onCollapse).semantics { contentDescription = label },
                ) { Icon(SkyIcons.Up, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AnimatedContent(
                selected.dayOfMonth, label = "pad-date",
                transitionSpec = { if (reduced) fadeIn(snap()) togetherWith fadeOut(snap()) else (slideInVertically { it / 4 } + fadeIn(tween(260))) togetherWith (slideOutVertically { -it / 5 } + fadeOut(tween(120))) },
            ) { number ->
                Text(number.toString(), style = SkyType.h1.copy(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 74.sp, lineHeight = 76.sp, letterSpacing = (-3).sp), color = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    selected.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale).uppercase(locale),
                    style = SkyType.tt.copy(letterSpacing = 2.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(if (selected == today) stringResource(R.string.pad_today) else selected.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), count).joinToString(" · "),
                    style = SkyType.cap, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The line keeps its room without a button, so the pad under it never jumps.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(
                    if (action == null) {
                        Modifier
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = onAction != null, role = Role.Button) { onAction?.invoke() }
                            .drawBehind { drawLine(Color.White.copy(alpha = 0.7f), Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 1.dp.toPx()) }
                    },
                ),
        ) {
            if (action != null) {
                Text(action, style = SkyType.sb.copy(fontWeight = FontWeight.SemiBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(Modifier.size(26.dp).border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) { Icon(SkyIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
        }
    }
}

/** The binding strip: back a month on the left, tear one off on the right. */
@Composable
private fun BoxScope.Binding(accent: Color, enabled: Boolean, onBack: () -> Unit, onTear: () -> Unit) {
    @Composable
    fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(width = 56.dp, height = Strip).clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    ) { Box(Modifier.size(width = 36.dp, height = 22.dp).background(Color.White.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp)) } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(Strip)
            .clip(RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp))
            .background(Brush.verticalGradient(0f to lerp(accent, Color.White, 0.16f), 0.55f to accent, 1f to lerp(accent, Color.Black, 0.2f))),
    ) {
        Arrow(SkyIcons.Back, stringResource(R.string.pad_back), onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            repeat(2) { Box(Modifier.size(10.dp).background(Brush.radialGradient(listOf(Color.White, Color(0xFFC9CCD3), Color(0xFF7D818A))), CircleShape)) }
        }
        Arrow(SkyIcons.Next, stringResource(R.string.pad_tear), onTear)
    }
}

@Composable
private fun BoxScope.Stubs(n: Int, paper: Color) {
    val shapes = remember { List(3) { stub(it) } }
    for (i in 0 until n) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = Strip - 2.dp).fillMaxWidth().height(14.dp).graphicsLayer { shape = shapes[i]; clip = true; alpha = 1f - i * 0.12f; shadowElevation = 1.dp.toPx() }.background(paper))
    }
}

/** What stays under the strip when a sheet goes: a torn fringe. */
private fun stub(seed: Int) = GenericShape { size, _ ->
    val random = Random(seed + 7)
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    var x = size.width
    var low = false
    while (x > 0f) {
        lineTo(x, size.height * (if (low) 0.66f + random.nextFloat() * 0.3f else 0.34f + random.nextFloat() * 0.16f))
        x -= size.width * (0.045f + random.nextFloat() * 0.025f)
        low = !low
    }
    lineTo(0f, size.height * 0.5f)
    close()
}

// ------------------------------------------------------------------------------------------------
// Tearing

/** One sheet: how far it is ripped, how it swings, and how it falls. Lengths are px, angles degrees. */
private class SheetState(private val seed: Int) {
    private enum class Mode { Idle, Drag, Back, Finish, Script, Nudge, Fall }

    var size by mutableStateOf(IntSize.Zero)
    private var mode by mutableStateOf(Mode.Idle)
    /** The share of the top edge that is ripped, 0..1. */
    var ripped by mutableFloatStateOf(0f)
        private set
    var swing by mutableFloatStateOf(0f)
        private set
    var right by mutableStateOf(true)
        private set
    var fallen by mutableStateOf(Offset.Zero)
        private set
    var age by mutableFloatStateOf(0f)
        private set
    val falling: Boolean get() = mode == Mode.Fall
    private val free: Boolean get() = mode != Mode.Finish && mode != Mode.Script && mode != Mode.Fall

    private var grab = Offset.Zero
    private var at = Offset.Zero
    private var decided = false
    private var firstShare = 0f
    private var firstPull = 30f
    private var clock = 0f
    private var length = 0f
    private var velocity = Offset.Zero
    private var speed = Offset.Zero
    private var tearY = 0f
    private var px = 1f
    private var loop: Job? = null
    private var torn: () -> Unit = {}

    private val sign get() = if (right) 1f else -1f
    fun pivot(share: Float = ripped): Float = if (right) size.width * (1f - share) else size.width * share

    fun measure(density: Float, tearAt: Float) {
        px = density
        tearY = tearAt
    }

    fun start(from: Offset): Boolean {
        if (!free) return false
        grab = from
        at = from
        decided = false
        mode = Mode.Drag
        return true
    }

    fun move(to: Offset, scope: CoroutineScope, onTorn: () -> Unit) {
        at = to
        torn = onTorn
        run(scope)
    }

    fun release(v: Offset, scope: CoroutineScope, cancelled: Boolean) {
        if (mode != Mode.Drag) return
        velocity = v
        val pulled = (at - grab).getDistance() / px
        val fast = v.getDistance() / px > 700f && pulled > 34f
        mode = if (!cancelled && decided && (pulled > minOf(74f, firstPull + 34f) || fast)) Mode.Finish else Mode.Back
        run(scope)
    }

    fun tear(scope: CoroutineScope, ms: Int, onTorn: () -> Unit) {
        if (!free) return
        torn = onTorn
        right = true
        velocity = Offset.Zero
        clock = 0f
        length = ms / 1000f
        mode = Mode.Script
        run(scope)
    }

    fun nudge(scope: CoroutineScope) {
        if (mode != Mode.Idle || size == IntSize.Zero) return
        right = true
        clock = 0f
        length = 1.15f
        mode = Mode.Nudge
        run(scope)
    }

    private fun run(scope: CoroutineScope) {
        if (loop?.isActive == true) return
        loop = scope.launch {
            var last = withFrameNanos { it }
            while (mode != Mode.Idle) {
                val t = withFrameNanos { it }
                step(((t - last) / 1e9f).coerceIn(0.001f, 0.034f))
                last = t
            }
        }
    }

    private fun step(dt: Float) {
        when (mode) {
            Mode.Drag -> {
                val pull = (at - grab).getDistance() / px
                if (!decided && pull > 8f) {
                    decided = true
                    right = grab.x > size.width / 2f
                    // The tear first runs up to the hand, then follows it.
                    val share = minOf(0.62f, (if (right) size.width - grab.x else grab.x) / size.width)
                    firstShare = share + 0.06f
                    firstPull = 26f + 70f * share
                }
                val d = (pull - 8f).coerceAtLeast(0f)
                val reach = (hypot(size.width.toFloat(), size.height.toFloat()) / px * 0.36f).coerceIn(150f, 260f)
                val want = if (decided) minOf(1f, firstShare * minOf(1f, d / firstPull) + (d - firstPull).coerceAtLeast(0f) / reach) else 0f
                val ox = pivot(want)
                var turn = Math.toDegrees((atan2(at.y - tearY, at.x - ox) - atan2(grab.y - tearY, grab.x - ox)).toDouble()).toFloat()
                if (turn > 180f) turn -= 360f
                if (turn < -180f) turn += 360f
                val angle = sign * minOf(38f, maxOf(4f + 10f * want, sign * turn * 0.9f + 9f * want))
                val k = minOf(1f, dt * 24f)
                ripped += (want - ripped) * k
                swing += (angle - swing) * k
                if (ripped > 0.985f) letGo()
            }
            Mode.Back -> {
                val k = minOf(1f, dt * 13f)
                ripped -= ripped * k
                swing -= swing * k
                if (ripped < 0.002f && abs(swing) < 0.05f) flat()
            }
            Mode.Finish -> {
                ripped = minOf(1f, ripped + dt * (2f + 5.5f * ripped))
                swing += (sign * (14f + 12f * ripped) - swing) * minOf(1f, dt * 12f)
                if (ripped >= 1f) letGo()
            }
            Mode.Script -> {
                clock += dt
                val p = minOf(1f, clock / length)
                ripped = p * p * (3f - 2f * p)
                swing = sign * (6f + 18f * ripped) * minOf(1f, p * 4f)
                if (p >= 1f) letGo()
            }
            Mode.Nudge -> {
                clock += dt
                val p = minOf(1f, clock / length)
                val e = sin(p * Math.PI).toFloat().let { it * it }
                ripped = 0.2f * e
                swing = sign * 9f * e
                if (p >= 1f) flat()
            }
            Mode.Fall -> {
                age += dt
                speed = Offset(speed.x, speed.y + 2500f * px * dt)
                fallen += speed * dt
                swing += sign * 55f * dt
                if (age > 0.86f) mode = Mode.Idle
            }
            Mode.Idle -> Unit
        }
    }

    private fun flat() {
        ripped = 0f
        swing = 0f
        mode = Mode.Idle
    }

    /** The last fibre goes: the same pose, now turning around the middle of the sheet. */
    private fun letGo() {
        ripped = 1f
        val a = Math.toRadians(swing.toDouble())
        val d = Offset(pivot(1f) - size.width / 2f, tearY - size.height / 2f)
        fallen = Offset((d.x - (d.x * cos(a) - d.y * sin(a))).toFloat(), (d.y - (d.x * sin(a) + d.y * cos(a))).toFloat())
        speed = Offset(
            -sign * 80f * px + (velocity.x * 0.3f).coerceIn(-280f * px, 280f * px),
            30f * px + (velocity.y * 0.3f).coerceIn(-120f * px, 320f * px),
        )
        age = 0f
        mode = Mode.Fall
        torn()
    }

    val moving: Boolean get() = mode != Mode.Idle || ripped > 0f

    /** The loose part: a ragged top where it was ripped, cut off at the point the tear has reached. */
    fun loose(): Path {
        val w = size.width.toFloat()
        val x = pivot().coerceIn(0f, w)
        val from = if (right) x else 0f
        val to = if (right) w else x
        val random = Random(seed)
        return Path().apply {
            moveTo(from, tearY + 2f * px)
            var at = 0f
            while (at < w) {
                val y = tearY + random.nextFloat() * 4.6f * px
                if (at > from && at < to) lineTo(at, y)
                at += (3f + random.nextFloat() * 5f) * px
            }
            lineTo(to, tearY + 2f * px)
            lineTo(to, size.height.toFloat())
            lineTo(from, size.height.toFloat())
            close()
        }
    }
}

/** A sheet of paper that can be torn off. What it shows is recorded once and drawn as the fixed and the loose part. */
@Composable
private fun Sheet(
    state: SheetState,
    enabled: Boolean,
    accent: Color,
    dropIn: Boolean,
    reduced: Boolean,
    onTorn: () -> Unit,
    onFallen: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val paper = MeyouwwTheme.crayon.card
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layer = rememberGraphicsLayer()
    val goes by rememberUpdatedState(onTorn)
    val gone by rememberUpdatedState(onFallen)
    val may by rememberUpdatedState(enabled)
    val arrive = remember { Animatable(if (dropIn) 0f else 1f) }
    LaunchedEffect(Unit) { if (dropIn) arrive.animateTo(1f, tween(400, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))) }
    LaunchedEffect(state.falling) {
        if (!state.falling) return@LaunchedEffect
        delay(900)
        gone()
    }
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged {
                state.size = it
                with(density) { state.measure(this.density, TearAt.toPx()) }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!may) return@awaitEachGesture
                    // Only sideways: up and down still scroll the page.
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    if (!may) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    if (!reduced && !state.start(down.position)) return@awaitEachGesture
                    var last = slop.position
                    if (!reduced) state.move(last, scope) { goes() }
                    val finished = drag(slop.id) { change ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        last = change.position
                        if (!reduced) state.move(last, scope) { goes() }
                        change.consume()
                    }
                    if (reduced) {
                        if (finished && abs(last.x - down.position.x) > 60.dp.toPx()) goes()
                    } else {
                        val v = tracker.calculateVelocity()
                        state.release(Offset(v.x, v.y), scope, cancelled = !finished)
                    }
                }
            }
            .graphicsLayer {
                if (arrive.value < 1f) {
                    translationY = (1f - arrive.value) * -12.dp.toPx()
                    scaleX = 1f + 0.045f * (1f - arrive.value)
                    scaleY = scaleX
                    alpha = (arrive.value / 0.6f).coerceAtMost(1f)
                }
            }
            .drawWithContent { drawSheet(state, layer, paper) }
            .background(paper)
            .drawBehind {
                // The perforation.
                val y = TearAt.toPx()
                val hole = lerp(paper, if (accent == Color.Unspecified) Color.Black else Color.Gray, 0.55f)
                var x = 5.dp.toPx()
                while (x < size.width - 5.dp.toPx()) { drawCircle(hole, 0.8.dp.toPx(), Offset(x, y)); x += 6.dp.toPx() }
            },
    ) { content() }
}

private fun ContentDrawScope.drawSheet(s: SheetState, layer: GraphicsLayer, paper: Color) {
    if (!s.moving) { drawContent(); return }
    if (s.age > 0.86f) return
    val content = this
    layer.record { content.drawContent() }
    val x = s.pivot()
    val lift = (0.25f + s.ripped * 1.2f).coerceAtMost(1f)
    val shape = s.loose()
    if (!s.falling) {
        clipRect(left = if (s.right) 0f else x, right = if (s.right) x else size.width) { drawLayer(layer) }
        // The strip of paper left behind.
        val stub = Path().apply {
            val top = (Strip - 2.dp).toPx()
            addRect(Rect(if (s.right) x else 0f, top, if (s.right) size.width else x, TearAt.toPx() + 2.dp.toPx()))
        }
        drawPath(stub, paper)
    }
    val fade = if (s.age < 0.44f) 1f else (1f - (s.age - 0.44f) / 0.4f).coerceIn(0f, 1f)
    val pivot = if (s.falling) center else Offset(x, TearAt.toPx())
    translate(if (s.falling) s.fallen.x else 0f, if (s.falling) s.fallen.y else 0f) {
        rotate(s.swing, pivot) {
            // A soft shadow, wider the further the paper is from the pad.
            for (i in 1..5) translate((if (s.right) -1f else 1f) * i * lift * 1.2.dp.toPx(), i * (1f + 1.6f * lift).dp.toPx()) { drawPath(shape, Color.Black.copy(alpha = 0.05f * fade)) }
            clipPath(shape) {
                layer.alpha = fade
                drawLayer(layer)
                drawRect(Color.Black.copy(alpha = 0.05f * lift * fade))
                if (!s.falling) {
                    val w = 54.dp.toPx()
                    val from = if (s.right) x else x - w
                    drawRect(
                        Brush.horizontalGradient(if (s.right) listOf(Color.Black.copy(alpha = 0.2f * lift), Color.Transparent) else listOf(Color.Transparent, Color.Black.copy(alpha = 0.2f * lift)), from, from + w),
                        Offset(from, 0f), Size(w, size.height),
                    )
                }
            }
        }
    }
    layer.alpha = 1f
}

// ------------------------------------------------------------------------------------------------
// A month

@Composable
private fun MonthFace(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    accent: Color,
    day: (LocalDate) -> PadDay,
    open: LocalDate?,
    enabled: Boolean,
    onJump: (Int) -> Unit,
    onDay: (LocalDate) -> Unit,
    opened: @Composable (from: Rect, area: IntSize) -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val ink = MaterialTheme.colorScheme.onSurface
    val reduced = LocalReducedMotion.current
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val gridStart = remember(month, firstDay) { month.atDay(1).let { it.minusDays(Math.floorMod(it.dayOfWeek.value - firstDay.value, 7).toLong()) } }
    val accentInk = if (crayon.card.luminanceIsDark()) lerp(accent, Color.White, 0.48f) else accent
    val cells = remember(month) { HashMap<LocalDate, LayoutCoordinates>() }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val near = remember { Animatable(0f) }
    LaunchedEffect(open != null) { if (reduced) near.snapTo(if (open != null) 1f else 0f) else near.animateTo(if (open != null) 1f else 0f, tween(620, easing = Settle)) }
    // The day stays where it is while the sheet moves back.
    var showing by remember { mutableStateOf<LocalDate?>(null) }
    if (open != null && showing != open) showing = open
    LaunchedEffect(open, near.isRunning) { if (open == null && !near.isRunning && near.value < 0.01f) showing = null }
    val rect = showing?.let { d -> cells[d]?.takeIf { it.isAttached }?.let { c -> root?.takeIf { it.isAttached }?.localBoundingBoxOf(c, clipBounds = false) } }

    Box(Modifier.fillMaxSize().onPlaced { root = it }) {
        Column(
            Modifier
                .fillMaxSize()
                .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && near.value > 0.02f) Modifier.blur((7 * near.value).dp) else Modifier)
                .padding(start = 12.dp, end = 12.dp, top = TearAt + 14.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                Text(name, style = SkyType.h2.copy(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 28.sp, letterSpacing = (-0.8).sp), color = ink, modifier = Modifier.semantics { heading() })
                Text(month.year.toString(), style = SkyType.h2.copy(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 28.sp, letterSpacing = (-0.8).sp), color = crayon.textSoft)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                java.time.Month.entries.forEach { m ->
                    val on = m == month.month
                    val label = m.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, role = Role.Button) { onJump(m.value) }.semantics { contentDescription = label; this.selected = on },
                    ) {
                        Text(
                            m.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                            style = SkyType.pill.copy(fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold),
                            color = if (on) accentInk else crayon.textSoft, modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp).background(lerp(crayon.card, ink, 0.14f)))
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { i ->
                    Text(
                        firstDay.plus(i.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale).uppercase(locale), style = SkyType.pill.copy(fontSize = 10.5.sp),
                        color = crayon.textSoft, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f).clearAndSetSemantics { },
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                repeat(6) { w ->
                    Row(Modifier.weight(1f)) {
                        repeat(7) { d ->
                            val date = gridStart.plusDays(w * 7L + d)
                            val inMonth = YearMonth.from(date) == month
                            DayCell(
                                date = date, inMonth = inMonth, today = date == today, selected = date == selected, accent = accent, accentInk = accentInk,
                                info = if (inMonth) day(date) else PadDay(), enabled = enabled, onClick = { onDay(date) },
                                modifier = Modifier.weight(1f).fillMaxHeight().then(if (inMonth) Modifier.onPlaced { cells[date] = it } else Modifier),
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth().height(20.dp).clearAndSetSemantics { }) {
                Icon(SkyIcons.Down, contentDescription = null, tint = crayon.textSoft, modifier = Modifier.size(12.dp))
                Text(stringResource(R.string.pad_pull).uppercase(locale), style = SkyType.pill.copy(fontSize = 10.sp, letterSpacing = 1.5.sp), color = crayon.textSoft)
            }
        }
        if (near.value > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = near.value }.background(crayon.card.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.4f else 0.86f)))
        }
        val size = root?.size
        if (rect != null && size != null && open != null) opened(rect, size)
    }
}

private fun Color.luminanceIsDark(): Boolean = 0.299f * red + 0.587f * green + 0.114f * blue < 0.5f

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    today: Boolean,
    selected: Boolean,
    accent: Color,
    accentInk: Color,
    info: PadDay,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val crayon = MeyouwwTheme.crayon
    val ink = MaterialTheme.colorScheme.onSurface
    val full = remember(date) { date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) }
    val said = (listOfNotNull(full, info.words) + info.notes.map { it.text }).joinToString(". ")
    val noted = info.notes.isNotEmpty()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.then(
            if (inMonth) {
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .semantics(mergeDescendants = true) {
                        contentDescription = said
                        this.selected = selected
                    }
            } else {
                Modifier.clearAndSetSemantics { }
            },
        ),
    ) {
        if (noted) Box(Modifier.offset(x = 4.dp, y = 4.dp).size(28.dp), contentAlignment = Alignment.Center) { SmallSticky(info.notes, date.dayOfMonth, accent, 28.dp) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(if (noted) Modifier.offset(x = (-13).dp, y = (-12).dp) else Modifier)
                .size(if (noted) 21.dp else 30.dp)
                .then(
                    when {
                        today -> Modifier.background(accent, CircleShape)
                        info.mark == PadMark.Fertile -> Modifier.background(crayon.lilac, CircleShape)
                        info.mark == PadMark.Expected -> Modifier.drawBehind { drawCircle(accentInk, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5.dp.toPx(), 3.dp.toPx())))) }
                        else -> Modifier
                    },
                )
                .then(if (selected && !today) Modifier.border(1.5.dp, ink.copy(alpha = 0.4f), CircleShape) else Modifier),
        ) {
            Text(
                date.dayOfMonth.toString().padStart(2, '0'),
                style = SkyType.tt.copy(fontSize = if (noted) 11.sp else 15.sp, lineHeight = 16.sp, fontWeight = if (today) FontWeight.ExtraBold else FontWeight.SemiBold),
                color = when {
                    !inMonth -> crayon.textSoft.copy(alpha = 0.4f)
                    today -> Color.White
                    info.mark == PadMark.Fertile -> SkyInk.onPastel
                    date.dayOfWeek.value >= 6 -> crayon.textSoft
                    else -> ink
                },
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        if (info.dots.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp)) { info.dots.forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) } }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Notes

private val StickyShape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomEnd = 18.dp, bottomStart = 3.dp)
private val StickySize = 160.dp

@Composable
private fun SmallSticky(notes: List<PadNote>, dayOfMonth: Int, accent: Color, size: Dp) {
    val tilt = ((dayOfMonth * 37) % 9 - 4).toFloat()
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Sticky(notes.first().paper, accent, Modifier.requiredSize(StickySize).graphicsLayer { val k = size / StickySize; scaleX = k; scaleY = k; rotationZ = tilt }) {
            Text(notes.first().text, style = noteStyle(notes.first().text), color = NoteInk, overflow = TextOverflow.Clip)
        }
        if (notes.size > 1) {
            Box(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(14.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                Text("+" + (notes.size - 1), style = SkyType.pill.copy(fontSize = 8.sp, lineHeight = 8.sp), color = Color.White)
            }
        }
    }
}

private fun noteStyle(text: String) = androidx.compose.ui.text.TextStyle(
    fontFamily = Caveat, fontWeight = FontWeight.SemiBold,
    fontSize = when { text.length <= 16 -> 32.sp; text.length <= 38 -> 27.sp; text.length <= 54 -> 23.sp; else -> 21.sp },
    lineHeight = when { text.length <= 16 -> 33.sp; text.length <= 38 -> 28.sp; text.length <= 54 -> 24.sp; else -> 22.sp },
)

/** A square of coloured paper with a curled corner, held by a pin in the pad's colour. */
@Composable
private fun Sticky(paper: PadPaper, accent: Color, modifier: Modifier = Modifier, pinDrop: () -> Float = { 1f }, content: @Composable BoxScope.() -> Unit) {
    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { for (i in 1..5) drawRoundRect(Color.Black.copy(alpha = 0.05f), Offset(i * 0.8.dp.toPx(), i * 2.4.dp.toPx()), size, CornerRadius(6.dp.toPx())) }
                .clip(StickyShape)
                .background(Brush.linearGradient(listOf(paper.light, paper.deep)))
                .drawBehind { drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)), Offset(size.width * 0.74f, size.height * 0.8f), Offset(size.width, size.height)), Offset(size.width * 0.7f, size.height * 0.78f), Size(size.width * 0.3f, size.height * 0.22f)) }
                .padding(start = 14.dp, end = 12.dp, top = 36.dp, bottom = 10.dp),
            content = content,
        )
        Canvas(Modifier.align(Alignment.TopCenter).offset(y = (-13).dp).size(44.dp).graphicsLayer { val p = pinDrop(); translationY = (1f - p) * -60.dp.toPx(); alpha = p.coerceIn(0f, 1f) }) { drawPin(accent) }
    }
}

private fun DrawScope.drawPin(accent: Color) {
    val u = size.width / 44f
    drawOval(Color.Black.copy(alpha = 0.22f), Offset(16 * u, 27 * u), Size(20 * u, 9 * u))
    drawLine(Color(0xFF8D929B), Offset(21 * u, 23 * u), Offset(26.4f * u, 31.2f * u), 2.2f * u, StrokeCap.Round)
    fun head(c: Offset, r: Float) {
        drawCircle(accent, r, c)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.9f), 0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.4f), center = c + Offset(-0.28f * r, -0.4f * r), radius = 1.56f * r), r, c)
    }
    head(Offset(20 * u, 17 * u), 10.6f * u)
    drawCircle(Color.Black.copy(alpha = 0.16f), 4.9f * u, Offset(20.6f * u, 17.8f * u))
    head(Offset(19.2f * u, 16.2f * u), 4.5f * u)
}

/** A day up close: it grows out of its cell; its note can be written, changed, turned over and taken off. */
@Composable
private fun OpenDay(
    date: LocalDate,
    info: PadDay,
    from: Rect,
    area: IntSize,
    accent: Color,
    pinLabel: String,
    startWriting: Boolean,
    today: LocalDate,
    onSave: (suspend (LocalDate, String, PadPaper, PadNote?) -> Boolean)?,
    onPin: suspend (LocalDate) -> Boolean,
    onRemove: suspend (LocalDate, PadNote) -> Boolean,
    onClose: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val ink = MaterialTheme.colorScheme.onSurface
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales[0]
    var index by remember(date) { mutableIntStateOf(0) }
    val note = info.notes.getOrNull(index.coerceIn(0, (info.notes.size - 1).coerceAtLeast(0)))
    // What is being written: a new note, or the words of one that can be changed.
    var writing by rememberSaveable(date) { mutableStateOf(startWriting && info.notes.none { it.editable }) }
    var words by rememberSaveable(date, note?.id, writing) { mutableStateOf(if (writing) "" else note?.text.orEmpty()) }
    var paper by rememberSaveable(date, note?.id, writing) { mutableStateOf(if (writing) PadPaper.Yellow else note?.paper ?: PadPaper.Yellow) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val editing = onSave != null && (writing || note?.editable == true)
    val shown = writing || note != null
    if (startWriting && !writing) LaunchedEffect(date) { info.notes.indexOfFirst { it.editable }.takeIf { it >= 0 }?.let { index = it } }

    fun work(block: suspend () -> Boolean, then: () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            val ok = block()
            busy = false
            if (ok) then() else failed = true
        }
    }
    fun done() {
        val old = note.takeIf { !writing }
        val text = words.trim()
        if (!editing || text.isEmpty() || (old != null && old.text == text && old.paper == paper)) onClose() else work({ onSave(date, text, paper, old) }, onClose)
    }

    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(if (reduced) 0 else 660, easing = Settle)) }
    val land = remember(note?.id, writing) { Animatable(if (reduced || (!writing && grow.value < 1f)) 1f else 0f) }
    LaunchedEffect(note?.id, writing) { land.animateTo(1f, tween(620, easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.1f))) }

    val top = with(density) { (TearAt + 46.dp).toPx() }
    val bottom = with(density) { 74.dp.toPx() }
    val target = with(density) { Size(minOf(area.width * 0.84f, 300.dp.toPx()), minOf(area.height - top - bottom, 236.dp.toPx())) }
    val place = Rect(Offset((area.width - target.width) / 2f, top + (area.height - top - bottom - target.height) / 2f), target)

    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, enabled = !busy) { done() }) {
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(place.left.toInt(), place.top.toInt()) }
                .size(with(density) { place.width.toDp() }, with(density) { place.height.toDp() })
                .graphicsLayer {
                    val g = grow.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    val sx = from.width / place.width
                    scaleX = sx + (1f - sx) * g
                    val sy = from.height / place.height
                    scaleY = sy + (1f - sy) * g
                    translationX = (from.left - place.left) * (1f - g)
                    translationY = (from.top - place.top) * (1f - g)
                    alpha = (g * 3f).coerceAtMost(1f)
                }
                .skySurface(fill = lerp(crayon.card, ink, 0.05f), edge = lerp(crayon.card, ink, 0.16f), shadow = crayon.shadow, sunX = crayon.sunX, cornerRadius = 18.dp, depth = 2.dp, lift = 10.dp, blur = 16.dp, belly = false)
                .clickable(remember { MutableInteractionSource() }, null) { },
        ) {
            Box(Modifier.padding(12.dp).size(76.dp).background(if (date == today) accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                Text(date.dayOfMonth.toString().padStart(2, '0'), style = SkyType.h1.copy(fontFamily = MeyouwwFonts.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 44.sp), color = if (date == today) Color.White else ink)
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 16.dp).size(StickySize)) {
                if (shown) {
                    Sticky(
                        paper = if (editing) paper else note?.paper ?: paper,
                        accent = accent,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val l = land.value
                            translationX = (1f - l) * 52.dp.toPx()
                            translationY = (1f - l) * -78.dp.toPx()
                            rotationZ = -1.5f + (1f - l) * 17f
                            alpha = (l * 2f).coerceIn(0f, 1f)
                        },
                        pinDrop = { ((land.value - 0.5f) * 2f).coerceIn(0f, 1f) },
                    ) {
                        if (editing) {
                            val focus = remember { FocusRequester() }
                            val hint = stringResource(R.string.pad_write)
                            BasicTextField(
                                value = words,
                                onValueChange = { words = it.replace("\n", " ").take(PAD_NOTE_MAX) },
                                textStyle = noteStyle(words).copy(color = NoteInk),
                                cursorBrush = SolidColor(Color(0xFFC2410C)),
                                enabled = !busy,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { done() }),
                                modifier = Modifier.fillMaxSize().focusRequester(focus).semantics { contentDescription = hint },
                                decorationBox = { inner -> Box { if (words.isEmpty()) Text(hint, style = noteStyle("write a note").copy(fontSize = 25.sp), color = NoteInk.copy(alpha = 0.6f)); inner() } },
                            )
                            if (writing) LaunchedEffect(Unit) { delay(if (reduced) 0 else 560); runCatching { focus.requestFocus() } }
                        } else {
                            Text(note?.text.orEmpty(), style = noteStyle(note?.text.orEmpty()), color = NoteInk, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                } else if (info.canPin) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(ink.copy(alpha = 0.04f))
                            .drawBehind { drawRoundRect(ink.copy(alpha = 0.36f), cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))) }
                            .clickable(enabled = !busy, role = Role.Button) { if (onSave != null) writing = true else work({ onPin(date) }) { } },
                    ) {
                        Icon(SkyIcons.Pin, contentDescription = null, tint = if (crayon.card.luminanceIsDark()) lerp(accent, Color.White, 0.48f) else accent, modifier = Modifier.size(34.dp))
                        Text(pinLabel, style = SkyType.h3, color = ink, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        // The date and what the day is.
        Text(
            text = if (failed) stringResource(R.string.pad_failed) else date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale) + ", " + date.format(DateTimeFormatter.ofPattern("d MMMM", locale)) + (info.words?.let { " · $it" } ?: ""),
            style = SkyType.cap, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = TearAt + 9.dp, start = 12.dp, end = 12.dp).graphicsLayer { alpha = grow.value }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .background(crayon.card, CircleShape).border(1.dp, lerp(crayon.card, ink, 0.14f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).graphicsLayer { alpha = grow.value; translationY = (1f - grow.value) * 8.dp.toPx() }
                .background(crayon.card, CircleShape).border(1.dp, lerp(crayon.card, ink, 0.14f), CircleShape).clickable(remember { MutableInteractionSource() }, null) { }.padding(4.dp),
        ) {
            val many = info.notes.size > 1 && !writing
            if (many) ToolText((index + 1).toString() + "/" + info.notes.size + " ›", onClick = { index = (index + 1) % info.notes.size })
            if (busy) CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.padding(12.dp).size(20.dp))
            if (editing) {
                PadPaper.entries.forEach { p ->
                    val label = stringResource(p.label)
                    val on = p == paper
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(width = 32.dp, height = 44.dp).clickable(remember { MutableInteractionSource() }, null, !busy, role = Role.RadioButton) { paper = p }.semantics { contentDescription = label; this.selected = on },
                    ) { Box(Modifier.size(if (on) 28.dp else 24.dp).border(if (on) 2.dp else 0.dp, if (on) ink else Color.Transparent, CircleShape).padding(if (on) 4.dp else 0.dp).background(Brush.linearGradient(listOf(p.light, p.deep)), CircleShape).border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)) }
                }
                if (!writing && note != null) ToolIcon(SkyIcons.Trash, stringResource(R.string.pad_remove), ink, !busy) { work({ onRemove(date, note) }) { index = 0 } }
                ToolIcon(SkyIcons.Close, stringResource(R.string.pad_cancel), ink, !busy) { onClose() }
                ToolPrimary(SkyIcons.Check, stringResource(R.string.pad_save), accent, !busy) { done() }
            } else {
                ToolText(stringResource(R.string.pad_close), onClick = onClose)
                if (note?.removable == true) ToolText(stringResource(R.string.pad_remove), SkyIcons.Trash, !busy) { work({ onRemove(date, note) }) { index = 0 } }
                if (info.canPin && (note == null || onSave != null)) ToolPrimary(SkyIcons.Pin, pinLabel, accent, !busy) { if (onSave != null) writing = true else work({ onPin(date) }) { } }
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun ToolText(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 44.dp).padding(horizontal = 12.dp)) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
        Text(text, style = SkyType.lb, color = ink)
    }
}

@Composable
private fun ToolPrimary(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, accent: Color, enabled: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clip(CircleShape).background(accent).clickable(enabled = enabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 44.dp).padding(start = 12.dp, end = 16.dp)) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(text, style = SkyType.lb, color = Color.White)
    }
}
