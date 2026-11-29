package com.example.joggingapp

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable

/**
 * Creates a small green directional arrow bitmap for the run start marker.
 * The arrow points in the direction of initial travel (bearing from first to second point).
 */
fun makeStartArrowDrawable(context: Context, bearingDeg: Float): BitmapDrawable {
    val size = dpToPx(context, 28)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val r = size / 2f - 2

    // Outer circle
    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2E7D32")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, r, circlePaint)

    // White border
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    canvas.drawCircle(cx, cy, r, borderPaint)

    // Arrow triangle pointing up, then rotated to bearing
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    val path = Path().apply {
        val aw = r * 0.45f
        val ah = r * 0.65f
        moveTo(cx, cy - ah)          // tip
        lineTo(cx - aw, cy + ah * 0.3f)
        lineTo(cx + aw, cy + ah * 0.3f)
        close()
    }
    canvas.save()
    canvas.rotate(bearingDeg, cx, cy)
    canvas.drawPath(path, arrowPaint)
    canvas.restore()

    return BitmapDrawable(context.resources, bmp)
}

/**
 * Creates a checkered flag bitmap for the run end marker.
 */
fun makeFinishFlagDrawable(context: Context): BitmapDrawable {
    val size = dpToPx(context, 28)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val r = size / 2f - 2

    // Red outer circle
    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C62828")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, r, circlePaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    canvas.drawCircle(cx, cy, r, borderPaint)

    // Checkered pattern inside (2x2 grid of squares)
    val squareSize = r * 0.38f
    val startX = cx - squareSize
    val startY = cy - squareSize
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#212121"); style = Paint.Style.FILL }

    // Clip to circle
    val clipPath = Path().apply { addCircle(cx, cy, r - 3f, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clipPath)
    for (row in 0..3) {
        for (col in 0..3) {
            val x = startX - squareSize + col * squareSize
            val y = startY - squareSize + row * squareSize
            val paint = if ((row + col) % 2 == 0) whitePaint else blackPaint
            canvas.drawRect(x, y, x + squareSize, y + squareSize, paint)
        }
    }
    canvas.restore()

    return BitmapDrawable(context.resources, bmp)
}

/**
 * A map pin: a circle holding the person's profile [photo] (or their initials on [fill]) above a
 * pointer whose tip marks the position. The ring is blue while the position is live from GPS and
 * grey when it is only the last known one. Anchor it bottom-centre.
 */
fun makeAvatarPinDrawable(
    context: Context, displayName: String, photo: Bitmap?, gpsActive: Boolean, fill: Int
): BitmapDrawable {
    val width = dpToPx(context, 46)
    val height = dpToPx(context, 60)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = width / 2f
    val ring = dpToPx(context, 4).toFloat()
    val r = width / 2f - ring / 2f - 1f
    val cy = r + ring / 2f + 1f
    val ringColor = Color.parseColor(if (gpsActive) "#1E88E5" else "#9E9E9E")
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Pointer, then its tip dot
    val tipY = height - dpToPx(context, 3).toFloat()
    paint.color = ringColor
    canvas.drawPath(Path().apply {
        moveTo(cx - r * 0.38f, cy + r * 0.85f)
        lineTo(cx + r * 0.38f, cy + r * 0.85f)
        lineTo(cx, tipY)
        close()
    }, paint)
    canvas.drawCircle(cx, tipY, dpToPx(context, 3).toFloat(), paint)

    paint.color = fill
    canvas.drawCircle(cx, cy, r, paint)
    if (photo != null) {
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        paint.color = Color.WHITE
        canvas.drawBitmap(photo, Rect(0, 0, photo.width, photo.height), RectF(cx - r, cy - r, cx + r, cy + r), paint)
        canvas.restore()
    } else {
        val initials = displayName.trim().split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
            .take(2).joinToString("")
        paint.color = Color.WHITE
        if (initials.isNotEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = r * 0.85f
            paint.isFakeBoldText = true
            canvas.drawText(initials, cx, cy - (paint.descent() + paint.ascent()) / 2f, paint)
        } else {
            // Fallback: simple person glyph (head + shoulders)
            canvas.drawCircle(cx, cy - r * 0.22f, r * 0.28f, paint)
            canvas.drawRoundRect(RectF(cx - r * 0.42f, cy + r * 0.05f, cx + r * 0.42f, cy + r * 0.7f),
                r * 0.42f, r * 0.42f, paint)
        }
    }

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = ring
    paint.color = ringColor
    canvas.drawCircle(cx, cy, r, paint)
    return BitmapDrawable(context.resources, bmp)
}

private fun dpToPx(context: Context, dp: Int): Int =
    (dp * context.resources.displayMetrics.density + 0.5f).toInt()

/**
 * Calculates bearing in degrees from point a to point b.
 */
fun bearingDeg(a: Point, b: Point): Float {
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val y = Math.sin(dLon) * Math.cos(lat2)
    val x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon)
    return ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360).toFloat()
}
