package com.example.joggingapp

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged

private const val MAX_ZOOM = 5f

/** How far a picture is zoomed in and moved, for [pinchZoom] and [zoomed]. */
class ZoomState {
    var zoom by mutableStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)

    /** Where a point of the unzoomed picture is now, in a box of [width] x [height]. */
    fun toScreen(x: Float, y: Float, width: Float, height: Float): Offset {
        val cx = width / 2; val cy = height / 2
        return Offset(cx + (x - cx) * zoom + pan.x, cy + (y - cy) * zoom + pan.y)
    }
}

/** Draws this content zoomed and moved by [state]. */
fun Modifier.zoomed(state: ZoomState): Modifier = graphicsLayer {
    scaleX = state.zoom; scaleY = state.zoom
    translationX = state.pan.x; translationY = state.pan.y
}

/**
 * Two fingers pinch to zoom (1x to 5x) and move; once zoomed, one finger moves the picture too.
 * A plain tap is left alone, so a clickable on the same box still works, and at 1x one-finger
 * swipes are left alone, so the list around it still scrolls.
 */
fun Modifier.pinchZoom(state: ZoomState): Modifier = pointerInput(state) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var moved = 0f
        var active = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val fingers = event.changes.count { it.pressed }
            val pan = event.calculatePan()
            if (!active) {
                moved += pan.getDistance()
                active = fingers >= 2 || (state.zoom > 1f && moved > viewConfiguration.touchSlop)
            }
            if (active) {
                val zoom = (state.zoom * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                val step = zoom / state.zoom
                // Zoom about the fingers, not the middle of the picture.
                val centre = Offset(size.width / 2f, size.height / 2f)
                val c = if (fingers >= 2) event.calculateCentroid(useCurrent = true) - centre else Offset.Zero
                val next = (state.pan - c) * step + c + pan
                val maxX = (zoom - 1f) * size.width / 2f
                val maxY = (zoom - 1f) * size.height / 2f
                state.zoom = zoom
                state.pan = if (zoom <= 1f) Offset.Zero
                    else Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}
