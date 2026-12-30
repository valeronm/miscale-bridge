package com.miscalebridge.app.backup

import com.miscalebridge.app.db.toEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class RestorePlanTest {

    @Test fun anEmptyPhoneTakesEveryWeighIn() {
        assertEquals(
            WeighInPlan(added = listOf(scaleRow(), importedRow()), replaced = emptyList(), kept = 0),
            planWeighIns(stored = emptyList(), backup = listOf(scaleRow(), importedRow())),
        )
    }

    @Test fun aStoredScaleReadingStays() {
        val stored = scaleRow().copy(writtenRecordCount = 0)
        assertEquals(
            WeighInPlan(added = emptyList(), replaced = emptyList(), kept = 1),
            planWeighIns(listOf(stored), listOf(scaleRow())),
        )
        assertEquals(
            WeighInPlan(added = emptyList(), replaced = emptyList(), kept = 1),
            planWeighIns(listOf(stored), listOf(scaleRow().copy(rawHex = ""))),
        )
    }

    @Test fun aScaleReadingReplacesAHealthConnectImport() {
        assertEquals(
            WeighInPlan(added = emptyList(), replaced = listOf(scaleRow()), kept = 0),
            planWeighIns(listOf(scaleRow().copy(rawHex = "", impedanceOhm = null)), listOf(scaleRow())),
        )
    }

    @Test fun aReplacedImportStaysMarkedAsInHealthConnect() {
        assertEquals(
            listOf(true),
            planWeighIns(
                stored = listOf(scaleRow().copy(rawHex = "", writtenRecordCount = 0)),
                backup = listOf(scaleRow().copy(writtenRecordCount = 0)),
            ).replaced.map { it.toEntry().isInHealthConnect },
        )
    }

    @Test fun aStoredImportStaysOverAnotherImport() {
        assertEquals(
            WeighInPlan(added = emptyList(), replaced = emptyList(), kept = 1),
            planWeighIns(listOf(importedRow()), listOf(importedRow().copy(weightKg = 1.0))),
        )
    }

    @Test fun theSameTimeUnderAnotherProfileIsAnotherWeighIn() {
        val other = scaleRow().copy(profileId = 3)
        assertEquals(
            WeighInPlan(added = listOf(other), replaced = emptyList(), kept = 0),
            planWeighIns(listOf(scaleRow()), listOf(other)),
        )
    }

    @Test fun autoWriteGoesOnOnlyWithPermission() {
        fun step(wanted: Boolean = true, available: Boolean = true, permitted: Boolean = true) =
            autoWriteStep(wanted, available, permitted)
        assertEquals(AutoWriteStep.ON, step())
        assertEquals(AutoWriteStep.ASK_PERMISSION, step(permitted = false))
        assertEquals(AutoWriteStep.STAYS_OFF, step(available = false, permitted = false))
        assertEquals(AutoWriteStep.NONE, step(wanted = false))
    }

    @Test fun settingsAreAskedAboutOnlyWhenBothSidesHaveDifferentOnes() {
        val other = settings().copy(autoWrite = false)
        assertEquals(SettingsStep.RESTORE, settingsStep(stored = null, backup = settings()))
        assertEquals(SettingsStep.ASK, settingsStep(stored = other, backup = settings()))
        assertEquals(SettingsStep.KEEP, settingsStep(stored = settings(), backup = settings()))
        assertEquals(SettingsStep.KEEP, settingsStep(stored = settings(), backup = null))
        assertEquals(SettingsStep.KEEP, settingsStep(stored = null, backup = null))
    }
}
