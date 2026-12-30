package com.miscalebridge.app.history

import com.miscalebridge.app.backup.importedRow
import com.miscalebridge.app.backup.scaleRow
import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.db.toEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class DeletionStepTest {

    @Test fun aSavedReadingIsDeletedInBothPlacesOrNotAtAll() {
        assertEquals(DeletionStep.DELETE_BOTH, step(scaleRow(), canWrite = true))
        assertEquals(DeletionStep.REFUSE, step(scaleRow(), canWrite = false))
    }

    @Test fun anImportOfThisAppsOwnRecordIsDeletedInBothPlacesOrNotAtAll() {
        val own = importedRow().copy(dataOriginPackageName = OWN)
        assertEquals(DeletionStep.DELETE_BOTH, step(own, canWrite = true))
        assertEquals(DeletionStep.REFUSE, step(own, canWrite = false))
    }

    @Test fun anUnmarkedReadingIsDeletedInHealthConnectWhereAllowed() {
        val unmarked = scaleRow().copy(writtenRecordCount = 0)
        assertEquals(DeletionStep.DELETE_BOTH, step(unmarked, canWrite = true))
        assertEquals(DeletionStep.DELETE_HERE, step(unmarked, canWrite = false))
    }

    @Test fun anotherAppsWeighInIsDeletedHereOnly() {
        for (canWrite in listOf(true, false)) {
            assertEquals(DeletionStep.DELETE_HERE, step(importedRow(), canWrite))
            assertEquals(DeletionStep.DELETE_HERE, step(importedRow().copy(dataOriginPackageName = null), canWrite))
        }
    }

    private fun step(row: WeighInEntity, canWrite: Boolean) =
        deletionStep(row.toEntry().healthConnectCopy(OWN)) { canWrite }

    private companion object { const val OWN = "com.miscalebridge.app" }
}
