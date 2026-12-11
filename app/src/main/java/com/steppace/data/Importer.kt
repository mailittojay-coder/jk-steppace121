package com.steppace.data

import android.content.Context
import android.net.Uri
import com.steppace.core.Csv
import com.steppace.core.Hourly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ImportResult(val days: Int, val walks: Int, val skipped: Int)

/** Reads CSV files written by [Exporter] back into the database. Never overwrites better data. */
object Importer {

    suspend fun import(context: Context, uri: Uri, dao: StepDao): ImportResult = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Cannot open file")
        val rows = Csv.parse(bytes.toString(Charsets.UTF_8))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() }
            ?: throw IllegalArgumentException("Empty file")
        val body = rows.drop(1)

        when {
            header.firstOrNull() == "date" && "steps" in header -> importDaily(header, body, dao)
            header.firstOrNull() == "start" && "duration_sec" in header -> importWalks(header, body, dao)
            else -> throw IllegalArgumentException("Not a JeKe StepPace export")
        }
    }

    private fun cell(row: List<String>, index: Int): String =
        if (index >= 0 && index < row.size) row[index].trim() else ""

    private suspend fun importDaily(header: List<String>, body: List<List<String>>, dao: StepDao): ImportResult {
        val iDate = header.indexOf("date")
        val iSteps = header.indexOf("steps")
        val iDist = header.indexOf("distance_km")
        val iKcal = header.indexOf("calories_kcal")
        val iActive = header.indexOf("active_minutes")
        val iGoal = header.indexOf("goal")
        val today = LocalDate.now().toString()

        var imported = 0
        var skipped = 0
        for (row in body) {
            val date = runCatching { LocalDate.parse(cell(row, iDate)) }.getOrNull()
            val steps = cell(row, iSteps).toIntOrNull()
            if (date == null || steps == null || steps < 0 || date.toString() == today) {
                skipped++
                continue
            }
            val existing = dao.getDay(date.toString())
            if (existing != null && existing.steps >= steps) {
                skipped++
                continue
            }
            dao.upsertDay(
                DailySteps(
                    date = date.toString(),
                    steps = steps,
                    distanceM = (cell(row, iDist).toDoubleOrNull() ?: 0.0) * 1000.0,
                    calories = cell(row, iKcal).toDoubleOrNull() ?: 0.0,
                    activeSeconds = ((cell(row, iActive).toDoubleOrNull() ?: 0.0) * 60.0).toLong(),
                    hourly = existing?.hourly ?: Hourly.encode(IntArray(24)),
                    goal = cell(row, iGoal).toIntOrNull() ?: 8000,
                )
            )
            imported++
        }
        return ImportResult(days = imported, walks = 0, skipped = skipped)
    }

    private suspend fun importWalks(header: List<String>, body: List<List<String>>, dao: StepDao): ImportResult {
        val iStart = header.indexOf("start")
        val iDuration = header.indexOf("duration_sec")
        val iSteps = header.indexOf("steps")
        val iDist = header.indexOf("distance_km")
        val iKcal = header.indexOf("calories_kcal")
        val iAvg = header.indexOf("avg_pace_min_per_km")
        val iBest = header.indexOf("best_pace_min_per_km")
        val iCadence = header.indexOf("avg_cadence_spm")
        val iSplitLen = header.indexOf("split_length_km")
        val iSplits = header.indexOf("splits_sec")
        val iSeries = header.indexOf("pace_series_sec_per_km")
        val zone = ZoneId.systemDefault()

        var imported = 0
        var skipped = 0
        for (row in body) {
            val start = runCatching { LocalDateTime.parse(cell(row, iStart)) }.getOrNull()
            val duration = cell(row, iDuration).toLongOrNull()
            if (start == null || duration == null) {
                skipped++
                continue
            }
            val startedAtMs = start.atZone(zone).toInstant().toEpochMilli()
            if (dao.countSessionsAt(startedAtMs) > 0) {
                skipped++
                continue
            }
            dao.insertSession(
                WalkSession(
                    startedAtMs = startedAtMs,
                    durationSec = duration,
                    steps = cell(row, iSteps).toIntOrNull() ?: 0,
                    distanceM = (cell(row, iDist).toDoubleOrNull() ?: 0.0) * 1000.0,
                    calories = cell(row, iKcal).toDoubleOrNull() ?: 0.0,
                    avgPaceSecPerKm = cell(row, iAvg).toDoubleOrNull()?.let { it * 60.0 },
                    bestPaceSecPerKm = cell(row, iBest).toDoubleOrNull()?.let { it * 60.0 },
                    avgCadenceSpm = cell(row, iCadence).toDoubleOrNull(),
                    splitsSec = cell(row, iSplits).replace(';', ','),
                    splitUnitM = (cell(row, iSplitLen).toDoubleOrNull() ?: 1.0) * 1000.0,
                    paceSeries = cell(row, iSeries).replace(';', ','),
                )
            )
            imported++
        }
        return ImportResult(days = 0, walks = imported, skipped = skipped)
    }
}
