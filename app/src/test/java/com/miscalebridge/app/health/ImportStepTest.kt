package com.miscalebridge.app.health

import com.miscalebridge.app.backup.importedRow
import com.miscalebridge.app.backup.scaleRow
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportStepTest {

    private val unmarked = scaleRow().copy(profileId = SAVED_ID, writtenRecordCount = 0)
    private val unmarkedUnderAnotherId = unmarked.copy(profileId = SAVED_ID + 1)
    private val imported = importedRow().copy(profileId = SAVED_ID)

    @Test fun thisAppsRecordLinksAnUnmarkedReading() {
        assertEquals(ImportStep.Link(listOf(unmarked)), importStep(listOf(unmarked), SAVED_ID, writtenByThisApp = true))
    }

    @Test fun thisAppsRecordLinksAReadingUnderAnotherProfileId() {
        assertEquals(
            ImportStep.Link(listOf(unmarkedUnderAnotherId)),
            importStep(listOf(unmarkedUnderAnotherId), SAVED_ID, writtenByThisApp = true),
        )
    }

    @Test fun aReadingIsLinkedBesideTheSecondRowOfAnEarlierImport() {
        assertEquals(
            ImportStep.Link(listOf(unmarkedUnderAnotherId)),
            importStep(listOf(imported, unmarkedUnderAnotherId), SAVED_ID, writtenByThisApp = true),
        )
    }

    @Test fun aMarkedReadingIsKept() {
        for (reading in listOf(unmarked, unmarkedUnderAnotherId)) {
            assertEquals(
                ImportStep.Keep,
                importStep(listOf(reading.copy(writtenRecordCount = 1)), SAVED_ID, writtenByThisApp = true),
            )
        }
    }

    @Test fun anotherAppsRecordNeverLinks() {
        assertEquals(ImportStep.Keep, importStep(listOf(unmarked), SAVED_ID, writtenByThisApp = false))
        assertEquals(ImportStep.Add, importStep(listOf(unmarkedUnderAnotherId), SAVED_ID, writtenByThisApp = false))
    }

    @Test fun aRecordWithoutAReadingIsAddedOnceAndThenRefreshed() {
        for (own in listOf(true, false)) {
            assertEquals(ImportStep.Add, importStep(emptyList(), SAVED_ID, own))
            assertEquals(ImportStep.Refresh, importStep(listOf(imported), SAVED_ID, own))
        }
    }

    private companion object { const val SAVED_ID = 3 }
}
