package com.meyouww.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.messageRes
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkySwitch
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.ChangeResult
import com.meyouww.core.model.ContactPermissions
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel
import com.meyouww.core.model.WallpaperMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What they may do on this phone. Each switch is saved on its own, at once. */
internal data class BondState(val permissions: ContactPermissions? = null, val saving: Boolean = false, val message: Int? = null)

@HiltViewModel
internal class BondViewModel @Inject constructor(private val repo: FriendsRepository) : ViewModel() {
    private val _state = MutableStateFlow(BondState())
    val state: StateFlow<BondState> = _state.asStateFlow()
    private var id: String? = null

    fun load(contact: String) {
        if (id != contact) _state.value = BondState()
        id = contact
        viewModelScope.launch {
            when (val got = repo.permissions(contact)) {
                is Outcome.Success -> _state.update { it.copy(permissions = got.value?.permissions, message = if (got.value == null) R.string.bond_unavailable else null) }
                is Outcome.Failure -> _state.update { it.copy(message = got.error.messageRes()) }
            }
        }
    }

    fun set(changes: JsonObject) {
        val contact = id ?: return
        val now = _state.value.permissions ?: return
        _state.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            when (val done = repo.updatePermissions(contact, changes, now.version)) {
                is Outcome.Success -> _state.update {
                    val said = when (done.value.result) {
                        ChangeResult.Ok -> null
                        ChangeResult.NeedsNotifications -> R.string.bond_needs_notifications
                        else -> R.string.bond_changed
                    }
                    it.copy(saving = false, permissions = done.value.permissions ?: it.permissions, message = said)
                }
                is Outcome.Failure -> _state.update { it.copy(saving = false, message = done.error.messageRes()) }
            }
            if (_state.value.message != null) repo.permissions(contact).let { if (it is Outcome.Success) _state.update { s -> s.copy(permissions = it.value?.permissions ?: s.permissions) } }
        }
    }
}

/** One thing they may do here: its switch, and what turning it changes on the server. */
internal class Allow(val icon: ImageVector, val tone: SkyTone, val title: Int, val detail: Int, val on: (ContactPermissions) -> Boolean, val change: ((Boolean) -> JsonObject)?)

/** The same four as on the website (web/contact.mjs). [Allow.change] is null where your relationship doesn't have it. */
internal fun allowances(level: RelationshipLevel): List<Allow> {
    val partner = level == RelationshipLevel.Partner
    val close = level != RelationshipLevel.Friend
    return listOf(
        Allow(
            SkyIcons.Wallpaper, SkyTone.Blue, R.string.bond_wallpaper, if (partner) R.string.bond_wallpaper_auto else R.string.bond_wallpaper_ask,
            { if (partner) it.mode == WallpaperMode.Auto else it.mode == WallpaperMode.Ask },
            { on -> buildJsonObject { put("wallpaper_mode", if (partner) (if (on) WallpaperMode.Auto else WallpaperMode.Ask).wire else (if (on) WallpaperMode.Ask else WallpaperMode.Never).wire) } },
        ),
        Allow(
            SkyIcons.Alarm, SkyTone.Peach, R.string.perks_alarm, if (close) R.string.bond_alarm_auto else R.string.bond_alarm_ask,
            { if (close) it.alarmAuto else it.alarmRequests }, { on -> buildJsonObject { put(if (close) "alarm_auto" else "alarm_requests", on) } },
        ),
        Allow(SkyIcons.Calendar, SkyTone.Mint, R.string.perks_reminder, R.string.bond_reminder, { it.reminderSuggestions }, { on -> buildJsonObject { put("reminder_suggestions", on) } }),
        Allow(
            SkyIcons.Sound, SkyTone.Lilac, R.string.perks_sound, if (partner) R.string.bond_sound else R.string.bond_sound_no,
            { partner && it.ringerAllowed }, if (partner) ({ on -> buildJsonObject { put("ringer_allowed", on) } }) else null,
        ),
    )
}

/** "You and Riya": the two of you, and four switches for what they may do on this phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BondSheet(name: String, friend: Friend, onDismiss: () -> Unit, onMore: (() -> Unit)? = null, viewModel: BondViewModel = hiltViewModel()) {
    val crayon = MeyouwwTheme.crayon
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(friend.id) { viewModel.load(friend.id) }
    RisingSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = crayon.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { SheetGrip() },
    ) { BondContent(name, friend, state, viewModel::set, onMore) }
}

/** The little bar at the top of a sheet. */
@Composable
internal fun SheetGrip() {
    Box(Modifier.padding(top = 12.dp, bottom = 12.dp).size(width = 40.dp, height = 4.dp).background(MeyouwwTheme.crayon.edge.copy(alpha = 0.6f), RoundedCornerShape(2.dp)))
}

@Composable
internal fun BondContent(name: String, friend: Friend, state: BondState, onChange: (JsonObject) -> Unit, onMore: (() -> Unit)?) {
    val crayon = MeyouwwTheme.crayon
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 22.dp).navigationBarsPadding(),
    ) {
        Row(Modifier.padding(bottom = 12.dp)) {
            Box(Modifier.size(68.dp).clip(CircleShape).background(SkyTone.Blue.fill()).border(3.dp, SkyTone.Blue.ink(), CircleShape), contentAlignment = Alignment.Center) {
                Icon(SkyIcons.Heart, contentDescription = null, tint = SkyTone.Blue.ink(), modifier = Modifier.size(28.dp))
            }
            Box(Modifier.offset(x = (-14).dp).background(crayon.card, CircleShape).padding(3.dp)) {
                RingedCoin(name, friend.id, skyLevelTone(friend.levelValue), friend.card.avatar, 68.dp)
            }
        }
        Text(stringResource(R.string.perks_title, name), style = SkyType.h2, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(skyLevelLabel(friend), style = SkyType.body, color = crayon.textSoft)
        Text(
            stringResource(R.string.bond_can, name), style = SkyType.h3, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.Start).padding(start = 6.dp, top = 18.dp, bottom = 10.dp).semantics { heading() },
        )
        SheetLines {
            val list = allowances(friend.levelValue)
            list.forEachIndexed { i, allow ->
                val now = state.permissions
                val on = now != null && allow.on(now)
                val change = allow.change
                val ready = now != null && !state.saving && change != null
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
                        .toggleable(on, enabled = ready, role = Role.Switch) { value -> change?.let { onChange(it(value)) } }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(allow.tone.fill()), contentAlignment = Alignment.Center) {
                        Icon(if (change == null) SkyIcons.Lock else allow.icon, contentDescription = null, tint = allow.tone.ink(), modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(allow.title), style = SkyType.tt, color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(allow.detail), style = SkyType.sb, color = crayon.textSoft)
                    }
                    SkySwitch(on, enabled = ready)
                }
                if (i < list.lastIndex) HorizontalDivider(color = crayon.line)
            }
        }
        state.message?.let { Text(stringResource(it), style = SkyType.sb, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)) }
        Text(stringResource(R.string.bond_same, name), style = SkyType.sb, color = crayon.textSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 14.dp))
        if (onMore != null) SheetButton(stringResource(R.string.bond_more), onMore)
    }
}
