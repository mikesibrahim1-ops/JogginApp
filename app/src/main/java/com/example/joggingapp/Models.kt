package com.example.joggingapp

data class Point(
    val lat: Double,
    val lon: Double,
    val timeMs: Long,
    val speed: Float,
    // Height in metres and where it came from; null on older saves and pause markers.
    val alt: Double? = null,
    val baro: Boolean? = null
)
