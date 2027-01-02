package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.scene.skyCaster
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.meyouww.core.chat.ChatArt
import com.meyouww.core.chat.ChatPoint
import com.meyouww.core.designsystem.component.Sticker
import kotlin.math.roundToInt

internal const val MAX_GESTURE_POINTS = (ChatArt.MAX_POINTS - 1) * com.meyouww.core.chat.ChatDrawing.MAX_MARKS + 1

internal const val PEN = "pen"
internal const val ARRANGE = "arrange"
internal const val ERASER = "eraser"
internal const val SCROLL_CHAT = "scroll"


private fun Float.degrees() = ((roundToInt() % 360) + 360) % 360

internal data class InkRow(val offset: Int, val size: Int)

/** Continue the measured layout beyond the visible rows while ink can still overlap the viewport. */
internal fun inkRows(keys: List<String>, visible: Map<String, InkRow>, heights: MutableMap<String, Int>,
    first: Int, last: Int, reach: Int): Map<String, InkRow> {
    visible.forEach { (key, row) -> heights[key] = row.size }
    val result = visible.toMutableMap()
    val head = keys.getOrNull(first)?.let(visible::get) ?: return result
    var top = head.offset
    for (i in first - 1 downTo 0) {
        val h = heights[keys[i]] ?: break
        if (head.offset - top > reach) break
        top -= h
        result[keys[i]] = InkRow(top, h)
    }
    val tail = keys.getOrNull(last)?.let(visible::get) ?: return result
    top = tail.offset + tail.size
    for (i in last + 1 until keys.size) {
        val h = heights[keys[i]] ?: break
        if (top - tail.offset > reach) break
        result[keys[i]] = InkRow(top, h)
        top += h
    }
    return result
}

/** The original ink follows the bubble even when the toolbar or keyboard changes viewport height. */
private fun ChatArt.position(p: ChatPoint, size: IntSize, row: InkRow?, start: Int): Offset {
    val first = points.first()
    val x = p.x * size.width / 1000f
    val top = row?.let { it.offset - start } ?: 0
    val relative = rowY
    val ratio = aspect
    val y = when {
        row == null -> p.y * size.height / 1000f
        relative != null && ratio != null -> top + relative * row.size / 1000f +
            (p.y - first.y) * (size.width * ratio / 1000000f)
        else -> top + (offset + p.y - first.y) * size.height / 1000f
    }
    return Offset(x, y)
}

/** How big a sticker is when it is carried from the picker, as on the web. */
private const val CARRIED_SIZE = 90

private fun ChatArt.anchored(list: LazyListState, keys: Set<String>, size: IntSize): ChatArt {
    val height = size.height
    val layout = list.layoutInfo
    val y = points.first().y * height / 1000f
    val row = layout.visibleItemsInfo.filter { (it.key as? String) in keys }.minByOrNull {
        val top = it.offset - layout.viewportStartOffset
        maxOf(top - y, y - top - it.size, 0f)
    } ?: layout.visibleItemsInfo.firstOrNull { it.key == "e2ee" }
    val delta = row?.let { ((y - it.offset + layout.viewportStartOffset) * 1000 / height).roundToInt() } ?: 0
    val relative = row?.let { ((y - it.offset + layout.viewportStartOffset) * 1000 / it.size.coerceAtLeast(1)).roundToInt() }
    return copy(anchor = row?.key as? String, offset = delta.coerceIn(-10000, 10000),
        rowY = relative?.coerceIn(-100000, 100000), aspect = (height * 1000f / size.width).roundToInt().coerceIn(1, 20000))
}

