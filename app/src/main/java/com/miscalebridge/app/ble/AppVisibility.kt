package com.miscalebridge.app.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Health Connect can open a second activity, which starts before the first one stops. */
class AppVisibility {
    private var started = 0
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible

    fun started() {
        started++
        _visible.value = true
    }

    /** A [recreating] activity starts again at once. */
    fun stopped(recreating: Boolean) {
        started--
        if (!recreating) _visible.value = started > 0
    }
}
