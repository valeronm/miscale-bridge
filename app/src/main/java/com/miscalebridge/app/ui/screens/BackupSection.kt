package com.miscalebridge.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.miscalebridge.app.MiScaleApp
import com.miscalebridge.app.backup.AutoWriteStep
import com.miscalebridge.app.backup.BackupSession
import com.miscalebridge.app.backup.BackupState
import com.miscalebridge.app.backup.ExportResult
import com.miscalebridge.app.backup.ImportFailure
import com.miscalebridge.app.backup.Restored
import com.miscalebridge.app.health.HealthConnectPermissions
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private class Message(val text: String, val isError: Boolean = false)

class BackupPickers(val export: () -> Unit, val import: () -> Unit)

/** Call above the tabs: after a rotation the picked file arrives while Settings isn't shown. */
@Composable
fun rememberBackupPickers(session: BackupSession): BackupPickers {
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(session::export) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(session::import) }

    return remember(exportLauncher, importLauncher) {
        BackupPickers(
            export = { exportLauncher.launch("miscale-bridge-backup-${LocalDateTime.now().format(STAMP)}.json") },
            // Some file apps don't know the JSON type, and would gray the backup out.
            import = { importLauncher.launch(arrayOf("*/*")) },
        )
    }
}

/** Call above the tabs: an import can finish while Settings isn't shown. */
@Composable
fun BackupPrompts(session: BackupSession) {
    val state by session.state.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { session.permissionAnswered(granted = it.containsAll(HealthConnectPermissions.WRITES)) }

    LaunchedEffect(state) {
        if ((state as? BackupState.Imported)?.restored?.autoWrite == AutoWriteStep.ASK_PERMISSION) {
            session.permissionRequested()
            permissionLauncher.launch(HealthConnectPermissions.WRITES)
        }
    }

    if (state is BackupState.AskAboutSettings) {
        AlertDialog(
            onDismissRequest = session::cancelImport,
            title = { Text("Import settings too?") },
            text = {
                Text(
                    "The scale, profile or auto-write settings in this backup differ from the ones " +
                        "in the app. Importing them replaces the current ones.",
                )
            },
            confirmButton = {
                Column {
                    TextButton(onClick = { session.answer(withSettings = false) }) {
                        Text("Weigh-ins only")
                    }
                    TextButton(onClick = { session.answer(withSettings = true) }) {
                        Text("Weigh-ins and settings")
                    }
                }
            },
            dismissButton = { TextButton(onClick = session::cancelImport) { Text("Cancel") } },
        )
    }
}

@Composable
fun BackupSection(app: MiScaleApp, pickers: BackupPickers) {
    val state by app.backupSession.state.collectAsState()
    val saved by app.profileStore.config.collectAsState(initial = null)
    val entries by app.history.entries.collectAsState()
    val busy = state is BackupState.Working

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = pickers.export,
            enabled = !busy && (saved != null || !entries.isNullOrEmpty()),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Export to file") }
        Text(
            "The file is not encrypted. It holds your scale's bindkey, your profile " +
                "and all weigh-ins, so keep it private.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = pickers.import,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Import from file") }
        state.message()?.let {
            Text(
                it.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (it.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun BackupState.message(): Message? = when (this) {
    BackupState.Idle, BackupState.Working, is BackupState.AskAboutSettings -> null
    is BackupState.Exported -> when (result) {
        ExportResult.WRITTEN -> Message("Exported.")
        ExportResult.UNCHECKED -> Message(
            "Exported, but the app could not confirm that the file is complete. Check it before you rely on it.",
            isError = true,
        )
        ExportResult.FAILED -> Message("Export failed.", isError = true)
    }
    is BackupState.Imported -> Message(restored.summary())
    is BackupState.ImportFailed -> Message(
        when (failure) {
            ImportFailure.NEWER -> "This backup is from a newer version of the app. Update the app to import it."
            ImportFailure.DAMAGED -> "This backup is damaged."
            ImportFailure.NOT_OURS -> "This file is not a MiScale Bridge backup."
            ImportFailure.UNREADABLE -> "The file could not be read."
            ImportFailure.NOT_SAVED -> "Import failed."
        } + " Nothing was changed.",
        isError = true,
    )
}

private fun Restored.summary(): String = buildString {
    append("Weigh-ins: ${weighIns.added.size} added")
    if (weighIns.replaced.isNotEmpty()) append(", ${weighIns.replaced.size} replaced with the scale's own reading")
    if (weighIns.kept > 0) append(", ${weighIns.kept} already in the app")
    append(if (withSettings) ". Settings restored." else ". Settings not changed.")
    if (autoWrite == AutoWriteStep.STAYS_OFF) {
        append("\nAuto-write is off: the app has no permission to write to Health Connect.")
    }
}

private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
