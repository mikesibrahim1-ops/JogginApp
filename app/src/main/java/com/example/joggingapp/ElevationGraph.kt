package com.example.joggingapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Card
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.joggingapp.ui.theme.JogginTheme

/** The flattest graph spans this much height, so a level route doesn't look mountainous. */
private const val MIN_SPAN_M = 20.0

/**
 * Height-over-distance card for the summary screen and history cards. Draws nothing without
 * height data. [flat] drops the shadow, for use inside another card.
 *
 * Touch or drag along the graph to scrub: a marker follows the finger, the line above shows
 * the height and distance there, and [onScrub] gets the spot (with its lat/lon) to mark on a map.
 */
@Composable
fun ElevationGraph(points: List<Point>, flat: Boolean = false, onScrub: (ProfilePoint?) -> Unit = {}) {
    val profile = remember(points) { elevationProfile(points) }
    if (profile.isEmpty()) return
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val start = profile.first().alt
    val low = profile.minOf { it.alt }
    val high = profile.maxOf { it.alt }
    val totalKm = profile.last().km
    // Heights are shown relative to the start: the absolute values aren't sea-level heights.
    fun rel(alt: Double) = "${relativeToStart(alt, start)} ${S.unitMetres}"
    val range = S.elevationRange(rel(low), rel(high))
    val lineColor = c.highlight
    val gridColor = c.divider

    var scrub by remember(points) { mutableStateOf<ProfilePoint?>(null) }
    var widthPx by remember { mutableStateOf(1f) }
    val report by rememberUpdatedState(onScrub)
    fun scrubTo(x: Float) {
        scrub = profileAt(profile, (x / widthPx).coerceIn(0f, 1f) * totalKm)
        report(scrub)
    }
    val label = scrub?.let { String.format("%s  •  %.2f %s", rel(it.alt), Units.current.fromKm(it.km), Units.current.distLabel(S)) } ?: range

    Card(modifier = Modifier.fillMaxWidth(), elevation = if (flat) 0.dp else 2.dp, shape = RoundedCornerShape(12.dp), backgroundColor = c.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("⛰  ${S.elevationTitle}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            Text(label, fontSize = 12.sp, color = if (scrub != null) c.highlight else c.textSecondary,
                fontWeight = if (scrub != null) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(100.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(profile) { detectTapGestures { scrubTo(it.x) } }
                .pointerInput(profile) {
                    detectHorizontalDragGestures(onDragStart = { scrubTo(it.x) }) { change, _ ->
                        change.consume(); scrubTo(change.position.x)
                    }
                }
                .semantics { contentDescription = range }) {
                val span = maxOf(high - low, MIN_SPAN_M)
                val bottom = (low + high - span) / 2
                fun x(km: Double) = (km / totalKm * size.width).toFloat()
                fun y(alt: Double) = (size.height - (alt - bottom) / span * size.height).toFloat()
                val line = Path()
                val fill = Path()
                fill.moveTo(0f, size.height)
                profile.forEachIndexed { i, p ->
                    if (i == 0) line.moveTo(x(p.km), y(p.alt)) else line.lineTo(x(p.km), y(p.alt))
                    fill.lineTo(x(p.km), y(p.alt))
                }
                fill.lineTo(size.width, size.height)
                fill.close()
                drawPath(fill, lineColor.copy(alpha = 0.15f))
                drawPath(line, lineColor, style = Stroke(width = 2.dp.toPx()))
                drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                scrub?.let { s ->
                    val sx = x(s.km); val sy = y(s.alt)
                    drawLine(lineColor.copy(alpha = 0.6f), Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.5.dp.toPx())
                    drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(sx, sy))
                    drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(sx, sy))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0", fontSize = 10.sp, color = c.textSecondary)
                Text(String.format("%.2f %s", Units.current.fromKm(totalKm), Units.current.distLabel(S)), fontSize = 10.sp, color = c.textSecondary)
            }
        }
    }
}
