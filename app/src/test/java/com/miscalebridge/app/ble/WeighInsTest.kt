package com.miscalebridge.app.ble

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant

class WeighInsTest {

    private val mine = S400Measurement(
        weightKg = 70.5,
        heartRateBpm = 72,
        impedanceOhm = 540.0,
        impedanceLowOhm = null,
        isLowFrequency = false,
        timestamp = Instant.ofEpochSecond(1_700_000_000L),
        profileId = 1,
        rawHex = "deadbeef",
    )
    private val mineMerged = mine.copy(impedanceLowOhm = 500.0)
    private val myNext = mine.copy(timestamp = mine.timestamp.plusSeconds(120))
    private val other = mine.copy(weightKg = 55.0, timestamp = mine.timestamp.plusSeconds(60), profileId = 2)

    private val start = WeighIns().withSavedProfile(1)

    @Test fun theSecondFrameCompletesTheReading() {
        assertEquals(mineMerged, start.receiving(mine, second(mine)).reading)
    }

    @Test fun aRepeatedMainFrameKeepsTheSecondImpedance() {
        assertEquals(mineMerged, start.receiving(mine, second(mine), mine).reading)
    }

    @Test fun theNextWeighInStartsWithoutTheSecondImpedance() {
        assertEquals(myNext, start.receiving(mine, second(mine), myNext).reading)
    }

    @Test fun theSecondFrameOfAMissedWeighInCompletesNothing() {
        assertEquals(null, start.receiving(second(mine)).reading)
        assertEquals(mine, start.receiving(mine, second(myNext)).reading)
    }

    @Test fun anotherProfileLeavesTheReadingAlone() {
        val after = start.receiving(mine, other, second(other))
        assertEquals(mine, after.reading)
        assertEquals(2, after.skippedProfileId)
    }

    @Test fun anotherProfileIsNoReading() {
        assertEquals(null, start.receiving(other, second(other)).reading)
    }

    @Test fun aProfileThatSettingsRefusesIsAnotherProfile() {
        for (id in listOf(0, 17, 255)) {
            val after = start.receiving(other.copy(profileId = id))
            assertEquals(null, after.reading)
            assertEquals(id, after.skippedProfileId)
        }
    }

    @Test fun theNoticeStaysUntilTheNextAcceptedWeighIn() {
        val skipped = start.receiving(mine, other)
        assertEquals(2, skipped.receiving(mine, second(mine)).skippedProfileId)
        assertEquals(2, skipped.withSavedProfile(1).skippedProfileId)
        assertEquals(null, skipped.receiving(myNext).skippedProfileId)
    }

    @Test fun aCorrectedNumberAppliesFromTheNextWeighIn() {
        val corrected = start.receiving(other).withSavedProfile(2)
        assertEquals(null, corrected.skippedProfileId)
        assertEquals(corrected, corrected.receiving(other, second(other)))

        val next = other.copy(timestamp = other.timestamp.plusSeconds(60))
        assertEquals(next, corrected.receiving(next).reading)
    }

    @Test fun aSkippedWeighInStaysSkippedWithoutANoticeAfterAnotherChange() {
        val changedTwice = start.receiving(other).withSavedProfile(2).withSavedProfile(1)
        assertEquals(changedTwice, changedTwice.receiving(other))
    }

    @Test fun anAcceptedWeighInIsStillCompletedAfterTheNumberChanged() {
        val after = start.receiving(mine).withSavedProfile(2).receiving(mine, second(mine))
        assertEquals(mineMerged, after.reading)
        assertEquals(null, after.skippedProfileId)
    }

    @Test fun aFrameWithNeitherWeightNorImpedanceChangesNothing() {
        val empties = listOf(
            empty(profileId = 1, at = mine.timestamp),
            empty(profileId = 1, at = myNext.timestamp),
            empty(profileId = 0, at = myNext.timestamp),
        )
        for (before in listOf(start, start.receiving(mine), start.receiving(mine, other))) {
            for (empty in empties) assertEquals(before, before.receiving(empty))
        }
    }

    @Test fun aDeletedReadingIsClearedAndItsLaterFramesAreIgnored() {
        val deleted = start.receiving(mine).withDeleted(mine.weighInKey)
        assertEquals(null, deleted.reading)
        assertEquals(true, deleted.isDeleted(mine.weighInKey))
        assertEquals(deleted, deleted.receiving(second(mine), mine))
        assertEquals(myNext, deleted.receiving(myNext).reading)
    }

    @Test fun deletingAnOlderWeighInKeepsTheReading() {
        val after = start.receiving(mine, myNext).withDeleted(mine.weighInKey)
        assertEquals(myNext, after.reading)
        assertEquals(myNext, after.receiving(mine).reading)
        assertEquals(false, after.isDeleted(myNext.weighInKey))
    }

    private fun WeighIns.receiving(vararg frames: S400Measurement) = frames.fold(this) { state, f -> state.receiving(f) }

    private fun second(main: S400Measurement) = main.copy(
        weightKg = 0.0, heartRateBpm = null, impedanceOhm = null, impedanceLowOhm = 500.0, isLowFrequency = true,
    )

    private fun empty(profileId: Int, at: Instant): S400Measurement {
        val body = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
            .put(profileId.toByte()).putInt(0).putInt(at.epochSecond.toInt())
        return S400Parser.parse(body.array())!!
    }
}
