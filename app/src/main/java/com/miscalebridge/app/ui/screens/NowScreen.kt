package com.miscalebridge.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.miscalebridge.app.MiScaleApp
import com.miscalebridge.app.ble.S400Measurement
import com.miscalebridge.app.ble.ScaleScanner
import com.miscalebridge.app.health.HealthConnectPermissions
import com.miscalebridge.app.profile.ProfileStore
import com.miscalebridge.app.ui.f
import com.miscalebridge.app.ui.relative
import kotlinx.coroutines.launch

@Composable
fun NowScreen(
    app: MiScaleApp,
    profileStore: ProfileStore,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by profileStore.config.collectAsState(initial = null)
    val weighIns by app.scanController.weighIns.collectAsState()
    val derivedPair by app.latestDerived.collectAsState()
    val status by app.scanController.status.collectAsState()
    val autoWriteOn by profileStore.autoWrite.collectAsState(initial = false)

    val bleGranted by app.scanController.permitted.collectAsState()

    // When non-null, an AlertDialog asks "save this reading too?" after the
    // auto-write toggle goes ON with a cached measurement on screen.
    var pendingOneShot by remember { mutableStateOf<S400Measurement?>(null) }
    val bleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { app.scanController.refreshPermission() }

    val hcLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(HealthConnectPermissions.WRITES)) {
            scope.launch {
                profileStore.setAutoWrite(true)
                // Read after the switch is stored, or a weigh-in arriving in between is neither written nor
                // asked about.
                pendingOneShot = weighIns.reading
            }
        }
    }

    val view = LocalView.current
    val scanWanted by app.scanController.scanWanted.collectAsState()
    DisposableEffect(view, scanWanted) {
        // A screen timeout stops the scan like leaving the app does, and would miss the weigh-in.
        view.keepScreenOn = scanWanted
        onDispose { view.keepScreenOn = false }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            weighIns.skippedProfileId?.let { SkippedNotice(sent = it, saved = weighIns.savedProfileId) }
            if (derivedPair != null) {
            val (m, derived) = derivedPair!!
            ReadingHeadline(m, derived, time = m.timestamp.relative()) {
                if (status == ScaleScanner.Status.MEASURING) {
                    Spacer(Modifier.height(8.dp))
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = { Text("Measuring…") },
                        colors = AssistChipDefaults.assistChipColors(
                            disabledLabelColor = Color.White,
                            disabledContainerColor = Color(0xFF1565C0),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            readingSections(m, derived).forEach { Section(it) }
        } else if (config == null || !bleGranted) {
            SetupState(
                profileMissing = config == null,
                permissionMissing = !bleGranted,
                onOpenSettings = onOpenSettings,
                onRequestBlePermission = { bleLauncher.launch(ScaleScanner.PERMISSIONS.toTypedArray()) },
            )
        } else {
            EmptyState(
                title = when (status) {
                    ScaleScanner.Status.MEASURING -> "Measuring…"
                    ScaleScanner.Status.READY -> "Ready for measurement"
                    ScaleScanner.Status.SEARCHING -> "Searching for scale…"
                    ScaleScanner.Status.IDLE -> "Starting…"
                    ScaleScanner.Status.ERROR_NO_PERMISSION -> "Bluetooth permission missing"
                    ScaleScanner.Status.ERROR_BT_OFF -> "Bluetooth is off"
                },
                body = when (status) {
                    ScaleScanner.Status.MEASURING -> "Hold steady — results in a moment."
                    ScaleScanner.Status.READY -> "Step on the scale."
                    ScaleScanner.Status.SEARCHING -> "Wake the scale by touching the platform."
                    ScaleScanner.Status.ERROR_BT_OFF -> "Turn Bluetooth on in system settings."
                    else -> ""
                },
            )
        }
        }

        // Sticky bottom: divider + auto-write toggle. Stays put while the
        // upper section scrolls.
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Auto-write to Health Connect",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    if (autoWriteOn) "Each weigh-in is saved automatically."
                    else "Off — readings stay in the app only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoWriteOn,
                onCheckedChange = { wantOn ->
                    if (!wantOn) {
                        scope.launch { profileStore.setAutoWrite(false) }
                        return@Switch
                    }
                    // Permission grant is async — the hcLauncher callback
                    // above flips the toggle on once everything is granted.
                    scope.launch {
                        val granted = HealthConnectClient
                            .getOrCreate(context)
                            .permissionController
                            .getGrantedPermissions()
                        if (granted.containsAll(HealthConnectPermissions.WRITES)) {
                            profileStore.setAutoWrite(true)
                            pendingOneShot = weighIns.reading
                        } else {
                            hcLauncher.launch(HealthConnectPermissions.WRITES)
                        }
                    }
                },
            )
        }
    }

    pendingOneShot?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingOneShot = null },
            title = { Text("Save current measurement?") },
            text = {
                Text(
                    "Send the current reading (${pending.weightKg.f(1)} kg, " +
                        "${pending.timestamp.relative()}) to Health Connect now? " +
                        "Future weigh-ins will save automatically."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    config?.let { app.saveToHealthConnect(pending, it) }
                    pendingOneShot = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { pendingOneShot = null }) { Text("Skip") }
            },
        )
    }
}

@Composable
private fun SkippedNotice(sent: Int, saved: Int?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Weigh-in skipped", style = MaterialTheme.typography.titleSmall)
            Text(
                "The scale sent it for profile $sent. The profile id in Settings is $saved.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Setup checklist shown while prerequisites are missing. Each missing item gets
 * an inline action button so the user never has to hunt for the right tab.
 */
@Composable
private fun SetupState(
    profileMissing: Boolean,
    permissionMissing: Boolean,
    onOpenSettings: () -> Unit,
    onRequestBlePermission: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Let's get set up", style = MaterialTheme.typography.titleMedium)
        Text(
            "MiScale Bridge listens for broadcasts from your S400 scale and " +
                "writes the results to Health Connect. To start, finish the " +
                "steps below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (profileMissing) {
            SetupStep(
                title = "Add your profile",
                body = "The app needs your scale's MAC, bindkey, and your " +
                    "height/age/sex to decrypt broadcasts and compute body " +
                    "composition.",
                actionLabel = "Open profile",
                onAction = onOpenSettings,
            )
        }
        if (permissionMissing) {
            SetupStep(
                title = "Allow Bluetooth",
                body = "Required to receive scale broadcasts. No data leaves " +
                    "the phone.",
                actionLabel = "Grant Bluetooth permission",
                onAction = onRequestBlePermission,
            )
        }
    }
}

@Composable
private fun SetupStep(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAction) { Text(actionLabel) }
    }
}
