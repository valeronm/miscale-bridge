package com.miscalebridge.app.ble

import java.time.Instant

/** A new [savedProfileId] applies from the next weigh-in. */
data class WeighIns(
    val savedProfileId: Int? = null,
    /** The last weigh-in that matched [savedProfileId] when it arrived, until it is deleted. */
    val reading: S400Measurement? = null,
    /** The profile of a weigh-in skipped since [reading] arrived and [savedProfileId] was set. */
    val skippedProfileId: Int? = null,
    /** Outlives [skippedProfileId], as a restarted scan can receive the skipped weigh-in again. */
    private val lastSkipped: Pair<Int, Instant>? = null,
    private val deleted: Set<Pair<Int, Instant>> = emptySet(),
) {
    fun withSavedProfile(id: Int?): WeighIns =
        if (id == savedProfileId) this else copy(savedProfileId = id, skippedProfileId = null)

    fun withDeleted(weighIn: Pair<Int, Instant>): WeighIns =
        copy(reading = reading?.takeIf { it.weighInKey != weighIn }, deleted = deleted + weighIn)

    fun isDeleted(weighIn: Pair<Int, Instant>): Boolean = weighIn in deleted

    fun receiving(frame: S400Measurement): WeighIns = when {
        // The scale sometimes sends a frame with neither a weight nor an impedance.
        frame.weightKg == 0.0 && !frame.isLowFrequency -> this
        isDeleted(frame.weighInKey) -> this
        frame.weighInKey == reading?.weighInKey -> copy(reading = reading.completedBy(frame))
        // Without its main frame, a second impedance has no weight to go with.
        frame.isLowFrequency || frame.weighInKey == lastSkipped -> this
        frame.profileId == savedProfileId -> copy(reading = frame, skippedProfileId = null)
        else -> copy(skippedProfileId = frame.profileId, lastSkipped = frame.weighInKey)
    }

    private fun S400Measurement.completedBy(frame: S400Measurement): S400Measurement = when {
        frame.isLowFrequency -> copy(impedanceLowOhm = frame.impedanceLowOhm)
        // A restarted scan can receive the main frame again, which lacks the second impedance.
        frame == copy(impedanceLowOhm = null) -> this
        else -> frame
    }
}
