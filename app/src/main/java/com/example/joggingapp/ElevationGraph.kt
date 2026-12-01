package com.example.joggingapp

import androidx.compose.foundation.Canvas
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
import kotlin.math.roundToInt

/** The flattest graph spans this much height, so a level route doesn't look mountainous. */
private const val MIN_SPAN_M = 20.0

/**
 * Height-over-distance card for the summary screen and history cards. Draws nothing without
 * height data. [flat] drops the shadow, for use inside another card.
 */
@Composable
fun ElevationGraph(points: List<Point>, flat: Boolean = false) {
    val profile = remember(points) { elevationProfile(points) }
    if (profile.isEmpty()) return
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val start = profile.first().alt
    val low = profile.minOf { it.alt }
    val high = profile.maxOf { it.alt }
    val totalKm = profile.last().km
    // Heights are shown relative to the start: the absolute values aren't sea-level heights.
    fun rel(alt: Double) = (alt - start).roundToInt().let { "${if (it > 0) "+" else ""}$it ${S.unitMetres}" }
    val range = S.elevationRange(rel(low), rel(high))
    val lineColor = c.highlight
    val gridColor = c.divider

    Card(modifier = Modifier.fillMaxWidth(), elevation = if (flat) 0.dp else 2.dp, shape = RoundedCornerShape(12.dp), backgroundColor = c.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("⛰  ${S.elevationTitle}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
            Text(range, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = range }) {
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
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0", fontSize = 10.sp, color = c.textSecondary)
                Text(String.format("%.2f %s", totalKm, S.km), fontSize = 10.sp, color = c.textSecondary)
            }
        }
    }
}
