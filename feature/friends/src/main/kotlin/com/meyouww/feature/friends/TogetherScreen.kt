package com.meyouww.feature.friends

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.messageRes
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.data.together.TogetherRepository
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonScreen
import com.meyouww.core.designsystem.component.PersonAvatar
import com.meyouww.core.designsystem.component.SkyButton
import com.meyouww.core.designsystem.component.SkyButtonTone
import com.meyouww.core.designsystem.component.SkyCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyPill
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.Sticker
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.component.ink
import com.meyouww.core.designsystem.component.liquidGlass
import com.meyouww.core.designsystem.component.skyHalo
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.Friend
import com.meyouww.core.model.Profile
import com.meyouww.core.model.RelationshipLevel
import com.meyouww.core.model.TogetherAll
import com.meyouww.core.model.TogetherDay
import com.meyouww.core.model.TogetherState
import com.meyouww.core.model.TogetherSummary
import com.meyouww.core.notifications.together.TogetherWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TogetherUiState(
    val name: String = "",
    val together: TogetherState? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    @param:StringRes val message: Int? = null,
    /** All my friends, and how long I have been with each. */
    val all: TogetherAll? = null,
    val friends: List<Friend> = emptyList(),
    val friend: Friend? = null,
    val me: Profile? = null,
    /** This phone may read its precise place, and also while meyouww is closed. */
    val precise: Boolean = false,
    val background: Boolean = false,
)

@HiltViewModel
class TogetherViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val together: TogetherRepository,
    private val friends: FriendsRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    private val local = MutableStateFlow(TogetherUiState())
    private var id: String? = null

    val state: StateFlow<TogetherUiState> = combine(local, friends.friends, profiles.profile) { s, list, me ->
        val friend = list?.firstOrNull { it.id == id }
        s.copy(name = friend?.card?.name.orEmpty(), friend = friend, friends = list.orEmpty(), me = me)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TogetherUiState())

    fun load(friendId: String) {
        id = friendId
        local.update { it.copy(precise = TogetherWorker.precise(context), background = TogetherWorker.background(context)) }
        viewModelScope.launch {
            if (friends.friends.value == null) friends.refreshFriends()
            read()
        }
    }

    private suspend fun read() {
        val friend = id ?: return
        val outcome = together.state(friend)
        local.update {
            when (outcome) {
                is Outcome.Success -> it.copy(together = outcome.value, loading = false)
                is Outcome.Failure -> it.copy(loading = false, message = if (it.together == null) outcome.error.messageRes() else it.message)
            }
        }
        // Switched on here before, perhaps while the phone was off.
        if (outcome is Outcome.Success && outcome.value.run { mine || everyone } && outcome.value.thisPhone && TogetherWorker.allowed(context)) TogetherWorker.start(context)
        (together.all() as? Outcome.Success)?.value?.let { all -> local.update { it.copy(all = all) } }
    }

    /** One yes for every friend, this one included even if it was left out before. */
    fun yes() = change { friend ->
        val outcome = together.everyone(true)
        if (outcome is Outcome.Success && outcome.value) {
            TogetherWorker.start(context)
            if (local.value.together?.run { everyone && !mine } == true) return@change together.set(friend, true)
        }
        outcome
    }

    /** With nobody any more, until I say yes again. */
    fun stop() = change { together.everyone(false) }

    /** Leaves this friend out, or takes them in again. */
    fun set(on: Boolean) = change {
        val outcome = together.set(it, on)
        if (on && outcome is Outcome.Success && outcome.value) TogetherWorker.start(context)
        outcome
    }

    fun forget() = change { together.forget(it) }

    /** Android asked, and the answer was no. */
    fun refused() = local.update { it.copy(message = R.string.together_refused, precise = TogetherWorker.precise(context), background = TogetherWorker.background(context)) }

    fun messageShown() = local.update { it.copy(message = null) }

    private fun change(block: suspend (String) -> Outcome<Boolean>) {
        val friend = id ?: return
        if (local.value.busy) return
        local.update { it.copy(busy = true, message = null, precise = TogetherWorker.precise(context), background = TogetherWorker.background(context)) }
        viewModelScope.launch {
            val message = when (val outcome = block(friend)) {
                is Outcome.Success -> if (outcome.value) null else R.string.together_failed
                is Outcome.Failure -> outcome.error.messageRes()
            }
            read()
            local.update { it.copy(busy = false, message = message) }
        }
    }
}

