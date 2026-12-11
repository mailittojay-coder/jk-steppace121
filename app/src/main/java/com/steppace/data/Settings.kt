package com.steppace.data

import android.content.Context
import com.steppace.core.UnitSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val dailyGoal: Int = 8000,
    val weeklyGoal: Int = 56_000,
    val heightCm: Int = 170,
    val weightKg: Int = 70,
    val units: UnitSystem = UnitSystem.METRIC,
    /** Calibrated step length in metres; null means "derive from height". */
    val manualStrideM: Double? = null,
    /** Lengthen the estimated stride as cadence rises. */
    val autoStride: Boolean = true,
    val trackingEnabled: Boolean = true,
    val startOnBoot: Boolean = true,
    val goalNotification: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Lifetime totals captured when the average-cadence stat was last reset. */
    val cadenceBaseSteps: Long = 0L,
    val cadenceBaseActiveSec: Long = 0L,
    /** ISO date of the last reset, or empty for "all time". */
    val cadenceSince: String = "",
    val onboarded: Boolean = false,
    /** Target walking pace in seconds per km; 0 means off. */
    val targetPaceSecPerKm: Int = 0,
    val dynamicColors: Boolean = false,
    val eveningReminder: Boolean = true,
    val inactivityReminder: Boolean = false,
    val weeklySummary: Boolean = true,
    val milestoneSounds: Boolean = true,
)

/** SharedPreferences-backed settings exposed as a StateFlow. */
class SettingsRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** An install that already counted steps skips first-run setup after an update. */
    private val existingInstall =
        context.applicationContext.getSharedPreferences("tracker", Context.MODE_PRIVATE).contains("counter_base")

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    fun update(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        save(next)
        _settings.value = next
    }

    private fun load(): UserSettings {
        val d = UserSettings()
        val stride = prefs.getFloat(KEY_STRIDE, -1f)
        return UserSettings(
            dailyGoal = prefs.getInt(KEY_GOAL, d.dailyGoal),
            weeklyGoal = prefs.getInt(KEY_WEEKLY_GOAL, d.weeklyGoal),
            heightCm = prefs.getInt(KEY_HEIGHT, d.heightCm),
            weightKg = prefs.getInt(KEY_WEIGHT, d.weightKg),
            units = if (prefs.getString(KEY_UNITS, "metric") == "imperial") UnitSystem.IMPERIAL else UnitSystem.METRIC,
            manualStrideM = if (stride > 0f) stride.toDouble() else null,
            autoStride = prefs.getBoolean(KEY_AUTO_STRIDE, d.autoStride),
            trackingEnabled = prefs.getBoolean(KEY_TRACKING, d.trackingEnabled),
            startOnBoot = prefs.getBoolean(KEY_BOOT, d.startOnBoot),
            goalNotification = prefs.getBoolean(KEY_GOAL_NOTIF, d.goalNotification),
            keepScreenOn = prefs.getBoolean(KEY_SCREEN_ON, d.keepScreenOn),
            cadenceBaseSteps = prefs.getLong(KEY_CAD_STEPS, d.cadenceBaseSteps),
            cadenceBaseActiveSec = prefs.getLong(KEY_CAD_ACTIVE, d.cadenceBaseActiveSec),
            cadenceSince = prefs.getString(KEY_CAD_SINCE, d.cadenceSince) ?: "",
            onboarded = prefs.getBoolean(KEY_ONBOARDED, existingInstall),
            targetPaceSecPerKm = prefs.getInt(KEY_TARGET_PACE, d.targetPaceSecPerKm),
            dynamicColors = prefs.getBoolean(KEY_DYNAMIC, d.dynamicColors),
            eveningReminder = prefs.getBoolean(KEY_EVENING, d.eveningReminder),
            inactivityReminder = prefs.getBoolean(KEY_INACTIVE, d.inactivityReminder),
            weeklySummary = prefs.getBoolean(KEY_WEEKLY, d.weeklySummary),
            milestoneSounds = prefs.getBoolean(KEY_MILESTONE_SOUNDS, d.milestoneSounds),
        )
    }

    private fun save(s: UserSettings) {
        prefs.edit()
            .putInt(KEY_GOAL, s.dailyGoal)
            .putInt(KEY_WEEKLY_GOAL, s.weeklyGoal)
            .putInt(KEY_HEIGHT, s.heightCm)
            .putInt(KEY_WEIGHT, s.weightKg)
            .putString(KEY_UNITS, if (s.units == UnitSystem.IMPERIAL) "imperial" else "metric")
            .putFloat(KEY_STRIDE, s.manualStrideM?.toFloat() ?: -1f)
            .putBoolean(KEY_AUTO_STRIDE, s.autoStride)
            .putBoolean(KEY_TRACKING, s.trackingEnabled)
            .putBoolean(KEY_BOOT, s.startOnBoot)
            .putBoolean(KEY_GOAL_NOTIF, s.goalNotification)
            .putBoolean(KEY_SCREEN_ON, s.keepScreenOn)
            .putLong(KEY_CAD_STEPS, s.cadenceBaseSteps)
            .putLong(KEY_CAD_ACTIVE, s.cadenceBaseActiveSec)
            .putString(KEY_CAD_SINCE, s.cadenceSince)
            .putBoolean(KEY_ONBOARDED, s.onboarded)
            .putInt(KEY_TARGET_PACE, s.targetPaceSecPerKm)
            .putBoolean(KEY_DYNAMIC, s.dynamicColors)
            .putBoolean(KEY_EVENING, s.eveningReminder)
            .putBoolean(KEY_INACTIVE, s.inactivityReminder)
            .putBoolean(KEY_WEEKLY, s.weeklySummary)
            .putBoolean(KEY_MILESTONE_SOUNDS, s.milestoneSounds)
            .apply()
    }

    private companion object {
        const val KEY_GOAL = "goal"
        const val KEY_WEEKLY_GOAL = "weekly_goal"
        const val KEY_HEIGHT = "height_cm"
        const val KEY_WEIGHT = "weight_kg"
        const val KEY_UNITS = "units"
        const val KEY_STRIDE = "manual_stride_m"
        const val KEY_AUTO_STRIDE = "auto_stride"
        const val KEY_TRACKING = "tracking_enabled"
        const val KEY_BOOT = "start_on_boot"
        const val KEY_GOAL_NOTIF = "goal_notification"
        const val KEY_SCREEN_ON = "keep_screen_on"
        const val KEY_CAD_STEPS = "cadence_base_steps"
        const val KEY_CAD_ACTIVE = "cadence_base_active_sec"
        const val KEY_CAD_SINCE = "cadence_since"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_TARGET_PACE = "target_pace_sec_km"
        const val KEY_DYNAMIC = "dynamic_colors"
        const val KEY_EVENING = "evening_reminder"
        const val KEY_INACTIVE = "inactivity_reminder"
        const val KEY_WEEKLY = "weekly_summary"
        const val KEY_MILESTONE_SOUNDS = "milestone_sounds"
    }
}
