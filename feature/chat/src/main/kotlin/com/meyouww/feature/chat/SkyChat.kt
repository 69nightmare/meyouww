package com.meyouww.feature.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyField
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyPill
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.Sticker
import com.meyouww.core.designsystem.component.WhityPacks
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.skyGlass
import com.meyouww.core.designsystem.component.snowLedge
import com.meyouww.core.designsystem.component.skySurface
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel

/*
 * The chat in the Living Sky look, as on its design boards: a glass header, glass day chips,
 * round bubbles (yours pink, theirs the card) with one tight corner, a glass composer, and the
 * "Send Riya something" sheet with its tiles and stickers.
 */

/** The board's chat header (.hd): back, their coin with the online dot, name and relationship, "tap for more", search. */
@Composable
internal fun SkyChatHeader(
    name: String,
    peer: Friend?,
    peerId: String?,
    muted: Boolean,
    online: Boolean,
    status: String?,
    groupSubtitle: String?,
    onBack: () -> Unit,
    onSheet: () -> Unit,
    onSearch: () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp)
            .snowLedge(36.dp, 10f)
            .skyGlass(36.dp, crayon.card, crayon.hardShadow, crayon.shadow, crayon.sunX)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        SkyIconButton(SkyIcons.Back, stringResource(R.string.chat_back), onBack, size = SkyIconSize.Small)
        // Their coin, name and relationship: tap for the relationship, profile and chat options.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .clickable(enabled = peerId != null, onClickLabel = stringResource(R.string.chat_open_menu), role = Role.Button, onClick = onSheet),
        ) {
            Box {
                if (groupSubtitle != null) {
                    IconCoin(SkyIcons.Group, SkyTone.Butter.fill(), 44.dp)
                } else {
                    PersonAvatar(name.take(1).uppercase(), (peerId ?: name).hashCode(), size = 44.dp, photo = peer?.avatar, tint = peer?.let { skyLevelTone(it.levelValue).fill() })
                }
                if (online) OnlineDot(Modifier.align(Alignment.BottomEnd))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        name,
                        style = SkyType.tt,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    if (peer != null && groupSubtitle == null) SkyLevelPill(peer, name)
                }
                val tap = stringResource(if (muted) R.string.chat_sky_muted_tap else R.string.chat_sky_tap)
                Text(
                    listOfNotNull(groupSubtitle ?: status, tap).joinToString(" · "),
                    style = SkyType.sb,
                    color = crayon.textSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        com.meyouww.core.calls.CallButtons(peerId, name, groupSubtitle != null)
        SkyIconButton(SkyIcons.Search, stringResource(R.string.chat_search), onSearch, size = SkyIconSize.Small)
    }
}

/** The green "online" dot on a coin's corner, ringed in the card colour. */
@Composable
internal fun OnlineDot(modifier: Modifier = Modifier) {
    val crayon = MeyouwwTheme.crayon
    Box(
        modifier
            .size(14.dp)
            .background(crayon.card, CircleShape)
            .padding(2.5.dp)
            .background(Color(0xFF2FA866), CircleShape)
            .clearAndSetSemantics { },
    )
}

/** The board's glass day chip (.dchip): "Today", "Only you and Riya can read this chat", group notes. */
@Composable
internal fun SkyDayChip(text: String, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val crayon = MeyouwwTheme.crayon
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .padding(bottom = 2.dp)
                .skySurface(crayon.card.copy(alpha = 0.86f), crayon.hardShadow, Color.Transparent, 0f, cornerRadius = 999.dp, depth = 2.dp, belly = false)
                .clip(RoundedCornerShape(999.dp))
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = crayon.textSoft, modifier = Modifier.size(14.dp))
            Text(text, style = SkyType.pill.copy(lineHeight = 18.sp), color = crayon.textSoft, textAlign = TextAlign.Center)
        }
    }
}

/**
 * A bubble's face (.bb): yours pink, theirs the card, with a tight bottom corner on the sender's
 * side. In a run from one person the top corner on that side is tight too ([first] is false), so
 * the run reads as one block. A small edge and a short shadow, so bubbles close together don't
 * smudge into each other.
 */
