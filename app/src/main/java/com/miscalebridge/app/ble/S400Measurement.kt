package com.miscalebridge.app.ble

import java.time.Instant

/**
 * One decoded measurement, possibly assembled from two frames: the main
 * reading (weight + HR + regular impedance) plus an optional follow-up
 * "low-frequency impedance" pulse the scale emits as you step off.
 */
data class S400Measurement(
    val weightKg: Double,
    val heartRateBpm: Int?,
    /** Regular-frequency impedance from the main reading. */
    val impedanceOhm: Double?,
    /** Low-frequency impedance from the follow-up frame, if it has arrived. */
    val impedanceLowOhm: Double?,
    /** True when this frame *was* a standalone low-frequency-only emission. */
    val isLowFrequency: Boolean,
    val timestamp: Instant,
    val profileId: Int,
    /** Hex of the raw decrypted inner payload — kept for debugging. */
    val rawHex: String,
)

val S400Measurement.weighInKey: Pair<Int, Instant> get() = profileId to timestamp

/** A restarted scan can receive the main frame again, which lacks the second impedance that [shown] already has. */
fun S400Measurement.keepingSecondImpedance(shown: S400Measurement?): S400Measurement =
    if (shown != null && shown.copy(impedanceLowOhm = null) == this) shown else this

/** A restarted scan has no [lastMain], but [shown] can be the reading this second-impedance frame completes. */
fun S400Measurement.mainReading(lastMain: S400Measurement?, shown: S400Measurement?): S400Measurement? =
    lastMain ?: shown?.takeIf { it.weighInKey == weighInKey }
