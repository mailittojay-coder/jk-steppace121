package com.steppace.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.steppace.core.Calc
import com.steppace.core.Format
import com.steppace.core.LiveState
import com.steppace.core.Pace
import com.steppace.core.PaceZone
import com.steppace.core.Records
import com.steppace.core.RecordsCalc
import com.steppace.core.SessionState
import com.steppace.core.UnitSystem
import com.steppace.data.UserSettings
import com.steppace.data.WalkSession
import com.steppace.tracking.WalkSummary
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val walkDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())

private fun formatWalkDate(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(walkDateFormat)

@Composable
fun WalkScreen(
    session: SessionState?,
    live: LiveState,
    settings: UserSettings,
    walks: List<WalkSession>,
    records: Records,
    summary: WalkSummary?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onDeleteWalk: (WalkSession) -> Unit,
    onDismissSummary: () -> Unit,
    onCalibrate: (steps: Int, distanceM: Double) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val units = settings.units

    // Re-read the monotonic clock twice a second while a walk is on screen.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(session != null) {
        while (session != null) {
            now = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }

    var detail by remember { mutableStateOf<WalkSession?>(null) }
    val selected = detail
    if (selected != null) {
        BackHandler { detail = null }
        WalkDetailScreen(selected, units, records, onBack = { detail = null }, modifier = modifier)
        return
    }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Walk", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        if (session == null) {
            IdleWalkCard(onStart)
        } else {
            ActiveWalk(session, live, units, now, settings.targetPaceSecPerKm, onPause, onResume, onStop)
        }

        if (session == null) {
            SectionTitle("Recent walks")
            if (walks.isEmpty()) {
                Text(
                    "Walks you record show up here with their pace, distance and splits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                walks.forEach { w -> WalkRow(w, units, onDeleteWalk, onOpen = { detail = w }) }
            }
        }
    }

    if (summary != null) {
        SummaryDialog(summary, units, records, onDismissSummary, onCalibrate)
    }
}

