package com.steppace.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steppace.StepPaceApp
import com.steppace.core.DayPoint
import com.steppace.core.Stats
import com.steppace.core.Records
import com.steppace.core.RecordsCalc
import com.steppace.core.WalkLite
import com.steppace.data.Exporter
import com.steppace.data.ImportResult
import com.steppace.data.Importer
import com.steppace.data.StepTotals
import com.steppace.data.UserSettings
import com.steppace.data.WalkSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as StepPaceApp

    val tracker = app.tracker
    val settingsRepo = app.settingsRepo

    val live = tracker.live
    val session = tracker.session
    val summary = tracker.summary
    val settings: StateFlow<UserSettings> = settingsRepo.settings

    /** Saved history merged with today's live numbers (today is not in the database until flushed). */
    val days: StateFlow<Map<LocalDate, DayPoint>> =
        combine(app.db.stepDao().observeRecentDays(4000), live) { rows, now ->
            val map = HashMap<LocalDate, DayPoint>(rows.size + 1)
            for (r in rows) {
                val d = LocalDate.parse(r.date)
                map[d] = DayPoint(d, r.steps, r.goal, r.distanceM)
            }
            val today = LocalDate.now()
            map[today] = DayPoint(today, now.steps, now.goal, now.distanceM)
            map
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val streak: StateFlow<Int> = days
        .map { map ->
            Stats.currentStreak(
                map.mapValues { (_, p) -> p.steps > 0 && p.steps >= p.goal },
                LocalDate.now(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Steps since Monday, including today's live count. */
    val weekSteps: StateFlow<Int> = days
        .map { Stats.weekSteps(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Writes the daily and walk CSV files and returns shareable URIs for them. */
    suspend fun exportCsv(): List<Uri> = Exporter.export(app, app.db.stepDao())

    private val allWalks: StateFlow<List<WalkSession>> = app.db.stepDao().observeSessions(2000)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Personal bests across every saved walk and day. */
    val records: StateFlow<Records> = combine(allWalks, days) { walks, dayMap ->
        RecordsCalc.compute(
            walks.map {
                WalkLite(it.startedAtMs, it.distanceM, it.durationSec, it.avgPaceSecPerKm, it.splits, it.splitUnitM)
            },
            dayMap,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Records())

    suspend fun importCsv(uri: Uri): ImportResult = Importer.import(app, uri, app.db.stepDao())

    val walks: StateFlow<List<WalkSession>> = app.db.stepDao().observeSessions(50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Lifetime totals of saved days before today. Re-subscribes when the date changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val pastTotals: StateFlow<StepTotals> =
        flow {
            while (true) {
                emit(LocalDate.now().toString())
                delay(60_000L)
            }
        }
            .distinctUntilChanged()
            .flatMapLatest { today -> app.db.stepDao().observeTotalsBefore(today) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StepTotals(0L, 0L))

    private fun lifetimeSteps(): Long = pastTotals.value.steps + live.value.steps
    private fun lifetimeActiveSec(): Long = pastTotals.value.activeSeconds + live.value.activeSeconds

    /** Average steps per active minute since the last reset (or ever, if never reset). */
    val cadenceAverage: StateFlow<CadenceAverage> =
        combine(pastTotals, live, settings) { past, now, st ->
            val steps = past.steps + now.steps - st.cadenceBaseSteps
            val active = past.activeSeconds + now.activeSeconds - st.cadenceBaseActiveSec
            CadenceAverage(Stats.avgCadenceSpm(steps, active), st.cadenceSince)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CadenceAverage(null, ""))

    fun resetCadenceAverage() {
        val steps = lifetimeSteps()
        val active = lifetimeActiveSec()
        val today = LocalDate.now().toString()
        settingsRepo.update {
            it.copy(cadenceBaseSteps = steps, cadenceBaseActiveSec = active, cadenceSince = today)
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) = settingsRepo.update(transform)
}

/** [cadenceSpm] is null until there is a minute of activity; [since] is an ISO date or empty for all time. */
data class CadenceAverage(val cadenceSpm: Double?, val since: String)
