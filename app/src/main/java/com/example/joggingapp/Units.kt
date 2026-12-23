package com.example.joggingapp

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** jog_prefs key for the Options-pane "Units" switch. Absent = miles (UK default). */
const val PREF_DISTANCE_UNIT = "distance_unit"

const val KM_PER_MILE = 1.609344

/**
 * Distance/speed display unit. Everything is stored and calculated in metres/km and m/s;
 * only what the user SEES is converted (exercise-target goals are typed in the chosen unit and
 * stored in km). Achievements and the 1 km / 5 km records stay in km: they are named after
 * km distances ("Run 5 km", "10K Crusher").
 */
enum class DistanceUnit(val code: String) {
    MILES("mi"), KILOMETRES("km");

    /** Kilometres → this unit. */
    fun fromKm(km: Double): Double = if (this == MILES) km / KM_PER_MILE else km
    fun fromKm(km: Float): Float = fromKm(km.toDouble()).toFloat()
    /** A distance typed in this unit → kilometres (what targets are stored in). */
    fun toKm(value: Double): Double = if (this == MILES) value * KM_PER_MILE else value
    fun toKm(value: Float): Float = toKm(value.toDouble()).toFloat()
    /** A stored km amount shown in this unit: "5", "6.2" (no trailing ".0"). */
    fun amountText(km: Float): String {
        val v = fromKm(km.toDouble())
        val r = Math.round(v * 10) / 10.0
        return if (r % 1.0 == 0.0) r.toLong().toString() else String.format("%.1f", r)
    }
    fun progressText(S: AppStrings, curKm: Float, goalKm: Float): String {
        val cur = String.format("%.1f", fromKm(curKm.toDouble())); val goal = amountText(goalKm)
        return if (this == MILES) S.exProgressMi(cur, goal) else S.exProgressKm(cur, goal)
    }
    /** Metres per second → mph or km/h. */
    fun speedFromMs(ms: Double): Double = fromKm(ms * 3.6)
    fun speedFromMs(ms: Float): Float = speedFromMs(ms.toDouble()).toFloat()
    /** Metres in one of this unit (for whole-unit voice cues). */
    val metres: Double get() = if (this == MILES) KM_PER_MILE * 1000.0 else 1000.0

    fun distLabel(S: AppStrings): String = if (this == MILES) S.unitMiles else S.km
    fun speedLabel(S: AppStrings): String = if (this == MILES) S.statMph else S.statKmh
    fun distHeader(S: AppStrings): String = if (this == MILES) S.statDistanceMi else S.statDistanceKm

    companion object {
        fun fromCode(code: String?): DistanceUnit = values().firstOrNull { it.code == code } ?: MILES
    }
}

/**
 * The app-wide chosen unit. Compose state, so every screen that reads [Units.current]
 * redraws as soon as the Options toggle changes. Code without Compose (the tracking
 * service, share text) calls [read] for the persisted value.
 */
object Units {
    var current: DistanceUnit by mutableStateOf(DistanceUnit.MILES)
        private set

    fun read(context: Context): DistanceUnit = DistanceUnit.fromCode(
        context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).getString(PREF_DISTANCE_UNIT, null))

    fun load(context: Context) { current = read(context) }

    fun set(context: Context, unit: DistanceUnit) {
        context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
            .edit().putString(PREF_DISTANCE_UNIT, unit.code).apply()
        current = unit
    }
}
