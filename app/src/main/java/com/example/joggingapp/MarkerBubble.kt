package com.example.joggingapp

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow

/**
 * The bubble shown when a map marker is tapped. osmdroid's own bubble finds its text views by
 * resource name at run time and shows up blank when that lookup fails, so this one builds its
 * view in code: the marker's title, and its snippet on a second line. A tap closes it.
 */
class MarkerBubble(mapView: MapView) : InfoWindow(makeView(mapView), mapView) {

    override fun onOpen(item: Any?) {
        val marker = item as? Marker ?: return
        val text = listOfNotNull(marker.title, marker.snippet).filter { it.isNotBlank() }.joinToString("\n")
        (mView as TextView).text = text
        mView.setOnClickListener { close() }
    }

    override fun onClose() = Unit

    private companion object {
        fun makeView(mapView: MapView): TextView {
            val ctx = mapView.context
            val dp = { v: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics) }
            return TextView(ctx).apply {
                setTextColor(android.graphics.Color.BLACK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                val h = dp(12f).toInt(); val v = dp(8f).toInt()
                setPadding(h, v, h, v)
                background = GradientDrawable().apply {
                    setColor(android.graphics.Color.WHITE)
                    cornerRadius = dp(10f)
                    setStroke(dp(1f).toInt(), android.graphics.Color.parseColor("#33000000"))
                }
                elevation = dp(4f)
            }
        }
    }
}
