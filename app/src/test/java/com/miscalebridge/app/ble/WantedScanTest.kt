package com.miscalebridge.app.ble

import com.miscalebridge.app.profile.Sex
import com.miscalebridge.app.profile.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WantedScanTest {

    private val visible = MutableStateFlow(true)
    private val permitted = MutableStateFlow(true)
    private val bluetoothOn = MutableStateFlow(true)
    private val profile = MutableStateFlow<UserProfile?>(scale("AA:BB:CC:DD:EE:01"))

    private val first = WantedScan.Of("00".repeat(16), "AA:BB:CC:DD:EE:01")
    private val second = WantedScan.Of("00".repeat(16), "AA:BB:CC:DD:EE:02")

    @Test fun leavingTheAppStopsTheScanAndReturningStartsIt() =
        assertWanted(first, WantedScan.None, first) {
            visible.value = false
            visible.value = true
        }

    @Test fun bluetoothTurnedOffAndOnAgain() =
        assertWanted(first, WantedScan.BluetoothOff, first) {
            bluetoothOn.value = false
            bluetoothOn.value = true
        }

    @Test fun everyBluetoothChangeReachesTheScan() = runBlocking {
        val changes = flowOf(true, false, true)
        assertEquals(
            listOf(first, WantedScan.BluetoothOff, first),
            wantedScan(visible, permitted, changes, profile).take(3).toList(),
        )
    }

    @Test fun anotherScaleRestartsTheScan() =
        assertWanted(first, second) { profile.value = scale("AA:BB:CC:DD:EE:02") }

    @Test fun anotherHeightLeavesTheScanRunning() =
        assertWanted(first) { profile.value = profile.value!!.copy(heightCm = 181) }

    @Test fun nothingStartsAScanInTheBackground() {
        visible.value = false
        permitted.value = false
        bluetoothOn.value = false
        assertWanted(WantedScan.None) {
            permitted.value = true
            bluetoothOn.value = true
            profile.value = scale("AA:BB:CC:DD:EE:02")
        }
    }

    @Test fun theScanWaitsForAProfileAndThePermission() {
        profile.value = null
        permitted.value = false
        assertWanted(WantedScan.None, first) {
            profile.value = scale("AA:BB:CC:DD:EE:01")
            permitted.value = true
        }
    }

    private fun assertWanted(vararg expected: WantedScan, changes: () -> Unit) = runBlocking {
        val seen = mutableListOf<WantedScan>()
        val collecting = launch(Dispatchers.Unconfined) {
            wantedScan(visible, permitted, bluetoothOn, profile).collect(seen::add)
        }
        changes()
        collecting.cancel()
        assertEquals(expected.toList(), seen)
    }

    private fun scale(mac: String) = UserProfile(
        macAddress = mac,
        bindkeyHex = "00".repeat(16),
        heightCm = 180,
        age = 40,
        sex = Sex.FEMALE,
        profileId = 1,
    )
}
