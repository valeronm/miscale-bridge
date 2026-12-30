package com.miscalebridge.app.health

import com.miscalebridge.app.ble.S400Measurement
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class AutoWriteGateTest {

    private val gate = AutoWriteGate()
    private val main = S400Measurement(
        weightKg = 70.5,
        heartRateBpm = 72,
        impedanceOhm = 540.0,
        impedanceLowOhm = null,
        isLowFrequency = false,
        timestamp = Instant.ofEpochSecond(1_700_000_000L),
        profileId = 1,
        rawHex = "deadbeef",
    )
    private val merged = main.copy(impedanceLowOhm = 500.0)
    private val next = main.copy(timestamp = main.timestamp.plusSeconds(60))

    @Test fun turningAutoWriteOnBetweenTwoFramesWritesFromTheNextWeighIn() {
        assertEquals(false, gate.allows(main, autoWrite = false))
        assertEquals(false, gate.allows(merged, autoWrite = true))
        assertEquals(true, gate.allows(next, autoWrite = true))
    }

    @Test fun theSecondFrameCanRetryAFailedWrite() {
        assertEquals(true, gate.allows(main, autoWrite = true))
        assertEquals(true, gate.allows(merged, autoWrite = true))
    }

    @Test fun turningAutoWriteOffStopsTheWrites() {
        assertEquals(true, gate.allows(main, autoWrite = true))
        assertEquals(false, gate.allows(merged, autoWrite = false))
    }
}
