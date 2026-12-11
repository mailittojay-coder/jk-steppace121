package com.steppace.tracking

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.steppace.core.Calc
import com.steppace.core.Hourly
import com.steppace.core.LiveState
import com.steppace.core.Milestones
import com.steppace.core.PaceEstimator
import com.steppace.core.SensorStatus
import com.steppace.core.SessionCodec
import com.steppace.core.SessionState
import com.steppace.core.Stats
import com.steppace.core.UnitSystem
import com.steppace.data.DailySteps
import com.steppace.data.SettingsRepository
import com.steppace.data.StepDao
import com.steppace.data.WalkSession
import com.steppace.service.Notifications
import com.steppace.service.Sounds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** What the "walk finished" dialog shows. [saved] is false for walks too short to keep. */
data class WalkSummary(val session: WalkSession, val saved: Boolean)

/**
 * Process-wide step tracker. The foreground service feeds it sensor events; the UI observes
 * [live], [session] and [summary].
 *
 * All mutable state is touched on the main thread only (sensor callbacks and the service
 * ticker both run there); database writes are handed to a single IO consumer so they stay ordered.
 */
class StepTracker(
    context: Context,
    private val dao: StepDao,
    private val settingsRepo: SettingsRepository,
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("tracker", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Channel<DailySteps>(Channel.UNLIMITED)
    private val loaded = CompletableDeferred<Unit>()

    private val pace = PaceEstimator()

    // Today's running totals.
    private var todayKey = LocalDate.now().toString()
    private var steps = 0
    private var distanceM = 0.0
    private var calories = 0.0
    private var activeMs = 0L
    private var hourly = IntArray(24)

    // Step-counter bookkeeping.
    private var counterBase = prefs.getLong(KEY_COUNTER, -1L)
    private var bootBase = prefs.getInt(KEY_BOOT, -1)
    private var firstCounterEvent = true
    private var lastStepElapsed = 0L

    // Persistence throttling.
    private var dirty = false
    private var sessionDirty = false
    private var lastPersistElapsed = 0L

    // Sensor configuration, set by the service once it knows what hardware exists.
    private var countFromCounter = true
    private var paceFromDetector = false
    private var sensorStatus = SensorStatus.UNKNOWN

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private val _session = MutableStateFlow<SessionState?>(null)
    val session: StateFlow<SessionState?> = _session.asStateFlow()

    private val _summary = MutableStateFlow<WalkSummary?>(null)
    val summary: StateFlow<WalkSummary?> = _summary.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            for (day in writes) dao.upsertDay(day)
        }
        scope.launch {
            dao.getDay(todayKey)?.let { row ->
                steps = row.steps
                distanceM = row.distanceM
                calories = row.calories
                activeMs = row.activeSeconds * 1000L
                hourly = Hourly.decode(row.hourly)
            }
            restoreSession()
            publish()
            loaded.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    // ---------------------------------------------------------------------------------------
    // Sensor input
    // ---------------------------------------------------------------------------------------

    fun configureSources(hasCounter: Boolean, hasDetector: Boolean) {
        countFromCounter = hasCounter
        paceFromDetector = hasCounter && hasDetector
        sensorStatus = SensorStatus.OK
        publish()
    }

    fun setSensorStatus(status: SensorStatus) {
        sensorStatus = status
        publish()
    }

    /** TYPE_STEP_COUNTER event: cumulative steps since the phone booted. */
    fun onCounter(value: Float, nowElapsed: Long) {
        if (!countFromCounter) return
        val v = value.toLong()
        val boot = bootCount()

        val rebooted = boot != -1 && bootBase != -1 && boot != bootBase
        val delta = when {
            counterBase < 0L -> 0L
            rebooted -> v
            v >= counterBase -> v - counterBase
            else -> v // counter reset without a detected reboot
        }
        val firstEverReading = counterBase < 0L
        counterBase = v
        bootBase = boot
        if (firstEverReading) saveCounterBase()

        // The first reading after the service starts includes steps taken while we were not
        // running. Those still count toward the day, but they are not live walking.
        val catchUp = firstCounterEvent && delta > 8
        firstCounterEvent = false

        if (delta > 0L) addSteps(delta.toInt(), nowElapsed, live = !catchUp)
    }

    /** TYPE_STEP_DETECTOR event: exactly one step, delivered immediately. */
    fun onDetector(nowElapsed: Long) {
        if (paceFromDetector) {
            pace.onSteps(1, nowElapsed)
            publish()
        } else if (!countFromCounter) {
            addSteps(1, nowElapsed, live = true)
        }
    }

    /** Called about once per second by the service. */
    fun tick(nowElapsed: Long) {
        rollDayIfNeeded()
        pace.update(nowElapsed)
        publish()
        if ((dirty || sessionDirty) && nowElapsed - lastPersistElapsed >= PERSIST_INTERVAL_MS) {
            persist()
        }
    }

    /** Write everything out now (service shutting down). */
    fun flush() = persist()

    // ---------------------------------------------------------------------------------------
    // Core accounting
    // ---------------------------------------------------------------------------------------

    private fun addSteps(n: Int, now: Long, live: Boolean) {
        rollDayIfNeeded()
        val before = steps
        val st = settingsRepo.settings.value

        if (live && !paceFromDetector) pace.onSteps(n, now)
        val cadence = if (live) pace.cadenceSpm else null

        val stride = Calc.strideLengthM(st.heightCm, cadence, st.manualStrideM, st.autoStride)
        val dist = n * stride

        val dtSec: Double = if (live) {
            val gap = now - lastStepElapsed
            val seconds = if (lastStepElapsed > 0L && gap in 1L..3000L) gap / 1000.0 else n * 0.6
            lastStepElapsed = now
            seconds
        } else {
            n / (Calc.DEFAULT_CADENCE_SPM / 60.0)
        }

        val speed = Calc.speedMps(cadence ?: Calc.DEFAULT_CADENCE_SPM, stride)
        val kcal = Calc.netKcal(speed, st.weightKg, dtSec)

        steps += n
        distanceM += dist
        calories += kcal
        activeMs += (dtSec * 1000.0).toLong()
        hourly[LocalTime.now().hour] += n
        dirty = true

        if (live) {
            val s = _session.value
            if (s != null && !s.isPaused) {
                val paceNow = cadence?.let { Calc.paceSecPerKm(Calc.speedMps(it, stride)) }
                _session.value = s.applySteps(n, dist, kcal, paceNow, now)
                sessionDirty = true
            }
        }

        publish()
        checkMilestones(before, st.dailyGoal, st.goalNotification, st.milestoneSounds, live)
    }

    private fun rollDayIfNeeded() {
        val key = LocalDate.now().toString()
        if (key == todayKey) return
        persist() // flush the finished day under its own key
        todayKey = key
        steps = 0
        distanceM = 0.0
        calories = 0.0
        activeMs = 0L
        hourly = IntArray(24)
        dirty = true
    }

    /** Fires once per day for each of the 50% and 100% marks of the daily goal. */
    private fun checkMilestones(before: Int, goal: Int, notify: Boolean, sound: Boolean, live: Boolean) {
        for (percent in Milestones.crossed(before, steps, goal)) {
            val key = if (percent >= 100) KEY_GOAL_DATE else KEY_HALF_DATE
            if (prefs.getString(key, "") == todayKey) continue
            prefs.edit().putString(key, todayKey).apply()
            if (notify) {
                if (percent >= 100) Notifications.goalReached(app, steps) else Notifications.halfway(app, steps, goal)
            }
            // Steps recovered after the service was not running are not worth a sound.
            if (sound && live) Sounds.playMilestone(app, percent)
        }
    }

    private fun publish() {
        val st = settingsRepo.settings.value
        val cadence = pace.cadenceSpm
        val stride = Calc.strideLengthM(st.heightCm, cadence, st.manualStrideM, st.autoStride)
        val speed = cadence?.let { Calc.speedMps(it, stride) }
        val paceSec = speed?.let { Calc.paceSecPerKm(it) }
        _live.value = LiveState(
            steps = steps,
            distanceM = distanceM,
            calories = calories,
            activeSeconds = activeMs / 1000L,
            hourly = hourly.toList(),
            cadenceSpm = cadence,
            speedMps = if (paceSec != null) speed else null,
            paceSecPerKm = paceSec,
            sensorStatus = sensorStatus,
            goal = st.dailyGoal,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Walk sessions
    // ---------------------------------------------------------------------------------------

    fun startSession() {
        if (_session.value != null) return
        val units = settingsRepo.settings.value.units
        _summary.value = null
        _session.value = SessionState(
            startedAtMs = System.currentTimeMillis(),
            segmentStartElapsed = SystemClock.elapsedRealtime(),
            splitUnitM = if (units == UnitSystem.METRIC) 1000.0 else Calc.METERS_PER_MILE,
        )
        persistSession()
    }

    fun pauseSession() {
        val s = _session.value ?: return
        if (s.isPaused) return
        _session.value = s.copy(
            accumulatedMs = s.movingMs(SystemClock.elapsedRealtime()),
            segmentStartElapsed = null,
        )
        persistSession()
    }

    fun resumeSession() {
        val s = _session.value ?: return
        if (!s.isPaused) return
        _session.value = s.copy(segmentStartElapsed = SystemClock.elapsedRealtime())
        persistSession()
    }

    fun stopSession() {
        val s = _session.value ?: return
        val now = SystemClock.elapsedRealtime()
        val durationSec = s.movingMs(now) / 1000L
        val keep = s.steps >= MIN_SAVED_STEPS && durationSec >= MIN_SAVED_SECONDS

        val walk = WalkSession(
            startedAtMs = s.startedAtMs,
            durationSec = durationSec,
            steps = s.steps,
            distanceM = s.distanceM,
            calories = s.calories,
            avgPaceSecPerKm = s.avgPaceSecPerKm(now),
            bestPaceSecPerKm = s.bestPaceSecPerKm,
            avgCadenceSpm = s.avgCadenceSpm(now),
            splitsSec = s.splitsSec.joinToString(","),
            splitUnitM = s.splitUnitM,
            paceSeries = s.paceSamples.joinToString(","),
        )

        _session.value = null
        sessionDirty = false
        prefs.edit().remove(KEY_SESSION).apply()

        if (keep) scope.launch(Dispatchers.IO) { dao.insertSession(walk) }
        _summary.value = WalkSummary(walk, keep)
    }

    /** Steps since Monday: saved days plus today's live count. */
    suspend fun weekStepsNow(): Int {
        val today = LocalDate.now()
        val start = Stats.weekStart(today)
        val past = if (today == start) {
            0L
        } else {
            dao.daysBetween(start.toString(), today.minusDays(1).toString()).sumOf { it.steps.toLong() }
        }
        return (past + steps).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun dismissSummary() {
        _summary.value = null
    }

    /** Derive a personal step length from a walk whose real distance the user knows. */
    fun calibrateStride(walkSteps: Int, actualDistanceM: Double): Boolean {
        if (walkSteps < 30 || actualDistanceM <= 0.0) return false
        val stride = actualDistanceM / walkSteps
        if (stride !in 0.3..1.6) return false
        settingsRepo.update { it.copy(manualStrideM = stride) }
        return true
    }

    fun deleteSession(session: WalkSession) {
        scope.launch(Dispatchers.IO) { dao.deleteSession(session) }
    }

    // ---------------------------------------------------------------------------------------
    // Persistence
    // ---------------------------------------------------------------------------------------

    private fun persist() {
        writes.trySend(
            DailySteps(
                date = todayKey,
                steps = steps,
                distanceM = distanceM,
                calories = calories,
                activeSeconds = activeMs / 1000L,
                hourly = Hourly.encode(hourly),
                goal = settingsRepo.settings.value.dailyGoal,
            )
        )
        // The counter baseline is saved together with the totals so they never disagree:
        // after a crash, steps taken since the last save are recovered from the sensor delta.
        saveCounterBase()
        persistSession()
        dirty = false
        lastPersistElapsed = SystemClock.elapsedRealtime()
    }

    private fun saveCounterBase() {
        prefs.edit().putLong(KEY_COUNTER, counterBase).putInt(KEY_BOOT, bootBase).apply()
    }

    private fun persistSession() {
        val s = _session.value
        if (s == null) {
            prefs.edit().remove(KEY_SESSION).apply()
        } else {
            prefs.edit().putString(KEY_SESSION, SessionCodec.encode(s)).apply()
        }
        sessionDirty = false
    }

    private fun restoreSession() {
        val restored = SessionCodec.decode(prefs.getString(KEY_SESSION, null)) ?: return
        val now = SystemClock.elapsedRealtime()
        val start = restored.segmentStartElapsed
        // A start time in the future means the phone rebooted; resume as paused.
        _session.value = if (start != null && start > now) restored.copy(segmentStartElapsed = null) else restored
    }

    private fun bootCount(): Int = try {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
    } catch (e: Exception) {
        -1
    }

    private companion object {
        const val KEY_COUNTER = "counter_base"
        const val KEY_BOOT = "boot_base"
        const val KEY_SESSION = "session"
        const val KEY_GOAL_DATE = "goal_notified_date"
        const val KEY_HALF_DATE = "half_notified_date"
        const val PERSIST_INTERVAL_MS = 15_000L
        const val MIN_SAVED_STEPS = 10
        const val MIN_SAVED_SECONDS = 10L
    }
}
