package com.miscalebridge.app.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.miscalebridge.app.ble.weighInKey
import com.miscalebridge.app.history.DeletionFailure
import com.miscalebridge.app.history.DeletionState
import com.miscalebridge.app.history.HealthConnectCopy
import com.miscalebridge.app.history.MeasurementHistory
import com.miscalebridge.app.history.WeighInDeletion
import com.miscalebridge.app.history.healthConnectCopy
import com.miscalebridge.app.ui.exact

@Composable
fun DeleteButton(
    entry: MeasurementHistory.Entry,
    ownPackage: String,
    deletion: WeighInDeletion,
    modifier: Modifier = Modifier,
) {
    val state by deletion.state.collectAsState()
    var confirming by rememberSaveable { mutableStateOf(false) }
    val working = state is DeletionState.Working

    OutlinedButton(onClick = { confirming = true }, enabled = !working, modifier = modifier) {
        Text(if (working) "Deleting…" else "Delete")
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Delete this weigh-in?") },
            text = { Text(deletionScope(entry, ownPackage)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    deletion.delete(entry.measurement.weighInKey)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

private fun deletionScope(entry: MeasurementHistory.Entry, ownPackage: String): String =
    when (entry.healthConnectCopy(ownPackage)) {
        HealthConnectCopy.OWN ->
            "It is deleted from this app and from Health Connect. $OTHER_APPS_STAY This can't be undone."
        HealthConnectCopy.POSSIBLY_OWN ->
            "It is deleted from this app. If this app also saved it to Health Connect and still has access, " +
                "it is deleted there too. $OTHER_APPS_STAY This can't be undone."
        HealthConnectCopy.OTHER_APPS ->
            "It is deleted from this app only. The next Import brings it back unless you also delete it in " +
                "${entry.originName ?: "the app it came from"} or in Health Connect."
    }

private const val OTHER_APPS_STAY =
    "A record that another app saved there stays, and the next Import can add it here."

@Composable
fun DeletionFailedDialog(deletion: WeighInDeletion) {
    val failed = deletion.state.collectAsState().value as? DeletionState.Failed ?: return
    AlertDialog(
        onDismissRequest = deletion::failureSeen,
        title = { Text("Weigh-in not deleted") },
        text = {
            Text(
                "The weigh-in of ${failed.time.exact()} is still in this app. " + when (failed.failure) {
                    DeletionFailure.NO_ACCESS ->
                        "It is also in Health Connect, where this app has no access to delete it. Allow this app " +
                            "to write all its data types in Health Connect, then try again."
                    DeletionFailure.NOT_DELETED ->
                        "Some or all of its Health Connect records may be deleted already. Try again."
                }
            )
        },
        confirmButton = { TextButton(onClick = deletion::failureSeen) { Text("OK") } },
    )
}
