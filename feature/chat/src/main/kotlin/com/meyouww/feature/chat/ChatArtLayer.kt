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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListItemInfo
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

internal const val PEN = "pen"
internal const val ERASER = "eraser"
internal const val SCROLL_CHAT = "scroll"

internal data class SentMark(val id: String, val art: ChatArt)

/** The original ink follows the bubble even when the toolbar or keyboard changes viewport height. */
private fun ChatArt.position(p: ChatPoint, size: IntSize, row: LazyListItemInfo?, start: Int): Offset {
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

private fun nearStroke(at: Offset, points: List<Offset>, radius: Float): Boolean {
    var a = points.first()
    for (b in points) {
        val d = b - a
        val t = if (d == Offset.Zero) 0f else (((at.x - a.x) * d.x + (at.y - a.y) * d.y) / d.getDistanceSquared()).coerceIn(0f, 1f)
        if ((at - (a + d * t)).getDistanceSquared() <= radius * radius) return true
        a = b
    }
    return false
}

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
@Composable
internal fun ChatArtLayer(
    shared: List<SentMark>,
    pending: List<ChatArt>,
    ink: Int,
    width: Int,
    onErase: (ChatArt) -> Unit,
    onRemoveShared: (String) -> Unit,
    messageKeys: Set<String>,
    list: LazyListState,
    tool: String?,
    onSend: (ChatArt) -> Unit,
    onChooseSticker: (String) -> Unit,
) {
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var draft by remember(tool) { mutableStateOf<ChatArt?>(null) }
    val send by rememberUpdatedState(onSend)
    val keys by rememberUpdatedState(messageKeys)
    val latestPending by rememberUpdatedState(pending)
    val latestShared by rememberUpdatedState(shared)
    val erase by rememberUpdatedState(onErase)
    val removeShared by rememberUpdatedState(onRemoveShared)
    val input = if (tool == null || tool == SCROLL_CHAT) Modifier else Modifier.pointerInput(tool, list, ink, width) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (size.width == 0 || size.height == 0) return@awaitEachGesture
            fun point(at: Offset) = ChatPoint(
                (at.x * 1000 / size.width).roundToInt().coerceIn(0, 1000),
                (at.y * 1000 / size.height).roundToInt().coerceIn(0, 1000),
            )
            if (tool == ERASER) {
                fun hit(mark: ChatArt, at: Offset): Boolean {
                    val layout = list.layoutInfo
                    val row = layout.visibleItemsInfo.firstOrNull { it.key == mark.anchor }
                    if (row == null && mark.anchor != null) return false
                    val positions = mark.points.map { mark.position(it, size, row, layout.viewportStartOffset) }
                    val radius = if (mark.sticker == null) (10 + mark.width / 2).dp.toPx() else 30.dp.toPx()
                    return nearStroke(at, positions, radius)
                }
                val erased = mutableSetOf<ChatArt>()
                fun eraseAt(at: Offset) {
                    latestPending.lastOrNull { it !in erased && hit(it, at) }?.let { erased += it; erase(it) }
                }
                eraseAt(down.position)
                var moved = false
                while (true) {
                    val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (move.isConsumed) break
                    move.consume()
                    if ((move.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) eraseAt(move.position)
                    if (!move.pressed) {
                        if (!moved && erased.isEmpty()) latestShared.lastOrNull { hit(it.art, move.position) }?.let { removeShared(it.id) }
                        break
                    }
                }
                return@awaitEachGesture
            }
            val points = mutableListOf(point(down.position))
            val stamp = tool.takeUnless { it == PEN }
            draft = ChatArt(points.toList(), stamp, color = ink, width = width)
            var end = down.position
            var finished = false
            do {
                val event = awaitPointerEvent()
                val move = event.changes.firstOrNull { it.id == down.id } ?: break
                if (move.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break
                end = move.position
                move.consume()
                val next = point(end)
                if (stamp != null) points[0] = next
                else if (points.last() != next) {
                    // Preserve the whole stroke on long gestures while bounding the wire payload.
                    if (points.size >= ChatArt.MAX_POINTS) {
                        val sampled = points.filterIndexed { index, _ -> index % 2 == 0 }
                        points.clear()
                        points.addAll(sampled)
                    }
                    points.add(next)
                }
                draft = ChatArt(points.toList(), stamp, color = ink, width = width)
                finished = !move.pressed
            } while (!finished)
            if (finished && end.x in 0f..size.width.toFloat() && end.y in 0f..size.height.toFloat()) {
                send(ChatArt(points.toList(), stamp, color = ink, width = width).anchored(list, keys, size))
            }
            draft = null
        }
    }
    var frame by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragging by remember(tool) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { frame = it }.clipToBounds().onSizeChanged { bounds = it }.then(input)) {
        val layout = list.layoutInfo
        val visibleRows = layout.visibleItemsInfo.associateBy { it.key }
        val all = remember(shared, pending, draft) { shared.map { it.art } + pending + listOfNotNull(draft) }
        Canvas(Modifier.fillMaxSize()) {
            for (mark in all) {
                if (mark.sticker != null) continue
                val row = mark.anchor?.let { visibleRows[it] }
                if (row == null && mark.anchor != null) continue
                val color = Color(mark.color)
                val line = mark.width.dp.toPx()
                var previous: Offset? = null
                for (p in mark.points) {
                    val at = mark.position(p, bounds, row, layout.viewportStartOffset)
                    val from = previous
                    if (from == null) drawCircle(color, line / 2, at)
                    else drawLine(color, from, at, line, StrokeCap.Round)
                    previous = at
                }
            }
        }
        for (mark in all) {
            val sticker = stickerFor(mark.sticker) ?: continue
            val row = mark.anchor?.let { visibleRows[it] }
            if (row == null && mark.anchor != null) continue
            val at = mark.position(mark.points.first(), bounds, row, layout.viewportStartOffset)
            Sticker(sticker, size = 60.dp, modifier = Modifier.offset {
                IntOffset((at.x - 30.dp.toPx()).roundToInt(), (at.y - 30.dp.toPx()).roundToInt())
            })
        }
        if (tool == PEN) {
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
                                    ChatArt(listOf(ChatPoint((at.x * 1000 / bounds.width).roundToInt(), (at.y * 1000 / bounds.height).roundToInt())), key)
                                } else null
                            }
                            detectDragGesturesAfterLongPress(
                                onDragStart = { cursor = it; dragging = true; update() },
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
