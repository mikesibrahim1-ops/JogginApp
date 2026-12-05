package com.example.joggingapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.Text

/** Which screen edge a tab grows out of. */
enum class TabEdge { LEFT, RIGHT, TOP, BOTTOM }

/** Which icon a tab shows. */
enum class TabIcon { OPTIONS, MEDAL, UP, HOME_LEFT, HOME_RIGHT, HOME_DOWN }

private const val FILLET_DP = 12f
private const val CORNER_DP = 18f
private const val K = 0.552f   // cubic quarter-circle factor

/**
 * The tab outline: a rounded body joined to the edge by two concave curves.
 * Built along the edge (a) and out from it (o), then turned to the edge it sits on.
 * [closed] = false leaves out the straight run along the edge, for the outline stroke.
 */
private fun tabPath(edge: TabEdge, size: Size, f: Float, r: Float, closed: Boolean): Path {
    val along = if (edge == TabEdge.LEFT || edge == TabEdge.RIGHT) size.height else size.width
    val out = if (edge == TabEdge.LEFT || edge == TabEdge.RIGHT) size.width else size.height
    fun p(a: Float, o: Float): Offset = when (edge) {
        TabEdge.RIGHT -> Offset(size.width - o, a)
        TabEdge.LEFT -> Offset(o, a)
        TabEdge.BOTTOM -> Offset(a, size.height - o)
        TabEdge.TOP -> Offset(a, o)
    }
    val L = along; val D = out
    val path = Path()
    fun move(a: Float, o: Float) { val q = p(a, o); path.moveTo(q.x, q.y) }
    fun line(a: Float, o: Float) { val q = p(a, o); path.lineTo(q.x, q.y) }
    fun cubic(a1: Float, o1: Float, a2: Float, o2: Float, a3: Float, o3: Float) {
        val q1 = p(a1, o1); val q2 = p(a2, o2); val q3 = p(a3, o3)
        path.cubicTo(q1.x, q1.y, q2.x, q2.y, q3.x, q3.y)
    }
    move(0f, 0f)
    cubic(0.55f * f, 0f, f, 0.45f * f, f, f)
    line(f, D - r)
    cubic(f, D - r + K * r, f + r - K * r, D, f + r, D)
    line(L - f - r, D)
    cubic(L - f - r + K * r, D, L - f, D - r + K * r, L - f, D - r)
    line(L - f, f)
    cubic(L - f, 0.45f * f, L - 0.55f * f, 0f, L, 0f)
    if (closed) path.close()
    return path
}

private class EdgeTabShape(val edge: TabEdge) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(tabPath(edge, size, FILLET_DP * density.density, CORNER_DP * density.density, closed = true))
}

/**
 * A tab that grows out of a screen edge, as users asked for in place of the swipe hints.
 * [width] and [height] include the two curves that join it to the edge.
 */
@Composable
fun EdgeTab(
    edge: TabEdge,
    icon: TabIcon,
    label: String,
    description: String,
    fill: Color,
    outline: Color,
    content: Color,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = EdgeTabShape(edge)
    val side = edge == TabEdge.LEFT || edge == TabEdge.RIGHT
    Box(
        modifier
            .size(width, height)
            .shadow(6.dp, shape)
            .clip(shape)
            .drawBehind {
                val f = FILLET_DP.dp.toPx(); val r = CORNER_DP.dp.toPx()
                drawPath(tabPath(edge, size, f, r, closed = true), fill)
                drawPath(tabPath(edge, size, f, r, closed = false), outline,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = if (side) 0.dp else FILLET_DP.dp, end = if (side) 0.dp else FILLET_DP.dp,
                top = if (side) FILLET_DP.dp else 0.dp, bottom = if (side) FILLET_DP.dp else 0.dp,
            ),
        contentAlignment = Alignment.Center
    ) {
        val iconView: @Composable () -> Unit = { TabGlyph(icon, content, Modifier.size(if (side) 24.dp else 18.dp)) }
        if (side) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                iconView()
                if (label.isNotEmpty()) Text(label, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = content, maxLines = 1)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                iconView()
                if (label.isNotEmpty()) Text(" $label", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = content, maxLines = 1)
            }
        }
    }
}

/** Line icons drawn in code, so they follow the theme colour. */
@Composable
private fun TabGlyph(icon: TabIcon, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension / 24f
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun pt(x: Float, y: Float) = Offset(x * s, y * s)
        fun poly(vararg xy: Float, close: Boolean = false) {
            val path = Path().apply {
                moveTo(xy[0] * s, xy[1] * s)
                var i = 2
                while (i < xy.size) { lineTo(xy[i] * s, xy[i + 1] * s); i += 2 }
                if (close) close()
            }
            drawPath(path, color, style = stroke)
        }
        when (icon) {
            TabIcon.OPTIONS -> {   // three sliders
                poly(3f, 6f, 21f, 6f); poly(3f, 12f, 21f, 12f); poly(3f, 18f, 21f, 18f)
                knob(pt(15f, 6f), s, color); knob(pt(9f, 12f), s, color); knob(pt(17f, 18f), s, color)
            }
            TabIcon.MEDAL -> {     // a cup
                poly(7f, 4f, 17f, 4f, 17f, 9f)
                drawArc(color, 0f, 180f, false, topLeft = pt(7f, 4f), size = Size(10f * s, 10f * s), style = stroke)
                poly(7f, 9f, 7f, 4f)
                poly(7f, 6f, 4f, 6f, 4f, 8f, 7f, 11f); poly(17f, 6f, 20f, 6f, 20f, 8f, 17f, 11f)
                poly(12f, 14f, 12f, 18f); poly(8f, 21f, 16f, 21f); poly(9f, 18f, 15f, 18f)
            }
            TabIcon.UP -> poly(5f, 15f, 12f, 8f, 19f, 15f)
            TabIcon.HOME_LEFT, TabIcon.HOME_RIGHT, TabIcon.HOME_DOWN -> {
                poly(3f, 11f, 12f, 3.5f, 21f, 11f)
                poly(5.5f, 9.5f, 5.5f, 20f, 10f, 20f, 10f, 14.5f, 14f, 14.5f, 14f, 20f, 18.5f, 20f, 18.5f, 9.5f)
            }
        }
    }
}

private fun DrawScope.knob(c: Offset, s: Float, color: Color) {
    drawCircle(color, radius = 2.6f * s, center = c)
}

/** The "Map" tab shown inside a pane, in the spot the pane was opened from. */
@Composable
fun HomeTab(edge: TabEdge, label: String, description: String, fill: Color, outline: Color, content: Color,
            modifier: Modifier = Modifier, onClick: () -> Unit) {
    val side = edge == TabEdge.LEFT || edge == TabEdge.RIGHT
    EdgeTab(edge, when (edge) {
        TabEdge.LEFT -> TabIcon.HOME_RIGHT; TabEdge.RIGHT -> TabIcon.HOME_LEFT; else -> TabIcon.HOME_DOWN
    }, label, description, fill, outline, content,
        width = if (side) SIDE_TAB_W else END_TAB_W, height = if (side) SIDE_TAB_H else END_TAB_H,
        modifier = modifier, onClick = onClick)
}

/** Side tabs on the map sit just under the draw-route button. */
val EDGE_TAB_TOP = 66.dp
val SIDE_TAB_W = 54.dp
val SIDE_TAB_H = 84.dp
val END_TAB_W = 112.dp   // narrow enough to clear the map's copyright line on a 360 dp phone
val END_TAB_H = 36.dp