@Composable
internal fun Modifier.skyBubble(mine: Boolean, first: Boolean = true): Modifier {
    val crayon = MeyouwwTheme.crayon
    val night = crayon.isDark
    val fill = skyBubbleFace(mine)
    val edge = if (!mine) crayon.hardShadow else if (night) NightBubble.edge else crayon.pressShadowFor(fill)
    val tight = 6.dp
    return this.then(if (night) Modifier.moonRim() else Modifier).skySurface(
        fill = fill,
        edge = edge,
        shadow = crayon.shadow.copy(alpha = crayon.shadow.alpha * 0.6f),
        sunX = crayon.sunX * 0.3f,
        cornerRadius = 20.dp,
        depth = 2.dp,
        lift = 3.dp,
        blur = 6.dp,
        belly = night,
        bottomStart = if (!mine) tight else null,
        bottomEnd = if (mine) tight else null,
        topStart = if (!mine && !first) tight else null,
        topEnd = if (mine && !first) tight else null,
    )
}

/** Your message box at night: berry, with light words. The web's are the same (--mine-a in web/sky.css). */
private object NightBubble {
    val face = Color(0xFF7D294F)
    val edge = Color(0xFF3A0F25)
    val ink = Color(0xFFFFEEF4)
    val soft = Color(0xFFF0BFD0)
}

/** The moon stands above the messages: their upper edge catches its light. */
private fun Modifier.moonRim(): Modifier = drawWithContent {
    drawContent()
    val line = 1.2.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0x8CCDD8FF), 0.45f to Color(0x14CDD8FF), 1f to Color.Transparent),
        topLeft = Offset(line / 2, line / 2), size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(19.dp.toPx()), style = Stroke(line),
    )
}

/** What a bubble is filled with. */
@Composable
internal fun skyBubbleFace(mine: Boolean): Color {
    val crayon = MeyouwwTheme.crayon
    return if (!mine) crayon.card else if (crayon.isDark) NightBubble.face else SkyTone.Pink.fill()
}

/** Text colours in a bubble: on your pink, the pastel ink; on theirs, the card's. */
@Composable
internal fun skyBubbleInk(mine: Boolean): Color = if (mine) (if (MeyouwwTheme.crayon.isDark) NightBubble.ink else SkyInk.onPastel) else MaterialTheme.colorScheme.onSurface

/** The meta line's colour (.mt): the board's soft cocoa on your pink, the card's soft text on theirs. */
@Composable
internal fun skyMetaInk(mine: Boolean): Color = if (mine) (if (MeyouwwTheme.crayon.isDark) NightBubble.soft else Color(0xFF6B5560)) else MeyouwwTheme.crayon.textSoft

/** A quoted message inside a bubble (.qt): a berry bar on the left, who wrote it in bold, and what it said. */
@Composable
internal fun SkyQuote(who: String, text: String, ink: Color) {
    val onBerry = ink == NightBubble.ink
    Row(
        Modifier
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = if (onBerry) 0.14f else 0.5f))
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (onBerry) NightBubble.soft else SkyInk.berryOnPink))
        Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(who, style = SkyType.pill.copy(lineHeight = 16.sp), color = if (onBerry) NightBubble.soft else SkyInk.berryOnPink, maxLines = 1)
            Text(text, style = SkyType.body.copy(fontSize = 14.sp, lineHeight = 19.sp), color = if (onBerry || ink == SkyInk.onPastel) ink else Color(0xFF33263A), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A wallpaper in the chat, as on the board: the picture in a bubble, then when and how it went. */
@Composable
internal fun SkyWallpaperBubble(
    mine: Boolean,
    picture: ImageBitmap?,
    title: String,
    meta: String,
    onOpen: (() -> Unit)?,
    status: (@Composable () -> Unit)? = null,
) {
    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .skyBubble(mine)
                .clip(RoundedCornerShape(22.dp))
                .then(if (onOpen != null) Modifier.clickable(onClickLabel = stringResource(R.string.chat_wp_view), role = Role.Button, onClick = onOpen) else Modifier)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 196.dp, height = 112.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SkyTone.Blue.fill()),
            ) {
                if (picture != null) {
                    Image(picture, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text("🎨", fontSize = 28.sp, modifier = Modifier.semantics { contentDescription = title })
                        Text(stringResource(R.string.chat_wp_not_here), style = SkyType.sm, color = SkyInk.onPastel, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.align(Alignment.End).padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    meta,
                    style = SkyType.pill.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, lineHeight = 16.sp),
                    color = skyMetaInk(mine),
                )
                status?.invoke()
            }
        }
    }
}