/**
 * The way to a yes: Android's question for the precise place first, then the one for "all the time", which has to be
 * explained. Returns what to do on a tap. Ask only after saying what it is for ([R.string.together_disclosure]).
 */
@Composable
internal fun rememberTogetherYes(onYes: () -> Unit, onRefused: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var askAlways by rememberSaveable { mutableStateOf(false) }
    val always = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Without "all the time" it stays switched on, and the screen says what is missing.
        onYes()
        if (!granted) onRefused()
    }
    val precise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        when {
            !TogetherWorker.precise(context) -> onRefused()
            !TogetherWorker.background(context) -> askAlways = true
            else -> onYes()
        }
    }
    if (askAlways) {
        ConfirmDialog(
            title = stringResource(R.string.together_always_title),
            body = stringResource(R.string.together_always_body, alwaysLabel(context)),
            confirmLabel = stringResource(R.string.together_always_go),
            onDismiss = { askAlways = false },
            onConfirm = {
                askAlways = false
                if (Build.VERSION.SDK_INT >= 29) always.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            },
        )
    }
    return {
        when {
            !TogetherWorker.precise(context) -> precise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            !TogetherWorker.background(context) -> askAlways = true
            else -> onYes()
        }
    }
}

/** How long two friends have been close to each other, and on which dates. Never where. */
@Composable
fun TogetherScreen(friendId: String, onBack: () -> Unit, onOpenFriend: (String) -> Unit = {}, viewModel: TogetherViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Also after coming back from Android's settings.
    LifecycleResumeEffect(friendId) {
        viewModel.load(friendId)
        onPauseOrDispose { }
    }
    var askForget by rememberSaveable { mutableStateOf(false) }
    val sayYes = rememberTogetherYes(onYes = { viewModel.yes() }, onRefused = viewModel::refused)

    CrayonScreen(title = stringResource(R.string.together_title), onBack = onBack) {
        TogetherPage(
            state = state,
            onYes = sayYes,
            onEveryone = { on -> if (on) sayYes() else viewModel.stop() },
            onSwitch = { on -> if (on && (!state.precise || !state.background)) sayYes() else viewModel.set(on) },
            onFix = {
                // Android asks for each only once or twice; after that only its settings can change it.
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
            onForget = { askForget = true },
            onRetry = { viewModel.load(friendId) },
            onMessageShown = viewModel::messageShown,
            onOpenFriend = onOpenFriend,
        )
    }
    if (askForget) {
        ConfirmDialog(
            title = stringResource(R.string.together_forget_title),
            body = stringResource(R.string.together_forget_body, state.name),
            confirmLabel = stringResource(R.string.together_forget),
            onDismiss = { askForget = false },
            onConfirm = { askForget = false; viewModel.forget() },
        )
    }
}

/** What this phone calls "Allow all the time". */
private fun alwaysLabel(context: Context): String =
    if (Build.VERSION.SDK_INT >= 30) context.packageManager.backgroundPermissionOptionLabel.toString() else context.getString(R.string.together_always_label)

@Composable
internal fun TogetherPage(
    state: TogetherUiState,
    onYes: () -> Unit,
    onEveryone: (Boolean) -> Unit,
    onSwitch: (Boolean) -> Unit,
    onFix: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
    onMessageShown: () -> Unit,
    onOpenFriend: (String) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
) {
    val crayon = MeyouwwTheme.crayon
    val name = state.name.ifBlank { stringResource(R.string.level_friend) }
    state.message?.let {
        SkyChip(stringResource(it), tone = SkyTone.Butter, onClick = onMessageShown, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    val together = state.together
    if (together == null) {
        if (state.loading) {
            WhityLoading(stringResource(R.string.together_loading), Modifier.fillMaxWidth().padding(top = 48.dp))
        } else {
            SkyButton(stringResource(R.string.together_retry), onRetry, tone = SkyButtonTone.Quiet)
        }
        return
    }
    val summary = remember(together, zone) { TogetherSummary(together.spans, zone) }
    val met = summary.days.isNotEmpty()
    Hero(state, together, summary, name, today)
    // Nobody is asked by a friend: each person says yes once, for all of them.
    if (!together.mine && !together.everyone) Ask(state.busy, onYes)
    if (together.mine) {
        when {
            !together.thisPhone -> Notice(R.string.together_other_phone, R.string.together_use_this, state.busy, onYes)
            !state.precise -> Notice(R.string.together_need_precise, R.string.together_open_settings, false, onFix)
            !state.background -> Notice(R.string.together_need_always, R.string.together_open_settings, false, onFix)
            !together.theirs -> Soft(stringResource(R.string.together_not_yet, name))
            together.myPhoneOk && !together.theirPhoneOk -> Soft(stringResource(R.string.together_their_phone, name))
        }
    }
    if (met) {
        Next(summary)
        Week(summary, today)
        Month(summary, today, zone)
    }
    Others(state, today, zone, onOpenFriend)
    SkyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (together.everyone || together.mine) {
            SwitchRow(
                title = stringResource(R.string.together_switch_all),
                detail = stringResource(R.string.together_switch_all_detail),
                checked = together.everyone,
                enabled = !state.busy,
                onCheckedChange = onEveryone,
            )
            SwitchRow(
                title = stringResource(R.string.together_switch, name),
                detail = stringResource(R.string.together_switch_detail),
                checked = together.mine,
                enabled = !state.busy,
                onCheckedChange = onSwitch,
            )
        }
        Text(stringResource(R.string.together_how), style = SkyType.sb, color = crayon.textSoft, modifier = Modifier.padding(vertical = 8.dp))
        if (met) {
            TextButton(onClick = onForget, enabled = !state.busy) { Text(stringResource(R.string.together_forget), style = SkyType.button, color = SkyInk.danger) }
        }
    }
}

/** A photo or letter in a ring, as on Your people. */
@Composable
private fun Coin(name: String, id: String, photo: String?, tone: SkyTone, size: Dp, modifier: Modifier = Modifier) {
    val edge = if (MeyouwwTheme.crayon.isDark) tone.ink() else MeyouwwTheme.crayon.pressShadowFor(tone.fill())
    Box(modifier.size(size).clip(CircleShape).background(tone.fill()), contentAlignment = Alignment.Center) {
        if (photo != null) {
            PersonAvatar(name.take(1).uppercase(), id.hashCode(), size = size, photo = photo, tint = tone.fill())
        } else {
            Text(name.take(1).uppercase(), style = SkyType.h1.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp), color = tone.ink())
        }
        Box(Modifier.matchParentSize().border(3.dp, edge, CircleShape))
    }
}

private fun toneOf(level: RelationshipLevel?): SkyTone = when (level) {
    RelationshipLevel.Partner -> SkyTone.Pink
    RelationshipLevel.BestFriend -> SkyTone.Lilac
    else -> SkyTone.Mint
}

/** The two of them, side by side while apart and overlapping while together, over all their hours. */
@Composable
private fun Hero(state: TogetherUiState, together: TogetherState, summary: TogetherSummary, name: String, today: LocalDate) {
    val tone = toneOf(state.friend?.levelValue)
    val ink = tone.ink()
    val met = summary.days.isNotEmpty()
    val gap by animateDpAsState(if (together.now) (-20).dp else 78.dp, if (LocalReducedMotion.current) snap() else spring(stiffness = Spring.StiffnessLow), label = "apart")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(34.dp, tone.fill().copy(alpha = if (MeyouwwTheme.crayon.isDark) 0.86f else 0.92f))
            .padding(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 14.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                val mine = state.me?.let { it.nickname ?: it.displayName }.orEmpty().ifBlank { "M" }
                Coin(mine, state.me?.id.orEmpty(), state.me?.avatarPath, SkyTone.Blue, 84.dp)
                Coin(name, state.friend?.id.orEmpty(), state.friend?.card?.avatar, tone, 84.dp)
            }
            // A dotted way between the two, which closes when they meet; the heart is on it either way.
            if (gap > 10.dp) {
                Canvas(Modifier.size(width = gap - 8.dp, height = 4.dp)) {
                    drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.1f, 9.dp.toPx())), alpha = 0.7f)
                }
            }
            Box(
                Modifier.offset(y = if (together.now) 32.dp else 0.dp).size(32.dp).clip(CircleShape).background(MeyouwwTheme.crayon.red),
                contentAlignment = Alignment.Center,
            ) { Icon(SkyIcons.Heart, contentDescription = null, tint = MeyouwwTheme.crayon.onRed, modifier = Modifier.size(18.dp)) }
        }
        val status = when {
            together.now -> R.string.together_now
            together.running -> R.string.together_counting
            else -> R.string.together_paused
        }
        Box(Modifier.padding(top = if (together.now) 18.dp else 14.dp, bottom = 6.dp)) {
            SkyPill(stringResource(status), tone = if (together.now) SkyTone.Mint else null, icon = if (together.now) SkyIcons.Heart else null)
        }
        if (!met) {
            Text(stringResource(R.string.together_none_yet), style = SkyType.h1, color = ink, modifier = Modifier.semantics { heading() })
            Text(stringResource(if (together.running) R.string.together_none_yet_body else R.string.together_start_body, name), style = SkyType.body, color = ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            return@Column
        }
        val spoken = lengthText(summary.total)
        Text(bigLength(summary.total), style = SkyType.big, color = ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading(); contentDescription = spoken })
        Text(stringResource(R.string.together_total, name), style = SkyType.body, color = ink)
        val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Max)) {
            Fact(stringResource(R.string.together_this_month), lengthText(summary.monthTotal(YearMonth.from(today))), ink, Modifier.weight(1f).fillMaxHeight())
            Fact(stringResource(R.string.together_days), pluralStringResource(R.plurals.together_days_count, summary.days.size, summary.days.size), ink, Modifier.weight(1f).fillMaxHeight())
            summary.longestDay?.let { Fact(stringResource(R.string.together_longest), lengthText(it.total), ink, Modifier.weight(1f).fillMaxHeight()) }
        }
        if (!together.now) summary.lastDay?.let {
            Text(if (it == today) stringResource(R.string.together_last_today) else stringResource(R.string.together_last, date.format(it)), style = SkyType.sm, color = ink, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun Fact(label: String, value: String, ink: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = 0.11f)).padding(horizontal = 11.dp, vertical = 10.dp)) {
        Text(value, style = SkyType.tt, color = ink)
        Text(label, style = SkyType.sm, color = ink)
    }
}

