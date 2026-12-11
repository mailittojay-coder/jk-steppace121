package com.steppace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steppace.core.Format
import com.steppace.core.UnitSystem
import com.steppace.data.UserSettings
import java.text.NumberFormat

/** First-run setup: units, body measurements and a daily goal. */
@Composable
fun OnboardingScreen(
    settings: UserSettings,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    onFinish: () -> Unit,
) {
    val nf = NumberFormat.getIntegerInstance()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Welcome to JeKe StepPace", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "A few details make your distance, pace and calories more accurate. " +
                    "Everything stays on your phone and you can change it any time in Settings.",
                style = MaterialTheme.typography.bodyMedium,
            )

            SectionTitle("Units")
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

            SectionTitle("About you")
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

            SectionTitle("Your goal")
            Stepper(
                label = "Daily steps",
                value = nf.format(settings.dailyGoal),
                onMinus = { onChange { it.copy(dailyGoal = (it.dailyGoal - 500).coerceAtLeast(1000)) } },
                onPlus = { onChange { it.copy(dailyGoal = (it.dailyGoal + 500).coerceAtMost(50_000)) } },
            )

            Text(
                "Tip: after a walk of a distance you know, enter it in the walk summary. " +
                    "JeKe StepPace then learns your real step length and pace gets much more accurate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) {
                Text("Get started")
            }
        }
    }
}
