package com.meyouww.feature.settings

import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.SkyButtonTone
import com.meyouww.core.designsystem.component.SkyButton
import com.meyouww.core.designsystem.component.LocalFlatCards
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.chat.BackupInfo
import com.meyouww.core.chat.BackupResult
import com.meyouww.core.chat.BackupState
import com.meyouww.core.chat.ChatBackup
import com.meyouww.core.chat.ChatRepository
import com.meyouww.core.chat.DriveAccess
import com.meyouww.core.chat.RestoreResult
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.notifications.chat.ChatBackupWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/** A line to show under the backup buttons: a string and what goes into it. */
data class BackupMessage(val res: Int, val args: List<Any> = emptyList(), val error: Boolean = false)

data class BackupUi(
    /** What is in Google Drive (null: none, or not looked yet; see [looked]). */
    val inDrive: BackupInfo? = null,
    val looked: Boolean = false,
    val busy: Boolean = false,
    val message: BackupMessage? = null,
)

/**
 * The chat backup card in Settings and the "bring your chats back?" question on a new phone.
 * Everything that needs Google Drive first asks Google for the person's OK; the first time,
 * that opens Google's own consent screen.
 */
@HiltViewModel
class BackupViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backup: ChatBackup,
    private val auth: AuthRepository,
    private val chat: ChatRepository,
) : ViewModel() {
    val accountEmail: String? get() = auth.currentEmail()

    private enum class Action { Look, BackUp, Restore, Nightly, Delete }

    val state: StateFlow<BackupState> = backup.state

    private val _ui = MutableStateFlow(BackupUi())
    val ui: StateFlow<BackupUi> = _ui.asStateFlow()

    /** Google's consent screen to launch, when it is needed. */
    private val _consent = MutableStateFlow<PendingIntent?>(null)
    val consent: StateFlow<PendingIntent?> = _consent.asStateFlow()
    private var waiting: Action? = null

    /** How bringing the chats back by itself went, to say so once. */
    private val _broughtBack = MutableStateFlow<BackupMessage?>(null)
    val broughtBack: StateFlow<BackupMessage?> = _broughtBack.asStateFlow()
    private var byItself = false

    /**
     * On a phone with no chats yet (a new one, or a fresh install) they come back from Google Drive without a question.
     * Only Google itself may ask, the first time this phone uses Drive.
     */
    fun bringBack() {
        viewModelScope.launch {
            // Closed before every photo was back: carry on.
            if (backup.mediaWaiting) ChatBackupWorker.restoreMedia(context, again = true)
            if (!backup.shouldOfferRestore() && !backup.mayAskAgain()) {
                // Not new here: quietly pick up what the person's other devices have saved.
                if (backup.follows()) ChatBackupWorker.follow(context)
                return@launch
            }
            byItself = true
            start(Action.Restore)
        }
    }

    fun broughtBackShown() {
        _broughtBack.value = null
    }

    fun look() = start(Action.Look)

    fun backUpNow() = start(Action.BackUp)

    fun restore() = start(Action.Restore)

    fun deleteBackup() = start(Action.Delete)

    fun setNightly(on: Boolean) {
        if (on) {
            start(Action.Nightly)
        } else {
            backup.setNightly(false)
            ChatBackupWorker.cancelNightly(context)
        }
    }

    fun setWifiOnly(on: Boolean) {
        backup.setWifiOnly(on)
        if (state.value.nightly) ChatBackupWorker.scheduleNightly(context, on)
    }

    fun setIncludeMedia(on: Boolean) = backup.setIncludeMedia(on)

    private fun start(action: Action) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, message = null) }
            when (val access = DriveAccess.authorize(context, auth.currentEmail())) {
                is DriveAccess.Result.Token -> perform(action, access.token)
                is DriveAccess.Result.NeedsConsent -> {
                    waiting = action
                    _consent.value = access.intent
                }
                DriveAccess.Result.Unavailable -> _ui.update { it.copy(busy = false, message = BackupMessage(R.string.backup_unavailable, error = true)) }
            }
        }
    }

    fun consentLaunched() {
        _consent.value = null
    }

    /** Back from Google's consent screen. */
    fun onConsent(data: Intent?) {
        val action = waiting
        waiting = null
        val token = DriveAccess.tokenFrom(context, data)
        if (token == null && byItself) {
            // They said no to Google. Settings still has the button.
            byItself = false
            backup.restoreOffered()
        }
        if (action == null || token == null) {
            _ui.update { it.copy(busy = false, message = BackupMessage(R.string.backup_declined, error = true)) }
        } else {
            viewModelScope.launch { perform(action, token) }
        }
    }

    /** Without a network, or when Drive didn't answer, it tries again the next time the app starts. */
    private fun settled(result: RestoreResult) {
        if (!byItself) return
        byItself = false
        if (result == RestoreResult.Offline || result == RestoreResult.Failed) return
        backup.restoreOffered()
        if (result is RestoreResult.Done && result.messages > 0) {
            // They keep a copy in Drive, so this phone goes on with it. If the old one still does, it only waits.
            backup.setNightly(true)
            ChatBackupWorker.scheduleNightly(context, state.value.wifiOnly)
        }
        if (result is RestoreResult.Done && result.messages > 0) _broughtBack.value = BackupMessage(R.string.restore_done, listOf(result.messages))
    }

    private suspend fun perform(action: Action, token: String) {
        val message: BackupMessage? = when (action) {
            Action.Delete -> {
                ChatBackupWorker.cancelNightly(context)
                try {
                    backup.deleteCloudBackup(token)
                    BackupMessage(R.string.backup_removed)
                } catch (e: java.io.IOException) {
                    BackupMessage(R.string.backup_remove_failed, error = true)
                }
            }
            Action.Look -> null
            Action.Nightly -> {
                backup.setNightly(true)
                ChatBackupWorker.scheduleNightly(context, state.value.wifiOnly)
                BackupMessage(R.string.backup_nightly_on)
            }
            Action.BackUp -> when (val result = backup.backUp(token)) {
                is BackupResult.Done -> BackupMessage(R.string.backup_done, listOf(result.messages, result.files))
                BackupResult.DriveDenied -> BackupMessage(R.string.backup_denied, error = true)
                BackupResult.Offline -> BackupMessage(R.string.backup_offline, error = true)
                BackupResult.Failed -> BackupMessage(R.string.backup_failed, error = true)
            }
            Action.Restore -> when (val result = backup.restore(token).also(::settled)) {
                is RestoreResult.Done -> {
                    // The files first: people look at their photos. Group names and members follow.
                    if (result.filesWaiting > 0) ChatBackupWorker.restoreMedia(context)
                    chat.refreshGroups()
                    chat.syncNicknameBook()
                    if (result.filesWaiting > 0) {
                        BackupMessage(R.string.restore_done_files, listOf(result.messages, result.filesWaiting))
                    } else {
                        BackupMessage(R.string.restore_done, listOf(result.messages))
                    }
                }
                RestoreResult.NoBackup -> BackupMessage(R.string.restore_none, error = true)
                RestoreResult.WrongAccount -> BackupMessage(R.string.restore_wrong, error = true)
                RestoreResult.DriveDenied -> BackupMessage(R.string.backup_denied, error = true)
                RestoreResult.Offline -> BackupMessage(R.string.backup_offline, error = true)
                RestoreResult.Failed -> BackupMessage(R.string.restore_failed, error = true)
            }
        }
        val inDrive = backup.latest(token)
        _ui.update { it.copy(busy = false, message = message, inDrive = inDrive, looked = true) }
    }
}