/** What it does, before anything is switched on: Android's permission questions come only after this. */
@Composable
private fun Ask(busy: Boolean, onYes: () -> Unit) {
    SkyCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised, spacing = 10.dp) {
        Text(stringResource(R.string.together_ask_title), style = SkyType.h2, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.together_ask_body), style = SkyType.sb)
        Text(stringResource(R.string.together_disclosure), style = SkyType.sb)
        SkyButton(stringResource(R.string.together_yes), onYes, block = true, loading = busy)
    }
}

@Composable
private fun Soft(text: String) = Text(text, style = SkyType.sm.copy(shadow = skyHalo()), color = SkyInk.onSkySoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))

@Composable
private fun Notice(@StringRes text: Int, @StringRes button: Int, busy: Boolean, onClick: () -> Unit) {
    SkyCard(modifier = Modifier.fillMaxWidth(), tone = SkyTone.Butter, spacing = 10.dp) {
        Text(stringResource(text), style = SkyType.sb, color = SkyInk.onPastel)
        SkyButton(stringResource(button), onClick, small = true, loading = busy)
    }
}

/** Something to look forward to: the next round number of hours. */
@Composable
private fun Next(summary: TogetherSummary) {
    val next = summary.milestone
    val ink = SkyTone.Butter.ink()
    SkyCard(modifier = Modifier.fillMaxWidth(), tone = SkyTone.Butter, padding = PaddingValues(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Sticker(WhitySticker.Love, size = 78.dp, decorative = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.together_next, lengthText(Duration.ofHours(next.hours))), style = SkyType.h3, color = ink)
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(10.dp).clip(CircleShape).background(ink.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(next.part.coerceAtLeast(0.04f)).clip(CircleShape).background(ink))
                }
                Text(stringResource(R.string.together_next_left, lengthText(next.left)), style = SkyType.sb, color = ink)
            }
        }
    }
}

