package com.miscalebridge.app.health

import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.db.isFromScale

sealed interface ImportStep {
    data object Add : ImportStep
    data object Refresh : ImportStep
    data object Keep : ImportStep
    data class Link(val unmarked: List<WeighInEntity>) : ImportStep
}

/**
 * This app writes a record at the reading's own time, so its record belongs to the reading at that second even when
 * the scale's frame carried another profile id than the saved one. Another app's record there may be a different
 * weigh-in and never marks a reading.
 */
fun importStep(storedAtThatSecond: List<WeighInEntity>, profileId: Int, writtenByThisApp: Boolean): ImportStep {
    val readings = storedAtThatSecond.filter { it.isFromScale }
    if (writtenByThisApp && readings.isNotEmpty()) {
        val unmarked = readings.filter { it.writtenRecordCount == 0 }
        return if (unmarked.isEmpty()) ImportStep.Keep else ImportStep.Link(unmarked)
    }
    val sameKey = storedAtThatSecond.find { it.profileId == profileId }
    // An earlier import can lack body composition that Health Connect has now; a scale reading is fuller than any import.
    return when {
        sameKey == null -> ImportStep.Add
        sameKey.isFromScale -> ImportStep.Keep
        else -> ImportStep.Refresh
    }
}
