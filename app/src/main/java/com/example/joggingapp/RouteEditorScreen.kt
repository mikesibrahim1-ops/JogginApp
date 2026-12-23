package com.example.joggingapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.location.LocationManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.joggingapp.ui.theme.JogginTheme
import com.google.gson.Gson
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import android.graphics.Point as ScreenPoint

/** Finger reach around a point or the line. */
private const val TOUCH_DP = 24f
private const val MAX_MINUTES = 24 * 60

/** The map button that opens the editor: a drawn route between two pins. */
@Composable
fun DrawRouteButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = JogginTheme.colors
    val label = LocalStrings.current.manualButton
    Box(modifier = modifier.size(44.dp).clip(CircleShape).background(c.surface)
        .border(1.dp, c.highlight, CircleShape).clickable(onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        val ink = c.onSurface
        androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
            val w = size.width
            fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(w * x, w * y)
            val stops = listOf(at(0.12f, 0.85f), at(0.3f, 0.35f), at(0.62f, 0.68f), at(0.85f, 0.2f))
            for (i in 1 until stops.size) drawLine(ink, stops[i - 1], stops[i], strokeWidth = w * 0.09f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round)
            stops.forEach { drawCircle(ink, w * 0.11f, it) }
        }
    }
}

/**
 * Press and hold to place the start (or to drag a point, or to pull a new one out of the line);
 * tap to add points; tap the start to close a loop.
 */
private class DraftOverlay(
    private val density: Float,
    private val draft: () -> RouteDraft,
    private val selected: () -> Int?,
    private val onTap: (hit: DraftHit, lat: Double, lon: Double) -> Unit,
    /** Returns the index now under the finger, or null if there is nothing to drag. */
    private val onHold: (hit: DraftHit, lat: Double, lon: Double) -> Int?,
    private val onDrag: (index: Int, lat: Double, lon: Double) -> Unit,
    private val onDragEnd: () -> Unit
) : Overlay() {
    private var dragging: Int? = null

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f * density; color = 0xFF6A1B9A.toInt()
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f * density; color = android.graphics.Color.WHITE
    }

    private fun screen(map: MapView): List<Pair<Float, Float>> {
        val tmp = ScreenPoint()
        return draft().points.map {
            map.projection.toPixels(GeoPoint(it.lat, it.lon), tmp)
            tmp.x.toFloat() to tmp.y.toFloat()
        }
    }

    private fun hit(e: MotionEvent, map: MapView) =
        hitTest(screen(map), draft().closed, e.x, e.y, TOUCH_DP * density)

    private fun geo(e: MotionEvent, map: MapView) = map.projection.fromPixels(e.x.toInt(), e.y.toInt())

    private fun tap(e: MotionEvent, map: MapView) {
        val g = geo(e, map)
        onTap(hit(e, map), g.latitude, g.longitude)
        map.invalidate()
    }

    override fun onSingleTapUp(e: MotionEvent, mapView: MapView): Boolean { tap(e, mapView); return true }
    // Two quick taps are two points, not a zoom (pinch still zooms).
    override fun onDoubleTap(e: MotionEvent, mapView: MapView) = true
    override fun onDoubleTapEvent(e: MotionEvent, mapView: MapView): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) tap(e, mapView)
        return true
    }

    override fun onLongPress(e: MotionEvent, mapView: MapView): Boolean {
        val g = geo(e, mapView)
        dragging = onHold(hit(e, mapView), g.latitude, g.longitude)
        if (dragging != null) mapView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        mapView.invalidate()
        return true
    }

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        val index = dragging ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> geo(event, mapView).let { onDrag(index, it.latitude, it.longitude) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                dragging = null
                onDragEnd()
            }
        }
        mapView.invalidate()
        return true
    }

    override fun draw(c: Canvas, osmv: MapView, shadow: Boolean) {
        if (shadow) return
        val pts = screen(osmv)
        if (pts.isEmpty()) return
        val path = Path()
        pts.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        if (draft().closed) path.close()
        c.drawPath(path, line)
        pts.forEachIndexed { i, (x, y) ->
            val big = i == 0 || i == pts.lastIndex
            val r = (if (big) 9f else 6f) * density
            fill.color = when {
                i == selected() -> 0xFFFFA000.toInt()
                i == 0 -> 0xFF2E7D32.toInt()
                i == pts.lastIndex -> 0xFFC62828.toInt()
                else -> 0xFF6A1B9A.toInt()
            }
            c.drawCircle(x, y, r, fill)
            c.drawCircle(x, y, r, ring)
        }
        // A wide halo while dragging, so the point shows around the fingertip.
        dragging?.let { i ->
            pts.getOrNull(i)?.let { (x, y) ->
                fill.color = 0x40FFA000
                c.drawCircle(x, y, 34f * density, fill)
            }
        }
    }
}

