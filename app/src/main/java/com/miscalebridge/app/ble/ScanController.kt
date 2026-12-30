package com.miscalebridge.app.ble

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.miscalebridge.app.profile.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import java.time.Instant

/** Use it on the main thread, where frames arrive. */
class ScanController(
    private val context: Context,
    private val scanner: ScaleScanner,
    profile: Flow<UserProfile?>,
) {
    val status: StateFlow<ScaleScanner.Status> = scanner.status
    val weighIns: StateFlow<WeighIns> = scanner.weighIns

    /** The scanner needs the profile id before a scan starts, and a new id doesn't restart the scan. */
    private val profile = profile.onEach { scanner.setSavedProfile(it?.profileId) }

    private val _scanWanted = MutableStateFlow(false)
    /** Also true while the start waits, when [status] is still idle. */
    val scanWanted: StateFlow<Boolean> = _scanWanted

    private val visibility = AppVisibility()
    private val starts = ScanStarts()

    private val _permitted = MutableStateFlow(scanner.hasPermissions())
    val permitted: StateFlow<Boolean> = _permitted

    fun activityStarted() {
        // The user can allow Bluetooth in the system settings while the app is in the background.
        refreshPermission()
        visibility.started()
    }

    fun activityStopped(recreating: Boolean) = visibility.stopped(recreating)

    fun weighInDeleted(weighIn: Pair<Int, Instant>) = scanner.setDeleted(weighIn)

    fun refreshPermission() {
        _permitted.value = scanner.hasPermissions()
    }

    suspend fun run() = wantedScan(visibility.visible, permitted, bluetoothOn(), profile).collectLatest { wanted ->
        _scanWanted.value = wanted is WantedScan.Of
        when (wanted) {
            WantedScan.None -> scanner.stop()
            WantedScan.BluetoothOff -> scanner.stop(ScaleScanner.Status.ERROR_BT_OFF)
            is WantedScan.Of -> keepScanning(S400Parser.bindkeyFromHex(wanted.bindkeyHex), wanted.macAddress)
        }
    }

    private suspend fun keepScanning(bindkey: ByteArray, macAddress: String) {
        while (true) {
            scanner.stop()
            delay(starts.waitMs(SystemClock.elapsedRealtime()))
            starts.record(SystemClock.elapsedRealtime())
            scanner.start(bindkey, macAddress)
            scanner.status.first { !it.isScanning }
            delay(RETRY_MS)
        }
    }

    private fun bluetoothOn(): Flow<Boolean> = callbackFlow {
        val adapter = context.getSystemService(BluetoothManager::class.java).adapter
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // The adapter can be on again by the time the broadcast that it went off arrives.
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                trySend(state == BluetoothAdapter.STATE_ON)
            }
        }
        // The Bluetooth process sends this broadcast under its own uid, which a non-exported receiver doesn't get.
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
        trySend(adapter?.isEnabled == true)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private companion object {
        const val RETRY_MS = 5_000L
    }
}
