package com.example.joggingapp

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow

/** One button in a [MarkerBubble]: its text and what a tap does. */
data class BubbleAction(val label: String, val onClick: () -> Unit)

/**
 * The bubble shown when a map marker is tapped. osmdroid's own bubble finds its text views by
 * resource name at run time and shows up blank when that lookup fails, so this one builds its
 * view in code: the marker's title, its snippet on a second line, then any [actions] as buttons
 * (a buddy's pin: invite, cheer). Tapping the text or a button closes it.
 */
class MarkerBubble(mapView: MapView, actions: List<BubbleAction> = emptyList()) :
    InfoWindow(makeView(mapView, actions), mapView) {

    private val label: TextView = (mView as LinearLayout).getChildAt(0) as TextView

    init {
        val box = mView as LinearLayout
        label.setOnClickListener { close() }
        for (i in 1 until box.childCount) {
            val action = actions[i - 1]
            box.getChildAt(i).setOnClickListener { close(); action.onClick() }
        }
    }

    override fun onOpen(item: Any?) {
        val marker = item as? Marker ?: return
        label.text = listOfNotNull(marker.title, marker.snippet).filter { it.isNotBlank() }.joinToString("\n")
    }

    override fun onClose() = Unit

    private companion object {
        fun makeView(mapView: MapView, actions: List<BubbleAction>): LinearLayout {
            val ctx = mapView.context
            val dp = { v: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics) }
            val h = dp(12f).toInt(); val v = dp(8f).toInt()
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(h, v, h, v)
                background = GradientDrawable().apply {
                    setColor(android.graphics.Color.WHITE)
                    cornerRadius = dp(10f)
                    setStroke(dp(1f).toInt(), android.graphics.Color.parseColor("#33000000"))
                }
                elevation = dp(4f)
                addView(TextView(ctx).apply {
                    setTextColor(android.graphics.Color.BLACK)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                })
                actions.forEach { action ->
                    addView(TextView(ctx).apply {
                        text = action.label
                        setTextColor(android.graphics.Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        gravity = Gravity.CENTER
                        minHeight = dp(44f).toInt()   // a comfortable tap target
                        setPadding(h, 0, h, 0)
                        background = GradientDrawable().apply {
                            setColor(android.graphics.Color.parseColor("#FB8C00"))   // the buddy pin colour
                            cornerRadius = dp(8f)
                        }
                        contentDescription = action.label
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6f).toInt() })
                }
            }
        }
    }
}
