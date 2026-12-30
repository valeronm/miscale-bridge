package com.miscalebridge.app.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanStartsTest {

    private val starts = ScanStarts()

    @Test fun theFirstFiveStartsDoNotWait() {
        for (now in 0L..4_000L step 1_000L) {
            assertEquals(0L, starts.waitMs(now))
            starts.record(now)
        }
    }

    @Test fun theSixthWaitsUntilTheFirstIsOverThirtySecondsOld() {
        for (now in 0L..4_000L step 1_000L) starts.record(now)
        val sixth = 5_000L + starts.waitMs(5_000L)
        assertTrue("$sixth", sixth in 30_001L..32_000L)
        assertEquals(0L, starts.waitMs(sixth))
    }

    @Test fun startsFarApartNeverWait() {
        for (now in 0L..200_000L step 10_000L) {
            assertEquals(0L, starts.waitMs(now))
            starts.record(now)
        }
    }
}