/** Launches Google's consent screen whenever the view model asks for it. */
@Composable
private fun DriveConsent(viewModel: BackupViewModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsent(result.data)
    }
    val consent by viewModel.consent.collectAsStateWithLifecycle()
    LaunchedEffect(consent) {
        val intent = consent ?: return@LaunchedEffect
        viewModel.consentLaunched()
        runCatching { launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build()) }
            .onFailure { viewModel.onConsent(null) }
    }
}

/** Settings: back up now, every night, and restore. */
@Composable
internal fun BackupCard(viewModel: BackupViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val crayon = MeyouwwTheme.crayon
    val context = LocalContext.current
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    DriveConsent(viewModel)

    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.backup_remove)) },
        text = { Text(stringResource(R.string.backup_remove_confirm, viewModel.accountEmail.orEmpty())) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; viewModel.deleteBackup() }) { Text(stringResource(R.string.backup_remove)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
    val flat = crayon.living && LocalFlatCards.current
    CrayonCard(modifier = Modifier.fillMaxWidth(), seed = 12) {
        if (!flat) {
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.backup_body), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
        }

        val status = when {
            state.running && state.total > 0 -> stringResource(R.string.backup_running_files, state.done, state.total)
            state.running -> stringResource(R.string.backup_running)
            state.lastAt > 0 -> stringResource(R.string.backup_last, dates.format(Date(state.lastAt)))
            else -> stringResource(R.string.backup_never)
        }
        Text(status, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val inDrive = ui.inDrive
        if (inDrive != null) {
            Text(
                stringResource(R.string.backup_in_drive, dates.format(Date(inDrive.at)), Formatter.formatShortFileSize(context, inDrive.bytes), inDrive.files),
                style = MaterialTheme.typography.bodyMedium,
                color = crayon.textSoft,
            )
        } else if (ui.looked) {
            Text(stringResource(R.string.backup_none_in_drive), style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
        }

        SwitchRow(
            title = stringResource(R.string.backup_nightly),
            detail = stringResource(R.string.backup_nightly_detail),
            checked = state.nightly,
            onCheckedChange = viewModel::setNightly,
        )
        SwitchRow(
            title = stringResource(R.string.backup_media),
            detail = stringResource(R.string.backup_media_detail),
            checked = state.includeMedia,
            onCheckedChange = viewModel::setIncludeMedia,
        )
        SwitchRow(title = stringResource(R.string.backup_wifi), checked = state.wifiOnly, onCheckedChange = viewModel::setWifiOnly)

        val working = ui.busy || state.running
        if (flat) {
            // Living Sky, as on the board: Back up now (pink) and Restore side by side.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkyButton(stringResource(R.string.backup_sky_now), viewModel::backUpNow, modifier = Modifier.weight(1f), small = true, tone = SkyButtonTone.Pink, loading = working)
                SkyButton(stringResource(R.string.backup_sky_restore), viewModel::restore, modifier = Modifier.weight(1f), small = true, tone = SkyButtonTone.Quiet, enabled = !working)
            }
        } else {
        CrayonButton(stringResource(R.string.backup_now), onClick = viewModel::backUpNow, loading = working, modifier = Modifier.fillMaxWidth())
        CrayonButton(
            stringResource(R.string.backup_restore),
            onClick = viewModel::restore,
            kind = ButtonKind.Secondary,
            enabled = !working,
            modifier = Modifier.fillMaxWidth(),
        )
        }
        CrayonButton(stringResource(R.string.backup_remove), onClick = { confirmDelete = true },
            enabled = !working && !viewModel.accountEmail.isNullOrBlank(), kind = ButtonKind.Quiet, modifier = Modifier.fillMaxWidth())
        if (!ui.looked) {
            CrayonButton(
                stringResource(R.string.backup_look),
                onClick = viewModel::look,
                kind = ButtonKind.Quiet,
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ui.message?.let { message ->
            Text(
                stringResource(message.res, *message.args.toTypedArray()),
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** On a new phone, brings the chats back from Google Drive by itself and says so when it is done. */
@Composable
fun BackupRestorer(viewModel: BackupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    DriveConsent(viewModel)
    LaunchedEffect(viewModel) { viewModel.bringBack() }
    val done by viewModel.broughtBack.collectAsStateWithLifecycle()
    LaunchedEffect(done) {
        val message = done ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, resources.getString(message.res, *message.args.toTypedArray()), android.widget.Toast.LENGTH_LONG).show()
        viewModel.broughtBackShown()
    }
}
