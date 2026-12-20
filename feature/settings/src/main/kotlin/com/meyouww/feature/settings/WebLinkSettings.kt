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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.meyouww.core.chat.WebLink
import com.meyouww.core.chat.WebState
import com.meyouww.core.designsystem.component.ButtonKind
import com.meyouww.core.designsystem.component.CrayonButton
import com.meyouww.core.designsystem.component.CrayonCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class WebLinkViewModel @Inject constructor(val link: WebLink) : ViewModel()

@Composable
internal fun WebLinkSettings(viewModel: WebLinkViewModel = hiltViewModel()) {
    val link = viewModel.link
    val state by link.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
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