/** Where to open a new drawing. Uses the phone's last known position; GPS is not switched on. */
@SuppressLint("MissingPermission")
private fun startingPoint(context: Context): GeoPoint? {
    val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    if (granted) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val last = runCatching { manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) } }
            .getOrDefault(emptyList()).maxByOrNull { it.time }
        if (last != null) return GeoPoint(last.latitude, last.longitude)
    }
    return RouteStorage.loadRoutes(context).asSequence().flatMap { it.points.asSequence() }
        .firstOrNull { !it.lat.isNaN() && (it.lat != 0.0 || it.lon != 0.0) }
        ?.let { GeoPoint(it.lat, it.lon) }
}

/** Keeps the drawing when Android rebuilds the screen. */
private val DraftSaver = Saver<RouteDraft, String>(
    save = { Gson().toJson(it) },
    restore = { Gson().fromJson(it, RouteDraft::class.java) }
)

@Composable
fun RouteEditorScreen(existing: SavedRoute?, onSave: (SavedRoute) -> Unit, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current

    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(existing?.let(::draftOf) ?: RouteDraft()) }
    var undo by remember { mutableStateOf(emptyList<RouteDraft>()) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var activity by rememberSaveable { mutableStateOf(existing?.activityType ?: 0) }
    var startMs by rememberSaveable { mutableStateOf(existing?.timestamp ?: System.currentTimeMillis()) }
    val existingMin = existing?.let { (movingDurationSec(it.points) / 60L).toInt() }
    var hours by rememberSaveable { mutableStateOf(existingMin?.let { (it / 60).toString() } ?: "") }
    var minutes by rememberSaveable { mutableStateOf(existingMin?.let { (it % 60).toString() } ?: "") }
    var changed by rememberSaveable { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }

    fun change(next: RouteDraft) {
        if (next == draft) return
        undo = undo + draft
        draft = next
        changed = true
    }

    val map = remember {
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = MapTiles.USER_AGENT
            osmdroidTileCache = java.io.File(context.cacheDir, "osmdroid")
        }
        MapView(context).apply {
            setTileSource(MapTiles.tileSource())
            setMultiTouchControls(true)
            // Pinch zooms; the pop-up buttons would cover the route.
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            isClickable = true
            controller.setZoom(17.0)
            val points = draft.line
            if (points.size < 2) {
                controller.setCenter(points.firstOrNull()?.let { GeoPoint(it.lat, it.lon) }
                    ?: startingPoint(context) ?: GeoPoint(51.5074, -0.1278))
            } else {
                val box = BoundingBox(points.maxOf { it.lat }, points.maxOf { it.lon },
                    points.minOf { it.lat }, points.minOf { it.lon })
                controller.setCenter(box.centerWithDateLine)
                addOnFirstLayoutListener { _, _, _, _, _ -> zoomToBoundingBox(box.increaseByScale(1.3f), false) }
            }
            overlays.add(DraftOverlay(
                density = context.resources.displayMetrics.density,
                draft = { draft },
                selected = { selected },
                onTap = { hit, lat, lon ->
                    val point = (hit as? DraftHit.OnPoint)?.index
                    when {
                        point == 0 && !draft.finished && draft.points.size >= 3 -> { change(draft.close()); selected = null }
                        point != null -> selected = if (selected == point) null else point
                        selected != null -> selected = null
                        // The first point needs a hold, so a stray tap starts nothing.
                        !draft.finished && draft.points.isNotEmpty() -> change(draft.add(lat, lon))
                    }
                },
                onHold = { hit, lat, lon ->
                    val next = when {
                        hit is DraftHit.OnPoint -> draft
                        hit is DraftHit.OnLine -> draft.insert(hit.insertAt, lat, lon)
                        !draft.finished -> draft.add(lat, lon)
                        else -> null
                    }
                    if (next == null) null else {
                        // One undo step for the whole hold-and-drag.
                        undo = undo + draft
                        draft = next
                        changed = true
                        selected = null
                        when (hit) {
                            is DraftHit.OnPoint -> hit.index
                            is DraftHit.OnLine -> hit.insertAt
                            else -> next.points.lastIndex
                        }
                    }
                },
                onDrag = { index, lat, lon -> draft = draft.move(index, lat, lon) },
                // A hold that never moved the point leaves nothing to undo.
                onDragEnd = { if (undo.lastOrNull() == draft) undo = undo.dropLast(1) }
            ))
        }
    }
    DisposableEffect(Unit) {
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    LaunchedEffect(draft, selected) { map.invalidate() }

    fun leave() { if (changed) askDiscard = true else onClose() }
    BackHandler { leave() }
    if (askDiscard) {
        AlertDialog(onDismissRequest = { askDiscard = false }, backgroundColor = c.surface,
            text = { Text(S.manualDiscard, color = c.onSurface) },
            confirmButton = { TextButton(onClick = onClose) { Text(S.manualDiscardYes, color = c.error) } },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text(S.manualKeepEditing, color = c.highlight) } })
    }

    val totalMin = (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
    val canSave = draft.finished && draft.points.size >= 2 && totalMin in 1..MAX_MINUTES
    val km = calcDistanceKm(draft.line)

    Column(modifier = Modifier.fillMaxSize().background(c.surface).imePadding()) {
        Row(modifier = Modifier.fillMaxWidth().background(c.primary).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (existing == null) S.manualAddTitle else S.manualEditTitle, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, color = c.onPrimary, modifier = Modifier.weight(1f))
            Text(S.cancel, fontSize = 15.sp, color = c.onPrimary,
                modifier = Modifier.clickable { leave() }.padding(6.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(0.dp))) {
            FollowDarkMode(map)
            AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
            Text(when {
                    draft.points.isEmpty() -> S.manualHintStart
                    selected != null -> S.manualHintSelected
                    draft.finished -> S.manualHintFinished
                    else -> S.manualHintDraw
                },
                fontSize = 13.sp, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color(0xD9000000)).padding(horizontal = 12.dp, vertical = 8.dp))
            Text("${String.format("≈ %.2f", Units.current.fromKm(km))} ${Units.current.distLabel(S)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color(0xD96A1B9A)).padding(horizontal = 12.dp, vertical = 6.dp))
            Text("© OpenStreetMap contributors", fontSize = 10.sp, color = Color(0xFF333333),
                modifier = Modifier.align(Alignment.BottomStart).background(Color(0xB0FFFFFF)).padding(horizontal = 6.dp, vertical = 2.dp))
        }
        // Save sits outside the scrolling part, so it is never cut off.
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorButton("↶ ${S.manualUndo}", enabled = undo.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    draft = undo.last(); undo = undo.dropLast(1); selected = null; changed = true
                }
                val picked = selected
                if (picked != null) {
                    EditorButton("🗑 ${S.manualDeletePoint}", modifier = Modifier.weight(1f)) {
                        change(draft.delete(picked)); selected = null
                    }
                } else if (draft.finished) {
                    EditorButton("＋ ${S.manualAddMore}", modifier = Modifier.weight(1f)) { change(draft.resume()) }
                } else {
                    EditorButton("✓ ${S.manualFinish}", enabled = draft.points.size >= 2, filled = true,
                        modifier = Modifier.weight(1f)) { change(draft.finish()) }
                }
            }
            if (draft.finished) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mode in 0..2) {
                        EditorButton("${emojiForMode(mode)} ${labelForMode(mode, S)}", filled = activity == mode,
                            modifier = Modifier.weight(1f)) { activity = mode; changed = true }
                    }
                }
                val dateFmt = remember { SimpleDateFormat(DATE_FMT_FULL, Locale.getDefault()) }
                EditorButton("📅 ${S.manualWhen}: ${dateFmt.format(Date(startMs))}", modifier = Modifier.fillMaxWidth()) {
                    pickDateTime(context, startMs) { startMs = it; changed = true }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("⏱ ${S.manualRoughTime}", fontSize = 14.sp, color = c.onBackground, modifier = Modifier.weight(1f))
                    NumberField(hours, S.manualHours) { hours = it; changed = true }
                    NumberField(minutes, S.manualMinutes) { minutes = it; changed = true }
                }
                Text("✍️ ${S.manualNotCounted}", fontSize = 12.sp, color = c.textSecondary)
            }
        }
            if (draft.finished) {
                EditorButton(S.save, enabled = canSave, filled = true, modifier = Modifier.fillMaxWidth()) {
                    // A new id on every save, so cached map pictures and card figures refresh.
                    onSave(buildManualRoute(System.currentTimeMillis().toString(), draft, activity, startMs,
                        totalMin, existing?.title))
                }
            }
        }
    }
}

