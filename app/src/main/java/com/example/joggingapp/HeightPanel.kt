package com.example.joggingapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.joggingapp.ui.theme.JogginTheme

/** The flattest panel spans this much height, so a level route doesn't look mountainous. */
private const val PANEL_MIN_SPAN_M = 20.0

/**
 * The ups and downs of a route in a small box, in the map's height colours, with a straight line
 * at the height where it started. Not sea level: the phone's heights are only good for comparing.
 */
@Composable
fun HeightPanel(points: List<Point>, heights: HeightColouring, modifier: Modifier = Modifier) {
    val profile = remember(points) { elevationProfile(points) }
    if (profile.isEmpty()) return
    val S = LocalStrings.current
    val unit = S.unitMetres
    fun rel(alt: Double) = "${relativeToStart(alt, heights.startM)} $unit"
    val description = S.elevationRange(rel(heights.lowM), rel(heights.highM))
    val highlight = JogginTheme.colors.accent

    Column(modifier.width(170.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.65f))
        .semantics { contentDescription = description }.padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text("▲ ${rel(heights.highM)}", fontSize = 10.sp, color = Color.White)
        Canvas(Modifier.fillMaxWidth().height(56.dp).padding(vertical = 3.dp)) {
            val low = heights.lowM
            val high = heights.highM
            val span = maxOf(high - low, PANEL_MIN_SPAN_M)
            val bottom = (low + high - span) / 2
            val totalKm = profile.last().km
            fun x(km: Double) = (km / totalKm * size.width).toFloat()
            fun y(alt: Double) = (size.height - (alt - bottom) / span * size.height).toFloat()
            val startY = y(heights.startM)
            drawLine(Color.White, Offset(0f, startY), Offset(size.width, startY), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            profile.zipWithNext().forEach { (a, b) ->
                val level = if (high - low < 1.0) HEIGHT_LEVELS / 2
                    else Math.round(((a.alt + b.alt) / 2 - low) / (high - low) * (HEIGHT_LEVELS - 1)).toInt()
                        .coerceIn(0, HEIGHT_LEVELS - 1)
                drawLine(Color(heightArgb(level)), Offset(x(a.km), y(a.alt)), Offset(x(b.km), y(b.alt)),
                    strokeWidth = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        Text("▼ ${rel(heights.lowM)}", fontSize = 10.sp, color = Color.White)
        Text("┄ ${S.heightStartLine}", fontSize = 10.sp, color = highlight)
    }
}
