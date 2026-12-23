package com.example.joggingapp

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.osmdroid.views.MapView
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dark map for dark mode. The OSM tiles only come in a light style, so in dark mode they
 * are recoloured on the phone: brightness is inverted (white streets → near-black), then
 * the hue is turned 180° back so water stays blue, parks green and main roads warm. A
 * slight dim keeps the brightest parts from glaring at night. No other tile server needed.
 * Light mode, and the route snapshots used for history cards and sharing, keep the
 * normal map.
 */
object MapDark {
    /** Rec. 709 luminance weights used by the hue rotation. */
    private const val LR = 0.213f
    private const val LG = 0.715f
    private const val LB = 0.072f
    /** Overall level after inverting (1 = as inverted, lower = darker). */
    const val DIM = 0.88f

    /** 4×5 colour matrix (android.graphics.ColorMatrix layout): invert, hue +180°, dim. */
    fun matrix(): FloatArray {
        val invert = floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        )
        return concat(dimMatrix(DIM), concat(hueRotation(180.0), invert))
    }

    /** Applies [matrix] to one ARGB colour; for tests and for reasoning about the look. */
    fun apply(r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
        val m = matrix()
        fun ch(row: Int) = (m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4])
            .toInt().coerceIn(0, 255)
        return Triple(ch(0), ch(1), ch(2))
    }

    private fun hueRotation(deg: Double): FloatArray {
        val c = cos(Math.toRadians(deg)).toFloat(); val s = sin(Math.toRadians(deg)).toFloat()
        return floatArrayOf(
            LR + c * (1 - LR) + s * (-LR), LG + c * (-LG) + s * (-LG), LB + c * (-LB) + s * (1 - LB), 0f, 0f,
            LR + c * (-LR) + s * 0.143f, LG + c * (1 - LG) + s * 0.140f, LB + c * (-LB) + s * (-0.283f), 0f, 0f,
            LR + c * (-LR) + s * (-(1 - LR)), LG + c * (-LG) + s * LG, LB + c * (1 - LB) + s * LB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun dimMatrix(k: Float) = floatArrayOf(
        k, 0f, 0f, 0f, 0f,
        0f, k, 0f, 0f, 0f,
        0f, 0f, k, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** a ∘ b: apply b first, then a (4×5 matrices with an implicit last row 0 0 0 0 1). */
    private fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 4) {
            for (j in 0 until 5) {
                var v = 0f
                for (k in 0 until 4) v += a[i * 5 + k] * b[k * 5 + j]
                if (j == 4) v += a[i * 5 + 4]
                out[i * 5 + j] = v
            }
        }
        return out
    }

    /** Turns the dark recolouring on or off for one map. */
    fun set(mapView: MapView, dark: Boolean) {
        mapView.overlayManager.tilesOverlay.setColorFilter(
            if (dark) ColorMatrixColorFilter(ColorMatrix(matrix())) else null)
        // Area outside the tiles (while loading / past the edge) matches the mode.
        mapView.overlayManager.tilesOverlay.loadingBackgroundColor =
            if (dark) android.graphics.Color.rgb(32, 33, 36) else android.graphics.Color.rgb(230, 230, 230)
        mapView.overlayManager.tilesOverlay.loadingLineColor =
            if (dark) android.graphics.Color.rgb(48, 49, 52) else android.graphics.Color.rgb(200, 192, 192)
        mapView.invalidate()
    }
}

/** Keeps [mapView]'s tiles in step with the app's dark mode, switching live when it changes. */
@Composable
fun FollowDarkMode(mapView: MapView) {
    val dark = !MaterialTheme.colors.isLight
    LaunchedEffect(mapView, dark) { MapDark.set(mapView, dark) }
}
