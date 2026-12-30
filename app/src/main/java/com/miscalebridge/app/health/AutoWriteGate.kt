package com.miscalebridge.app.health

import com.miscalebridge.app.ble.S400Measurement
import com.miscalebridge.app.ble.weighInKey
import java.time.Instant

/** A weigh-in that was on screen before auto-write was turned on needs the user's confirmation, and a later frame of
 *  it can arrive with auto-write on. */
class AutoWriteGate {
    private var weighIn: Pair<Int, Instant>? = null
    private var wasOn = false

    fun allows(m: S400Measurement, autoWrite: Boolean): Boolean {
        val current = m.weighInKey
        if (current != weighIn) {
            weighIn = current
            wasOn = autoWrite
        }
        return wasOn && autoWrite
    }
}
