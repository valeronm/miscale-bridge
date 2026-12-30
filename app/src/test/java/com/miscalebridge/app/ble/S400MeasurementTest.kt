package com.miscalebridge.app.ble

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class S400MeasurementTest {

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
    private val second = main.copy(
        weightKg = 0.0, heartRateBpm = null, impedanceOhm = null, impedanceLowOhm = 500.0, isLowFrequency = true,
    )
    private val merged = main.copy(impedanceLowOhm = 500.0)

    @Test fun aRepeatedMainFrameKeepsTheSecondImpedance() {
        assertEquals(merged, main.keepingSecondImpedance(merged))
    }

    @Test fun theSecondFrameAfterARestartCompletesTheReadingOnScreen() {
        assertEquals(main, second.mainReading(lastMain = null, shown = main))
    }

    @Test fun theSecondFrameOfAMissedWeighInCompletesNothing() {
        val missed = second.copy(timestamp = main.timestamp.plusSeconds(60))
        assertEquals(null, missed.mainReading(lastMain = null, shown = main))
        assertEquals(null, second.copy(profileId = 2).mainReading(lastMain = null, shown = main))
        assertEquals(null, second.mainReading(lastMain = null, shown = null))
    }

    @Test fun anotherWeighInStartsWithoutIt() {
        val next = main.copy(timestamp = main.timestamp.plusSeconds(60))
        assertEquals(next, next.keepingSecondImpedance(merged))
        assertEquals(main, main.keepingSecondImpedance(null))
    }
}
