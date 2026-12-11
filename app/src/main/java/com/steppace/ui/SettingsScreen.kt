package com.steppace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.os.Build
import com.steppace.core.Calc
import com.steppace.core.Format
import com.steppace.core.UnitSystem
import com.steppace.data.UserSettings
import java.text.NumberFormat
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nf = NumberFormat.getIntegerInstance()

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Group("Goal")
        Stepper(
            label = "Daily step goal",
            value = nf.format(settings.dailyGoal),
            onMinus = { onChange { it.copy(dailyGoal = (it.dailyGoal - 500).coerceAtLeast(1000)) } },
            onPlus = { onChange { it.copy(dailyGoal = (it.dailyGoal + 500).coerceAtMost(50_000)) } },
        )
        Stepper(
            label = "Weekly step goal",
            value = nf.format(settings.weeklyGoal),
            onMinus = { onChange { it.copy(weeklyGoal = (it.weeklyGoal - 5000).coerceAtLeast(10_000)) } },
            onPlus = { onChange { it.copy(weeklyGoal = (it.weeklyGoal + 5000).coerceAtMost(300_000)) } },
        )

        Group("Body and accuracy")
        Text(
            "Height and weight drive step length and calories. Better numbers mean better distance and pace.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Stepper(
            label = "Height",
            value = Format.height(settings.heightCm, settings.units),
            onMinus = { onChange { it.copy(heightCm = Format.stepHeightCm(it.heightCm, -1, it.units).coerceIn(100, 230)) } },
            onPlus = { onChange { it.copy(heightCm = Format.stepHeightCm(it.heightCm, 1, it.units).coerceIn(100, 230)) } },
        )
        Stepper(
            label = "Weight",
            value = Format.weight(settings.weightKg, settings.units),
            onMinus = { onChange { it.copy(weightKg = (it.weightKg - 1).coerceAtLeast(30)) } },
            onPlus = { onChange { it.copy(weightKg = (it.weightKg + 1).coerceAtMost(250)) } },
        )
        ToggleRow(
            title = "Adapt step length to speed",
            subtitle = "Estimate a longer stride when you walk faster",
            checked = settings.autoStride,
            onChange = { c -> onChange { it.copy(autoStride = c) } },
        )
        val manual = settings.manualStrideM
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Step length", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (manual != null) {
                        "Calibrated: ${String.format(Locale.getDefault(), "%.0f", manual * 100)} cm"
                    } else {
                        "Estimated from your height. Finish a walk of known distance to calibrate."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (manual != null) {
                TextButton(onClick = { onChange { it.copy(manualStrideM = null) } }) { Text("Reset") }
            }
        }

        Group("Walk pace target")
        Text(
            "Set a target and your phone vibrates during a recorded walk when you stay too slow " +
                "(two short pulses) or too fast (one long pulse) for a while.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Stepper(
            label = "Target pace",
            value = if (settings.targetPaceSecPerKm <= 0) {
                "Off"
            } else {
                "${Format.pace(settings.targetPaceSecPerKm.toDouble(), settings.units)} ${Format.paceUnit(settings.units)}"
            },
            onMinus = {
                onChange {
                    it.copy(targetPaceSecPerKm = if (it.targetPaceSecPerKm <= 240) 0 else it.targetPaceSecPerKm - 15)
                }
            },
            onPlus = {
                onChange {
                    it.copy(
                        targetPaceSecPerKm = if (it.targetPaceSecPerKm <= 0) 600 else (it.targetPaceSecPerKm + 15).coerceAtMost(1200),
                    )
                }
            },
        )

        Group("Units")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = settings.units == UnitSystem.METRIC,
                onClick = { onChange { it.copy(units = UnitSystem.METRIC) } },
                label = { Text("Metric (km)") },
            )
            FilterChip(
                selected = settings.units == UnitSystem.IMPERIAL,
                onClick = { onChange { it.copy(units = UnitSystem.IMPERIAL) } },
                label = { Text("Imperial (mi)") },
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Group("Appearance")
            ToggleRow(
                title = "Use system colours",
                subtitle = "Match your wallpaper colours (Android 12 and newer)",
                checked = settings.dynamicColors,
                onChange = { c -> onChange { it.copy(dynamicColors = c) } },
            )
        }

        Group("Tracking")
        ToggleRow(
            title = "Track steps in the background",
            subtitle = "Keeps a small notification with your live count",
            checked = settings.trackingEnabled,
            onChange = { c -> onChange { it.copy(trackingEnabled = c) } },
        )
        ToggleRow(
            title = "Start after reboot",
            subtitle = "Resume tracking when the phone turns on",
            checked = settings.startOnBoot,
            onChange = { c -> onChange { it.copy(startOnBoot = c) } },
        )
        ToggleRow(
            title = "Goal notification",
            subtitle = "Get notified when you reach your daily goal",
            checked = settings.goalNotification,
            onChange = { c -> onChange { it.copy(goalNotification = c) } },
        )
        ToggleRow(
            title = "Milestone sounds",
            subtitle = "Play a sound at 50% and 100% of your daily goal (not on silent or vibrate)",
            checked = settings.milestoneSounds,
            onChange = { c -> onChange { it.copy(milestoneSounds = c) } },
        )
        ToggleRow(
            title = "Keep screen on during a walk",
            subtitle = "Handy for watching your pace live",
            checked = settings.keepScreenOn,
            onChange = { c -> onChange { it.copy(keepScreenOn = c) } },
        )

        Group("Reminders")
        ToggleRow(
            title = "Evening nudge",
            subtitle = "Once, after 7 pm, if you are well short of your daily goal",
            checked = settings.eveningReminder,
            onChange = { c -> onChange { it.copy(eveningReminder = c) } },
        )
        ToggleRow(
            title = "Inactivity reminder",
            subtitle = "After an hour without steps, between 9 am and 9 pm",
            checked = settings.inactivityReminder,
            onChange = { c -> onChange { it.copy(inactivityReminder = c) } },
        )
        ToggleRow(
            title = "Weekly summary",
            subtitle = "A recap of your week on Sunday evening",
            checked = settings.weeklySummary,
            onChange = { c -> onChange { it.copy(weeklySummary = c) } },
        )

        Group("Your data")
        Text(
            "Export your daily steps and recorded walks as CSV files you can open in a spreadsheet " +
                "or keep as a backup. Distances are in km and pace in min/km.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
            Text("Export data as CSV")
        }
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Text("Import data from CSV")
        }
        Text(
            "Import reads the files you exported earlier, for example after moving to a new phone. " +
                "It never replaces a day that already has more steps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Group("About")
        Text(
            "JeKe StepPace reads your phone's built-in step sensor. Everything stays on this device. " +
                "If steps stop counting in the background, set battery usage for JeKe StepPace to " +
                "\"Unrestricted\" in the system app settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Pace is estimated from your walking cadence and step length, not GPS, so it works indoors " +
                "and on a treadmill. Calibrate your step length for best accuracy. Default step length " +
                "is about ${(Calc.strideLengthM(170, null, null, false) * 100).toInt()} cm at 170 cm height.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Group(title: String) {
    Column(Modifier.padding(top = 12.dp)) {
        SectionTitle(title, Modifier.padding(bottom = 4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
internal fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalIconButton(onClick = onMinus) { Icon(Icons.Filled.Remove, contentDescription = "Decrease $label") }
        Text(
            value,
            Modifier
                .padding(horizontal = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        FilledTonalIconButton(onClick = onPlus) { Icon(Icons.Filled.Add, contentDescription = "Increase $label") }
    }
}

@Composable
internal fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
