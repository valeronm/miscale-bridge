package com.miscalebridge.app.backup

import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.db.isFromScale

data class WeighInPlan(
    val added: List<WeighInEntity>,
    val replaced: List<WeighInEntity>,
    val kept: Int,
)

/** A stored weigh-in stays, unless it came from Health Connect and [backup] has the scale's own, fuller reading. */
fun planWeighIns(stored: List<WeighInEntity>, backup: List<WeighInEntity>): WeighInPlan {
    val storedByKey = stored.associateBy { it.key }
    val (added, present) = backup.partition { it.key !in storedByKey }
    val (replaced, kept) = present.partition { it.isFromScale && !storedByKey.getValue(it.key).isFromScale }
    // The replaced row came from Health Connect, so at least its weight record is there.
    val marked = replaced.map { it.copy(writtenRecordCount = it.writtenRecordCount.coerceAtLeast(1)) }
    return WeighInPlan(added, marked, kept.size)
}

enum class SettingsStep { RESTORE, KEEP, ASK }

fun settingsStep(stored: BackupSettings?, backup: BackupSettings?): SettingsStep = when {
    backup == null || backup == stored -> SettingsStep.KEEP
    stored == null -> SettingsStep.RESTORE
    else -> SettingsStep.ASK
}

enum class AutoWriteStep { NONE, ON, ASK_PERMISSION, STAYS_OFF }

fun autoWriteStep(wanted: Boolean, available: Boolean, permitted: Boolean): AutoWriteStep = when {
    !wanted -> AutoWriteStep.NONE
    !available -> AutoWriteStep.STAYS_OFF
    permitted -> AutoWriteStep.ON
    else -> AutoWriteStep.ASK_PERMISSION
}

internal val WeighInEntity.key: Pair<Int, Long> get() = profileId to timestampEpochSec