/**
 * The traffic light in the Living Sky look: three lamps in a small glossy capsule, the current one
 * lit and glowing (red = not delivered yet, yellow = delivered, green = read), the others dimmed but
 * still showing their colour so you can tell which is which on any sky. [lamps] is colour to lit.
 */
@Composable
internal fun SkyDeliveryLight(lamps: List<Pair<Color, Boolean>>, label: String, color: Color, error: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF2A2238))
                .padding(horizontal = 4.dp, vertical = 3.dp),
        ) {
            lamps.forEach { (lamp, on) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (on) 12.dp else 8.dp)
                        .background(if (on) lamp.copy(alpha = 0.35f) else Color.Transparent, CircleShape),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(if (on) lamp else lamp.copy(alpha = 0.32f), CircleShape),
                    ) {
                        // A tiny shine on the lit lamp.
                        if (on) {
                            Box(
                                Modifier
                                    .padding(start = 1.5.dp, top = 1.5.dp)
                                    .size(2.5.dp)
                                    .background(Color.White.copy(alpha = 0.85f), CircleShape),
                            )
                        }
                    }
                }
            }
        }
        if (label.isNotEmpty()) {
            Text(
                label,
                style = SkyType.pill.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, lineHeight = 16.sp),
                color = if (error) MeyouwwTheme.crayon.onError else color,
            )
        }
    }
}

/** The board's composer (.cmp): a glass capsule with the pink +, the message well (stickers inside it), and the round mic or send. */
@Composable
internal fun SkyComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    onPencil: (() -> Unit)?,
    onFocused: () -> Unit,
    trayOpen: Boolean,
    onPlus: () -> Unit,
    onStickers: () -> Unit,
    action: @Composable () -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    val hint = stringResource(R.string.chat_message_hint)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .snowLedge(36.dp, 10f)
            .skyGlass(36.dp, crayon.card, crayon.hardShadow, crayon.shadow, crayon.sunX)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 3.dp),
    ) {
        SkyIconButton(
            SkyIcons.Plus,
            stringResource(R.string.chat_attach),
            onPlus,
            size = SkyIconSize.Small,
            tone = if (crayon.isDark) com.meyouww.core.designsystem.component.SkyIconTone.Berry else com.meyouww.core.designsystem.component.SkyIconTone.Pink,
            modifier = Modifier.graphicsLayer { rotationZ = if (trayOpen) 45f else 0f },
        )
        SkyField(
            value = text,
            onValueChange = onTextChange,
            placeholder = hint,
            singleLine = false,
            maxLines = 5,
            minHeight = 48.dp,
            corner = 24.dp,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            trailing = {
                Icon(
                    SkyIcons.Smile,
                    contentDescription = stringResource(R.string.chat_sky_stickers),
                    tint = crayon.textSoft,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onStickers)
                        .padding(4.dp),
                )
            },
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 5.dp)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .semantics { contentDescription = hint },
        )
        if (onPencil != null) {
            SkyIconButton(SkyIcons.Pencil, stringResource(R.string.chat_draw_here), onPencil, size = SkyIconSize.Small)
        }
        action()
    }
}

/** One tile in the chat-actions sheet (.tl): an icon over a short name, on a pastel. */
internal class SkyTrayTile(val label: String, val icon: ImageVector, val tone: SkyTone, val onClick: () -> Unit)