@Composable
private fun EditorButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true,
                         filled: Boolean = false, onClick: () -> Unit) {
    val c = JogginTheme.colors
    Box(modifier = modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
        .background(if (filled && enabled) c.primary else c.surfaceVariant)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> c.textSecondary.copy(alpha = 0.5f)
                filled -> c.onPrimary
                else -> c.onBackground
            })
    }
}

@Composable
private fun NumberField(value: String, label: String, onChange: (String) -> Unit) {
    val c = JogginTheme.colors
    OutlinedTextField(value = value,
        onValueChange = { text -> if (text.length <= 2 && text.all { it.isDigit() }) onChange(text) },
        label = { Text(label, fontSize = 11.sp) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = TextFieldDefaults.outlinedTextFieldColors(textColor = c.onBackground,
            unfocusedBorderColor = c.textSecondary, focusedBorderColor = c.highlight,
            unfocusedLabelColor = c.textSecondary, focusedLabelColor = c.highlight, cursorColor = c.highlight),
        modifier = Modifier.width(88.dp))
}

/** The phone's date picker then time picker; times in the future become now. */
private fun pickDateTime(context: Context, current: Long, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = current }
    DatePickerDialog(context, { _, year, month, day ->
        cal.set(year, month, day)
        TimePickerDialog(context, { _, hour, minute ->
            cal.set(Calendar.HOUR_OF_DAY, hour); cal.set(Calendar.MINUTE, minute)
            onPicked(minOf(cal.timeInMillis, System.currentTimeMillis()))
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
}
