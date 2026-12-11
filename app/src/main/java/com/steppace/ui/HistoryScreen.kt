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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steppace.core.DayPoint
import com.steppace.core.Format
import com.steppace.core.Records
import com.steppace.core.Stats
import com.steppace.core.UnitSystem
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HistoryScreen(
    days: Map<LocalDate, DayPoint>,
    units: UnitSystem,
    defaultGoal: Int,
    weeklyGoal: Int,
    streak: Int,
    cadence: CadenceAverage,
    onResetCadence: () -> Unit,
    records: Records,
    modifier: Modifier = Modifier,
) {
    var range by rememberSaveable { mutableIntStateOf(7) }
    var confirmReset by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val series = remember(days, range, today, defaultGoal) { Stats.series(days, today, range, defaultGoal) }
    val summary = remember(series) { Stats.summarize(series) }
    val nf = NumberFormat.getIntegerInstance()
    val totalDistance = series.sumOf { it.distanceM }
    val weekSteps = remember(days, today) { Stats.weekSteps(days, today) }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Weekly goal", Modifier.weight(1f))
                    Text(
                        "${nf.format(weekSteps)} / ${nf.format(weeklyGoal)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                LinearProgressIndicator(
                    progress = { (weekSteps.toFloat() / weeklyGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                )
                val daysLeft = 7 - today.dayOfWeek.value
                val remaining = (weeklyGoal - weekSteps).coerceAtLeast(0)
                Text(
                    when {
                        remaining == 0 -> "Weekly goal reached. Nicely done."
                        daysLeft == 0 -> "${nf.format(remaining)} steps short. A new week starts tomorrow."
                        else -> "${nf.format(remaining)} to go, about " +
                            "${nf.format((remaining + daysLeft - 1) / daysLeft)} a day for the last " +
                            "$daysLeft ${if (daysLeft == 1) "day" else "days"} of the week."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = range == 7, onClick = { range = 7 }, label = { Text("7 days") })
            FilterChip(selected = range == 30, onClick = { range = 30 }, label = { Text("30 days") })
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    "Dashed line is your goal. Solid bars reached it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BarChart(
                    values = series.map { it.steps },
                    labels = series.mapIndexed { i, p ->
                        if (range == 7) {
                            p.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                        } else if ((series.size - 1 - i) % 5 == 0) {
                            p.date.dayOfMonth.toString()
                        } else {
                            ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .padding(top = 12.dp),
                    goal = defaultGoal,
                    isHighlighted = { series[it].steps > 0 && series[it].steps >= series[it].goal },
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(Icons.Filled.TrendingUp, nf.format(summary.avgSteps), "Daily average", Modifier.weight(1f))
            StatTile(Icons.Filled.EmojiEvents, nf.format(summary.bestSteps), "Best day", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                Icons.Filled.LocalFireDepartment,
                "${summary.goalsHit} / $range",
                "Goals hit",
                Modifier.weight(1f),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            StatTile(
                Icons.Filled.Straighten,
                "${Format.distance(totalDistance, units)} ${Format.distanceUnit(units)}",
                "Total distance",
                Modifier.weight(1f),
            )
        }
        if (streak > 0) {
            Text(
                "Current streak: $streak ${if (streak == 1) "day" else "days"} in a row at or above your goal.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
        ) {
            Row(Modifier.padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        SectionTitle("Average steps per minute", Modifier.padding(start = 8.dp))
                    }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            Format.cadence(cadence.cadenceSpm),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "steps/min",
                            Modifier.padding(start = 6.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val sinceText = when {
                        cadence.cadenceSpm == null -> "Walk for a minute or so to see your average."
                        cadence.since.isBlank() -> "All time, over your active walking time."
                        else -> "Since " + runCatching {
                            LocalDate.parse(cadence.since)
                                .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
                        }.getOrDefault(cadence.since)
                    }
                    Text(
                        sinceText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { confirmReset = true }) { Text("Reset") }
            }
        }

        SectionTitle("Personal records")
        val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
        fun walkDate(ms: Long): String =
            Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFmt)

        val items = buildList {
            records.fastestAvgPace?.let { w ->
                add(
                    RecordItem(
                        "Fastest average pace",
                        "${Format.pace(w.avgPaceSecPerKm, units)} ${Format.paceUnit(units)}",
                        "${Format.distance(w.distanceM, units)} ${Format.distanceUnit(units)} on ${walkDate(w.startedAtMs)}",
                    )
                )
            }
            val splitPace = records.fastestSplitPaceSecPerKm
            val splitWalk = records.fastestSplitWalk
            if (splitPace != null && splitWalk != null) {
                add(
                    RecordItem(
                        "Fastest split",
                        "${Format.pace(splitPace, units)} ${Format.paceUnit(units)}",
                        walkDate(splitWalk.startedAtMs),
                    )
                )
            }
            records.longestWalk?.let { w ->
                add(
                    RecordItem(
                        "Longest walk",
                        "${Format.distance(w.distanceM, units)} ${Format.distanceUnit(units)}",
                        "${Format.duration(w.durationSec)} on ${walkDate(w.startedAtMs)}",
                    )
                )
            }
            records.bestDay?.let { d ->
                add(RecordItem("Best day", nf.format(d.steps), d.date.format(dateFmt)))
            }
            records.bestWeekStart?.let { start ->
                add(RecordItem("Best week", nf.format(records.bestWeekSteps), "Week of ${start.format(dateFmt)}"))
            }
            if (records.longestStreak > 0) {
                add(
                    RecordItem(
                        "Longest goal streak",
                        "${records.longestStreak} ${if (records.longestStreak == 1) "day" else "days"}",
                        "In a row at or above your goal",
                    )
                )
            }
        }
        if (items.isEmpty()) {
            Text(
                "Records appear here as you build up history and record walks.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    items.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                item.value,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        SectionTitle("Day by day")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
                series.asReversed().forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (p.date == today) "Today" else p.date.format(fmt),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                "${Format.distance(p.distanceM, units)} ${Format.distanceUnit(units)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            nf.format(p.steps),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (p.steps > 0 && p.steps >= p.goal) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset average?") },
            text = { Text("Your average steps per minute will start again from now. Your step history is not affected.") },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; onResetCadence() }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

private data class RecordItem(val label: String, val value: String, val detail: String)
