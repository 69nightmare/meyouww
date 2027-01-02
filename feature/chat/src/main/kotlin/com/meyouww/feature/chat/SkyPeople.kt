package com.meyouww.feature.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.chat.ChatConversation
import com.meyouww.core.designsystem.component.MAX_CONTENT_WIDTH
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyBadge
import com.meyouww.core.designsystem.component.SkyField
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconTone
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.StickerMessage
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.component.liquidGlass
import com.meyouww.core.designsystem.component.snowLedge
import com.meyouww.core.designsystem.component.skyHalo
import com.meyouww.core.designsystem.component.skySurface
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/**
 * Your people in the Living Sky look: the title on the sky with search and one + (a friend or a group); the
 * closest person first on a larger rose glass with a way to call them; and everyone else on a card of glass,
 * with a ring in the colour of what you are to each other. As on the website (web/chat.mjs).
 */
@Composable
internal fun SkyPeopleScreen(
    conversations: List<ChatConversation>?,
    friends: List<Friend>,
    online: Set<String>,
    query: String,
    onQuery: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onNewGroup: () -> Unit,
    onManageFriends: () -> Unit,
    onPin: (ChatConversation) -> Unit,
) {
    var searching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(query.isNotBlank()) }
    com.meyouww.core.designsystem.scene.SkyBesideTitle()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = MAX_CONTENT_WIDTH)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 96.dp),
        ) {
            // The bar: "Your people" and the friends button.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp),
            ) {
                Text(
                    stringResource(R.string.people_title),
                    style = SkyType.h1.copy(shadow = skyHalo()),
                    color = SkyInk.onSky,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                PlainSkyIcon(SkyIcons.Search, stringResource(if (searching) R.string.people_search_close else R.string.people_sky_search)) {
                    searching = !searching
                    if (!searching) onQuery("")
                }
                Box {
                    var adding by remember { mutableStateOf(false) }
                    SkyIconButton(SkyIcons.Plus, stringResource(R.string.people_sky_add), { adding = true }, tone = SkyIconTone.Accent)
                    DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.people_sky_friends)) }, leadingIcon = { Icon(SkyIcons.AddPerson, null) }, onClick = {
                            adding = false
                            onManageFriends()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.people_sky_new_group)) }, leadingIcon = { Icon(SkyIcons.NewGroup, null) }, onClick = {
                            adding = false
                            onNewGroup()
                        })
                    }
                }
            }
            if (searching) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                SkyField(
                    value = query,
                    onValueChange = onQuery,
                    placeholder = stringResource(R.string.people_sky_search),
                    leading = SkyIcons.Search,
                    minHeight = 50.dp,
                    corner = 26.dp,
                    modifier = Modifier.padding(horizontal = 16.dp).focusRequester(focus),
                )
            }
            val list = conversations
            val term = query.trim()
            when {
                list == null -> WhityLoading(stringResource(R.string.chat_loading), Modifier.fillMaxWidth().padding(top = 32.dp))
                else -> {
                    val matches = peopleMatching(list, friends, term = term)
                    if (matches.isEmpty && term.isEmpty()) {
                        StickerMessage(
                            WhitySticker.DayWaitingAtTheDoor,
                            title = stringResource(R.string.people_empty_title),
                            body = stringResource(R.string.people_empty_body),
                            modifier = Modifier.padding(16.dp),
                        )
                    } else if (matches.isEmpty) {
                        Text(
                            stringResource(R.string.people_no_match),
                            style = SkyType.sm.copy(shadow = skyHalo()),
                            color = SkyInk.onSkySoft,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        )
                    }
                    Column(Modifier.padding(top = 4.dp)) {
                        // The newest pinned person is the closest one.
                        val closest = matches.chats.firstOrNull { (c, f) -> c.pinned && !c.isGroup && f != null }?.first?.id
                        matches.chats.forEach { (conversation, friend) ->
                            ChatCard(
                                conversation, friend, online = friend != null && friend.id in online, closest = conversation.id == closest,
                                onClick = { onOpenChat(conversation.id) }, onPin = { onPin(conversation) },
                            )
                        }
                        matches.newFriends.forEach { friend -> NewFriendCard(friend) { onStartChat(friend.id) } }
                    }
                }
            }
            // The lock line, under the chats.
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp),
            ) {
                Icon(SkyIcons.Lock, contentDescription = null, tint = SkyInk.onSkySoft, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(R.string.people_sky_e2ee),
                    style = SkyType.sm.copy(shadow = skyHalo()),
                    color = SkyInk.onSkySoft,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The green of "online": the same as the dot on a chat's header coin. */
internal val OnlineGreen = Color(0xFF2FA866)

/** An icon straight on the sky, in the sky's own ink. */
@Composable
internal fun PlainSkyIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = SkyInk.onSky, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp)) }
}

