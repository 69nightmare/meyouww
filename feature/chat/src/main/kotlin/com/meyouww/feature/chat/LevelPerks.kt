package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyPill
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel

/**
 * The relationship pill in the Living Sky look ("Girlfriend", "Best Friend", "Friend"). Tap it to
 * see what that level lets the two of you do for each other. [tone] overrides the level's colour.
 */
@Composable
internal fun SkyLevelPill(friend: Friend, name: String, tone: SkyTone? = skyLevelTone(friend.levelValue)) {
    var open by rememberSaveable(friend.id) { mutableStateOf(false) }
    val label = skyLevelLabel(friend)
    SkyPill(
        label,
        tone = tone,
        // Not the pill's own onClick: that one grows to 48 dp and would make the card taller.
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClickLabel = stringResource(R.string.perks_open), role = Role.Button) { open = true },
    )
    if (open) LevelPerksSheet(name, friend, onDismiss = { open = false })
}

/**
 * The same pill in the Crayon and Pastel Whity looks: a small tag in the level's colour
 * (pink for a girlfriend / boyfriend, lilac for a best friend, mint for a friend). Tap it for
 * what that level allows. [fill] overrides the colour (the chat header uses the chat's mood).
 */
@Composable
internal fun LevelTag(friend: Friend, name: String, text: String = crayonLevelLabel(friend), fill: Color = skyLevelTone(friend.levelValue).fill()) {
    var open by rememberSaveable(friend.id) { mutableStateOf(false) }
    val crayon = MeyouwwTheme.crayon
    val shape = RoundedCornerShape(10.dp)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = crayon.onFill,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .then(if (crayon.classic) Modifier.border(1.5.dp, crayon.outline, shape) else Modifier)
            .clickable(onClickLabel = stringResource(R.string.perks_open), role = Role.Button) { open = true }
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
    if (open) LevelPerksSheet(name, friend, onDismiss = { open = false })
}

/** "Friend", "Best Friend 💛" or "Girlfriend 💗", as the Crayon and Pastel looks write it. */
@Composable
internal fun crayonLevelLabel(friend: Friend): String = when (friend.levelValue) {
    RelationshipLevel.Friend -> stringResource(R.string.chat_level_friend)
    RelationshipLevel.BestFriend -> stringResource(R.string.chat_level_bestie)
    RelationshipLevel.Partner -> stringResource(R.string.chat_level_partner, friend.label?.ifBlank { null } ?: stringResource(R.string.chat_level_partner_default))
}

/** What each level allows, as the server's privilege table (20261108140000_privilege_tiers) sets it. */
private data class Perk(val icon: ImageVector, val title: Int, val detail: Int, val allowed: Boolean)

private fun perksOf(level: RelationshipLevel): List<Perk> {
    val close = level.allowsAutomatic
    val partner = level.isPartner
    return listOf(
        Perk(SkyIcons.Heart, R.string.perks_chat, R.string.perks_chat_detail, true),
        Perk(SkyIcons.Wallpaper, R.string.perks_wallpaper, if (partner) R.string.perks_wallpaper_auto else R.string.perks_wallpaper_ask, partner),
        Perk(SkyIcons.Alarm, R.string.perks_alarm, if (close) R.string.perks_alarm_auto else R.string.perks_alarm_ask, close),
        Perk(SkyIcons.Calendar, R.string.perks_reminder, if (close) R.string.perks_reminder_auto else R.string.perks_reminder_ask, close),
        Perk(SkyIcons.Bell, R.string.perks_sound, if (partner) R.string.perks_sound_yes else R.string.perks_sound_no, partner),
    )
}

/**
 * What this relationship lets the two of you do for each other. Built from the shared card and
 * button, so it takes the look that's on (Crayon, Pastel Whity or Living Sky).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LevelPerksSheet(name: String, friend: Friend, onDismiss: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    if (crayon.living) {
        BondSheet(name, friend, onDismiss)
        return
    }
    val level = friend.levelValue
    val tone = skyLevelTone(level).fill()
    RisingSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (crayon.living) crayon.card else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp)))
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.perks_title, name),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                if (crayon.living) SkyPill(skyLevelLabel(friend), tone = skyLevelTone(level)) else LevelBadge(crayonLevelLabel(friend), tone)
            }
            Text(stringResource(R.string.perks_intro), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            perksOf(level).forEachIndexed { i, perk ->
                val fill = if (perk.allowed) tone else MaterialTheme.colorScheme.surface
                val ink = if (perk.allowed) crayon.onFill else MaterialTheme.colorScheme.onSurface
                CrayonCard(
                    modifier = Modifier.fillMaxWidth(),
                    fill = fill,
                    contentColor = ink,
                    seed = 900 + i,
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(36.dp).background(if (perk.allowed) crayon.card else crayon.blue, CircleShape),
                        ) {
                            Icon(perk.icon, contentDescription = null, tint = crayon.onFill, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(perk.title), style = MaterialTheme.typography.titleMedium, color = ink)
                            Text(stringResource(perk.detail), style = MaterialTheme.typography.bodyMedium, color = if (perk.allowed) ink.copy(alpha = 0.8f) else crayon.textSoft)
                        }
                        Icon(
                            if (perk.allowed) SkyIcons.Check else SkyIcons.Lock,
                            contentDescription = stringResource(if (perk.allowed) R.string.perks_yes else R.string.perks_not_yet),
                            tint = if (perk.allowed) ink else crayon.textSoft,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Text(stringResource(R.string.perks_footer, name), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            CrayonButton(stringResource(R.string.perks_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The level's name on its colour, not tappable (inside the sheet itself). */
@Composable
private fun LevelBadge(text: String, fill: Color) {
    val crayon = MeyouwwTheme.crayon
    val shape = RoundedCornerShape(10.dp)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = crayon.onFill,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .then(if (crayon.classic) Modifier.border(1.5.dp, crayon.outline, shape) else Modifier)
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}