@Composable
private fun IdleWalkCard(onStart: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.DirectionsWalk, contentDescription = null, modifier = Modifier.size(32.dp))
            Text("Record a walk", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Track time, distance, live pace and per-split pace for a single walk. " +
                    "Your all-day step count keeps running either way.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("Start walk", Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ActiveWalk(
    s: SessionState,
    live: LiveState,
    units: UnitSystem,
    now: Long,
    targetPaceSecPerKm: Int,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val nf = NumberFormat.getIntegerInstance()
    val movingSec = s.movingMs(now) / 1000L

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
            Text(
                if (s.isPaused) "Paused" else "Walking",
                style = MaterialTheme.typography.labelLarge,
                color = if (s.isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
            Metric(Format.duration(movingSec), "moving time", emphasis = true)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Metric(Format.distance(s.distanceM, units), Format.distanceUnit(units))
                Metric(
                    if (s.isPaused) "--:--" else Format.pace(live.paceSecPerKm, units),
                    "pace ${Format.paceUnit(units)}",
                )
                Metric(Format.pace(s.avgPaceSecPerKm(now), units), "avg ${Format.paceUnit(units)}")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Metric(nf.format(s.steps), "steps")
                Metric(Format.cadence(if (s.isPaused) null else live.cadenceSpm), "steps/min")
                Metric("${s.calories.roundToInt()}", "kcal")
            }
            if (targetPaceSecPerKm > 0) {
                val zone = if (s.isPaused) null else live.paceSecPerKm?.let { Pace.zone(it, targetPaceSecPerKm) }
                val zoneLabel = when (zone) {
                    PaceZone.ON_PACE -> "on pace"
                    PaceZone.TOO_SLOW -> "too slow"
                    PaceZone.TOO_FAST -> "too fast"
                    null -> "waiting for pace"
                }
                Text(
                    "Target ${Format.pace(targetPaceSecPerKm.toDouble(), units)} ${Format.paceUnit(units)} · $zoneLabel",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (zone == PaceZone.ON_PACE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (s.bestPaceSecPerKm != null) {
                Text(
                    "Best pace ${Format.pace(s.bestPaceSecPerKm, units)} ${Format.paceUnit(units)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.isPaused) {
            Button(onClick = onResume, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("Resume", Modifier.padding(start = 8.dp))
            }
        } else {
            FilledTonalButton(onClick = onPause, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Pause, contentDescription = null)
                Text("Pause", Modifier.padding(start = 8.dp))
            }
        }
        Button(
            onClick = onStop,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null)
            Text("Finish", Modifier.padding(start = 8.dp))
        }
    }

    if (s.splitsSec.isNotEmpty()) {
        SectionTitle("Splits")
        SplitsTable(s.splitsSec, s.splitUnitM, units)
    }
}

@Composable
internal fun SplitsTable(splits: List<Int>, splitUnitM: Double, units: UnitSystem) {
    val unitLabel = Format.distanceUnit(units)
    val fastest = splits.minOrNull()
    val slowest = splits.maxOrNull()
    val label = if (splitUnitM >= 1000.0 || units == UnitSystem.IMPERIAL) unitLabel else "lap"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            splits.forEachIndexed { i, sec ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$label ${i + 1}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    val tag = when {
                        splits.size > 1 && sec == fastest -> "fastest"
                        splits.size > 1 && sec == slowest -> "slowest"
                        else -> ""
                    }
                    if (tag.isNotEmpty()) {
                        Text(
                            tag,
                            Modifier.padding(end = 12.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (tag == "fastest") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        Format.duration(sec.toLong()),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkRow(walk: WalkSession, units: UnitSystem, onDelete: (WalkSession) -> Unit, onOpen: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(formatWalkDate(walk.startedAtMs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${Format.distance(walk.distanceM, units)} ${Format.distanceUnit(units)} · ${Format.duration(walk.durationSec)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Avg ${Format.pace(walk.avgPaceSecPerKm, units)} ${Format.paceUnit(units)} · " +
                        "${NumberFormat.getIntegerInstance().format(walk.steps)} steps · ${walk.calories.roundToInt()} kcal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onDelete(walk) }) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete walk")
            }
        }
    }
}

@Composable
private fun SummaryDialog(
    summary: WalkSummary,
    units: UnitSystem,
    records: Records,
    onDismiss: () -> Unit,
    onCalibrate: (steps: Int, distanceM: Double) -> Boolean,
) {
    val w = summary.session
    var measured by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text(if (summary.saved) "Walk saved" else "Walk too short to save") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${Format.distance(w.distanceM, units)} ${Format.distanceUnit(units)} in ${Format.duration(w.durationSec)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("Average pace ${Format.pace(w.avgPaceSecPerKm, units)} ${Format.paceUnit(units)}")
                if (w.bestPaceSecPerKm != null) {
                    Text("Best pace ${Format.pace(w.bestPaceSecPerKm, units)} ${Format.paceUnit(units)}")
                }
                Text("${w.steps} steps · ${w.calories.roundToInt()} kcal")
                val badges = RecordsCalc.badgesFor(records, w.startedAtMs)
                if (badges.isNotEmpty()) {
                    Text(
                        "New record: ${badges.joinToString(", ")}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (w.steps >= 30) {
                    HorizontalDivider()
                    Text(
                        "Know how far you really walked? Enter it to calibrate your step length " +
                            "and make distance and pace more accurate.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = measured,
                        onValueChange = { measured = it; message = null },
                        label = { Text("Actual distance (${Format.distanceUnit(units)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                val v = measured.replace(',', '.').toDoubleOrNull()
                                val meters = when {
                                    v == null -> null
                                    units == UnitSystem.METRIC -> v * 1000.0
                                    else -> v * Calc.METERS_PER_MILE
                                }
                                message = if (meters != null && onCalibrate(w.steps, meters)) {
                                    "Step length updated"
                                } else {
                                    "That distance does not look right for ${w.steps} steps"
                                }
                            },
                            enabled = measured.isNotBlank(),
                        ) { Text("Calibrate") }
                        if (message != null) {
                            Text(message!!, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
    )
}