/** Their photo or letter in a ring of your relationship's colour; a green dot while they are here. */
@Composable
internal fun RingedCoin(name: String, id: String, tone: SkyTone?, photo: String?, size: Dp, icon: ImageVector? = null, online: Boolean = false) {
    val crayon = MeyouwwTheme.crayon
    val ring = when {
        tone == null -> crayon.edge
        crayon.isDark -> tone.ink()
        else -> crayon.pressShadowFor(tone.fill())
    }
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size).clip(CircleShape).background(tone?.fill() ?: crayon.card),
        ) {
            when {
                icon != null -> Icon(icon, contentDescription = null, tint = tone?.ink() ?: crayon.onFill, modifier = Modifier.size(size * 0.46f))
                photo != null -> PersonAvatar(name.take(1).uppercase(), id.hashCode(), size = size, photo = photo, tint = tone?.fill())
                else -> Text(name.take(1).uppercase(), style = SkyType.h2.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp), color = tone?.ink() ?: crayon.onFill)
            }
            Box(Modifier.matchParentSize().border(3.dp, ring, CircleShape))
        }
        if (online) OnlineDot(Modifier.align(Alignment.BottomEnd))
    }
}

/** A round 3D coin with an icon on it (.a3 with an icon). */
@Composable
internal fun IconCoin(icon: ImageVector, face: Color, size: Dp) {
    val crayon = MeyouwwTheme.crayon
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .skySurface(face, crayon.pressShadowFor(face), crayon.shadow, crayon.sunX * 0.5f, cornerRadius = size / 2, depth = 4.dp, lift = 6.dp, blur = 10.dp)
            .clearAndSetSemantics { },
    ) {
        Icon(icon, contentDescription = null, tint = if (face == crayon.card) MaterialTheme.colorScheme.onSurface else SkyInk.onPastel, modifier = Modifier.size(size * 0.42f))
    }
}

/** The name shown for a chat: my nickname for them, their name, or the group's. */
@Composable
private fun conversationName(conversation: ChatConversation, friend: Friend?): String =
    conversation.nickname?.ifBlank { null }
        ?: friend?.card?.name?.ifBlank { null }
        ?: conversation.peerName.ifBlank { stringResource(if (conversation.isGroup) R.string.group_default_name else R.string.chat_friend) }

