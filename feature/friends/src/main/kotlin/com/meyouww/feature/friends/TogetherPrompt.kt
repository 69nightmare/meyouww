package com.meyouww.feature.friends

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.common.messageRes
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.together.TogetherRepository
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyButton
import com.meyouww.core.designsystem.component.SkyButtonTone
import com.meyouww.core.designsystem.component.SkyType
import com.meyouww.core.designsystem.component.Sticker
import com.meyouww.core.designsystem.component.WhitySticker
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.notifications.together.TogetherWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class TogetherPromptState(val show: Boolean = false, val busy: Boolean = false, val message: Int? = null)

/** The one question after the update: count your time with your friends? Asked once for each account, and answered for all friends. */
@HiltViewModel
internal class TogetherPromptViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val together: TogetherRepository,
    private val friends: FriendsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(TogetherPromptState())
    val state: StateFlow<TogetherPromptState> = _state.asStateFlow()
    private var looked = false

    fun look() {
        // Only the phone in a pocket can tell. A tablet at home would count wrongly, so it doesn't ask.
        if (looked || context.resources.configuration.smallestScreenWidthDp >= 600) return
        looked = true
        viewModelScope.launch {
            val me = auth.currentUserId() ?: return@launch again()
            if (TogetherWorker.asked(context, me)) return@launch
            if (friends.friends.value == null) friends.refreshFriends()
            // Nobody to count with yet: the question waits for the first friend.
            if (friends.friends.value.isNullOrEmpty()) return@launch again()
            val all = (together.all() as? Outcome.Success)?.value ?: return@launch again()
            if (all.everyone) TogetherWorker.setAsked(context, me) else _state.update { it.copy(show = true) }
        }
    }

    private fun again() {
        looked = false
    }

    fun yes() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val outcome = together.everyone(true)) {
                is Outcome.Success -> if (outcome.value) {
                    TogetherWorker.start(context)
                    close()
                } else {
                    _state.update { it.copy(busy = false, message = R.string.together_failed) }
                }
                is Outcome.Failure -> _state.update { it.copy(busy = false, message = outcome.error.messageRes()) }
            }
        }
    }

    fun refused() = _state.update { if (it.show) it.copy(busy = false, message = R.string.together_refused) else it }

    /** Answered, either way: it isn't asked again. */
    fun close() {
        auth.currentUserId()?.let { TogetherWorker.setAsked(context, it) }
        _state.value = TogetherPromptState()
    }
}

/** [active]: Home is on the screen and nothing else wants an answer. */
@Composable
fun TogetherPrompt(active: Boolean) {
    val viewModel: TogetherPromptViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        delay(1_800)
        viewModel.look()
    }
    val context = LocalContext.current
    val yes = rememberTogetherYes(onYes = viewModel::yes, onRefused = viewModel::refused)
    if (!state.show || !active) return
    TogetherSheet(state, yes, onLater = viewModel::close) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TogetherSheet(state: TogetherPromptState, onYes: () -> Unit, onLater: () -> Unit, onFix: () -> Unit) {
    RisingSheet(
        onDismissRequest = onLater,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MeyouwwTheme.crayon.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) { TogetherQuestion(state, onYes, onLater, onFix) }
}

@Composable
internal fun TogetherQuestion(state: TogetherPromptState, onYes: () -> Unit, onLater: () -> Unit, onFix: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 22.dp).navigationBarsPadding(),
    ) {
        Sticker(WhitySticker.LoveHugMe, size = 128.dp, decorative = true)
        Text(stringResource(R.string.together_ask_title), style = SkyType.h2, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.together_ask_body), style = SkyType.body)
        Text(stringResource(R.string.together_disclosure), style = SkyType.body)
        state.message?.let {
            Text(stringResource(it), style = SkyType.sb, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (it == R.string.together_refused) SkyButton(stringResource(R.string.together_open_settings), onFix, tone = SkyButtonTone.Quiet, block = true)
        }
        SkyButton(stringResource(R.string.together_yes), onYes, block = true, loading = state.busy)
        SkyButton(stringResource(R.string.together_later), onLater, tone = SkyButtonTone.Quiet, block = true)
        Text(stringResource(R.string.together_later_note), style = SkyType.sb, color = MeyouwwTheme.crayon.textSoft, textAlign = TextAlign.Center)
    }
}
