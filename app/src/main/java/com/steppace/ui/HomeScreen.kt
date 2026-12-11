package com.steppace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.steppace.core.Format
import com.steppace.core.LiveState
import com.steppace.core.SensorStatus
import com.steppace.data.UserSettings
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    live: LiveState,
    settings: UserSettings,
    streak: Int,
    weekSteps: Int,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onEnableTracking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nf = NumberFormat.getIntegerInstance()
    val units = settings.units
    val progress = if (live.goal > 0) live.steps.toFloat() / live.goal else 0f

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (streak > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        "$streak-day streak",
                        modifier = Modifier.padding(start = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        when {
            !permissionGranted -> NoticeCard(
                title = "Allow activity recognition",
                body = "JeKe StepPace needs this permission to read your phone's step sensor. Nothing leaves your phone.",
                actionLabel = "Allow",
                onAction = onRequestPermission,
                secondaryLabel = "App settings",
                onSecondary = onOpenAppSettings,
            )
            !settings.trackingEnabled -> NoticeCard(
                title = "Tracking is off",
                body = "Turn tracking on to count steps and measure your pace in the background.",
                actionLabel = "Turn on",
                onAction = onEnableTracking,
            )
            live.sensorStatus == SensorStatus.NO_SENSOR -> NoticeCard(
                title = "No step sensor found",
                body = "This phone does not report a step counter or step detector, so StepPace cannot count steps here.",
                actionLabel = "App settings",
                onAction = onOpenAppSettings,
            )
        }

        ProgressRing(
            progress = progress,
            modifier = Modifier
                .size(250.dp)
                .align(Alignment.CenterHorizontally),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    nf.format(live.steps),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "of ${nf.format(live.goal)} steps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (live.steps >= live.goal) "Goal reached" else "${(progress * 100).roundToInt()}%",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "This week",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${nf.format(weekSteps)} / ${nf.format(settings.weeklyGoal)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (weekSteps.toFloat() / settings.weeklyGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                Icons.Filled.Straighten,
                "${Format.distance(live.distanceM, units)} ${Format.distanceUnit(units)}",
                "Distance",
                Modifier.weight(1f),
            )
            StatTile(
                Icons.Filled.LocalFireDepartment,
                "${live.calories.roundToInt()} kcal",
                "Calories",
                Modifier.weight(1f),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            StatTile(
                Icons.Filled.Timer,
                Format.activeTime(live.activeSeconds),
                "Active",
                Modifier.weight(1f),
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    SectionTitle("Live pace", Modifier.padding(start = 8.dp).weight(1f))
                    Text(
                        if (live.paceSecPerKm != null) "Walking" else "Idle",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (live.paceSecPerKm != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Metric(Format.pace(live.paceSecPerKm, units), "min ${Format.paceUnit(units)}", emphasis = true)
                    Metric(Format.speed(live.speedMps, units), Format.speedUnit(units))
                    Metric(Format.cadence(live.cadenceSpm), "steps/min")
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
            Column(Modifier.padding(18.dp)) {
                SectionTitle("Steps by hour")
                Spacer(Modifier.height(12.dp))
                val currentHour = LocalTime.now().hour
                BarChart(
                    values = live.hourly,
                    labels = List(24) { if (it % 6 == 0) it.toString() else "" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    isHighlighted = { it == currentHour },
                )
            }
        }
    }
}
