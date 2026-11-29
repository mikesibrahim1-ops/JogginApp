package com.example.joggingapp

data class Point(
    val lat: Double,
    val lon: Double,
    val timeMs: Long,
    val speed: Float,
    // Height in metres and where it came from; null on older saves and pause markers.
    val alt: Double? = null,
    val baro: Boolean? = null,
    // True on the first point recorded after a pause: no distance, time or climb joins it to
    // the point before. Saved routes use this because JSON can't hold the NaN pause markers.
    val afterPause: Boolean? = null
)
