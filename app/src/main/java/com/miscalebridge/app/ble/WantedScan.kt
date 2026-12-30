package com.miscalebridge.app.ble

import com.miscalebridge.app.profile.UserProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

sealed interface WantedScan {
    data object None : WantedScan
    data object BluetoothOff : WantedScan
    data class Of(val bindkeyHex: String, val macAddress: String) : WantedScan
}

@OptIn(ExperimentalCoroutinesApi::class)
fun wantedScan(
    visible: Flow<Boolean>,
    permitted: Flow<Boolean>,
    bluetoothOn: Flow<Boolean>,
    profile: Flow<UserProfile?>,
): Flow<WantedScan> = visible.flatMapLatest { isVisible ->
    if (!isVisible) return@flatMapLatest flowOf(WantedScan.None)
    combine(permitted, bluetoothOn, profile) { isPermitted, isOn, p ->
        when {
            !isPermitted || p == null -> WantedScan.None
            !isOn -> WantedScan.BluetoothOff
            else -> WantedScan.Of(p.bindkeyHex, p.macAddress)
        }
    }
}.distinctUntilChanged()