/** The last seven dates as bars. */
@Composable
private fun Week(summary: TogetherSummary, today: LocalDate) {
    val crayon = MeyouwwTheme.crayon
    val locale = LocalLocale.current.platformLocale
    val week = remember(summary, today) { summary.week(today) }
    val sum = week.fold(Duration.ZERO) { a, b -> a + b.second }
    val most = week.maxOf { it.second }.coerceAtLeast(Duration.ofHours(1))
    SkyCard(modifier = Modifier.fillMaxWidth(), spacing = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.together_week), style = SkyType.h3, modifier = Modifier.weight(1f).semantics { heading() })
            Text(lengthText(sum), style = SkyType.tt)
        }
        Row(Modifier.fillMaxWidth().height(126.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            week.forEach { (date, length) ->
                val said = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(date) + ", " + lengthText(length)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                    modifier = Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = said },
                ) {
                    val part = length.toMinutes().toFloat() / most.toMinutes()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(if (length.isZero) 0.04f else part.coerceAtLeast(0.08f)).clip(RoundedCornerShape(10.dp))
                                .background(if (length.isZero) crayon.line else if (length == most) crayon.red else crayon.red.copy(alpha = 0.55f)),
                        )
                    }
                    Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(3), style = if (date == today) SkyType.cap else SkyType.hp, color = if (date == today) MaterialTheme.colorScheme.onSurface else crayon.textSoft)
                }
            }
        }
    }
}

