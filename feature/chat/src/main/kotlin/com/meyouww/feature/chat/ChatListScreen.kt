package com.meyouww.feature.chat

import com.meyouww.core.designsystem.component.PastelIcons
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meyouww.core.chat.ChatConversation
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CountBadge
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.SkyIcons
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import com.meyouww.core.designsystem.component.CrayonChip
import com.meyouww.core.designsystem.component.CrayonScreen
import com.meyouww.core.designsystem.component.CrayonTextField
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SectionTitle
import com.meyouww.core.designsystem.component.StickerMessage
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.pet.WhityBuddy
import com.meyouww.core.designsystem.pet.WhityReaction
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import java.text.DateFormat
import java.util.Date

/**
 * Friends and existing conversations share one entry point; all actions use the existing repositories.
 * Searching, adding a friend and requests live in a pop-up behind the + button, so the screen
 * opens straight onto the conversations.
 */
@Composable
fun ChatListScreen(
    onOpenChat: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onAddFriend: () -> Unit,
    onManageFriends: () -> Unit,
    viewModel: ChatListViewModel = hiltViewModel(),
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val friends by viewModel.friendList.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    com.meyouww.core.designsystem.theme.OnReconnect { viewModel.refresh() }
    var searching by rememberSaveable { mutableStateOf(false) }
    var makingGroup by rememberSaveable { mutableStateOf(false) }
    var listQuery by rememberSaveable { mutableStateOf("") }
    val listContext = LocalContext.current
    val pinLimit = stringResource(R.string.chat_pin_limit)
    val newGroup by viewModel.newGroup.collectAsStateWithLifecycle()
    val crayon = MeyouwwTheme.crayon
    // Made: open the new group's chat.
    LaunchedEffect(newGroup.openId) {
        val id = newGroup.openId ?: return@LaunchedEffect
        makingGroup = false
        viewModel.groupOpened()
        onOpenChat(id)
    }
    if (makingGroup) {
        PickFriendsDialog(
            title = stringResource(R.string.group_new),
            friends = friends.orEmpty(),
            confirm = stringResource(R.string.group_create),
            askName = true,
            busy = newGroup.busy,
            error = newGroup.error?.let { stringResource(it, newGroup.errorArg) },
            maxPick = GROUP_MAX - 1,
            onDismiss = {
                makingGroup = false
                viewModel.groupOpened()
            },
            onConfirm = { name, ids -> viewModel.createGroup(name, ids) },
        )
    }

    val online by viewModel.onlineFriends.collectAsStateWithLifecycle()
    if (crayon.living) {
        // Living Sky: your people laid out as their design board.
        SkyPeopleScreen(
            conversations = conversations,
            friends = friends.orEmpty(),
            online = online,
            query = listQuery,
            onQuery = { listQuery = it },
            onOpenChat = onOpenChat,
            onStartChat = onStartChat,
            onNewGroup = { makingGroup = true },
            onManageFriends = onManageFriends,
            onPin = { conversation ->
                viewModel.setPinned(conversation.id, !conversation.pinned) {
                    Toast.makeText(listContext, pinLimit, Toast.LENGTH_SHORT).show()
                }
            },
        )
        return
    }
    // Crayon and Pastel Whity: the same parts as Living Sky (online friends in green rings at the
    // top, the round "make a group" button at the bottom), drawn in this look.
    Box(Modifier.fillMaxSize()) {
    CrayonScreen(
        title = stringResource(R.string.people_title),
        trailing = {
            // Adding a friend is the + on Home; here the round button searches.
            RoundButton(
                fill = crayon.yellow,
                label = stringResource(if (searching) R.string.people_search_close else R.string.people_search_open),
                onClick = {
                    searching = !searching
                    if (!searching) listQuery = ""
                },
            ) {
                Icon(if (searching) PastelIcons.Close else PastelIcons.Search, contentDescription = null, tint = crayon.onFill)
            }
        },
    ) {
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            CrayonTextField(
                value = listQuery,
                onValueChange = { listQuery = it },
                label = stringResource(R.string.people_search_hint),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        } else {
            CrayonCard(modifier = Modifier.fillMaxWidth(), fill = crayon.peach, seed = 612) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.people_subtitle), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    // Heart eyes while a chat has something new; otherwise she watches (or naps at night).
                    WhityBuddy(width = 92.dp, idle = if (conversations.orEmpty().any { it.unread > 0 }) WhityReaction.Love else null, chatty = true)
                }
            }
        }
        if (!searching) OnlineCircles(conversations.orEmpty(), friends.orEmpty(), online, onOpenChat, onStartChat)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CrayonChip(stringResource(R.string.people_friends_requests), fill = crayon.bubblegum, onClick = onManageFriends)
        }
        SectionTitle(stringResource(R.string.people_conversations))
        val list = conversations
        if (list == null) {
            WhityLoading(stringResource(R.string.chat_loading), Modifier.fillMaxWidth().padding(top = 32.dp))
        } else {
            val term = listQuery.trim()
            val matches = peopleMatching(list, friends.orEmpty(), term = term)
            if (matches.isEmpty && term.isEmpty()) {
                StickerMessage(WhitySticker.DayWaitingAtTheDoor, title = stringResource(R.string.people_empty_title), body = stringResource(R.string.people_empty_body))
            } else if (matches.isEmpty) {
                Text(stringResource(R.string.people_no_match), style = MaterialTheme.typography.bodyMedium)
            }
            PeopleRows(
                matches,
                onOpenChat = onOpenChat,
                onStartChat = onStartChat,
                onPin = { conversation ->
                    viewModel.setPinned(conversation.id, !conversation.pinned) {
                        Toast.makeText(listContext, pinLimit, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        Text(stringResource(R.string.chat_list_e2ee), style = MaterialTheme.typography.bodySmall, color = crayon.textSoft)
        // Room under the last chat for the round button.
        Spacer(Modifier.height(64.dp))
    }
        // The round button: make a group.
        RoundButton(
            fill = crayon.bubblegum,
            label = stringResource(R.string.group_new),
            onClick = { makingGroup = true },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 16.dp),
        ) {
            Icon(SkyIcons.NewGroup, contentDescription = stringResource(R.string.group_new), tint = crayon.onFill, modifier = Modifier.size(28.dp))
        }
    }
}

/**
 * Crayon and Pastel Whity: only the friends who are online right now, as round faces in green
 * rings (as in Living Sky). Those with a chat come first. Nothing shows while nobody is online.
 */
@Composable
private fun OnlineCircles(
    conversations: List<ChatConversation>,
    friends: List<Friend>,
    online: Set<String>,
    onOpenChat: (String) -> Unit,
    onStartChat: (String) -> Unit,
) {
    val people = remember(conversations, friends, online) { onlinePeople(conversations, friends, online) }
    if (people.isEmpty()) return
    val onlineLabel = stringResource(R.string.chat_status_online)
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
    ) {
        people.forEach { (friend, conversation) ->
            val name = conversation?.nickname?.ifBlank { null } ?: friend.card.name
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .width(68.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = stringResource(R.string.chat_list_open, name), role = Role.Button) {
                        if (conversation != null) onOpenChat(conversation.id) else onStartChat(friend.id)
                    }
                    .padding(top = 4.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .border(3.dp, OnlineGreen, CircleShape)
                        .semantics { contentDescription = "$name, $onlineLabel" },
                ) {
                    PersonAvatar(name.take(1).uppercase(), friend.id.hashCode(), size = 54.dp, photo = friend.card.avatar)
                }
                Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Online friends, those I chat with first (in chat order), each with their chat if there is one. */
internal fun onlinePeople(conversations: List<ChatConversation>, friends: List<Friend>, online: Set<String>): List<Pair<Friend, ChatConversation?>> {
    val direct = conversations.filter { !it.isGroup }
    val chatByPeer = direct.associateBy { it.peerId }
    val order = direct.withIndex().associate { (i, c) -> c.peerId to i }
    return friends
        .filter { it.id in online }
        .sortedBy { order[it.id] ?: Int.MAX_VALUE }
        .map { it to chatByPeer[it.id] }
}

internal class PeopleMatches(
    val chats: List<Pair<ChatConversation, Friend?>>,
    val newFriends: List<Friend>,
) {
    val isEmpty get() = chats.isEmpty() && newFriends.isEmpty()
}

/** Conversations, then friends you haven't chatted with yet, filtered by name or @handle. */
internal fun peopleMatching(conversations: List<ChatConversation>, friends: List<Friend>, term: String): PeopleMatches {
    val byId = friends.associateBy { it.id }
    val withChat = conversations.mapTo(mutableSetOf()) { it.peerId }
    val chats = conversations.filter { conversation ->
        val person = byId[conversation.peerId]
        // peerName is the nickname when I gave one, so both names are searched.
        term.isEmpty() || conversation.peerName.contains(term, ignoreCase = true) ||
            person?.card?.name?.contains(term, ignoreCase = true) == true ||
            person?.card?.handle?.contains(term, ignoreCase = true) == true
    }.map { it to byId[it.peerId] }
    val newFriends = friends.filter { friend ->
        friend.id !in withChat && (term.isEmpty() || friend.card.name.contains(term, ignoreCase = true) ||
            friend.card.handle.contains(term, ignoreCase = true))
    }
    return PeopleMatches(chats, newFriends)
}

@Composable
private fun PeopleRows(
    matches: PeopleMatches,
    onOpenChat: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onPin: ((ChatConversation) -> Unit)? = null,
) {
    matches.chats.forEach { (conversation, friend) ->
        ConversationRow(conversation, friend, onClick = { onOpenChat(conversation.id) }, onPin = onPin?.let { pin -> { pin(conversation) } })
    }
    matches.newFriends.forEach { friend -> FriendChatRow(friend, onClick = { onStartChat(friend.id) }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(conversation: ChatConversation, friend: Friend?, onClick: () -> Unit, onPin: (() -> Unit)? = null) {
    // A nickname I gave wins over their own name.
    val name = conversation.nickname?.ifBlank { null }
        ?: friend?.card?.name?.ifBlank { null }
        ?: conversation.peerName.ifBlank { stringResource(if (conversation.isGroup) R.string.group_default_name else R.string.chat_friend) }
    var menu by remember { mutableStateOf(false) }
    val pinLabel = stringResource(if (conversation.pinned) R.string.chat_unpin else R.string.chat_pin)
    Box {
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
            text = { Text(pinLabel) },
            onClick = {
                menu = false
                onPin?.invoke()
            },
        )
    }
    CrayonCard(
        // Tap opens the chat; press and hold pins it to the top (or lets it go).
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).combinedClickable(
            onClickLabel = stringResource(R.string.chat_list_open, name),
            onLongClickLabel = pinLabel,
            onLongClick = { if (onPin != null) menu = true },
            onClick = onClick,
        ),
        seed = conversation.id.hashCode(),
        // Living Sky: unread chats float higher instead of being tinted.
        fill = if (conversation.unread > 0 && !MeyouwwTheme.crayon.living) MeyouwwTheme.crayon.blue.copy(alpha = 0.32f) else MaterialTheme.colorScheme.surface,
        level = if (conversation.unread > 0) CardLevel.Raised else CardLevel.Normal,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PersonAvatar(name.take(1).uppercase(), conversation.peerId.hashCode(), size = 48.dp, photo = friend?.card?.avatar)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    // Tap for what this relationship lets you do (as in Living Sky).
                    if (friend != null && !conversation.isGroup) LevelTag(friend, name)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (conversation.lastStatus != null) ListLight(conversation.lastStatus, name)
                    Text(
                        conversationPreview(conversation.lastText, conversation.lastKind, conversation.lastFromMe),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeyouwwTheme.crayon.textSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conversation.lastKind != null) {
                    Text(
                        (if (conversation.pinned) "📌 " else "") + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(conversation.lastAt)),
                        style = MaterialTheme.typography.labelSmall,
                    )
                } else if (conversation.pinned) {
                    Text("📌", style = MaterialTheme.typography.labelSmall)
                }
                CountBadge(conversation.unread)
            }
        }
    }
    }
}

@Composable
private fun FriendChatRow(friend: Friend, onClick: () -> Unit) {
    val card = friend.card
    CrayonCard(
        modifier = Modifier.fillMaxWidth(),
        seed = friend.id.hashCode(),
        onClick = onClick,
        onClickLabel = stringResource(R.string.chat_list_open, card.name),
        level = CardLevel.Flat,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PersonAvatar(card.initial, friend.id.hashCode(), size = 48.dp, photo = card.avatar)
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.chat_list_empty_preview), style = MaterialTheme.typography.bodyMedium, color = MeyouwwTheme.crayon.textSoft)
            }
        }
    }
}
