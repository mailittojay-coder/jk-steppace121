package com.steppace.core

enum class SensorStatus { UNKNOWN, OK, NO_SENSOR, NO_PERMISSION }

/** Everything the UI and notification need to know about "today, right now". */
data class LiveState(
    val steps: Int = 0,
    val distanceM: Double = 0.0,
    val calories: Double = 0.0,
    val activeSeconds: Long = 0L,
    val hourly: List<Int> = List(24) { 0 },
    val cadenceSpm: Double? = null,
    val speedMps: Double? = null,
    val paceSecPerKm: Double? = null,
    val sensorStatus: SensorStatus = SensorStatus.UNKNOWN,
    val goal: Int = 8000,
)
