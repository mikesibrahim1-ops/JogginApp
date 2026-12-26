package com.example.joggingapp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** Marks osmdroid overlays that belong to the buddy layer so they can be swapped out. */
private const val BUDDY_TAG = "buddy_overlay"
/** Zoom for the locate button and the first fix: street level (16 showed too wide an area). */
private const val LOCATE_ZOOM = 18.0
/** Space (dp) between the top of the bottom "Activity" tab and the map's +/− buttons. */
private const val ZOOM_GAP_ABOVE_TAB_DP = 8f

/**
 * Pure decision logic for the focus (GPS crosshair) button. Extracted so the branch
 * selection can be unit-tested without an osmdroid MapView / Compose runtime.
 */
object FocusTapDecision {
    /** What the focus-button tap should do, given the current map/location state. */
    enum class Action {
        /** Actively tracking a run — centre on the latest real trail point. */
        CENTRE_ON_TRAIL,
        /** A GPS fix is already available — centre on it immediately. */
        CENTRE_ON_FIX,
        /** No location permission — cannot ever get a fix; tell the user. */
        NO_PERMISSION,
        /** Permission granted but the phone's Location setting is off — tell the user. */
        LOCATION_OFF,
        /** Permission granted but no fix yet — enable + await the next fix to centre. */
        AWAIT_FIX
    }

    /**
     * @param hasTrailPoint true when the run path has at least one non-NaN point.
     * @param hasFix true when the location overlay already has a current fix.
     * @param hasPermission true when FINE or COARSE location is granted.
     */
    fun decide(
        hasTrailPoint: Boolean, hasFix: Boolean, hasPermission: Boolean, locationOn: Boolean = true
    ): Action = when {
        hasTrailPoint -> Action.CENTRE_ON_TRAIL
        // An old fix must not count while the phone's Location is off (tester report 2026-12-26).
        hasPermission && !locationOn -> Action.LOCATION_OFF
        hasFix -> Action.CENTRE_ON_FIX
        !hasPermission -> Action.NO_PERMISSION
        else -> Action.AWAIT_FIX
    }

    /**
     * The focus button colour reflects real GPS state, not just whether a run is active.
     * @return true when the button should treat itself as having a usable fix.
     */
    fun gpsAvailable(
        gotFirstFix: Boolean, hasFix: Boolean, hasGpsSignalHint: Boolean, locationOn: Boolean = true
    ): Boolean = locationOn && (gotFirstFix || hasFix || hasGpsSignalHint)
}

/** My ring turns grey when no live fix has arrived for this long. */
private const val MY_GPS_ACTIVE_MS = 15_000L

/** One buddy on the live map: who, their visible trail, picture and GPS-live ring. */
data class MapBuddy(
    val view: BuddyView,
    val trail: List<BuddyTrailPoint>,
    val photo: android.graphics.Bitmap?,
    val gpsActive: Boolean
)

