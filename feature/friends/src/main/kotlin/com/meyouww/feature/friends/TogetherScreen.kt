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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.messageRes
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.together.TogetherRepository
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonScreen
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
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.component.WhityLoading
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.TogetherDay
import com.meyouww.core.model.TogetherState
import com.meyouww.core.model.TogetherSummary
import com.meyouww.core.notifications.together.TogetherWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

data class TogetherUiState(
    val name: String = "",
    val together: TogetherState? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    @param:StringRes val message: Int? = null,
    /** This phone may read its precise place, and also while meyouww is closed. */
    val precise: Boolean = false,
    val background: Boolean = false,
)

@HiltViewModel
class TogetherViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val together: TogetherRepository,
    private val friends: FriendsRepository,
) : ViewModel() {
    private val local = MutableStateFlow(TogetherUiState())
    private var id: String? = null

    val state: StateFlow<TogetherUiState> = combine(local, friends.friends) { s, list ->
        s.copy(name = list?.firstOrNull { it.id == id }?.card?.name.orEmpty())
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
        if (outcome is Outcome.Success && outcome.value.mine && outcome.value.thisPhone && TogetherWorker.allowed(context)) TogetherWorker.start(context)
    }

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

/** How long two friends have been close to each other, and on which dates. Never where. */
@Composable
fun TogetherScreen(friendId: String, onBack: () -> Unit, viewModel: TogetherViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Also after coming back from Android's settings.
    LifecycleResumeEffect(friendId) {
        viewModel.load(friendId)
        onPauseOrDispose { }
    }
    var askAlways by rememberSaveable { mutableStateOf(false) }
    var askForget by rememberSaveable { mutableStateOf(false) }

    val always = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Without "all the time" it stays switched on, and the screen says what is missing.
        viewModel.set(true)
        if (!granted) viewModel.refused()
    }
    val precise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        when {
            !TogetherWorker.precise(context) -> viewModel.refused()
            !TogetherWorker.background(context) -> askAlways = true
            else -> viewModel.set(true)
        }
    }
    fun switchOn() = when {
        !TogetherWorker.precise(context) -> precise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        !TogetherWorker.background(context) -> askAlways = true
        else -> { viewModel.set(true); Unit }
    }

    CrayonScreen(title = stringResource(R.string.together_title), onBack = onBack) {
        TogetherPage(
            state = state,
            onSwitch = { on -> if (on) switchOn() else viewModel.set(false) },
            onFix = {
                // Android asks for each only once or twice; after that only its settings can change it.
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
            onForget = { askForget = true },
            onRetry = { viewModel.load(friendId) },
            onMessageShown = viewModel::messageShown,
        )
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
    onSwitch: (Boolean) -> Unit,
    onFix: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
    onMessageShown: () -> Unit,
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
    if (summary.days.isNotEmpty() || together.running) Total(together, summary, name, today)
    // Something keeps this phone from counting.
    if (together.mine) {
        when {
            !together.thisPhone -> Notice(R.string.together_other_phone, R.string.together_use_this, state.busy) { onSwitch(true) }
            !state.precise -> Notice(R.string.together_need_precise, R.string.together_open_settings, false, onFix)
            !state.background -> Notice(R.string.together_need_always, R.string.together_open_settings, false, onFix)
            together.running && together.myPhoneOk && !together.theirPhoneOk ->
                Text(stringResource(R.string.together_their_phone, name), style = SkyType.sm, color = SkyInk.onSkySoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    if (!together.mine) Ask(together, name, state.busy) { onSwitch(true) }
    if (summary.days.isNotEmpty()) Month(summary, today, zone)
    SkyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (together.mine) {
            SwitchRow(
                title = stringResource(R.string.together_switch),
                detail = stringResource(if (together.theirs) R.string.together_both_on else R.string.together_waiting, name),
                checked = true,
                enabled = !state.busy,
                onCheckedChange = onSwitch,
            )
        }
        Text(stringResource(R.string.together_how), style = SkyType.sb, color = crayon.textSoft, modifier = Modifier.padding(vertical = 8.dp))
        if (summary.days.isNotEmpty()) {
            TextButton(onClick = onForget, enabled = !state.busy) { Text(stringResource(R.string.together_forget), style = SkyType.button, color = Color(0xFF8E1B1B)) }
        }
    }
}

/** What it does, before anything is switched on: Android's permission questions come only after this. */
@Composable
private fun Ask(together: TogetherState, name: String, busy: Boolean, onYes: () -> Unit) {
    SkyCard(modifier = Modifier.fillMaxWidth(), tone = SkyTone.Pink, level = CardLevel.Raised, spacing = 10.dp) {
        Text(
            stringResource(if (together.theirs) R.string.together_asked_title else R.string.together_intro_title, name),
            style = SkyType.h2,
            color = SkyInk.onPastel,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.together_intro, name), style = SkyType.sb, color = SkyInk.onPastel)
        Text(stringResource(R.string.together_disclosure), style = SkyType.sb, color = SkyInk.onPastel)
        SkyButton(stringResource(if (together.theirs) R.string.together_yes else R.string.together_ask, name), onYes, block = true, loading = busy)
    }
}

@Composable
private fun Notice(@StringRes text: Int, @StringRes button: Int, busy: Boolean, onClick: () -> Unit) {
    SkyCard(modifier = Modifier.fillMaxWidth(), tone = SkyTone.Butter, spacing = 10.dp) {
        Text(stringResource(text), style = SkyType.sb, color = SkyInk.onPastel)
        SkyButton(stringResource(button), onClick, small = true, loading = busy)
    }
}

@Composable
private fun Total(together: TogetherState, summary: TogetherSummary, name: String, today: LocalDate) {
    SkyCard(modifier = Modifier.fillMaxWidth(), tone = SkyTone.Pink, level = CardLevel.Raised, spacing = 6.dp) {
        val status = when {
            together.now -> R.string.together_now
            together.running -> R.string.together_counting
            else -> R.string.together_paused
        }
        SkyPill(stringResource(status), tone = if (together.now) SkyTone.Mint else null, icon = if (together.now) SkyIcons.Heart else null)
        if (summary.days.isEmpty()) {
            Text(stringResource(R.string.together_none_yet), style = SkyType.h2, color = SkyInk.onPastel)
            Text(stringResource(R.string.together_none_yet_body, name), style = SkyType.sb, color = SkyInk.onPastel)
        } else {
            Text(lengthText(summary.total), style = SkyType.h1, color = SkyInk.onPastel, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.together_total, name), style = SkyType.sb, color = SkyInk.onPastel)
            val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Fact(stringResource(R.string.together_this_month), lengthText(summary.monthTotal(YearMonth.from(today))), Modifier.weight(1f))
                Fact(stringResource(R.string.together_days), pluralStringResource(R.plurals.together_days_count, summary.days.size, summary.days.size), Modifier.weight(1f))
            }
            summary.longestDay?.let {
                Text(stringResource(R.string.together_longest, date.format(it.date), lengthText(it.total)), style = SkyType.sm, color = SkyInk.onPastel)
            }
            if (!together.now) summary.lastDay?.let {
                Text(stringResource(R.string.together_last, date.format(it)), style = SkyType.sm, color = SkyInk.onPastel)
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(MaterialTheme.shapes.medium).background(Color.White.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, style = SkyType.sm, color = SkyInk.onPastel)
        Text(value, style = SkyType.tt, color = SkyInk.onPastel)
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
