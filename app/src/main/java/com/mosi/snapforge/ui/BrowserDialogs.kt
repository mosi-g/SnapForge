package com.mosi.snapforge.ui

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

internal data class PendingDownload(val url: String, val fileName: String?)

/** External-app launch waiting for the user's confirmation dialog. */
internal data class PendingExternal(
    val display: String,
    val intent: Intent,
    val fallbackUrl: String?,
)

@Composable
internal fun LoginHelpDialog(
    onImportCookies: () -> Unit,
    onSystemBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.loginHelpTitle) },
        text = { Text(strings.loginHelpBody) },
        confirmButton = {
            SnapTextButton(text = strings.importCookies, onClick = onImportCookies)
        },
        dismissButton = {
            Row {
                SnapTextButton(text = strings.systemBrowser, onClick = onSystemBrowser)
                SnapTextButton(text = strings.closePlain, onClick = onDismiss)
            }
        },
    )
}

@Composable
internal fun PendingDownloadDialog(
    download: PendingDownload,
    onUseLink: () -> Unit,
    onSystemBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.downloadDetected) },
        text = {
            Text(
                (download.fileName?.let { "$it\n" } ?: "") + strings.downloadDetectedBody
            )
        },
        confirmButton = {
            SnapTextButton(text = strings.useForDownload, onClick = onUseLink)
        },
        dismissButton = {
            Row {
                SnapTextButton(text = strings.systemBrowser, onClick = onSystemBrowser)
                SnapTextButton(text = strings.cancel, onClick = onDismiss)
            }
        },
    )
}

@Composable
internal fun PendingExternalDialog(
    external: PendingExternal,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.externalOpenTitle) },
        text = { Text(strings.externalOpenBody + external.display) },
        confirmButton = {
            SnapTextButton(text = strings.openIt, onClick = onOpen)
        },
        dismissButton = {
            SnapTextButton(text = strings.cancel, onClick = onDismiss)
        },
    )
}

@Composable
internal fun LogoutDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.logoutTitle) },
        text = { Text(strings.logoutBody) },
        confirmButton = {
            SnapTextButton(
                text = strings.logout,
                onClick = onConfirm,
                contentColor = MaterialTheme.colorScheme.error,
            )
        },
        dismissButton = {
            SnapTextButton(text = strings.cancel, onClick = onDismiss)
        },
    )
}
