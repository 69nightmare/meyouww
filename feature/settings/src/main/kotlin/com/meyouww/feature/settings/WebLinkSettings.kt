package com.meyouww.feature.settings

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.meyouww.core.chat.BrowserSignOut
import com.meyouww.core.chat.WebLink
import com.meyouww.core.chat.WebState
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WebLinkViewModel @Inject constructor(val link: WebLink) : ViewModel() {
    /** Null until asked; then how it went. */
    val signedOut = MutableStateFlow<BrowserSignOut?>(null)
    val signingOut = MutableStateFlow(false)

    fun signOutBrowsers() {
        if (signingOut.value) return
        signingOut.value = true
        viewModelScope.launch {
            try {
                signedOut.value = link.signOutBrowsers()
            } finally {
                signingOut.value = false
            }
        }
    }
}

@Composable
internal fun WebLinkSettings(viewModel: WebLinkViewModel = hiltViewModel()) {
    val link = viewModel.link
    val state by link.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val signedOut by viewModel.signedOut.collectAsStateWithLifecycle()
    val signingOut by viewModel.signingOut.collectAsStateWithLifecycle()
    val busy = state is WebState.SigningIn || state is WebState.Active || state is WebState.Connecting || state is WebState.Confirm
    val hint = when {
        state is WebState.SigningIn -> R.string.web_sync
        state is WebState.SignedIn -> R.string.web_done
        state is WebState.Active -> R.string.web_active
        busy -> R.string.web_wait
        failed || state is WebState.Failed -> R.string.web_error
        else -> R.string.web_hint
    }
    CrayonCard(modifier = Modifier.fillMaxWidth(), seed = 29) {
        Text(stringResource(R.string.web_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium)
        CrayonButton(
            text = stringResource(if (busy) R.string.web_disconnect else R.string.web_scan),
            kind = ButtonKind.Secondary,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                failed = false
                if (busy) {
                    link.disconnect()
                } else {
                    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(context, options).startScan()
                        .addOnSuccessListener { link.start(it.rawValue.orEmpty()) }
                        .addOnFailureListener { failed = true }
                }
            },
        )
        CrayonButton(
            text = stringResource(R.string.web_sign_out_all),
            kind = ButtonKind.Quiet,
            modifier = Modifier.fillMaxWidth(),
            loading = signingOut,
            onClick = { confirmSignOut = true },
        )
        signedOut?.let { result ->
            val text = when (result) {
                BrowserSignOut.Done -> R.string.web_signed_out
                BrowserSignOut.WithinTheHour -> R.string.web_signed_out_later
                BrowserSignOut.Failed -> R.string.web_sign_out_failed
            }
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.web_sign_out_title)) },
            text = { Text(stringResource(R.string.web_sign_out_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    viewModel.signOutBrowsers()
                }) { Text(stringResource(R.string.web_sign_out_all)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    (state as? WebState.Confirm)?.let { request ->
        AlertDialog(
            onDismissRequest = link::disconnect,
            title = { Text(stringResource(R.string.web_confirm_title)) },
            text = { Text(stringResource(if (request.full) R.string.web_full_confirm else R.string.web_confirm, request.code)) },
            confirmButton = { TextButton(onClick = link::approve) { Text(stringResource(R.string.web_allow)) } },
            dismissButton = { TextButton(onClick = link::disconnect) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
