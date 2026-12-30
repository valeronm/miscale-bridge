package com.miscalebridge.app.ui.screens

import com.miscalebridge.app.backup.importedRow
import com.miscalebridge.app.backup.scaleRow
import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.db.toEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class WeighInPageTest {

    @Test fun aScaleReadingShowsEverySection() {
        assertEquals(
            listOf("Body composition", "Water compartments", "Impedance", "Details"),
            sections(scaleRow()).map { it.title },
        )
        assertEquals(
            listOf(Metric("Heart rate", "72 bpm"), Metric("Source", "S400 scale"), Metric("Health Connect", "Saved")),
            details(scaleRow()),
        )
    }

    @Test fun missingValuesAndTheirSectionsAreLeftOut() {
        val weightAndFat = importedRow().copy(bodyFatPercent = 20.0)
        assertEquals(
            listOf(
                MetricSection("Body composition", listOf(Metric("Body fat", "20.0 %", "13.8 kg"))),
                MetricSection("Details", details(weightAndFat)),
            ),
            sections(weightAndFat),
        )
        assertEquals(listOf("Details"), sections(importedRow()).map { it.title })
    }

    @Test fun anImportShowsTheAppItCameFrom() {
        fun source(row: WeighInEntity) = details(row).single { it.label == "Source" }.value
        assertEquals("Example Scale", source(importedRow()))
        assertEquals("com.example.scale", source(importedRow().copy(dataOriginAppLabel = null)))
        assertEquals("This app", source(importedRow().copy(dataOriginPackageName = OWN, dataOriginAppLabel = "MiScale Bridge")))
    }

    @Test fun aReadingWithoutAMarkIsNotShownAsSaved() {
        assertEquals("Not marked as saved", details(scaleRow().copy(writtenRecordCount = 0)).last().value)
    }

    private fun sections(row: WeighInEntity) = pageSections(row.toEntry(), OWN)
    private fun details(row: WeighInEntity) = sections(row).last().metrics

    private companion object { const val OWN = "com.miscalebridge.app" }
}
