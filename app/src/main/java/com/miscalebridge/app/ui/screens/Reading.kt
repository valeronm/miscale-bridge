package com.miscalebridge.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miscalebridge.app.ble.S400Measurement
import com.miscalebridge.app.compose.DerivedComposition
import com.miscalebridge.app.ui.f

data class Metric(val label: String, val value: String, val trailing: String? = null)

data class MetricSection(val title: String, val metrics: List<Metric>)

/** A section other than the water compartments is listed even when it has no values. */
fun readingSections(m: S400Measurement, derived: DerivedComposition): List<MetricSection> = buildList {
    add(MetricSection("Body composition", buildList {
        derived.bodyFatPercent?.let {
            val fatKg = m.weightKg * it / 100.0
            add(Metric("Body fat", "${it.f(1)} %", "${fatKg.f(1)} kg"))
        }
        derived.leanBodyMassKg?.let { add(Metric("Lean mass", "${it.f(1)} kg")) }
        derived.waterPercent?.let { wp ->
            derived.bodyWaterKg?.let { wk ->
                add(Metric("Water", "${wp.f(1)} %", "${wk.f(1)} kg"))
            }
        }
        derived.boneMassKg?.let { add(Metric("Bone", "${it.f(2)} kg")) }
        derived.skeletalMuscleMassKg?.let { add(Metric("Muscle (SMM)", "${it.f(1)} kg")) }
        derived.proteinPercent?.let { add(Metric("Protein", "${it.f(1)} %")) }
        derived.visceralFatRating?.let { add(Metric("Visceral fat", it.f(0))) }
        derived.bmrKcal?.let { add(Metric("BMR", "${it.f(0)} kcal/day")) }
    }))
    if (derived.ecwKg != null) {
        add(MetricSection("Water compartments", buildList {
            add(Metric("Extracellular (ECW)", "${derived.ecwKg.f(1)} L"))
            derived.icwKg?.let { add(Metric("Intracellular (ICW)", "${it.f(1)} L")) }
            derived.bcmKg?.let { add(Metric("Body cell mass", "${it.f(1)} kg")) }
            derived.ecwTbwRatioPct?.let { add(Metric("ECW / TBW", "${it.f(1)} %")) }
        }))
    }
    add(MetricSection("Impedance", buildList {
        m.impedanceOhm?.let { add(Metric("50 kHz", "${it.f(1)} Ω")) }
        m.impedanceLowOhm?.let { add(Metric("250 kHz", "${it.f(1)} Ω")) }
    }))
}

@Composable
fun ReadingHeadline(
    m: S400Measurement,
    derived: DerivedComposition,
    time: String,
    below: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "${m.weightKg.f(1)} kg",
            fontSize = 56.sp,
            fontWeight = FontWeight.Light,
        )
        Text(
            "BMI ${derived.bmi.f(1)}  ·  $time",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        below()
    }
}

@Composable
fun Section(section: MetricSection) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            section.title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        section.metrics.forEach { MetricRow(it) }
    }
}

@Composable
private fun MetricRow(metric: Metric) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(metric.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(metric.value, style = MaterialTheme.typography.bodyLarge)
        if (metric.trailing != null) {
            Text(
                "  ·  ${metric.trailing}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