@Composable
fun JogMap(
    path: List<Point>,
    routeColor: Color = Color(0xFF4CAF50),
    hasGpsSignal: Boolean = false,
    /** Every live buddy to draw, the people I'm walking with first (V1.77: several). */
    buddies: List<MapBuddy> = emptyList(),
    buddyUpdatedLabel: (Long) -> String = { "" },
    /** Buttons in a buddy pin's bubble (invite, cheer). */
    buddyActions: (BuddyView) -> List<BubbleAction> = { emptyList() },
    /** Changes to a new non-zero value when the user taps a "buddy online" notification,
     *  requesting the map center on [focusBuddyId]'s current fix. 0 = no pending focus. */
    focusBuddyNonce: Long = 0L,
    focusBuddyId: String? = null,
    /** True while an activity is tracking: only then does the map follow the GPS live. */
    liveLocation: Boolean = false,
    /** My name, used for initials when I have no profile picture. */
    myName: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var followLocation by remember { mutableStateOf(true) }
    var gotFirstFix by remember { mutableStateOf(false) }
    // Location permission granted AND the phone's Location setting on. While it isn't, my pin is
    // hidden and the focus button stays grey (tester report 2026-12-26: both kept showing).
    var locationUsable by remember { mutableStateOf(isLocationUsable(context)) }
    val currentLiveLocation by rememberUpdatedState(liveLocation)
    val strings by rememberUpdatedState(LocalStrings.current)

    // Build the MapView + a FrameLayout wrapper that holds the focus button
    val container = remember {
        Configuration.getInstance().apply {
            userAgentValue = MapTiles.USER_AGENT
            osmdroidBasePath = context.getExternalFilesDir(null)
            osmdroidTileCache = java.io.File(context.cacheDir, "osmdroid")
        }

        // Tile provider is chosen centrally in MapTiles.kt (OSM by default, OSM.de fallback).
        val mapView = MapView(context).apply {
            setTileSource(MapTiles.tileSource())
            setMultiTouchControls(true)
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(51.5074, -0.1278))
            isClickable = true
            // osmdroid's +/− buttons sit at the bottom centre, where the "Activity" edge tab
            // is drawn over the map: lift them just above the tab so they stay tappable.
            val dp = context.resources.displayMetrics.density
            zoomController.display.setAdditionalPixelMargins(0f, 0f, 0f, (END_TAB_H.value + ZOOM_GAP_ABOVE_TAB_DP) * dp)
        }

        // Wrap map + button in a FrameLayout so the button is a real child view
        val frame = FrameLayout(context)
        frame.addView(mapView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Focus button — native ImageButton in the bottom-right corner
        val btnSize = (44 * context.resources.displayMetrics.density).toInt()
        val margin = (12 * context.resources.displayMetrics.density).toInt()
        val btn = ImageButton(context).apply {
            // Circle background
            val circle = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(android.graphics.Color.parseColor("#9E9E9E")) // grey until GPS signal arrives
            }
            background = circle
            // Use a target/crosshair drawable from Android resources
            setImageResource(android.R.drawable.ic_menu_mylocation)
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            setPadding(8, 8, 8, 8)
            elevation = 8f
            tag = "focusBtn"
            contentDescription = "Re-centre map on my location"
        }
        val lp = FrameLayout.LayoutParams(btnSize, btnSize).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            bottomMargin = margin
            rightMargin = margin
        }
        frame.addView(btn, lp)

        // OSM tile usage policy REQUIRES visible "© OpenStreetMap contributors"
        // attribution on the map (bottom corner, not hidden). Bottom-left here since
        // the focus button occupies bottom-right.
        val attribution = android.widget.TextView(context).apply {
            text = "© OpenStreetMap contributors"
            setTextColor(android.graphics.Color.parseColor("#333333"))
            setBackgroundColor(android.graphics.Color.parseColor("#B0FFFFFF")) // translucent white
            textSize = 10f
            val padH = (6 * context.resources.displayMetrics.density).toInt()
            val padV = (2 * context.resources.displayMetrics.density).toInt()
            setPadding(padH, padV, padH, padV)
        }
        val attrLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.START }
        frame.addView(attribution, attrLp)

        // Return both as a pair so we can reference them in effects
        Pair(frame, mapView)
    }

    val frame = container.first
    val mapView = container.second

    val locationProvider = remember { JogLocationProvider(context) }

    val locationOverlay = remember {
        MyLocationNewOverlay(locationProvider, mapView).apply {
            enableMyLocation()
            enableFollowLocation()  // auto-pan to user location when GPS locks
            // Callback when first fix arrives — ensures map jumps to real location
            runOnFirstFix {
                gotFirstFix = true
                val loc = myLocation
                if (loc != null) {
                    mapView.post {
                        mapView.controller.animateTo(loc)
                        mapView.controller.setZoom(LOCATE_ZOOM)
                    }
                }
            }
        }
    }
    // My pin: profile picture in a ring that is blue only while live GPS fixes are arriving.
    var myGpsActive by remember { mutableStateOf(false) }
    LaunchedEffect(liveLocation) {
        while (true) {
            val fixAt = locationProvider.lastFixAt
            myGpsActive = liveLocation && fixAt > 0L &&
                android.os.SystemClock.elapsedRealtime() - fixAt < MY_GPS_ACTIVE_MS
            kotlinx.coroutines.delay(2000L)
        }
    }
    LaunchedEffect(myGpsActive, myName, ProfilePhoto.version) {
        val photo = ProfilePhoto.load(context, 192)
        val pin = makeAvatarPinDrawable(context, myName, photo, myGpsActive,
            android.graphics.Color.parseColor("#1565C0")).bitmap
        // The same picture whether standing or moving, with the pin's tip on the position.
        locationOverlay.setPersonIcon(pin)
        locationOverlay.setDirectionIcon(pin)
        locationOverlay.setPersonAnchor(0.5f, 0.95f)
        locationOverlay.setDirectionAnchor(0.5f, 0.95f)
        mapView.invalidate()
    }

    // True when we have (or should treat ourselves as having) a usable GPS fix. Drives the
    // focus-button colour so it reflects real signal, not just whether a run is active.
    fun gpsAvailable(): Boolean =
        FocusTapDecision.gpsAvailable(
            gotFirstFix, locationOverlay.myLocation != null, hasGpsSignal, locationOn = locationUsable)

    // Whether the user has granted a location permission. osmdroid's enableMyLocation() is
    // safe without it (it just never gets a fix), but we use this to give clear feedback.
    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    // Centres the map on a GeoPoint at the locate zoom, on the main thread, and refreshes
    // the focus button to reflect the current follow + GPS state.
    fun centreOn(point: GeoPoint) {
        mapView.post {
            mapView.controller.animateTo(point)
            mapView.controller.setZoom(LOCATE_ZOOM)
        }
        updateFocusButton(frame, followLocation, gpsAvailable())
    }

    // Follow the Location setting (and permission): checked every 2 s, as the user can switch it
    // from the quick settings without leaving the app.
    LaunchedEffect(Unit) {
        var wasOn: Boolean? = null
        while (true) {
            val on = isLocationUsable(context)
            if (on != wasOn) {
                locationUsable = on
                if (!on) {
                    // Forget the old fix so it can't be drawn or centred on, and hide my pin.
                    locationProvider.forget()
                    gotFirstFix = false
                    locationOverlay.disableMyLocation()
                } else if (wasOn == false) {
                    // Back on: show my pin again from a fresh fix.
                    locationOverlay.enableMyLocation()
                    if (currentLiveLocation) locationProvider.setLive(true) else locationProvider.once()
                }
                updateFocusButton(frame, followLocation, gpsAvailable())
                mapView.postInvalidate()
                wasOn = on
            }
            kotlinx.coroutines.delay(2000L)
        }
    }

    // Wire up overlays once
    LaunchedEffect(Unit) {
        mapView.overlays.clear()
        mapView.overlays.add(locationOverlay)
        mapView.post { mapView.invalidate() }

        // Detect user panning — disable follow mode
        mapView.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                followLocation = false
                updateFocusButton(frame, followLocation, gpsAvailable())
                return false
            }
            override fun onZoom(event: ZoomEvent?): Boolean = false
        })

        // Wire focus button click
        val btn = frame.findViewWithTag<android.widget.ImageButton>("focusBtn")
        btn?.setOnClickListener {
            followLocation = true
            updateFocusButton(frame, true, gpsAvailable())
            val action = FocusTapDecision.decide(
                hasTrailPoint = path.any { !it.lat.isNaN() },
                hasFix = locationOverlay.myLocation != null,
                hasPermission = hasLocationPermission(),
                locationOn = locationUsable
            )
            when (action) {
                // Actively tracking — keep centring on the latest real trail point.
                FocusTapDecision.Action.CENTRE_ON_TRAIL -> {
                    val last = path.last { !it.lat.isNaN() }
                    centreOn(GeoPoint(last.lat, last.lon))
                    AppLogger.log(context, LogCategory.GPS, "Focus tap: centred on latest trail point")
                }
                // A fix already exists — centre on it, then follow a fresh one.
                FocusTapDecision.Action.CENTRE_ON_FIX -> {
                    centreOn(locationOverlay.myLocation)
                    locationOverlay.enableFollowLocation()
                    locationProvider.once()
                    AppLogger.log(context, LogCategory.GPS, "Focus tap: centred on current fix")
                }
                // No permission — can never get a fix; tell the user instead of a silent no-op.
                FocusTapDecision.Action.NO_PERMISSION -> {
                    updateFocusButton(frame, following = false, hasGps = false)
                    android.widget.Toast.makeText(
                        context, "Enable location to centre the map", android.widget.Toast.LENGTH_SHORT
                    ).show()
                    AppLogger.log(context, LogCategory.GPS, "Focus tap: no location permission — cannot centre")
                }
                // Location is switched off on the phone — no fix can come; say so.
                FocusTapDecision.Action.LOCATION_OFF -> {
                    updateFocusButton(frame, following = false, hasGps = false)
                    android.widget.Toast.makeText(
                        context, strings.mapLocationOff, android.widget.Toast.LENGTH_SHORT
                    ).show()
                    AppLogger.log(context, LogCategory.GPS, "Focus tap: location is off — cannot centre")
                }
                // Permission granted but no fix yet — (re)enable my-location + follow, and
                // re-arm a one-shot centre for when the next fix lands.
                FocusTapDecision.Action.AWAIT_FIX -> {
                    if (!locationOverlay.isMyLocationEnabled) locationOverlay.enableMyLocation()
                    locationOverlay.enableFollowLocation()
                    locationOverlay.runOnFirstFix {
                        gotFirstFix = true
                        val loc = locationOverlay.myLocation
                        if (loc != null) centreOn(loc)
                    }
                    locationProvider.once()
                    AppLogger.log(context, LogCategory.GPS, "Focus tap: awaiting next fix to centre")
                }
            }
        }
    }

    // Update route whenever path or colour changes — split at NaN segment breaks
    LaunchedEffect(path.size, routeColor, hasGpsSignal) {
        // Defensively re-ensure the my-location overlay is attached (effect order isn't
        // guaranteed; a race could otherwise leave the blue dot off the map).
        if (!mapView.overlays.contains(locationOverlay)) mapView.overlays.add(locationOverlay)

        val argb = android.graphics.Color.argb(
            (routeColor.alpha * 255).toInt(),
            (routeColor.red * 255).toInt(),
            (routeColor.green * 255).toInt(),
            (routeColor.blue * 255).toInt()
        )

        // Remove old route overlays (keep locationOverlay AND the buddy trail)
        mapView.overlays.removeAll { it is Polyline && it.relatedObject != BUDDY_TAG }

        if (path.size >= 2) {
            // Draw each stretch between pauses as its own Polyline
            routeSegments(path).forEach { seg ->
                val line = Polyline(mapView).apply {
                    outlinePaint.color = argb
                    outlinePaint.strokeWidth = 10f
                    setPoints(seg.map { GeoPoint(it.lat, it.lon) })
                }
                mapView.overlays.add(0, line)
            }

            if (followLocation && path.isNotEmpty()) {
                val last = path.last { !it.lat.isNaN() }
                mapView.post { mapView.controller.animateTo(GeoPoint(last.lat, last.lon)) }
            }
        }
        // Update button colour based on GPS availability
        updateFocusButton(frame, followLocation, gpsAvailable())
        mapView.post { mapView.invalidate() }
    }

    // ── Buddy overlay: avatar marker at the buddy's latest fix + their route ──────
    // Rendered only when a buddy is live (mutual-on + fix < 15 min); otherwise the
    // overlays are removed. The trail is drawn in a distinct dashed BLUE (#2196F3) style,
    // distinct from the user's own route by being the only dashed polyline — colour alone
    // is insufficient since the user's route colour is user-selectable and may also be blue
    // (Req 5.2, 5b).
    // One key for the whole layer: who, where, how long each trail is, picture and GPS ring.
    val buddyKey = buddies.map { b ->
        listOf(b.view.user.appId, b.view.location?.lat, b.view.location?.lon, b.trail.size, b.photo, b.gpsActive)
    }
    LaunchedEffect(buddyKey) {
        // Defensively re-ensure the my-location overlay is attached (effect order isn't
        // guaranteed) so the buddy layer never ends up drawn without the user's blue dot.
        if (!mapView.overlays.contains(locationOverlay)) mapView.overlays.add(locationOverlay)

        // Clear any previous buddy overlays (tagged via relatedObject).
        mapView.overlays.removeAll { it is Marker && it.relatedObject == BUDDY_TAG }
        mapView.overlays.removeAll { it is Polyline && it.relatedObject == BUDDY_TAG }
        mapView.overlays.removeAll { it is BuddyRouteOverlay }

        buddies.forEachIndexed { i, b ->
            val loc = b.view.location
            if (!b.view.isLiveNow() || loc == null) return@forEachIndexed
            // Trail first (drawn under the pins): dotted, beside my route where they overlap
            // (V1.71), each buddy in their own colour and lane (V1.77). Dots, not colour, tell
            // it apart from mine: my route colour is user-selectable and may also be blue.
            if (b.trail.size >= 2) {
                mapView.overlays.add(0, BuddyRouteOverlay(
                    b.trail.sortedBy { it.at }.map { GeoPoint(it.lat, it.lon) },
                    colour = BuddyRouteOverlay.partnerColour(i), side = BuddyRouteOverlay.partnerSide(i)
                ))
            }
            mapView.overlays.add(Marker(mapView).apply {
                relatedObject = BUDDY_TAG
                position = GeoPoint(loc.lat, loc.lon)
                setAnchor(Marker.ANCHOR_CENTER, 0.95f)
                icon = makeAvatarPinDrawable(context, b.view.user.displayName, b.photo, b.gpsActive,
                    android.graphics.Color.parseColor("#FB8C00"))
                title = b.view.user.displayName.ifBlank { "Buddy" }
                snippet = buddyUpdatedLabel(loc.at)
                infoWindow = MarkerBubble(mapView, buddyActions(b.view))
            })
        }
        mapView.post { mapView.invalidate() }
    }

    // Focus the map on a buddy when a "buddy online" notification tap requests it.
    // Keyed on the nonce (bumped per tap) so repeated taps re-center; disables user
    // follow-mode so the buddy stays centered instead of snapping back to the user.
    val focusView = buddies.firstOrNull { it.view.user.appId == focusBuddyId }?.view
    LaunchedEffect(focusBuddyNonce, focusView?.location?.lat, focusView?.location?.lon) {
        if (focusBuddyNonce > 0L) {
            val loc = focusView?.location
            if (loc != null && focusView.isLiveNow()) {
                followLocation = false
                mapView.post {
                    mapView.controller.animateTo(GeoPoint(loc.lat, loc.lon))
                    mapView.controller.setZoom(16.0)
                }
                updateFocusButton(frame, followLocation, gpsAvailable())
            }
        }
    }

    // GPS only while this screen is visible: live during tracking, otherwise one fix on opening.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, liveLocation) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME ->
                    if (liveLocation) locationProvider.setLive(true) else locationProvider.once()
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> locationProvider.setLive(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            locationProvider.setLive(false)
        }
    }

    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose {
            locationOverlay.disableMyLocation()
            mapView.onPause()
        }
    }

    FollowDarkMode(mapView)
    AndroidView(
        factory = { frame },
        update = { _ ->
            // gotFirstFix triggers recomposition when osmdroid gets its first GPS lock
            updateFocusButton(frame, followLocation, gpsAvailable())
        },
        modifier = modifier
    )
}

/**
 * Updates the focus button colour. Two states only: green when GPS is on and a fix is
 * available, grey when GPS isn't working. Follow state no longer affects the colour.
 */
/** Location permission granted and the phone's Location setting switched on. */
private fun isLocationUsable(context: android.content.Context): Boolean {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
        ?: return false
    return granted && androidx.core.location.LocationManagerCompat.isLocationEnabled(lm)
}

private fun updateFocusButton(frame: FrameLayout, @Suppress("UNUSED_PARAMETER") following: Boolean, hasGps: Boolean = true) {
    val btn = frame.findViewWithTag<android.widget.ImageButton>("focusBtn") ?: return
    val color =
        if (hasGps) android.graphics.Color.parseColor("#43A047")  // green — GPS on & available
        else android.graphics.Color.parseColor("#9E9E9E")          // grey — GPS not working
    val circle = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }
    btn.post { btn.background = circle }
}
