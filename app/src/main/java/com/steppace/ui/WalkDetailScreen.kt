package com.steppace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steppace.core.Format
import com.steppace.core.Records
import com.steppace.core.RecordsCalc
import com.steppace.core.UnitSystem
import com.steppace.data.WalkSession
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** One saved walk in detail: headline numbers, pace over time, splits and any records it holds. */
@Composable
fun WalkDetailScreen(
    walk: WalkSession,
    units: UnitSystem,
    records: Records,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nf = NumberFormat.getIntegerInstance()
    val badges = RecordsCalc.badgesFor(records, walk.startedAtMs)
    val samples = remember(walk.paceSeries) { smooth(walk.paceSamples.map { if (it > 0) it.toDouble() else null }) }
    val known = samples.filterNotNull()
    val title = Instant.ofEpochMilli(walk.startedAtMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.getDefault()))

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }

        if (badges.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    badges.forEach { badge ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(
                                "Record: $badge",
                                Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Metric(Format.distance(walk.distanceM, units), Format.distanceUnit(units), emphasis = true)
                    Metric(Format.duration(walk.durationSec), "time", emphasis = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Metric(Format.pace(walk.avgPaceSecPerKm, units), "avg ${Format.paceUnit(units)}")
                    Metric(Format.pace(walk.bestPaceSecPerKm, units), "best ${Format.paceUnit(units)}")
                    Metric(Format.cadence(walk.avgCadenceSpm), "steps/min")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Metric(nf.format(walk.steps), "steps")
                    Metric("${walk.calories.roundToInt()}", "kcal")
                }
            }
        }

        if (known.size >= 3) {
            SectionTitle("Pace over time")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineChart(
                        values = samples,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        invertY = true,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "00:00",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            Format.duration(walk.durationSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Faster is higher. Fastest ${Format.pace(known.min(), units)}, slowest " +
                            "${Format.pace(known.max(), units)} ${Format.paceUnit(units)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (walk.splits.isNotEmpty()) {
            SectionTitle("Splits")
            SplitsTable(walk.splits, walk.splitUnitM, units)
        }
    }
}

/** Three-point moving average that keeps gaps (nulls) as gaps. */
private fun smooth(values: List<Double?>): List<Double?> =
    values.mapIndexed { i, v ->
        if (v == null) {
            null
        } else {
            val from = maxOf(0, i - 1)
            val to = minOf(values.lastIndex, i + 1)
            (from..to).mapNotNull { values[it] }.average()
        }
    }