/**
 * The board's chat-actions sheet (.sh3): "Send Riya something", a grid of tiles (photo, file,
 * doodle, wallpaper, alarm, reminder, or a poll in a group), the sticker packs and their
 * stickers, and a line about where things go. [extra] holds anything more (her phone's sound).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SkyChatTray(
    title: String,
    tiles: List<SkyTrayTile>,
    hint: String,
    onSticker: (WhitySticker) -> Unit,
    onPlace: (WhitySticker) -> Unit,
    onDismiss: () -> Unit,
    drag: StickerDrag? = null,
    onDropped: () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val crayon = MeyouwwTheme.crayon
    // While a sticker is carried to the chat the tray is see-through. It stays: the finger's drag belongs to it.
    val carrying = drag?.sticker != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (carrying) Color.Transparent else crayon.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = if (carrying) Color.Transparent else androidx.compose.material3.BottomSheetDefaults.ScrimColor,
        modifier = Modifier.graphicsLayer { alpha = if (carrying) 0f else 1f },
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp)))
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 26.dp)
                .navigationBarsPadding(),
        ) {
            Text(title, style = SkyType.h3, modifier = Modifier.padding(bottom = 10.dp).semantics { heading() })
            tiles.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Max)) {
                    row.forEach { tile ->
                        SkyCard(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            tone = tile.tone,
                            padding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                            corner = 22.dp,
                            onClick = tile.onClick,
                            onClickLabel = tile.label,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Icon(tile.icon, contentDescription = null, tint = SkyInk.onPastel, modifier = Modifier.size(24.dp))
                                Text(tile.label, style = SkyType.cap.copy(fontSize = 13.sp, lineHeight = 16.sp), color = SkyInk.onPastel, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            // Stickers: a chip per pack, then that pack's stickers four to a row.
            val packs = WhityPacks.all
            var selected by rememberSaveable { mutableStateOf(packs.first().first) }
            val current = packs.firstOrNull { it.first == selected }?.second ?: packs.first().second
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.chat_sky_stickers), style = SkyType.t, modifier = Modifier.padding(end = 2.dp).semantics { heading() })
                packs.forEach { (pack, _) ->
                    SkyChip(stringResource(WhityPacks.title(pack)), selected = pack == selected, height = 34.dp, onClick = { selected = pack })
                }
            }
            Text(stringResource(R.string.chat_sticker_gesture), style = SkyType.hp, modifier = Modifier.padding(top = 6.dp))
            current.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sticker ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Sticker(
                                sticker,
                                size = 72.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .pickSticker(sticker, drag, stringResource(sticker.label), stringResource(R.string.chat_place_sticker), onPlace = { onPlace(sticker) }, onDropped = onDropped, onPick = { onSticker(sticker) }),
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(hint, style = SkyType.hp, color = crayon.textSoft, modifier = Modifier.padding(top = 8.dp))
            extra()
        }
    }
}

/**
 * A text message with its time (and receipt) tucked in after the last line when it fits there,
 * the way a short "Okay" stays one line high; otherwise the time sits under the text on the right.
 */
@Composable
internal fun TextWithMeta(text: String, ink: Color, meta: @Composable () -> Unit, mentions: com.meyouww.core.chat.GroupMentions) {
    // The text's layout, read while measuring (Text reports it as it measures).
    val lines = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
    androidx.compose.ui.layout.Layout(
        content = {
            LinkedText(text, ink, mentions = mentions, onTextLayout = { lines[0] = it })
            meta()
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val body = measurables[0].measure(loose)
        val stamp = measurables[1].measure(loose)
        val gap = 8.dp.roundToPx()
        val result = lines[0]
        val last = result?.let { it.lineCount - 1 }
        // Only beside a last line running the same way as the screen (not under right-to-left text).
        val sameWay = result != null && last != null &&
            (result.getParagraphDirection(result.getLineStart(last)) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl) ==
            (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl)
        val lastWidth = if (result != null && last != null) kotlin.math.ceil(result.getLineRight(last) - result.getLineLeft(last)).toInt() else body.width
        val inline = sameWay && lastWidth + gap + stamp.width <= constraints.maxWidth
        if (inline) {
            val width = maxOf(body.width, lastWidth + gap + stamp.width).coerceIn(constraints.minWidth, constraints.maxWidth)
            val height = maxOf(body.height, stamp.height)
            layout(width, height) {
                body.placeRelative(0, 0)
                stamp.placeRelative(width - stamp.width, height - stamp.height)
            }
        } else {
            val width = maxOf(body.width, stamp.width).coerceIn(constraints.minWidth, constraints.maxWidth)
            val height = body.height + stamp.height
            layout(width, height) {
                body.placeRelative(0, 0)
                stamp.placeRelative(width - stamp.width, body.height)
            }
        }
    }
}
