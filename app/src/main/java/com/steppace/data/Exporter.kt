package com.steppace.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.steppace.core.Csv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Writes the user's data as two CSV files in the cache folder, ready to share. Always metric. */
object Exporter {

    suspend fun export(context: Context, dao: StepDao): List<Uri> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = LocalDate.now().toString()

        val dailyCsv = Csv.build(
            listOf("date", "steps", "distance_km", "calories_kcal", "active_minutes", "goal", "goal_met"),
            dao.allDays().map { d ->
                listOf(
                    d.date,
                    d.steps,
                    d.distanceM / 1000.0,
                    d.calories,
                    d.activeSeconds / 60.0,
                    d.goal,
                    d.steps >= d.goal,
                )
            },
        )

        val zone = ZoneId.systemDefault()
        val walksCsv = Csv.build(
            listOf(
                "start", "duration_sec", "steps", "distance_km", "calories_kcal",
                "avg_pace_min_per_km", "best_pace_min_per_km", "avg_cadence_spm",
                "split_length_km", "splits_sec", "pace_series_sec_per_km",
            ),
            dao.allSessions().map { w ->
                listOf(
                    Instant.ofEpochMilli(w.startedAtMs).atZone(zone).toLocalDateTime().withNano(0).toString(),
                    w.durationSec,
                    w.steps,
                    w.distanceM / 1000.0,
                    w.calories,
                    w.avgPaceSecPerKm?.let { it / 60.0 },
                    w.bestPaceSecPerKm?.let { it / 60.0 },
                    w.avgCadenceSpm,
                    w.splitUnitM / 1000.0,
                    w.splits.joinToString(";"),
                    w.paceSeries.replace(',', ';'),
                )
            },
        )

        val dailyFile = File(dir, "jeke-steppace-daily-$stamp.csv").apply { writeText(dailyCsv) }
        val walksFile = File(dir, "jeke-steppace-walks-$stamp.csv").apply { writeText(walksCsv) }

        val authority = "${context.packageName}.fileprovider"
        listOf(dailyFile, walksFile).map { FileProvider.getUriForFile(context, authority, it) }
    }
}
