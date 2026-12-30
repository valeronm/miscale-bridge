package com.miscalebridge.app.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaterPercentTest {

    @Test fun isTheShareOfTheWeight() {
        assertEquals(55.0, waterPercent(waterKg = 38.5, weightKg = 70.0)!!, 1e-9)
    }

    @Test fun isMissingWithoutAWeight() {
        assertNull(waterPercent(waterKg = 38.5, weightKg = 0.0))
        assertNull(waterPercent(waterKg = 0.0, weightKg = 0.0))
    }
}
