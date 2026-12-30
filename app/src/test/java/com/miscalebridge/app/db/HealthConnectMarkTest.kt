package com.miscalebridge.app.db

import com.miscalebridge.app.backup.importedRow
import com.miscalebridge.app.backup.scaleRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConnectMarkTest {

    private val unwritten = scaleRow().copy(writtenRecordCount = 0)

    @Test fun theSecondFrameKeepsTheMarkOfTheFirst() {
        val first = unwritten.copy(impedanceLowOhm = null, writtenRecordCount = 6)
        assertEquals(unwritten.copy(writtenRecordCount = 6), unwritten.keepingMarkOf(first))
    }

    @Test fun aScaleReadingOverAnImportStaysMarked() {
        val import = importedRow().copy(writtenRecordCount = 0)
        assertTrue(unwritten.keepingMarkOf(import).toEntry().isInHealthConnect)
    }

    @Test fun aLaterWriteMarksAnUnwrittenRow() {
        assertEquals(scaleRow().copy(writtenRecordCount = 4), scaleRow().copy(writtenRecordCount = 4).keepingMarkOf(unwritten))
    }

    @Test fun aWeighInThatWasNeverWrittenHasNoMark() {
        assertFalse(unwritten.keepingMarkOf(null).toEntry().isInHealthConnect)
        assertFalse(unwritten.keepingMarkOf(unwritten).toEntry().isInHealthConnect)
    }
}