/** The other friends, the longest first. A tap opens the page with them. */
@Composable
private fun Others(state: TogetherUiState, today: LocalDate, zone: ZoneId, onOpen: (String) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val rows = remember(state.all, state.friends, state.friend) {
        state.all?.friends.orEmpty().filter { it.id != state.friend?.id && (it.seconds > 0 || it.mine && it.theirs) }
            .mapNotNull { one -> state.friends.firstOrNull { it.id == one.id }?.let { it to one } }
    }
    if (rows.isEmpty()) return
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    SkyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(top = 14.dp, bottom = 6.dp), spacing = 2.dp) {
        Text(stringResource(R.string.together_others), style = SkyType.h3, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp).semantics { heading() })
        rows.forEach { (friend, one) ->
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(friend.id) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Coin(friend.card.name, friend.id, friend.card.avatar, toneOf(friend.levelValue), 46.dp)
                Column(Modifier.weight(1f)) {
                    Text(friend.card.name, style = SkyType.tt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val last = one.last?.let { runCatching { Instant.parse(it).atZone(zone).toLocalDate() }.getOrNull() }
                    Text(
                        when {
                            one.now -> stringResource(R.string.together_now)
                            last == null -> stringResource(R.string.together_none_yet)
                            last == today -> stringResource(R.string.together_last_today)
                            else -> stringResource(R.string.together_last, date.format(last))
                        },
                        style = SkyType.sb, color = crayon.textSoft,
                    )
                }
                Text(lengthText(one.total), style = SkyType.tt)
                Icon(SkyIcons.Next, contentDescription = null, tint = crayon.textSoft, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A month of dates, darker the longer they were together, and its times below. */
@Composable
private fun Month(summary: TogetherSummary, today: LocalDate, zone: ZoneId) {
    val crayon = MeyouwwTheme.crayon
    val locale = LocalLocale.current.platformLocale
    val latest = YearMonth.from(maxOf(today, summary.lastDay ?: today))
    val first = YearMonth.from(summary.firstDay ?: today)
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = latest.minusMonths(back.toLong())
    var picked by rememberSaveable(back) { mutableStateOf<String?>(null) }
    val days = remember(summary, month) { summary.month(month) }

    SkyCard(modifier = Modifier.fillMaxWidth(), spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + month.year,
                    style = SkyType.t,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                )
                Text(lengthText(summary.monthTotal(month)), style = SkyType.sb, color = crayon.textSoft)
            }
            if (month > first) SkyIconButton(SkyIcons.Back, stringResource(R.string.together_month_before), { back++ }, size = SkyIconSize.Small)
            if (back > 0) SkyIconButton(SkyIcons.Next, stringResource(R.string.together_month_after), { back-- }, size = SkyIconSize.Small, modifier = Modifier.padding(start = 6.dp))
        }
        val start = WeekFields.of(locale).firstDayOfWeek
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            repeat(7) { i ->
                Text(start.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale), style = SkyType.sm, color = crayon.textSoft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        val lead = (month.atDay(1).dayOfWeek.value - start.value + 7) % 7
        val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (week + List(7 - week.size) { null }).forEach { date ->
                    val day = date?.let { summary.days[it] }
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (date != null) DayCell(date, day, picked == date.toString(), today == date) { picked = if (picked == date.toString()) null else date.toString() }
                    }
                }
            }
        }
        val shown = days.filter { picked == null || it.date.toString() == picked }
        if (days.isEmpty()) Text(stringResource(R.string.together_month_empty), style = SkyType.sb, color = crayon.textSoft)
        shown.forEach { DayRow(it, zone, locale) }
    }
}

