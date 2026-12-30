package com.miscalebridge.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.miscalebridge.app.history.MeasurementHistory
import com.miscalebridge.app.history.WeighInDeletion
import com.miscalebridge.app.ui.exact

fun pageSections(entry: MeasurementHistory.Entry, ownPackage: String): List<MetricSection> =
    readingSections(entry.measurement, entry.derived).filter { it.metrics.isNotEmpty() } +
        MetricSection("Details", buildList {
            entry.measurement.heartRateBpm?.let { add(Metric("Heart rate", "$it bpm")) }
            add(Metric("Source", when {
                !entry.isImported -> "S400 scale"
                entry.dataOriginPackageName == ownPackage -> "This app"
                else -> entry.originName ?: "Unknown app"
            }))
            add(Metric("Health Connect", when {
                entry.isImported -> "Imported from there"
                entry.isInHealthConnect -> "Saved"
                else -> "Not marked as saved"
            }))
        })

@Composable
fun WeighInPage(
    entry: MeasurementHistory.Entry,
    ownPackage: String,
    deletion: WeighInDeletion,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReadingHeadline(entry.measurement, entry.derived, time = entry.measurement.timestamp.exact())
        Spacer(Modifier.height(8.dp))
        pageSections(entry, ownPackage).forEach { Section(it) }
        DeleteButton(entry, ownPackage, deletion, modifier = Modifier.fillMaxWidth())
    }
}
