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

private fun ChatArt.anchored(list: LazyListState, keys: Set<String>, height: Int): ChatArt {
    val layout = list.layoutInfo
    val y = points.first().y * height / 1000f
    val row = layout.visibleItemsInfo.filter { (it.key as? String) in keys }.minByOrNull {
        val top = it.offset - layout.viewportStartOffset
        maxOf(top - y, y - top - it.size, 0f)
    } ?: layout.visibleItemsInfo.firstOrNull { it.key == "e2ee" }
    val delta = row?.let { ((y - it.offset + layout.viewportStartOffset) * 1000 / height).roundToInt() } ?: 0
    return copy(anchor = row?.key as? String, offset = delta.coerceIn(-10000, 10000))
}

/** No pointer handler while reading: links, long presses and scrolling reach the underlying chat. */
@Composable
internal fun ChatArtLayer(
    marks: List<ChatArt>,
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
    val input = if (tool == null) Modifier else Modifier.pointerInput(tool, list) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (size.width == 0 || size.height == 0) return@awaitEachGesture
            fun point(at: Offset) = ChatPoint(
                (at.x * 1000 / size.width).roundToInt().coerceIn(0, 1000),
                (at.y * 1000 / size.height).roundToInt().coerceIn(0, 1000),
            )
            val points = mutableListOf(point(down.position))
            val stamp = tool.takeUnless { it == PEN }
            draft = ChatArt(points.toList(), stamp)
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
                draft = ChatArt(points.toList(), stamp)
                finished = !move.pressed
            } while (!finished)
            if (finished && end.x in 0f..size.width.toFloat() && end.y in 0f..size.height.toFloat()) {
                send(ChatArt(points.toList(), stamp).anchored(list, keys, size.height))
            }
            draft = null
        }
    }
    var frame by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragging by remember(tool) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { frame = it }.clipToBounds().onSizeChanged { bounds = it }.then(input)) {
        val layout = list.layoutInfo
        val offsets = layout.visibleItemsInfo.associate { it.key to (it.offset - layout.viewportStartOffset) }
        val all = if (draft == null) marks else marks + requireNotNull(draft)
        fun shift(mark: ChatArt): Float? {
            val anchor = mark.anchor ?: return 0f
            val top = offsets[anchor] ?: return if (anchor == "e2ee" || anchor in messageKeys) null else 0f
            return top + (mark.offset - mark.points.first().y) * bounds.height / 1000f
        }
        Canvas(Modifier.fillMaxSize()) {
            val color = Color(0xFFBE326C)
            val width = 3.dp.toPx()
            for (mark in all) {
                if (mark.sticker != null) continue
                val dy = shift(mark) ?: continue
                var previous: Offset? = null
                for (p in mark.points) {
                    val at = Offset(p.x * size.width / 1000f, p.y * size.height / 1000f + dy)
                    val from = previous
                    if (from == null) drawCircle(color, width / 2, at)
                    else drawLine(color, from, at, width, StrokeCap.Round)
                    previous = at
                }
            }
        }
        for (mark in all) {
            val sticker = stickerFor(mark.sticker) ?: continue
            val dy = shift(mark) ?: continue
            val p = mark.points.first()
            Sticker(sticker, size = 60.dp, modifier = Modifier.offset {
                IntOffset((p.x * bounds.width / 1000f - 30.dp.toPx()).roundToInt(), (p.y * bounds.height / 1000f + dy - 30.dp.toPx()).roundToInt())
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
                                    draft?.let { send(it.anchored(list, keys, bounds.height)) }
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
