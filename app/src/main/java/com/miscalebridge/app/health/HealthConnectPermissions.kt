package com.miscalebridge.app.health

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import kotlin.reflect.KClass

/** [WRITES] and [READS] are separate so that each flow requests only the permissions it needs. */
object HealthConnectPermissions {
    /** Every type a weigh-in is written as. */
    val RECORD_TYPES: List<KClass<out Record>> = listOf(
        WeightRecord::class,
        BodyFatRecord::class,
        BoneMassRecord::class,
        LeanBodyMassRecord::class,
        BodyWaterMassRecord::class,
        BasalMetabolicRateRecord::class,
    )

    val WRITES: Set<String> = RECORD_TYPES.map { HealthPermission.getWritePermission(it) }.toSet()

    val READS: Set<String> = RECORD_TYPES.map { HealthPermission.getReadPermission(it) }.toSet() +
        // Without this HC silently truncates readRecords to the last 30 days.
        HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
}
