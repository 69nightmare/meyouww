package com.meyouww.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.device.DeviceRepository
import com.meyouww.core.data.device.MyPhone
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.OffsetDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class PhonesViewModel @Inject constructor(private val devices: DeviceRepository) : ViewModel() {
    private val _phones = MutableStateFlow<List<MyPhone>>(emptyList())
    val phones = _phones.asStateFlow()
    private val _failed = MutableStateFlow(false)
    val failed = _failed.asStateFlow()

    fun load() {
        viewModelScope.launch { (devices.phones() as? Outcome.Success)?.let { _phones.value = it.value } }
    }

    fun signOut(phone: MyPhone) {
        viewModelScope.launch {
            _failed.value = (devices.signOutPhone(phone.id) as? Outcome.Success)?.value != true
            load()
        }
    }
}

/** The phones signed in to this account. Messages and calls reach all of them; a lost one is signed out here. */
@Composable
internal fun PhonesSettings(viewModel: PhonesViewModel = hiltViewModel()) {
    val phones by viewModel.phones.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    var leaving by remember { mutableStateOf<MyPhone?>(null) }
    CrayonCard(modifier = Modifier.fillMaxWidth(), seed = 31) {
        Text(stringResource(R.string.phones_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.phones_body), style = MaterialTheme.typography.bodyMedium)
        phones.forEach { phone ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(phone.name.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                    val seen = remember(phone.seen) {
                        runCatching { DateUtils.getRelativeTimeSpanString(OffsetDateTime.parse(phone.seen).toInstant().toEpochMilli()).toString() }.getOrDefault("")
                    }
                    Text(
                        if (phone.`this`) stringResource(R.string.phones_this) else stringResource(R.string.phones_seen, seen),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeyouwwTheme.crayon.textSoft,
                    )
                }
                if (!phone.`this`) TextButton(onClick = { leaving = phone }) { Text(stringResource(R.string.phones_sign_out)) }
            }
        }
        if (failed) Text(stringResource(R.string.phones_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    leaving?.let { phone ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text(stringResource(R.string.phones_confirm_title, phone.name.replaceFirstChar { it.uppercase() })) },
            text = { Text(stringResource(R.string.phones_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = null
                    viewModel.signOut(phone)
                }) { Text(stringResource(R.string.phones_sign_out)) }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