/**
 * One chat on a card of glass: their coin in its ring, the name, what was said last, and on the right the time over
 * the unread count. The [closest] person has a larger rose card with the way to you two and to call them.
 * Press and hold to pin or unpin.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatCard(conversation: ChatConversation, friend: Friend?, online: Boolean, closest: Boolean, onClick: () -> Unit, onPin: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val name = conversationName(conversation, friend)
    var menu by remember { mutableStateOf(false) }
    var two by remember { mutableStateOf(false) }
    val pinLabel = stringResource(if (conversation.pinned) R.string.chat_unpin else R.string.contact_pin)
    val unread = conversation.unread > 0
    val tone = if (conversation.isGroup) SkyTone.Butter else friend?.let { skyLevelTone(it.levelValue) }
    val ink = if (closest) SkyTone.Pink.ink() else MaterialTheme.colorScheme.onSurface
    val soft = if (closest) ink else crayon.textSoft
    val radius = if (closest) 32.dp else 30.dp
    if (two && friend != null) LevelPerksSheet(name, friend, onDismiss = { two = false })
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = if (closest) 12.dp else 10.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (closest) Modifier.snowLedge(radius, 10f) else Modifier)
                .liquidGlass(radius, if (closest) SkyTone.Pink.fill().copy(alpha = if (crayon.isDark) 0.86f else 0.9f) else null)
                .clip(RoundedCornerShape(radius))
                .combinedClickable(
                    onClickLabel = stringResource(R.string.chat_list_open, name),
                    onLongClickLabel = pinLabel,
                    onLongClick = { menu = true },
                    onClick = onClick,
                )
                .padding(start = if (closest) 14.dp else 11.dp, end = 16.dp, top = if (closest) 18.dp else 10.dp, bottom = if (closest) 14.dp else 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RingedCoin(
                    name, conversation.peerId, tone, friend?.card?.avatar.takeIf { !conversation.isGroup }, if (closest) 62.dp else 50.dp,
                    icon = if (conversation.isGroup) SkyIcons.Group else null, online = online,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(name, style = if (closest) SkyType.h3 else SkyType.tt, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (conversation.muted) {
                            Icon(SkyIcons.Mute, contentDescription = stringResource(R.string.people_sky_muted), tint = soft, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (conversation.lastStatus != null) ListLight(conversation.lastStatus, name)
                        Text(
                            conversationPreview(conversation.lastText, conversation.lastKind, conversation.lastFromMe),
                            style = if (unread) SkyType.sb.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold) else SkyType.sb,
                            color = if (unread) ink else soft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (conversation.pinned) {
                            Icon(SkyIcons.Pin, contentDescription = stringResource(R.string.people_sky_pinned), tint = ink, modifier = Modifier.size(15.dp))
                        }
                        if (conversation.lastKind != null) {
                            Text(whenText(conversation.lastAt), style = SkyType.cap, color = ink, maxLines = 1)
                        }
                    }
                    if (unread) {
                        if (conversation.muted) MutedBadge(conversation.unread) else SkyBadge(conversation.unread)
                    }
                }
            }
            if (closest && friend != null) {
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val face = ink.copy(alpha = 0.13f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(face)
                            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.perks_open)) { two = true }.padding(horizontal = 12.dp),
                    ) {
                        Icon(SkyIcons.Heart, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                        Text(skyLevelLabel(friend), style = SkyType.cap.copy(fontSize = 15.sp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    com.meyouww.core.calls.CallCoins(friend.id, name, ink, face)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(pinLabel) }, onClick = {
                menu = false
                onPin()
            })
        }
    }
}

/** A muted chat's count: grey and flat, so it doesn't call for attention. */
@Composable
private fun MutedBadge(count: Int) {
    val crayon = MeyouwwTheme.crayon
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .drawBehind { drawRect(crayon.edge) }
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(if (count > 99) "99+" else count.toString(), style = SkyType.pill, color = Color.White)
    }
}

/** A friend you haven't chatted with yet: a flat card that says hi. */
@Composable
private fun NewFriendCard(friend: Friend, onClick: () -> Unit) {
    val card = friend.card
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .fillMaxWidth()
            .liquidGlass(30.dp)
            .clip(RoundedCornerShape(30.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.chat_list_open, card.name), onClick = onClick)
            .padding(start = 11.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    ) {
        RingedCoin(card.name, friend.id, skyLevelTone(friend.levelValue), card.avatar, 50.dp)
        Column(Modifier.weight(1f)) {
            Text(card.name, style = SkyType.tt, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.chat_list_empty_preview), style = SkyType.sb, color = MeyouwwTheme.crayon.textSoft)
        }
    }
}

/** "Girlfriend", "Best Friend": the relationship pill's words (without the emoji the other looks add). */
@Composable
internal fun skyLevelLabel(friend: Friend): String = when (friend.levelValue) {
    RelationshipLevel.Friend -> stringResource(R.string.chat_level_friend)
    RelationshipLevel.BestFriend -> stringResource(R.string.people_sky_best_friend)
    RelationshipLevel.Partner -> friend.label?.ifBlank { null } ?: stringResource(R.string.chat_level_partner_default)
}

internal fun skyLevelTone(level: RelationshipLevel): SkyTone = when (level) {
    RelationshipLevel.Partner -> SkyTone.Pink
    RelationshipLevel.BestFriend -> SkyTone.Lilac
    RelationshipLevel.Friend -> SkyTone.Mint
}

/** The board's time on a chat card: the time today, the weekday this week, else the date. */
@Composable
private fun whenText(at: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(at).atZone(zone)
    val today = LocalDate.now(zone)
    val day = time.toLocalDate()
    return when {
        day == today -> time.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        day.isAfter(today.minusDays(7)) -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        else -> day.format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
}