@Composable
private fun DayCell(date: LocalDate, day: TogetherDay?, picked: Boolean, today: Boolean, onClick: () -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val strength = when {
        day == null -> 0f
        day.total < Duration.ofHours(1) -> 0.28f
        day.total < Duration.ofHours(4) -> 0.5f
        day.total < Duration.ofHours(8) -> 0.75f
        else -> 1f
    }
    val label = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(date) + (day?.let { ", " + lengthText(it.total) } ?: "")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(if (picked) crayon.berryDeep else if (day != null) crayon.red.copy(alpha = strength) else Color.Transparent)
            .then(if (day != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = label; selected = picked },
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = if (day != null || today) SkyType.tt else SkyType.sb,
            color = if (picked || strength >= 0.75f) crayon.onRed else if (today && day == null) crayon.red else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DayRow(day: TogetherDay, zone: ZoneId, locale: Locale) {
    val crayon = MeyouwwTheme.crayon
    val context = LocalContext.current
    val time = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hma"), locale) }
    val date = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    fun clock(at: Instant) = time.format(at.atZone(zone))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) { }) {
        Column(Modifier.weight(1f)) {
            Text(date.format(day.date), style = SkyType.tt)
            Text(day.spans.joinToString(", ") { clock(it.start) + " – " + clock(it.end) }, style = SkyType.sb, color = crayon.textSoft)
        }
        Text(lengthText(day.total), style = SkyType.tt, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 60.dp))
    }
}

/** "5 h 30 min", "45 min", "126 h". */
@Composable
private fun lengthText(length: Duration): String {
    val hours = length.toHours().toInt()
    val minutes = (length.toMinutes() % 60).toInt()
    return when {
        hours == 0 -> stringResource(R.string.together_minutes, minutes)
        minutes == 0 || hours >= 100 -> stringResource(R.string.together_hours, hours)
        else -> stringResource(R.string.together_hours_minutes, hours, minutes)
    }
}

/** The same with its numbers large and the units small. */
@Composable
private fun bigLength(length: Duration): AnnotatedString {
    val words = lengthText(length)
    return buildAnnotatedString {
        Regex("[0-9]+|[^0-9]+").findAll(words).forEach { part ->
            if (part.value.first().isDigit()) append(part.value) else withStyle(SpanStyle(fontSize = 22.sp)) { append(part.value) }
        }
    }
}