/** No pointer handler while reading: links, long presses and scrolling reach the underlying chat. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ChatArtLayer(
    shared: List<ChatArt>,
    pending: List<ChatArt>,
    ink: Int,
    width: Int,
    messageKeys: Set<String>,
    rowKeys: List<String>,
    onStroke: (List<ChatArt>) -> Unit,
    list: LazyListState,
    tool: String?,
    onSend: (ChatArt) -> Unit,
    onChooseSticker: (String) -> Unit,
    onEditSticker: (Int, ChatArt) -> Unit,
    carried: StickerDrag? = null,
    onDrop: (ChatArt) -> Unit = {},
    /** The row of stickers over the chat; the Living Sky look keeps them behind the smile. */
    shelf: Boolean = true,
) {
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var draft by remember(tool) { mutableStateOf<ChatArt?>(null) }
    val send by rememberUpdatedState(onSend)
    val finishStroke by rememberUpdatedState(onStroke)
    val keys by rememberUpdatedState(messageKeys)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var shelfScale by remember { mutableFloatStateOf(60f) }
    var shelfRotation by remember { mutableFloatStateOf(0f) }
    var dragging by remember(tool) { mutableStateOf(false) }
    val layout = list.layoutInfo
    val measured = remember(list, bounds.width, androidx.compose.ui.platform.LocalDensity.current) { mutableMapOf<String, Int>() }
    val items = layout.visibleItemsInfo
    val visibleRows = inkRows(rowKeys, items.associate { it.key.toString() to InkRow(it.offset, it.size) },
        measured, items.firstOrNull()?.index ?: -1, items.lastOrNull()?.index ?: -1, bounds.height * 3)
    val currentRows by rememberUpdatedState(visibleRows)
    val currentPending by rememberUpdatedState(pending)
    val edit by rememberUpdatedState(onEditSticker)
    var editing by remember(tool) { mutableIntStateOf(-1) }
    val input = if (tool == null || tool == SCROLL_CHAT) Modifier else Modifier.pointerInput(tool, list, ink, width) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (size.width == 0 || size.height == 0) return@awaitEachGesture
            fun point(at: Offset) = ChatPoint(
                (at.x * 1000 / size.width).roundToInt().coerceIn(0, 1000),
                (at.y * 1000 / size.height).roundToInt().coerceIn(0, 1000),
            )
            fun centerOf(mark: ChatArt): Offset? {
                val row = mark.anchor?.let(currentRows::get)
                if (mark.anchor != null && row == null) return null
                return mark.position(mark.points.first(), size, row, list.layoutInfo.viewportStartOffset)
            }
            val index = currentPending.indexOfLast { mark ->
                mark.sticker != null && centerOf(mark)?.let { at ->
                    val delta = down.position - at
                    val half = mark.stickerSize.dp.toPx() / 2
                    kotlin.math.abs(delta.x) <= half && kotlin.math.abs(delta.y) <= half
                } == true
            }
            val original = currentPending.getOrNull(index)
            if (tool == ARRANGE && original == null) return@awaitEachGesture
            if (original != null || (tool != PEN && tool != ERASER)) {
                editing = index
                var center = original?.let(::centerOf) ?: down.position
                var diameter = original?.stickerSize?.toFloat() ?: 60f
                var angle = original?.rotation?.toFloat() ?: 0f
                fun placement() = ChatArt(listOf(point(center)), sticker = original?.sticker ?: tool, stickerSize = diameter.roundToInt(), rotation = angle.degrees())
                draft = placement()
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        // Only pointers present in both samples contribute to pan/zoom.
                        // Lifting one finger leaves the sticker where the preview was.
                        val pan = event.calculatePan()
                        center = Offset((center.x + pan.x).coerceIn(0f, size.width.toFloat()), (center.y + pan.y).coerceIn(0f, size.height.toFloat()))
                        angle += event.calculateRotation()
                        diameter = (diameter * event.calculateZoom()).coerceIn(24f, 240f)
                        event.changes.forEach { it.consume() }
                        draft = placement()
                        if (event.changes.none { it.pressed }) {
                            if (center.x in 0f..size.width.toFloat() && center.y in 0f..size.height.toFloat()) {
                                val mark = placement().anchored(list, keys, size)
                                if (original == null) send(mark) else edit(index, mark)
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            }
                            break
                        }
                    }
                } finally { draft = null; editing = -1 }
                return@awaitEachGesture
            }
            val points = mutableListOf(point(down.position))
            fun stroke() = ChatArt(points.toList(), color = ink, width = width, eraser = tool == ERASER)
            draft = stroke()
            var end = down.position
            var finished = false
            do {
                val event = awaitPointerEvent()
                val move = event.changes.firstOrNull { it.id == down.id } ?: break
                if (event.changes.any { it.id != down.id && it.pressed }) {
                    // Two fingers move the chat underneath; the line they began with is forgotten.
                    draft = null
                    var pair = event
                    while (pair.changes.any { it.pressed }) {
                        list.dispatchRawDelta(-pair.calculatePan().y)
                        pair.changes.forEach { it.consume() }
                        pair = awaitPointerEvent()
                    }
                    break
                }
                if (move.isConsumed) break
                end = move.position
                move.consume()
                fun sample(at: Offset) {
                    val next = point(at)
                    if (points.last() != next) {
                        // Keep the trace in order. Split at the wire limit after lifting the pen.
                        if (points.size >= MAX_GESTURE_POINTS) {
                            val reduced = points.filterIndexed { index, _ -> index % 2 == 0 }
                            points.clear()
                            points.addAll(reduced)
                        }
                        points.add(next)
                    }
                }
                move.historical.forEach { sample(it.position) }
                sample(end)
                draft = stroke()
                finished = !move.pressed
            } while (!finished)
            if (finished && end.x in 0f..size.width.toFloat() && end.y in 0f..size.height.toFloat()) {
                finishStroke(stroke().segments().map { it.anchored(list, keys, size) })
            }
            draft = null
        }
    }
    var frame by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dropHere by rememberUpdatedState(onDrop)
    /** A place on the screen as a mark on this chat, or null when it isn't over it. */
    fun carriedTo(sticker: WhitySticker, at: Offset): ChatArt? {
        val to = frame?.takeIf { it.isAttached && bounds.width > 0 && bounds.height > 0 }?.screenToLocal(at) ?: return null
        if (to.x !in 0f..bounds.width.toFloat() || to.y !in 0f..bounds.height.toFloat()) return null
        return ChatArt(listOf(ChatPoint((to.x * 1000 / bounds.width).roundToInt(), (to.y * 1000 / bounds.height).roundToInt())), sticker = "whity:" + sticker.name, stickerSize = CARRIED_SIZE)
    }
    if (carried != null) androidx.compose.runtime.SideEffect {
        carried.over = { carriedTo(WhitySticker.Hi, it) != null }
        carried.drop = { sticker, at ->
            carriedTo(sticker, at)?.let {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                dropHere(it.anchored(list, keys, bounds))
            }
        }
    }
    val ghost = carried?.sticker?.let { carriedTo(it, carried.at) }
    // The first finger may start inside a shelf cell while the second lands on the canvas.
    val shelfPinch = if (tool != PEN && tool != ARRANGE) Modifier else Modifier.pointerInput(tool) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (dragging && event.changes.count { it.pressed } >= 2) {
                    shelfScale = (shelfScale * event.calculateZoom()).coerceIn(24f, 240f)
                    shelfRotation += event.calculateRotation()
                    draft = draft?.copy(stickerSize = shelfScale.roundToInt(), rotation = shelfRotation.degrees())
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { frame = it }.clipToBounds().onSizeChanged { bounds = it }.then(shelfPinch).then(input)) {
        val all = shared + pending.filterIndexed { i, _ -> i != editing } + listOfNotNull(draft, ghost)
        // Drawings stand in the light of the 3D sky too. A new list of lines, or a scrolled chat, is a new shadow.
        val start = layout.viewportStartOffset
        val lines = remember(all, visibleRows, bounds, start) {
            { canvas: android.graphics.Canvas, paint: android.graphics.Paint ->
                val brush = android.graphics.Paint(paint).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeCap = android.graphics.Paint.Cap.ROUND
                }
                for (mark in all) {
                    if (mark.sticker != null) continue
                    val row = mark.anchor?.let { visibleRows[it] }
                    if (row == null && mark.anchor != null) continue
                    brush.strokeWidth = (if (mark.eraser) mark.width * 3 else mark.width) * density
                    brush.xfermode = if (mark.eraser) android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) else null
                    var previous: Offset? = null
                    for (p in mark.points) {
                        val at = mark.position(p, bounds, row, start)
                        val from = previous ?: at
                        canvas.drawLine(from.x, from.y, at.x, at.y, brush)
                        previous = at
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxSize().then(if (all.any { it.sticker == null }) Modifier.skyCaster(lines) else Modifier).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            for (mark in all) {
                if (mark.sticker != null) continue
                val row = mark.anchor?.let { visibleRows[it] }
                if (row == null && mark.anchor != null) continue
                val color = Color(mark.color)
                val line = (if (mark.eraser) mark.width * 3 else mark.width).dp.toPx()
                val blend = if (mark.eraser) BlendMode.Clear else BlendMode.SrcOver
                var previous: Offset? = null
                for (p in mark.points) {
                    val at = mark.position(p, bounds, row, layout.viewportStartOffset)
                    val from = previous
                    if (from == null) drawCircle(color, line / 2, at, blendMode = blend)
                    else drawLine(color, from, at, line, StrokeCap.Round, blendMode = blend)
                    previous = at
                }
            }
        }
        for (mark in all) {
            val sticker = stickerFor(mark.sticker) ?: continue
            val row = mark.anchor?.let { visibleRows[it] }
            if (row == null && mark.anchor != null) continue
            val at = mark.position(mark.points.first(), bounds, row, layout.viewportStartOffset)
            Sticker(sticker, size = mark.stickerSize.dp, modifier = Modifier.offset {
                IntOffset((at.x - mark.stickerSize.dp.toPx() / 2).roundToInt(), (at.y - mark.stickerSize.dp.toPx() / 2).roundToInt())
            }.graphicsLayer { rotationZ = mark.rotation.toFloat() })
        }
        if (shelf && (tool == PEN || tool == ARRANGE)) {
            // Keep the source composed while dragging so the same finger can travel onto the chat.
            LazyRow(Modifier.align(Alignment.BottomStart).fillMaxWidth().alpha(if (dragging) 0f else 1f)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))) {
                items(WhitySticker.entries, key = { it.name }) { sticker ->
                    var cell by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    val key = "whity:" + sticker.name
                    Sticker(sticker, size = 44.dp, modifier = Modifier
                        .onGloballyPositioned { cell = it }
                        .clickable { onChooseSticker(key) }
                        .pointerInput(key) {
                            var cursor = Offset.Zero
                            fun update() {
                                val source = cell ?: return
                                val target = frame ?: return
                                if (!source.isAttached || !target.isAttached || bounds.width == 0 || bounds.height == 0) return
                                val at = target.localPositionOf(source, cursor)
                                draft = if (at.x in 0f..bounds.width.toFloat() && at.y in 0f..bounds.height.toFloat()) {
                                    ChatArt(listOf(ChatPoint((at.x * 1000 / bounds.width).roundToInt(), (at.y * 1000 / bounds.height).roundToInt())), key, stickerSize = shelfScale.roundToInt(), rotation = shelfRotation.degrees())
                                } else null
                            }
                            detectDragGesturesAfterLongPress(
                                onDragStart = { cursor = it; shelfScale = 60f; shelfRotation = 0f; dragging = true; update() },
                                onDrag = { move, _ -> move.consume(); cursor = move.position; update() },
                                onDragEnd = {
                                    draft?.let { send(it.anchored(list, keys, bounds)) }
                                    draft = null
                                    dragging = false
                                },
                                onDragCancel = { draft = null; dragging = false },
                            )
                        })
                }
            }
        }
    }
}
