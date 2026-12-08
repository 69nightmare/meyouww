package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meyouww.core.chat.ChatGroupMember
import com.meyouww.core.chat.ChatMessage
import com.meyouww.core.chat.ChatRepository
import com.meyouww.core.chat.MemberReceipt
import com.meyouww.core.chat.PollState
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyButton
import com.meyouww.core.designsystem.component.SkyButtonTone
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyDivider
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Who has seen my messages, each message's info, and poll votes and timers. Everything here comes
// from receipts and votes that travel inside the encryption; the server never sees any of it.

/** The people of a chat by user ID: a group's members, or the one other person in a 1:1 chat. */
internal typealias ChatPeople = Map<String, ChatGroupMember>

/** My message's readers, earliest first. */
internal fun ChatMessage.readers(): List<Pair<String, MemberReceipt>> =
    receipts.filterValues { it.read }.toList().sortedBy { it.second.readAt ?: Long.MAX_VALUE }

/**
 * In a group, in place of the traffic light: the little round faces of whoever has seen my
 * message (up to three, then +N). Before anyone has, a small ring: hollow while it is still on its
 * way, filled once it reached everyone's phone. Tapping it opens the message's info.
 */
@Composable
internal fun SeenByFaces(message: ChatMessage, people: ChatPeople, ring: Color, ink: Color, onClick: (() -> Unit)?) {
    val readers = message.readers()
    val names = readers.map { (id, _) -> people[id]?.name?.ifBlank { null } ?: stringResource(R.string.chat_friend) }
    val description = if (readers.isEmpty()) {
        stringResource(R.string.chat_seen_by_nobody, statusWord(message))
    } else {
        stringResource(R.string.chat_seen_by_names, names.joinToString(", "))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        if (readers.isEmpty()) {
            val delivered = message.status == ChatRepository.STATUS_DELIVERED
            Box(
                Modifier
                    .size(12.dp)
                    .then(if (delivered) Modifier.background(ink.copy(alpha = 0.55f), CircleShape) else Modifier)
                    .border(1.5.dp, ink.copy(alpha = 0.7f), CircleShape),
            )
        } else {
            readers.take(MAX_FACES).forEachIndexed { i, (id, _) ->
                Box(if (i > 0) Modifier.overlapStart(5.dp) else Modifier) { Face(people[id], id, 18.dp, ring, ink) }
            }
            val more = readers.size - MAX_FACES
            if (more > 0) {
                Text(
                    "+$more",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = ink,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}

private const val MAX_FACES = 3

/** Tucks a face [by] under the one before it (the stack of readers). */
private fun Modifier.overlapStart(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx()
    layout((placeable.width - shift).coerceAtLeast(0), placeable.height) { placeable.placeRelative(-shift, 0) }
}

/**
 * A person's round face: a thin line in the time's colour (so a face the same colour as the
 * bubble still shows), then a gap in the bubble's colour so overlapping faces stay apart.
 */
@Composable
private fun Face(person: ChatGroupMember?, id: String, size: Dp, ring: Color, ink: Color) {
    PersonAvatar(
        initial = person?.name?.firstOrNull()?.uppercase() ?: "?",
        seed = id.hashCode(),
        size = size,
        photo = person?.avatar,
        modifier = Modifier
            .border(1.dp, ring, CircleShape)
            .padding(1.dp)
            .border(1.dp, ink.copy(alpha = 0.55f), CircleShape),
    )
}

/** The words under my latest message in a group: who has seen it, or how far it got. */
@Composable
internal fun seenByLabel(message: ChatMessage): String {
    val readers = message.readers().size
    return when {
        message.status == ChatRepository.STATUS_FAILED -> stringResource(R.string.chat_status_failed)
        readers > 0 && readers == message.receipts.size -> stringResource(R.string.chat_seen_by_all)
        readers > 0 -> pluralStringResource(R.plurals.chat_seen_by_count, readers, readers)
        else -> statusWord(message)
    }
}

@Composable
private fun statusWord(message: ChatMessage): String = when (message.status) {
    ChatRepository.STATUS_SENDING, ChatRepository.STATUS_WAITING -> stringResource(R.string.chat_status_sending)
    ChatRepository.STATUS_DELIVERED, ChatRepository.STATUS_READ -> stringResource(R.string.chat_status_delivered)
    ChatRepository.STATUS_FAILED -> stringResource(R.string.chat_status_failed)
    else -> stringResource(R.string.chat_status_sent)
}

/** "Today, 6:53 pm", "Yesterday, 9:10 pm" or "8 Dec, 6:53 pm". */
@Composable
internal fun receiptTime(at: Long): String {
    val zone = ZoneId.systemDefault()
    val moment = Instant.ofEpochMilli(at).atZone(zone)
    val day = moment.toLocalDate()
    val today = LocalDate.now(zone)
    val time = remember(at) { moment.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) }
    val date = when (day) {
        today -> stringResource(R.string.chat_day_today)
        today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
        else -> remember(at) { moment.format(DateTimeFormatter.ofPattern("d MMM")) }
    }
    return stringResource(R.string.chat_info_at, date, time)
}

/**
 * My message's info: when it was sent, who has seen it and when, who it reached and when, and
 * who it hasn't reached yet. In a 1:1 chat it is the one other person.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageInfoSheet(message: ChatMessage, people: ChatPeople, onDismiss: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    // A 1:1 message from before receipts kept times still knows how far it got.
    val receipts = message.receipts.ifEmpty {
        people.keys.singleOrNull()?.let { only ->
            when (message.status) {
                ChatRepository.STATUS_READ, ChatRepository.STATUS_DELIVERED -> mapOf(only to MemberReceipt(message.status))
                else -> mapOf(only to MemberReceipt())
            }
        }.orEmpty()
    }
    val seen = receipts.filterValues { it.read }.toList().sortedBy { it.second.readAt ?: Long.MAX_VALUE }
    val reached = receipts.filterValues { it.delivered && !it.read }.toList().sortedBy { it.second.deliveredAt ?: Long.MAX_VALUE }
    val waiting = receipts.filterValues { !it.delivered }.keys.toList()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.chat_info_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            // What the message was, as a quiet quote.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(crayon.line.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(previewText(message), style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.chat_info_sent, receiptTime(message.sentAt)), style = MaterialTheme.typography.labelMedium, color = crayon.textSoft)
            }
            when (message.status) {
                ChatRepository.STATUS_FAILED -> Text(stringResource(R.string.chat_info_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                ChatRepository.STATUS_SENDING, ChatRepository.STATUS_WAITING -> Text(stringResource(R.string.chat_info_sending), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            }
            InfoSection(stringResource(R.string.chat_info_seen_by))
            if (seen.isEmpty()) {
                Text(stringResource(R.string.chat_info_nobody_seen), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            }
            seen.forEach { (id, r) ->
                PersonLine(
                    id, people[id],
                    detail = r.readAt?.let { stringResource(R.string.chat_info_seen_at, receiptTime(it)) } ?: stringResource(R.string.chat_info_seen),
                    extra = r.deliveredAt?.takeIf { d -> r.readAt == null || d < r.readAt!! - 60_000 }?.let { stringResource(R.string.chat_info_delivered_at, receiptTime(it)) },
                )
            }
            if (reached.isNotEmpty()) {
                InfoSection(stringResource(R.string.chat_info_delivered_to))
                reached.forEach { (id, r) ->
                    PersonLine(id, people[id], detail = r.deliveredAt?.let { stringResource(R.string.chat_info_delivered_at, receiptTime(it)) } ?: stringResource(R.string.chat_info_delivered))
                }
            }
            if (waiting.isNotEmpty() && message.status != ChatRepository.STATUS_FAILED) {
                InfoSection(stringResource(R.string.chat_info_waiting))
                waiting.forEach { id -> PersonLine(id, people[id], detail = stringResource(R.string.chat_info_waiting_detail)) }
            }
            Text(stringResource(R.string.chat_info_receipts_note), style = MaterialTheme.typography.bodySmall, color = crayon.textSoft, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun InfoSection(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        SkyDivider()
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    }
}

/** One person in an info or votes list: their face, name, and a line about them. */
@Composable
private fun PersonLine(id: String, person: ChatGroupMember?, detail: String?, extra: String? = null, you: Boolean = false) {
    val crayon = MeyouwwTheme.crayon
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
    ) {
        PersonAvatar(person?.name?.firstOrNull()?.uppercase() ?: "?", id.hashCode(), size = 40.dp, photo = person?.avatar)
        Column(Modifier.weight(1f)) {
            Text(
                if (you) stringResource(R.string.group_member_you) else person?.name?.ifBlank { null } ?: person?.username ?: stringResource(R.string.chat_friend),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = crayon.textSoft)
            if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = crayon.textSoft)
        }
    }
}

/** Who voted for what: each choice with its count and the people who picked it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PollVotesSheet(question: String, poll: PollState, people: ChatPeople, myId: String?, onDismiss: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val counts = poll.counts()
    val now = pollNow(poll)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.group_poll_votes_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            pollTimeLine(poll, now, long = true)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft) }
            poll.options.forEachIndexed { i, option ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    SkyDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { heading() }) {
                        Text(option, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(pluralStringResource(R.plurals.group_poll_votes, counts[i], counts[i]), style = MaterialTheme.typography.labelLarge, color = crayon.textSoft)
                    }
                    val voters = poll.voters(i)
                    if (voters.isEmpty()) {
                        Text(stringResource(R.string.group_poll_no_votes), style = MaterialTheme.typography.bodySmall, color = crayon.textSoft)
                    }
                    voters.forEach { id -> PersonLine(id, people[id], detail = null, you = id == myId) }
                }
            }
        }
    }
}

/** For the poll's creator: when voting should close. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PollTimerSheet(poll: PollState, onDismiss: () -> Unit, onSet: (Long) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.group_poll_timer_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.group_poll_timer_note), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            pollTimeLine(poll, pollNow(poll), long = true)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                POLL_DURATIONS.forEach { (label, ms) ->
                    SkyChip(stringResource(label), onClick = { onSet(System.currentTimeMillis() + ms) })
                }
            }
            SkyButton(
                stringResource(R.string.group_poll_close_now),
                onClick = { onSet(System.currentTimeMillis()) },
                tone = SkyButtonTone.Danger,
                block = true,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** The timer choices, for a new poll and for one already sent. */
internal val POLL_DURATIONS: List<Pair<Int, Long>> = listOf(
    R.string.group_poll_15m to 15 * 60_000L,
    R.string.group_poll_1h to 60 * 60_000L,
    R.string.group_poll_6h to 6 * 60 * 60_000L,
    R.string.group_poll_1d to 24 * 60 * 60_000L,
    R.string.group_poll_3d to 3 * 24 * 60 * 60_000L,
    R.string.group_poll_1w to 7 * 24 * 60 * 60_000L,
)

/** The time now, ticking while a poll with a timer is open (and once more when it closes). */
@Composable
internal fun pollNow(poll: PollState): Long {
    val ends = poll.endsAt
    val now by produceState(System.currentTimeMillis(), ends) {
        while (true) {
            value = System.currentTimeMillis()
            if (ends == null || value >= ends) break
            delay(minOf(30_000L, ends - value + 50L))
        }
    }
    return now
}

/** "12 min left", "3 h 5 min left", "2 days left", or "Voting closed" (with the time when [long]). */
@Composable
internal fun pollTimeLine(poll: PollState, now: Long, long: Boolean = false): String? {
    val ends = poll.endsAt ?: return null
    if (now >= ends) return if (long) stringResource(R.string.group_poll_closed_at, receiptTime(ends)) else stringResource(R.string.group_poll_closed)
    if (long) return stringResource(R.string.group_poll_closes_at, receiptTime(ends))
    val minutes = ((ends - now + 59_999L) / 60_000L).toInt()
    return when {
        minutes < 60 -> stringResource(R.string.group_poll_left_min, minutes)
        minutes < 48 * 60 -> stringResource(R.string.group_poll_left_hours, minutes / 60, minutes % 60)
        else -> (minutes / (24 * 60)).let { pluralStringResource(R.plurals.group_poll_left_days, it, it) }
    }
}
