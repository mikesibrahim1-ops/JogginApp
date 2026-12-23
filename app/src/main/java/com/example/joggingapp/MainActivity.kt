package com.example.joggingapp

import android.Manifest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Card
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.joggingapp.ui.theme.JogginTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Average-speed threshold (km/h) above which a walk-mode / untyped route is inferred to be a
 * run. Brisk walking tops out ~6.4 km/h, so a walk stays a walk below this. Used only for the
 * speed-based activity inference on `activityType == 0` routes (explicit Run/Cycle modes bypass it).
 */
internal const val WALK_RUN_THRESHOLD_KMH = 6.5f

val ROUTE_COLORS = listOf(
    "Light Green" to Color(0xFF66BB6A),
    "Blue"        to Color(0xFF2196F3),
    "Orange"      to Color(0xFFFF9800),
    "Red"         to Color(0xFFF44336),
    "Purple"      to Color(0xFF9C27B0),
    "White"       to Color(0xFFFFFFFF),
)

enum class TrackState { IDLE, TRACKING, PAUSED }

// Shared date-format patterns (used across history card, summary, and share text)
const val DATE_FMT_FULL = "dd MMM yyyy • HH:mm"
const val DATE_FMT_DATE = "dd MMM yyyy"
const val DATE_FMT_DAY  = "yyyyMMdd"

/** The Safety alert was removed (V1.72). Clear what older versions saved for it. */
private fun removeOldSafetyAlert(context: Context) {
    val p = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
    if (p.contains("safety_alert_enabled") || p.contains("safety_contact_number") || p.contains("safety_contact_name")) {
        p.edit().remove("safety_alert_enabled").remove("safety_contact_number").remove("safety_contact_name").apply()
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        try {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                .deleteNotificationChannel("joggin_safety")
        } catch (_: Exception) {}
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Install the uncaught-exception handler FIRST so any crash during startup
        // (intent handling, Compose/buddy bring-up) is captured in both crash_log.txt
        // and the in-app log (V1.59).
        CrashLogger.install(this)
        // Miles or kilometres, from the Options pane (default miles).
        Units.load(this)
        // Capture an invite deep link if the app was launched by one.
        handleBuddyInviteIntent(intent)
        // Capture a "focus buddy on the map" request if launched by a buddy-online notif.
        handleBuddyFocusIntent(intent)
        handleMedalIntent(intent)
        AppLogger.log(this, LogCategory.UI, "App launched — " +
            "recreated=${savedInstanceState != null} " +
            "device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} " +
            "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        // targetSdk 35+ always draws the app edge to edge (under the status and navigation
        // bars). Pad the whole app inside the safe area, with a black band behind the bars,
        // so nothing is hidden behind them or the keyboard.
        removeOldSafetyAlert(this)
        setContent {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Black)
                    .safeDrawingPadding()
            ) { JogApp(this@MainActivity) }
        }

    }

    // V1.71: say why the screen was torn down, so a run of quick relaunches in the log
    // can be told apart (rotation/theme change vs the app being closed).
    override fun onDestroy() {
        AppLogger.log(this, LogCategory.UI, "Screen closed — changingConfig=$isChangingConfigurations finishing=$isFinishing")
        super.onDestroy()
    }

    // Invites can arrive while the app is already running (singleTop relaunch).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBuddyInviteIntent(intent)
        handleBuddyFocusIntent(intent)
        handleMedalIntent(intent)
    }

    // Track foreground state so FCM push notifications don't double up with the in-app
    // Buddy Link notifications while the app is visible (see AppForeground).
    override fun onStart() {
        super.onStart()
        AppForeground.onActivityStarted()
        deleteOldSharedFiles(cacheDir)
        BuddyLinkController.get(this).onAppOpened()
    }

    override fun onStop() {
        AppForeground.onActivityStopped()
        super.onStop()
    }

    /** Extracts a Buddy Link invite URI from an intent and publishes it for the UI. */
    private fun handleBuddyInviteIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase()
        val looksLikeInvite = scheme == BuddyConstants.INVITE_SCHEME ||
            ((scheme == "https" || scheme == "http") && data.getQueryParameter("id") != null)
        if (looksLikeInvite) {
            AppLogger.log(this, LogCategory.UI, "Buddy Link invite intent received")
            BuddyInviteBus.pending = data.toString()
        }
    }

    /**
     * Extracts a "focus this buddy on the map" request from a buddy-online notification
     * tap and publishes it for the UI. Mirrors [handleBuddyInviteIntent] — the extra is
     * set by [BuddyNotifier.notifyBuddyOnline].
     */
    private fun handleBuddyFocusIntent(intent: Intent?) {
        val buddyId = intent?.getStringExtra(BuddyNotifier.EXTRA_FOCUS_BUDDY_ID) ?: return
        if (buddyId.isNotBlank()) {
            AppLogger.log(this, LogCategory.UI, "Buddy Link focus-on-map intent received")
            BuddyFocusBus.pending = buddyId
        }
    }

    /** A "medal unlocked" notification tap: open that medal (see [BuddyNotifier.notifyAchievementUnlocked]). */
    private fun handleMedalIntent(intent: Intent?) {
        val medalId = intent?.getStringExtra(BuddyNotifier.EXTRA_ACHIEVEMENT_ID) ?: return
        // Only known medals: the extra comes from our own notification, but check anyway.
        if (ALL_ACHIEVEMENTS.any { it.id == medalId }) MedalOpenBus.pending = medalId
        intent.removeExtra(BuddyNotifier.EXTRA_ACHIEVEMENT_ID)   // not again on a recreate
    }
}

/** Process-wide holder for a medal to open, from a "medal unlocked" notification tap. */
object MedalOpenBus {
    @Volatile var pending: String? = null
}

/**
 * A tiny process-wide holder for an incoming invite deep-link URI. MainActivity writes
 * to it from onCreate/onNewIntent; JogApp polls it once composition is ready. Kept
 * outside the Activity so a recreate doesn't lose a link that arrived mid-flight.
 */
object BuddyInviteBus {
    @Volatile var pending: String? = null
}

/**
 * Process-wide holder for a "focus this buddy on the map" request (buddy-online notif
 * tap). Same lifecycle as [BuddyInviteBus]: MainActivity writes the buddy appId from
 * onCreate/onNewIntent; JogApp polls it to switch to the map and center on the buddy.
 */
object BuddyFocusBus {
    @Volatile var pending: String? = null
}

fun haversineKm(a: Point, b: Point): Double {
    val R = 6371.0
    val dLat = Math.toRadians(b.lat - a.lat); val dLon = Math.toRadians(b.lon - a.lon)
    val sLat = Math.sin(dLat / 2); val sLon = Math.sin(dLon / 2)
    val h = sLat * sLat + Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * sLon * sLon
    return R * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h))
}

fun calcDistanceKm(path: List<Point>): Double {
    if (path.size < 2) return 0.0
    var d = 0.0
    for (i in 1 until path.size) {
        // Skip NaN segment-break sentinels
        if (path[i - 1].lat.isNaN() || path[i].lat.isNaN() || path[i].afterPause == true) continue
        d += haversineKm(path[i - 1], path[i])
    }
    return d
}

fun fmtTime(s: Int) = "%02d:%02d".format(s / 60, s % 60)

/** Elapsed seconds for a route, leaving out the time spent paused. */
fun calcDurationSeconds(points: List<Point>): Int = movingDurationSec(points).toInt()

fun fmtDuration(s: Int): String {
    val hrs = s / 3600
    val mins = (s % 3600) / 60
    return when {
        hrs > 0 -> "${hrs}h ${mins}m"
        mins > 0 -> "${mins} min"
        else -> "${s}s"
    }
}

fun emojiForMode(mode: Int): String = when (mode) { 1 -> "🏃"; 2 -> "🚴"; else -> "🚶" }

// English default (used by non-localized callers like the outgoing share text)
fun labelForMode(mode: Int): String = when (mode) { 1 -> "Run"; 2 -> "Cycle"; else -> "Walk" }

// Localized variant — pass the active AppStrings
fun labelForMode(mode: Int, s: AppStrings): String = when (mode) { 1 -> s.run; 2 -> s.cycle; else -> s.walk }

// Build a blended emoji string from the set of activity modes used (deduped, preserving order)
fun blendActivityEmoji(modes: List<Int>, current: Int): String {
    val distinct = modes.distinct().ifEmpty { listOf(current) }
    return distinct.joinToString("") { emojiForMode(it) }
}

fun blendActivityLabel(modes: List<Int>): String {
    val distinct = modes.distinct()
    return when {
        distinct.isEmpty() -> "Walk"
        distinct.size == 1 -> labelForMode(distinct.first())
        else -> distinct.joinToString(" + ") { labelForMode(it) }
    }
}

fun blendActivityLabel(modes: List<Int>, s: AppStrings): String {
    val distinct = modes.distinct()
    return when {
        distinct.isEmpty() -> s.walk
        distinct.size == 1 -> labelForMode(distinct.first(), s)
        else -> distinct.joinToString(" + ") { labelForMode(it, s) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JogApp(context: Context) {
    var trackState       by remember { mutableStateOf(TrackState.IDLE) }
    val path                  = remember { mutableStateListOf<Point>() }
    var avgSpeedMs       by remember { mutableStateOf(0f) }
    var minSpeedMs       by remember { mutableStateOf(Float.MAX_VALUE) }
    var maxSpeedMs       by remember { mutableStateOf(0f) }
    var elapsedSeconds   by remember { mutableStateOf(0) }
    var pendingStart     by remember { mutableStateOf(false) }
    var activityMode     by remember { mutableStateOf(0) }
    val usedActivityModes = remember { mutableStateListOf<Int>() }
    var stepCount        by remember { mutableStateOf(0) }
    var stepBaseline     by remember { mutableStateOf(-1f) }
    // Reconnects this screen to a run the tracking service is still recording. Without it a
    // reopened app looks idle, and tapping Start would begin again and lose the run so far.
    fun adoptRun(run: ActiveRun.Snapshot) {
        trackState = if (run.paused) TrackState.PAUSED else TrackState.TRACKING
        path.clear()
        path.addAll(run.path)
        val moving = run.path.filter { !it.lat.isNaN() && it.speed > 0f }
        avgSpeedMs = if (moving.isNotEmpty()) moving.map { it.speed }.average().toFloat() else 0f
        minSpeedMs = moving.minOfOrNull { it.speed } ?: Float.MAX_VALUE
        maxSpeedMs = moving.maxOfOrNull { it.speed } ?: 0f
        elapsedSeconds = run.elapsedSeconds
        activityMode = ActiveRun.activityMode
        usedActivityModes.clear()
        usedActivityModes.addAll(ActiveRun.usedModes)
        stepBaseline = ActiveRun.stepBaseline
        stepCount = ActiveRun.stepCount
        AppLogger.log(context, LogCategory.TRACKING,
            "Reconnected to run in progress — state=$trackState elapsed=${fmtTime(elapsedSeconds)} pathSize=${path.size} steps=$stepCount")
    }
    // Once per screen, before anything below reads this state.
    remember {
        val run = ForegroundLocationService.currentRun()
        if (run != null) adoptRun(run)
        run != null
    }
    LaunchedEffect(activityMode, usedActivityModes.size) {
        ActiveRun.activityMode = activityMode
        ActiveRun.usedModes = usedActivityModes.toList()
    }
    var showSummary      by remember { mutableStateOf(false) }
    var summaryRoute     by remember { mutableStateOf<SavedRoute?>(null) }
    var summarySteps     by remember { mutableStateOf(0) }
    var showAchievements by remember { mutableStateOf(false) }
    // The medal to open on the achievements screen (from a "medal unlocked" notification).
    var openMedalId by remember { mutableStateOf<String?>(null) }
    var showExerciseTargets by remember { mutableStateOf(false) }
    // Hand-drawn route editor; editingId is null for a new one. Saveable, so rotating the
    // phone or switching dark mode keeps the drawing.
    var showRouteEditor  by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var editingId        by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var savedRoutes      by remember { mutableStateOf(RouteStorage.loadRoutes(context)) }
    // Gold / silver standings for repeated routes, worked out off the main thread.
    val medals by produceState(emptyMap<String, Int>(), savedRoutes) {
        value = withContext(Dispatchers.Default) { routeMedals(savedRoutes) }
    }
    var optionsPaneOpen  by remember { mutableStateOf(false) }
    // Auto-update prompt (v1.47): holds the newer version string once a throttled
    // launch check finds one. Null = no prompt shown.
    var updatePromptVersion by remember { mutableStateOf<String?>(null) }
    var colorIdx         by remember { mutableStateOf(0) }
    val prefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }
    var userName by remember { mutableStateOf(prefs.getString("user_name", "") ?: "") }
    var showNameEntry by remember { mutableStateOf(userName.isEmpty()) }
    val routeColor   = ROUTE_COLORS[colorIdx].second
    val distKm       by remember { derivedStateOf { calcDistanceKm(path) } }
    val avgKmh       = avgSpeedMs * 3.6f
    val liveClimb    by remember { derivedStateOf { elevationTotals(path)?.gainM } }
    // Language is declared here (early) so activity labels can be localized. The actual
    // CompositionLocalProvider is set up further down when the UI tree is built.
    var appLanguage by remember { mutableStateOf(loadLanguage(context)) }
    // Achievement-unlock notifications: fire once on each genuine not-earned → earned
    // transition. Keyed on `savedRoutes` (the single source of truth, re-assigned after
    // every route save) — NOT recomposition — so opening AchievementsScreen never
    // re-fires. Null baseline suppresses alerts for achievements already earned at launch
    // (mirrors BuddyLinkController's prevOnlineIds initial-snapshot pattern).
    var prevEarnedIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(savedRoutes) {
        val progress = evaluateAchievements(savedRoutes)
        AchievementTransitions.newlyEarned(prevEarnedIds, progress).forEach { ap ->
            val name = localizedAchievementTitle(appLanguage, ap.achievement.id, ap.achievement.title)
            BuddyNotifier.notifyAchievementUnlocked(context, name, ap.achievement.id)
        }
        prevEarnedIds = AchievementTransitions.earnedSnapshot(progress)
        BuddyLinkController.get(context).refreshStats()
    }
    val S = stringsFor(appLanguage)
    val activityLabel = labelForMode(activityMode, S)
    // Blended emoji: if more than one activity type was used during the run, show them combined
    val activeModes = if (trackState != TrackState.IDLE && usedActivityModes.isNotEmpty()) usedActivityModes.toList() else listOf(activityMode)
    val activityEmoji = blendActivityEmoji(activeModes, activityMode)
    val activityBlendLabel = blendActivityLabel(activeModes, S)
    val sensorMgr  = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val stepSensor = remember { sensorMgr.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    val stepListener = remember {
        object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val v = e.values[0]
                if (stepBaseline < 0f) stepBaseline = v
                stepCount = (v - stepBaseline).toInt().coerceAtLeast(0)
                ActiveRun.stepBaseline = stepBaseline
                ActiveRun.stepCount = stepCount
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
    }
    DisposableEffect(trackState) {
        if (trackState == TrackState.TRACKING && stepSensor != null)
            sensorMgr.registerListener(stepListener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
        else sensorMgr.unregisterListener(stepListener)
        onDispose { sensorMgr.unregisterListener(stepListener) }
    }
    fun hasFine() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasNotif() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED else true
    fun hasActivity() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED else true

    // Clears every live-stat field back to zero. Used both when starting a fresh run
    // and when dismissing the summary, so the map screen never shows the last run's
    // stats/route while idle. Keep this the single source of truth for "reset".
    fun resetStats() {
        path.clear(); avgSpeedMs = 0f; minSpeedMs = Float.MAX_VALUE; maxSpeedMs = 0f
        stepCount = 0; stepBaseline = -1f; elapsedSeconds = 0
        ActiveRun.resetSteps()
        usedActivityModes.clear()
    }
    fun doStart() {
        ForegroundLocationService.currentRun()?.let { adoptRun(it); return }
        resetStats()
        usedActivityModes.add(activityMode)
        trackState = TrackState.TRACKING
        AppLogger.log(context, LogCategory.TRACKING,
            "Tracking started — mode=${labelForMode(activityMode)} " +
            "fineLocation=${hasFine()} stepSensor=${stepSensor != null}")
        ContextCompat.startForegroundService(context, Intent(context, ForegroundLocationService::class.java))
    }
    // The service times the run by the clock; counting ticks here fell behind it.
    fun syncElapsed() { ForegroundLocationService.currentElapsedSec()?.let { elapsedSeconds = it } }
    fun pauseTracking() {
        syncElapsed()
        AppLogger.log(context, LogCategory.TRACKING,
            "Paused — elapsed=${fmtTime(elapsedSeconds)} dist=${String.format("%.2f", distKm)}km points=${path.size}")
        trackState = TrackState.PAUSED
        if (path.isNotEmpty()) path.add(Point(Double.NaN, Double.NaN, System.currentTimeMillis(), 0f))
        try {
            ContextCompat.startForegroundService(context,
                Intent(context, ForegroundLocationService::class.java).apply { action = ForegroundLocationService.ACTION_PAUSE })
        } catch (_: Exception) {}
    }
    fun resumeTracking() {
        AppLogger.log(context, LogCategory.TRACKING,
            "Resumed — elapsed so far=${fmtTime(elapsedSeconds)} dist=${String.format("%.2f", distKm)}km")
        trackState = TrackState.TRACKING
        try {
            ContextCompat.startForegroundService(context,
                Intent(context, ForegroundLocationService::class.java).apply { action = ForegroundLocationService.ACTION_RESUME })
        } catch (_: Exception) {}
    }
    fun endRun() {
        syncElapsed()   // before the service is stopped
        AppLogger.log(context, LogCategory.TRACKING,
            "Run ending — state=$trackState elapsed=${fmtTime(elapsedSeconds)} pathSize=${path.size} avgKmh=${String.format("%.1f", avgSpeedMs * 3.6f)}")
        trackState = TrackState.IDLE
        try { context.stopService(Intent(context, ForegroundLocationService::class.java)) } catch (_: Exception) {}

        // Claim and clear the recovery prefs atomically as the very first thing we do.
        // This prevents the LaunchedEffect(Unit) crash-recovery block from racing with this
        // path and saving the same route a second time if the activity is recreated while
        // endRun() is in progress.
        val servicePrefs = context.getSharedPreferences("jog_service", Context.MODE_PRIVATE)
        val pendingExists = servicePrefs.getBoolean("pending_route_exists", false)
        // Read the JSON before clearing, so we still have it for recovery below
        val pendingJson = if (pendingExists) servicePrefs.getString("pending_route_points", null) else null
        if (pendingExists) {
            servicePrefs.edit().remove("pending_route_points").remove("pending_route_time").remove("pending_route_exists").apply()
        }

        // If path is empty (activity was in background and didn't receive live GPS broadcasts),
        // try to recover points the service had buffered before it shut down.
        if (path.size < 2 && pendingJson != null) {
            try {
                val type = object : com.google.gson.reflect.TypeToken<List<Point>>() {}.type
                val recovered: List<Point> = com.google.gson.Gson().fromJson(pendingJson, type)
                path.clear()
                path.addAll(recovered)
                val moving = recovered.filter { it.speed > 0f }
                avgSpeedMs = if (moving.isNotEmpty()) moving.map { it.speed }.average().toFloat() else 0f
                minSpeedMs = moving.minOfOrNull { it.speed } ?: 0f
                maxSpeedMs = recovered.maxOfOrNull { it.speed } ?: 0f
                AppLogger.log(context, LogCategory.SAVE,
                    "Path recovered from service buffer — ${recovered.size} points dist=${String.format("%.2f", calcDistanceKm(recovered))}km")
            } catch (e: Exception) {
                AppLogger.log(context, LogCategory.ERROR, "Failed to recover path from service buffer: ${e.message}")
            }
        }

        // Fewer than two real GPS fixes (indoors, or only pause marks): use the timer below,
        // or the saved activity shows 0s and no time at all.
        val realPoints = ActiveRun.pointsForSave(path)
        if (realPoints.size >= 2) {
            val dh = movingDurationSec(realPoints) / 3_600f
            val met = when (activityMode) { 1 -> if (avgSpeedMs * 3.6f < 9f) 8f else 10f; 2 -> 6f; else -> 3.5f }
            val blend = if (usedActivityModes.isNotEmpty()) usedActivityModes.distinct() else listOf(activityMode)
            val now = System.currentTimeMillis()
            // Run together: keep each partner's route with this activity (V1.71; V1.77 several).
            val partners = BuddyLinkController.get(context).runPartnerRoutesForSave()
            val partner = partners.firstOrNull()
            // From `path`, which still has the pause breaks that realPoints drops.
            val elevation = elevationTotals(path)
            val route = SavedRoute(id = now.toString(), points = realPoints,
                avgSpeed = avgSpeedMs, minSpeed = if (minSpeedMs == Float.MAX_VALUE) 0f else minSpeedMs,
                maxSpeed = maxSpeedMs, calories = met * 70f * dh, timestamp = now,
                activityType = activityMode, steps = stepCount, activityTypes = blend,
                buddyPoints = partner?.points, buddyName = partner?.name, partnerAppId = partner?.appId,
                groupRoutes = partners.takeIf { it.isNotEmpty() },
                elevGain = elevation?.gainM, elevLoss = elevation?.lossM)
            RouteStorage.saveRoute(context, route)
            savedRoutes = RouteStorage.loadRoutes(context)
            summaryRoute = route; summarySteps = stepCount; showSummary = true
            AppLogger.log(context, LogCategory.SAVE,
                "Route saved — id=${route.id} mode=${blendActivityLabel(blend)} " +
                "dist=${String.format("%.2f", calcDistanceKm(realPoints))}km " +
                "elapsed=${fmtTime(elapsedSeconds)} steps=$stepCount " +
                "kcal=${String.format("%.0f", route.calories)}")
        } else if (elapsedSeconds >= 10) {
            val dh = elapsedSeconds / 3_600f
            val met = when (activityMode) { 1 -> if (avgSpeedMs * 3.6f < 9f) 8f else 10f; 2 -> 6f; else -> 3.5f }
            val blend = if (usedActivityModes.isNotEmpty()) usedActivityModes.distinct() else listOf(activityMode)
            val now = System.currentTimeMillis()
            val syntheticPoints = listOf(
                Point(0.0, 0.0, now - (elapsedSeconds * 1000L), 0f),
                Point(0.0, 0.0, now, 0f)
            )
            val route = SavedRoute(id = now.toString(), points = syntheticPoints,
                avgSpeed = 0f, minSpeed = 0f, maxSpeed = 0f,
                calories = met * 70f * dh, timestamp = now,
                activityType = activityMode, steps = stepCount, activityTypes = blend)
            RouteStorage.saveRoute(context, route)
            savedRoutes = RouteStorage.loadRoutes(context)
            summaryRoute = route; summarySteps = stepCount; showSummary = true
            AppLogger.log(context, LogCategory.SAVE,
                "GPS-less route saved (timer fallback) — elapsed=${fmtTime(elapsedSeconds)} steps=$stepCount kcal=${String.format("%.0f", route.calories)}")
        } else {
            AppLogger.log(context, LogCategory.TRACKING,
                "Run discarded — too short (elapsed=${fmtTime(elapsedSeconds)} pathSize=${path.size})")
        }
    }
    val fgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val ok = results[Manifest.permission.ACCESS_FINE_LOCATION] == true || results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!ok) { pendingStart = false; BuddyLinkController.get(context).endWalkTogetherIfNotStarted(); return@rememberLauncherForActivityResult }
        if (pendingStart) { pendingStart = false; doStart() }
    }
    // Phone power saving can stop GPS with the screen off: warn before recording.
    var showPowerWarning by remember { mutableStateOf(false) }
    fun requestAndStart(warnPowerSaving: Boolean = true) {
        if (warnPowerSaving && trackState == TrackState.IDLE && BatterySaver.phoneMayStopRoute(context)) {
            showPowerWarning = true
            return
        }
        val req = mutableListOf<String>()
        if (!hasFine()) { req.add(Manifest.permission.ACCESS_FINE_LOCATION); req.add(Manifest.permission.ACCESS_COARSE_LOCATION) }
        if (!hasNotif() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) req.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!hasActivity() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) req.add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (req.isNotEmpty()) { pendingStart = true; fgLauncher.launch(req.toTypedArray()); return }
        doStart()
    }

    LaunchedEffect(Unit) {
        val req = mutableListOf<String>()
        if (!hasFine()) { req.add(Manifest.permission.ACCESS_FINE_LOCATION); req.add(Manifest.permission.ACCESS_COARSE_LOCATION) }
        if (!hasNotif() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) req.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!hasActivity() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) req.add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (req.isNotEmpty()) fgLauncher.launch(req.toTypedArray())
    }

    // ── Buddy Link controller (Phase 3-4) ────────────────────────────────────
    // One instance per process, kept across screen rebuilds so a pending run-together
    // invite isn't lost. Not disposed here: start() is idempotent.
    val buddyController = remember { BuddyLinkController.get(context) }
    LaunchedEffect(Unit) { buddyController.start() }
    // A transient, localized message shown after handling an invite deep link.
    var buddyInviteMessage by remember { mutableStateOf<String?>(null) }
    // Sender appId of an opened invite awaiting the recipient's Accept/Ignore choice.
    // Held across the enable flow so an invite opened before enabling is NOT dropped.
    var pendingInviteFrom by remember { mutableStateOf<String?>(null) }

    // "Buddy online" notification tap -> focus the map on that buddy. The nonce bumps
    // per tap so JogMap re-centers even on the same buddy; the id lets us confirm the
    // live buddy matches before centering.
    var buddyFocusNonce by remember { mutableStateOf(0L) }
    var buddyFocusId by remember { mutableStateOf<String?>(null) }

    // Time-based liveness (isLiveNow) is now driven reactively by the controller's own
    // 3s livenessTick (BuddyLinkController), which primaryBuddyView reads — so the map
    // repaints within ~3s of a buddy going live with no app restart. The old coarse 15s
    // buddyTick hack (292c501) is gone; no duplicate ticker here.

    // Poll the process-wide focus bus (same lifecycle as the invite bus): when a buddy
    // online notification was tapped, record the buddy id and bump the nonce.
    LaunchedEffect(Unit) {
        while (true) {
            val id = BuddyFocusBus.pending
            if (id != null) {
                BuddyFocusBus.pending = null
                buddyFocusId = id
                buddyFocusNonce = System.currentTimeMillis()
                optionsPaneOpen = false   // V1.76: "Show on map" on a buddy's page
            }
            // "Medal unlocked" notification tap -> that medal on the achievements screen.
            MedalOpenBus.pending?.let { medalId ->
                MedalOpenBus.pending = null
                openMedalId = medalId
                showAchievements = true
            }
            // Shared to an app (ShareSentReceiver): reload, so the share medal is noticed.
            if (ShareSentBus.pending != null) {
                ShareSentBus.pending = null
                savedRoutes = RouteStorage.loadRoutes(context)
            }
            delay(500L)
        }
    }

    // Co-op prompt: the route is only shared with consent, so when a buddy is live during
    // an activity and I'm on location-only, offer Route once per activity.
    var routePromptAsked by remember { mutableStateOf(false) }
    var showRoutePrompt by remember { mutableStateOf(false) }
    // derivedStateOf: primaryBuddyView reads the 3s tick, which must not recompose all of JogApp.
    val buddyLiveNow by remember { derivedStateOf { buddyController.primaryBuddyView != null } }
    LaunchedEffect(trackState, buddyLiveNow, buddyController.shareMode) {
        if (trackState == TrackState.IDLE) {
            routePromptAsked = false
        } else if (!routePromptAsked && buddyLiveNow && buddyController.shareMode == BuddyShareMode.PING
            && !buddyController.runRoutePending) {
            routePromptAsked = true
            showRoutePrompt = true
        }
    }

    // Run together: starts tracking once both agreed. Starting a location service from the
    // background isn't allowed, so wait for the app to be open, but not indefinitely.
    LaunchedEffect(buddyController.runStart) {
        val start = buddyController.runStart ?: return@LaunchedEffect
        val waitMs = start.at + BuddyConstants.RUN_INVITE_TTL_MS - System.currentTimeMillis()
        val open = withTimeoutOrNull(waitMs.coerceAtLeast(0L)) {
            while (!AppForeground.isForeground) delay(500L)
            true
        }
        buddyController.consumeRunStart()
        if (open != true) buddyController.endRunTogether()   // the run never started here
        if (open == true && trackState == TrackState.IDLE) {
            AppLogger.log(context, LogCategory.PROFILE, "Run together: starting tracking now (type=${start.activityType})")
            activityMode = start.activityType
            showSummary = false
            requestAndStart()
        } else {
            AppLogger.log(context, LogCategory.PROFILE, "Run together: auto-start skipped — " +
                if (open != true) "app wasn't opened in time" else "already tracking ($trackState)")
        }
    }

    // GPS/location-enabled state for CONDITION-1 is polled by BuddyLinkController itself
    // (2026-11-25), so it doesn't stop when this screen does.

    // Consume an incoming invite deep link (set by MainActivity). Parses + validates,
    // then either fires a link request or surfaces a localized error (Req 3.5b).
    LaunchedEffect(Unit) {
        while (true) {
            val raw = BuddyInviteBus.pending
            if (raw != null) {
                BuddyInviteBus.pending = null
                when (val res = BuddyInvite.parse(raw)) {
                    is BuddyInvite.ParseResult.Valid -> {
                        // HOLD the sender id regardless of enable state so the invite is
                        // never silently dropped. The Accept/Ignore dialog is shown once
                        // Buddy Link is enabled; if it isn't yet, prompt the user to enable.
                        pendingInviteFrom = res.appId
                        if (!buddyController.enabled) {
                            buddyInviteMessage = S.buddyInviteNeedsEnable
                        }
                    }
                    is BuddyInvite.ParseResult.Expired -> buddyInviteMessage = S.buddyLinkExpired
                    is BuddyInvite.ParseResult.Malformed -> buddyInviteMessage = S.buddyLinkInvalid
                }
            }
            delay(1000L)
        }
    }

    val locReceiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ForegroundLocationService.ACTION_LOCATION_BROADCAST) return
                if (trackState == TrackState.IDLE) return   // a late fix from a run already ended
                val lat = intent.getDoubleExtra(ForegroundLocationService.EXTRA_LAT, 0.0)
                val lon = intent.getDoubleExtra(ForegroundLocationService.EXTRA_LON, 0.0)
                val spd = intent.getFloatExtra(ForegroundLocationService.EXTRA_SPEED, 0f)
                val t   = intent.getLongExtra(ForegroundLocationService.EXTRA_TIME, System.currentTimeMillis())
                val alt = if (intent.hasExtra(ForegroundLocationService.EXTRA_ALT))
                    intent.getDoubleExtra(ForegroundLocationService.EXTRA_ALT, 0.0) else null
                path.add(Point(lat, lon, t, spd, alt,
                    intent.getBooleanExtra(ForegroundLocationService.EXTRA_BARO, false)))
                if (spd > 0f) minSpeedMs = minOf(minSpeedMs, spd)
                maxSpeedMs = maxOf(maxSpeedMs, spd)
                val moving = path.filter { !it.lat.isNaN() && it.speed > 0f }
                avgSpeedMs = if (moving.isNotEmpty()) moving.map { it.speed }.average().toFloat() else 0f
            }
        }
    }
    // Registered for the life of the screen, not by trackState: effects don't run while the app
    // is in the background, so a Resume from the notification would lose every fix until it opened.
    DisposableEffect(Unit) {
        try {
            // Internal-only broadcast (sent by ForegroundLocationService within this
            // app). NOT_EXPORTED so no other app can spoof LOCATION_UPDATE extras (P2-3).
            // ContextCompat handles the SDK gating for the export flag on all API levels.
            ContextCompat.registerReceiver(
                context,
                locReceiver,
                IntentFilter(ForegroundLocationService.ACTION_LOCATION_BROADCAST),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {}
        onDispose { try { context.unregisterReceiver(locReceiver) } catch (_: Exception) {} }
    }

    // Listen for pause/end actions triggered from the notification on lock screen
    val notifActionReceiver = remember {
        object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    "com.example.joggingapp.ACTION_PAUSE_FROM_NOTIF" -> {
                        AppLogger.log(context, LogCategory.NOTIF, "PAUSE_FROM_NOTIF received — inserting segment break")
                        if (path.isNotEmpty()) path.add(Point(Double.NaN, Double.NaN, System.currentTimeMillis(), 0f))
                        syncElapsed()
                        trackState = TrackState.PAUSED
                    }
                    "com.example.joggingapp.ACTION_RESUME_FROM_NOTIF" -> {
                        AppLogger.log(context, LogCategory.NOTIF, "RESUME_FROM_NOTIF received")
                        trackState = TrackState.TRACKING
                    }
                    "com.example.joggingapp.ACTION_END_FROM_NOTIF" -> {
                        AppLogger.log(context, LogCategory.NOTIF, "END_FROM_NOTIF received")
                        endRun()
                    }
                }
            }
        }
    }
    DisposableEffect(Unit) {
        val filter = IntentFilter().apply {
            addAction("com.example.joggingapp.ACTION_PAUSE_FROM_NOTIF")
            addAction("com.example.joggingapp.ACTION_RESUME_FROM_NOTIF")
            addAction("com.example.joggingapp.ACTION_END_FROM_NOTIF")
        }
        try {
            // Internal-only pause/resume/end broadcasts (sent by ForegroundLocationService
            // within this app). NOT_EXPORTED so no other app can spoof a fake End-run or
            // pause/resume against the live activity (P2-3).
            // ContextCompat handles the SDK gating for the export flag on all API levels.
            ContextCompat.registerReceiver(
                context,
                notifActionReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {}
        onDispose { try { context.unregisterReceiver(notifActionReceiver) } catch (_: Exception) {} }
    }

    LaunchedEffect(trackState) {
        if (trackState == TrackState.TRACKING) {
            while (trackState == TrackState.TRACKING) {
                delay(250L)   // often enough that the seconds don't visibly skip
                if (trackState == TrackState.TRACKING) syncElapsed()
            }
        }
    }

    // Recover pending route if the user ended via notification but the broadcast never
    // reached the activity (e.g. app was killed). This only fires on composition (app start),
    // so it must not race with endRun() — endRun() clears the flag synchronously first,
    // meaning if both code paths are live at the same time, endRun() wins.
    LaunchedEffect(Unit) {
        val servicePrefs = context.getSharedPreferences("jog_service", Context.MODE_PRIVATE)
        if (servicePrefs.getBoolean("pending_route_exists", false) && trackState == TrackState.IDLE) {
            AppLogger.log(context, LogCategory.SAVE, "Crash recovery: pending route found on app start")
            val json = servicePrefs.getString("pending_route_points", null)
            servicePrefs.edit().remove("pending_route_points").remove("pending_route_time").remove("pending_route_exists").apply()
            try {
                if (json != null) {
                    val type = object : com.google.gson.reflect.TypeToken<List<Point>>() {}.type
                    val recovered: List<Point> = com.google.gson.Gson().fromJson(json, type)
                    if (recovered.size >= 2) {
                        val moving = recovered.filter { it.speed > 0f }
                        val avg = if (moving.isNotEmpty()) moving.map { it.speed }.average().toFloat() else 0f
                        val min = moving.minOfOrNull { it.speed } ?: 0f
                        val max = recovered.maxOfOrNull { it.speed } ?: 0f
                        val dh = movingDurationSec(recovered) / 3_600f
                        val met = when (activityMode) { 1 -> if (avg * 3.6f < 9f) 8f else 10f; 2 -> 6f; else -> 3.5f }
                        val elevation = elevationTotals(recovered)
                        val route = SavedRoute(id = recovered.first().timeMs.toString(), points = recovered,
                            avgSpeed = avg, minSpeed = min, maxSpeed = max, calories = met * 70f * dh,
                            timestamp = recovered.first().timeMs, activityType = activityMode, steps = 0,
                            elevGain = elevation?.gainM, elevLoss = elevation?.lossM)
                        RouteStorage.saveRoute(context, route)
                        savedRoutes = RouteStorage.loadRoutes(context)
                        summaryRoute = route; summarySteps = 0; showSummary = true
                        AppLogger.log(context, LogCategory.SAVE,
                            "Crash recovery complete — ${recovered.size} points saved dist=${String.format("%.2f", calcDistanceKm(recovered))}km")
                    } else {
                        AppLogger.log(context, LogCategory.SAVE, "Crash recovery skipped — only ${recovered.size} point(s)")
                    }
                }
            } catch (e: Exception) {
                AppLogger.log(context, LogCategory.ERROR, "Crash recovery failed: ${e.message}")
            }
        }
    }

    var appTheme by remember { mutableStateOf(com.example.joggingapp.ui.theme.loadTheme(context)) }
    val paneWidth  = 280.dp
    val paneOffset by animateDpAsState(if (optionsPaneOpen) 0.dp else paneWidth, tween(300), label = "pane")

    var darkChoice by remember { mutableStateOf(com.example.joggingapp.ui.theme.loadDarkMode(context)) }
    val darkMode = darkChoice ?: androidx.compose.foundation.isSystemInDarkTheme()

    JogginTheme(appTheme = appTheme, darkTheme = darkMode) {
      CompositionLocalProvider(LocalStrings provides S, LocalLanguage provides appLanguage) {
        val c = JogginTheme.colors
        var saveBattery by remember { mutableStateOf(BatterySaver.isOn(context)) }
        var showSaverDialog by remember { mutableStateOf(false) }
        var lastTouchMs by remember { mutableStateOf(0L) }
        // Held up here so the page survives a visit to another screen.
        val pagerState = rememberPagerState(initialPage = 0)
        val pagerScope = rememberCoroutineScope()
        var openPage by remember { mutableStateOf<Int?>(null) }
        // V1.76: an activity picked on a buddy's page -> the history page, scrolled to its card.
        var historyFocusId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            while (true) {
                HistoryFocusBus.pendingRouteId?.let { id ->
                    HistoryFocusBus.pendingRouteId = null
                    optionsPaneOpen = false
                    historyFocusId = id
                    openPage = 1
                }
                delay(300L)
            }
        }
        Box(modifier = Modifier.fillMaxSize().background(c.background)
            // Watches every touch, without taking it, to hold off the dimmed screen.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        lastTouchMs = System.currentTimeMillis()
                    }
                }
            }
        ) {
            if (showPowerWarning) {
                PowerSavingWarningDialog(onStartAnyway = { requestAndStart(warnPowerSaving = false) },
                    onClose = { showPowerWarning = false; buddyController.endWalkTogetherIfNotStarted() })
            }
            if (showSaverDialog) {
                BatterySaverDialog(on = saveBattery,
                    onToggle = { saveBattery = it; BatterySaver.set(context, it) },
                    onClose = { showSaverDialog = false })
            }
            if (showNameEntry) {
                // First-launch name entry overlay
                Box(modifier = Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                    Card(modifier = Modifier.padding(32.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp), backgroundColor = c.surface) {
                        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(S.welcomeTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
                            Spacer(Modifier.height(8.dp))
                            Text(S.whatsYourName, fontSize = 14.sp, color = c.textSecondary)
                            Spacer(Modifier.height(16.dp))
                            var nameInput by remember { mutableStateOf("") }
                            androidx.compose.material.TextField(
                                value = nameInput, onValueChange = { nameInput = it },
                                placeholder = { Text(S.enterYourName) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(20.dp))
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(c.primary).clickable {
                                    if (nameInput.isNotBlank()) {
                                        userName = nameInput.trim()
                                        prefs.edit().putString("user_name", userName).apply()
                                        showNameEntry = false
                                    }
                                }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                Text(S.letsGo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                            }
                        }
                    }
                }
            } else if (showAchievements) {
                // BackHandler allows system back gesture/button to dismiss
                androidx.activity.compose.BackHandler { showAchievements = false; openMedalId = null }
                Box(Modifier.fillMaxSize()) {
                    AchievementsScreen(routes = savedRoutes, openId = openMedalId,
                        onOpened = { openMedalId = null },
                        onBack = { showAchievements = false; openMedalId = null })
                    HomeTab(TabEdge.LEFT, S.tabMap, S.tabBackToMap, c.primary, c.accent, c.onPrimary,
                        Modifier.align(Alignment.TopStart).padding(top = 24.dp)) {
                        showAchievements = false; openMedalId = null
                    }
                }
            } else if (showExerciseTargets) {
                ExerciseTargetsScreen(routes = savedRoutes, onBack = { showExerciseTargets = false })
            } else if (showRouteEditor && trackState == TrackState.IDLE) {
                val old = savedRoutes.find { it.id == editingId }
                RouteEditorScreen(existing = old, onSave = { route ->
                    if (old == null) RouteStorage.saveRoute(context, route)
                    else RouteStorage.replaceRoute(context, old.id, route)
                    AppLogger.log(context, LogCategory.SAVE,
                        "Manual route ${if (old == null) "added" else "edited"} — id=${route.id} points=${route.points.size}")
                    savedRoutes = RouteStorage.loadRoutes(context)
                    showRouteEditor = false
                    openPage = 1   // show the new card in the history
                }, onClose = { showRouteEditor = false })
            } else if (showSummary && summaryRoute != null) {
                SummaryScreen(route = summaryRoute!!, history = savedRoutes, steps = summarySteps, activityLabel = activityLabel, onShared = {
                    savedRoutes = RouteStorage.loadRoutes(context)
                }, onDone = {
                    showSummary = false
                    // Reset live stats so the map screen returns to a clean, zeroed state
                    // instead of showing the run we just finished.
                    resetStats()
                    summaryRoute = null; summarySteps = 0
                })
            } else {
                LaunchedEffect(openPage) {
                    openPage?.let { pagerState.scrollToPage(it); openPage = null }
                }
                // A buddy-online notification tap: jump to the map page (0) so the
                // focus-on-buddy animation in JogMap is visible.
                LaunchedEffect(buddyFocusNonce) {
                    if (buddyFocusNonce > 0L) pagerState.animateScrollToPage(0)
                }
                VerticalPager(state = pagerState, pageCount = 2, modifier = Modifier.fillMaxSize()) { page ->
                    when (page) {
                        0 -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    // liveBuddyViews reads the controller's 3s livenessTick
                                    // internally, so this read re-evaluates time-based liveness
                                    // and the map repaints when a buddy comes/goes live.
                                    val mapBuddies = buddyController.liveBuddyViews.map { v ->
                                        MapBuddy(v, buddyController.visibleTrailFor(v.user.appId),
                                            buddyController.buddyPhotos[v.user.appId], buddyController.isGpsActive(v))
                                    }
                                    JogMap(
                                        path = path, routeColor = routeColor, hasGpsSignal = path.isNotEmpty(),
                                        liveLocation = trackState == TrackState.TRACKING,
                                        buddies = mapBuddies,
                                        buddyUpdatedLabel = { atMs ->
                                            val mins = ((System.currentTimeMillis() - atMs) / 60000L).toInt()
                                            if (mins <= 0) S.buddyJustNow else S.buddyMinutesAgo(mins)
                                        },
                                        buddyActions = { v ->
                                            val name = v.user.displayName.ifBlank { buddyShortId(v.user.appId) }
                                            val say = { msg: String -> android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show() }
                                            listOf(
                                                BubbleAction("🤝  " + S.runTogetherInvite(activityMode)) {
                                                    val block = InviteRules.blockReason(v.user.appId, buddyController.outgoingRun,
                                                        LiveActivityBus.state.value == LiveActivityState.IDLE)
                                                    if (block == null) buddyController.askToRun(v) else say(inviteBlockText(block, name, S))
                                                },
                                                BubbleAction(S.buddyCheerButton) {
                                                    // fromName is MY name: it is what the buddy is told.
                                                    val decision = buddyController.sendCheer(v.user.appId, userName)
                                                    say(when (decision.reason) {
                                                        CheerRateLimit.Reason.OK -> S.buddyCheerSent(name)
                                                        CheerRateLimit.Reason.COOLDOWN -> S.buddyCheerCooldown
                                                        CheerRateLimit.Reason.DAILY_CAP -> S.buddyCheerDailyCap
                                                    })
                                                }
                                            )
                                        },
                                        focusBuddyNonce = buddyFocusNonce,
                                        focusBuddyId = buddyFocusId,
                                        myName = userName,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (trackState == TrackState.IDLE) {
                                        DrawRouteButton(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                                            editingId = null; showRouteEditor = true
                                        }
                                    }
                                    if (!optionsPaneOpen) EdgeTab(TabEdge.LEFT, TabIcon.MEDAL, S.tabMedals, S.tabOpenMedals,
                                        c.primary, c.accent, c.onPrimary, SIDE_TAB_W, SIDE_TAB_H,
                                        Modifier.align(Alignment.TopStart).padding(top = EDGE_TAB_TOP)) { showAchievements = true }
                                    BatterySaverChip(saveBattery,
                                        modifier = Modifier.align(Alignment.BottomStart)
                                            .padding(start = 10.dp, bottom = 34.dp)) { showSaverDialog = true }
                                    // ── Broadcast-on badge (top-center) while this device shares (Req 6.2) ──
                                    if (buddyController.visibleToSomeone && trackState != TrackState.IDLE) {
                                        Row(modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                                            .clip(RoundedCornerShape(50)).background(Color(0xCC1565C0)).padding(horizontal = 12.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("📡", fontSize = 12.sp)
                                            Text(S.buddyBroadcastOn, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    // ── Ahead / behind on a repeated route, updated each km ──
                                    val routeDelta = RouteStatusBus.deltaSec
                                    if (trackState != TrackState.IDLE && routeDelta != null) {
                                        RouteBanner(liveRouteText(S, routeDelta), ahead = routeDelta <= 0,
                                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 46.dp))
                                    }
                                    // ── Eye "eyes-on-you" indicator (bottom-center); tap → options (Req 11) ──
                                    // Sits above the map's +/− buttons, which sit above the Activity tab (JogMap).
                                    if (buddyController.hasWatchers) {
                                        Row(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp)
                                            .clip(RoundedCornerShape(50)).background(Color(0xCCEF6C00))
                                            .clickable { optionsPaneOpen = true }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .semantics { contentDescription = S.buddyEyesOnYou },
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("👁", fontSize = 14.sp)
                                            Text(S.buddyEyesOnYou, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    if (savedRoutes.isNotEmpty()) {
                                        EdgeTab(TabEdge.BOTTOM, TabIcon.UP, S.tabActivity, S.tabOpenActivity,
                                            c.surfaceVariant, c.accent, c.onBackground, END_TAB_W, END_TAB_H,
                                            Modifier.align(Alignment.BottomCenter)) {
                                            pagerScope.launch { pagerState.animateScrollToPage(1) }
                                        }
                                    }
                                }
                                Card(modifier = Modifier.fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { _, dragAmount ->
                                            if (dragAmount < -20) optionsPaneOpen = true   // swipe left → options
                                            if (dragAmount > 20) showAchievements = true    // swipe right → achievements
                                        }
                                    }, elevation = 8.dp,
                                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), backgroundColor = c.surfaceVariant) {
                                    // Centre lines (px, card coordinates) of the stats and Walk/Start rows,
                                    // where the floating Run-together tab sits (open / folded).
                                    var cardTopY by remember { mutableStateOf(0f) }
                                    var statsMidY by remember { mutableStateOf(0f) }
                                    var controlsMidY by remember { mutableStateOf(0f) }
                                    Box(Modifier.onGloballyPositioned { cardTopY = it.positionInRoot().y }) {
                                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(activityLabel, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.onBackground)
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Row(modifier = Modifier.fillMaxWidth()
                                            .onGloballyPositioned { statsMidY = it.positionInRoot().y + it.size.height / 2f - cardTopY },
                                            horizontalArrangement = Arrangement.SpaceEvenly) {
                                            StatItem(fmtTime(elapsedSeconds), S.statTime); VDivider()
                                            StatItem(String.format("%.2f", Units.current.fromKm(distKm)), Units.current.distHeader(S)); VDivider()
                                            StatItem(if (avgKmh > 0f) String.format("%.1f", Units.current.fromKm(avgKmh)) else "---", Units.current.speedLabel(S))
                                            if (trackState != TrackState.IDLE) {
                                                VDivider()
                                                StatItem(liveClimb?.let { String.format("%.0f", it) } ?: "---", S.statClimbM)
                                            }
                                        }
                                        // Exercise Targets progress rings (idle only — keeps the live-run card focused).
                                        if (trackState == TrackState.IDLE) {
                                            if (TargetRingsPref.shown(context)) {
                                                TargetRings(savedRoutes, refreshKey = showExerciseTargets) { showExerciseTargets = true }
                                            }
                                        }
                                        Spacer(Modifier.height(20.dp))

                                        when (trackState) {
                                            TrackState.PAUSED -> {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                                    BigButton(S.resume, c.success) { resumeTracking() }
                                                    BigButton(S.endRun, c.error) { endRun() }
                                                }
                                            }
                                            else -> {
                                                Row(modifier = Modifier.fillMaxWidth()
                                                    .onGloballyPositioned { controlsMidY = it.positionInRoot().y + it.size.height / 2f - cardTopY },
                                                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        val cycleActivityMode = {
                                                            if (trackState != TrackState.IDLE) {
                                                                // During activity: cycle is 2 → flip to walk (0); walk/run toggle between 0 and 1
                                                                activityMode = when (activityMode) {
                                                                    2 -> 0  // cycling → walking (can't run with a bike)
                                                                    1 -> 0  // running → walking
                                                                    else -> 1  // walking → running
                                                                }
                                                            } else {
                                                                // Pre-start: cycle through all three
                                                                activityMode = (activityMode + 1) % 3
                                                            }
                                                            if (trackState != TrackState.IDLE && !usedActivityModes.contains(activityMode)) {
                                                                usedActivityModes.add(activityMode)
                                                            }
                                                        }
                                                        val isBlendActive = trackState != TrackState.IDLE && usedActivityModes.distinct().size > 1
                                                        val btnColor = when {
                                                            isBlendActive -> c.blend
                                                            activityMode == 2 -> c.accent
                                                            activityMode == 1 -> c.primary
                                                            else -> c.walking
                                                        }
                                                        // Click lives on the circular icon so the tap ripple is clipped to a
                                                        // circle (clickable applied after clip(CircleShape)), not a square that
                                                        // spans the icon + label below it.
                                                        Box(modifier = Modifier.size(48.dp).clip(CircleShape).background(btnColor).clickable(onClick = cycleActivityMode), contentAlignment = Alignment.Center) { Text(activityEmoji, fontSize = if (activityEmoji.length > 2) 16.sp else 22.sp) }
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(if (trackState != TrackState.IDLE) activityBlendLabel else activityLabel, fontSize = 11.sp, color = c.textSecondary, textAlign = TextAlign.Center)
                                                    }
                                                    Box(modifier = Modifier.size(68.dp).shadow(6.dp, CircleShape).clip(CircleShape)
                                                        .background(if (trackState == TrackState.TRACKING) c.primaryDark else c.primary)
                                                        .clickable { if (trackState == TrackState.TRACKING) pauseTracking() else requestAndStart() }, contentAlignment = Alignment.Center) {
                                                        if (trackState == TrackState.TRACKING) {
                                                            Canvas(modifier = Modifier.size(24.dp)) { val bw = size.width * 0.22f; val bh = size.height * 0.7f; val gap = size.width * 0.18f; val top = (size.height - bh) / 2f
                                                                drawRect(Color(0xFFFFFFFF), topLeft = Offset((size.width - gap) / 2f - bw, top), size = androidx.compose.ui.geometry.Size(bw, bh))
                                                                drawRect(Color(0xFFFFFFFF), topLeft = Offset((size.width + gap) / 2f, top), size = androidx.compose.ui.geometry.Size(bw, bh)) }
                                                        } else {
                                                            Canvas(modifier = Modifier.size(24.dp)) { val w = size.width; val h = size.height; val triH = h * 0.6f; val triW = w * 0.52f; val cx = w / 2f; val cy = h / 2f
                                                                drawPath(Path().apply { moveTo(cx + triH * 0.67f, cy); lineTo(cx - triH * 0.33f, cy - triW / 2f); lineTo(cx - triH * 0.33f, cy + triW / 2f); close() }, Color(0xFFFFFFFF)) }
                                                        }
                                                    }
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text("👟", fontSize = 22.sp); Spacer(Modifier.height(4.dp))
                                                        Text("$stepCount", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
                                                        Text(S.steps, fontSize = 11.sp, color = c.textSecondary)
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    // Run-together tab: floats on the left edge over the card instead of
                                    // taking a row (which left a gap between the stats and the controls).
                                    if (trackState == TrackState.IDLE && controlsMidY > 0f) {
                                        RunTogetherTab(buddyController, activityMode,
                                            Modifier.align(Alignment.TopStart).padding(start = 24.dp),
                                            restCenterY = controlsMidY, openCenterY = statsMidY)
                                    }
                                    } // end Box
                                }
                            }
                        }
                        1 -> {
                            Column(modifier = Modifier.fillMaxSize().background(c.background)) {
                                var sortNewestFirst by remember { mutableStateOf(true) }
                                var showRecentRunsPanel by remember { mutableStateOf(false) }
                                // Single global map-share toggle for the whole history screen (moved out
                                // of each run card). Flips share_with_map, read by shareRoute().
                                val histPrefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }
                                var shareWithMap by remember { mutableStateOf(histPrefs.getBoolean("share_with_map", true)) }
                                Row(modifier = Modifier.fillMaxWidth().background(c.primary).padding(horizontal = 20.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(S.pastRuns, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.onPrimary)
                                    // Map-share toggle, between the title and the sort control.
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("🗺", fontSize = 14.sp, color = c.onPrimary.copy(alpha = if (shareWithMap) 1f else 0.5f))
                                        com.example.joggingapp.ui.theme.AppToggle(
                                            checked = shareWithMap,
                                            onToggle = {
                                                shareWithMap = !shareWithMap
                                                histPrefs.edit().putBoolean("share_with_map", shareWithMap).apply()
                                            },
                                            onLabel = S.toggleMapShareOn,
                                            offLabel = S.toggleMapShareOff,
                                            onExplanation = S.mapShareExplain,
                                            contentDescriptionText = S.includeMapWhenSharing,
                                        )
                                    }
                                    // Recent-runs summary toggle (📊), between the map toggle and the sort control.
                                    Text("📊", fontSize = 18.sp,
                                        color = c.onPrimary.copy(alpha = if (showRecentRunsPanel) 1f else 0.7f),
                                        modifier = Modifier
                                            .semantics { contentDescription = S.recentRunsChartDesc }
                                            .clickable { showRecentRunsPanel = !showRecentRunsPanel })
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(if (sortNewestFirst) S.newest else S.oldest, fontSize = 11.sp, color = c.onPrimary.copy(alpha = 0.8f))
                                        Text(if (sortNewestFirst) "↓" else "↑", fontSize = 16.sp, color = c.onPrimary.copy(alpha = 0.8f),
                                            modifier = Modifier.clickable { sortNewestFirst = !sortNewestFirst })
                                    }
                                }
                                // Memoize the sort so toggling Newest/Oldest only re-sorts when inputs change.
                                val sortedRoutes = remember(savedRoutes, sortNewestFirst) {
                                    if (sortNewestFirst) savedRoutes.sortedByDescending { it.timestamp } else savedRoutes.sortedBy { it.timestamp }
                                }
                                // Content area: the panel overlays the list (does not push it down).
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    val mapTab: @Composable () -> Unit = {
                                        HomeTab(TabEdge.TOP, S.tabMap, S.tabBackToMap, c.primary, c.accent, c.onPrimary,
                                            Modifier.align(Alignment.TopCenter)) {
                                            pagerScope.launch { pagerState.animateScrollToPage(0) }
                                        }
                                    }
                                    if (savedRoutes.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(S.noRunsYet, fontSize = 15.sp, color = c.textSecondary, textAlign = TextAlign.Center) }
                                    } else {
                                        // LazyColumn so only the visible HistoryRunCards compose — each card
                                        // builds a full osmdroid MapView, so eagerly composing all 40+ (the old
                                        // Column+verticalScroll+forEach) stalled the page for ~1s+ on first show.
                                        // Stable keys (route.id) keep card state across sort toggles / list edits.
                                        val historyListState = rememberLazyListState()
                                        LaunchedEffect(historyFocusId, sortedRoutes) {
                                            val id = historyFocusId ?: return@LaunchedEffect
                                            val index = sortedRoutes.indexOfFirst { it.id == id }
                                            if (index >= 0) historyListState.animateScrollToItem(index)
                                            historyFocusId = null
                                        }
                                        LazyColumn(
                                            state = historyListState,
                                            modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = END_TAB_H + 6.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            items(items = sortedRoutes, key = { it.id }) { route ->
                                                HistoryRunCard(route = route, medal = medals[route.id],
                                                    onEdit = if (route.isManual && trackState == TrackState.IDLE) {
                                                        { editingId = route.id; showRouteEditor = true }
                                                    } else null,
                                                    onShared = { savedRoutes = RouteStorage.loadRoutes(context) }, onDelete = { RouteStorage.deleteRoute(context, route.id); savedRoutes = RouteStorage.loadRoutes(context) }, onTitleChanged = { newTitle -> RouteStorage.updateRouteTitle(context, route.id, newTitle); savedRoutes = RouteStorage.loadRoutes(context) })
                                            }
                                            item { Spacer(Modifier.height(16.dp)) }
                                        }
                                    }
                                    if (showRecentRunsPanel) {
                                        RecentRunsPanel(
                                            routes = sortedRoutes,
                                            onClearAll = {
                                                AppLogger.log(context, LogCategory.UI, "All runs cleared — had ${savedRoutes.size} routes")
                                                RouteStorage.clearRoutes(context)
                                                savedRoutes = RouteStorage.loadRoutes(context)
                                                showRecentRunsPanel = false
                                            },
                                            modifier = Modifier.align(Alignment.TopCenter)
                                        )
                                    }
                                    if (!showRecentRunsPanel) mapTab()
                                }
                            }
                        }
                    }
                }
            }

            if (!showSummary && !showAchievements && !showExerciseTargets) {
                // Back closes the options pane, or takes the history page back to the map, instead of leaving the app.
                androidx.activity.compose.BackHandler(enabled = optionsPaneOpen) { optionsPaneOpen = false }
                androidx.activity.compose.BackHandler(enabled = !optionsPaneOpen && pagerState.currentPage == 1 &&
                    !showNameEntry && !(showRouteEditor && trackState == TrackState.IDLE)) {
                    pagerScope.launch { pagerState.animateScrollToPage(0) }
                }
                if (optionsPaneOpen) { Box(modifier = Modifier.fillMaxSize().background(Color(0x66000000)).clickable { optionsPaneOpen = false }) }
                Box(modifier = Modifier.width(paneWidth + SIDE_TAB_W).fillMaxHeight().align(Alignment.CenterEnd).offset(x = paneOffset)) {
                // Closed, it waits on the map's right edge; open, it rides on the pane and takes you back.
                val onMap = !showNameEntry && !(showRouteEditor && trackState == TrackState.IDLE) && pagerState.currentPage == 0
                if (optionsPaneOpen) {
                    HomeTab(TabEdge.RIGHT, S.tabMap, S.tabBackToMap, c.secondary, c.accent, c.onSecondary,
                        Modifier.align(Alignment.TopStart).padding(top = EDGE_TAB_TOP)) { optionsPaneOpen = false }
                } else if (onMap) {
                    EdgeTab(TabEdge.RIGHT, TabIcon.OPTIONS, S.hintOptions, S.tabOpenOptions,
                        c.primary, c.accent, c.onPrimary, SIDE_TAB_W, SIDE_TAB_H,
                        Modifier.align(Alignment.TopStart).padding(top = EDGE_TAB_TOP)) { optionsPaneOpen = true }
                }
                Box(modifier = Modifier.width(paneWidth).fillMaxHeight().align(Alignment.CenterEnd).shadow(16.dp).background(c.secondary)) {
                    OptionsPaneContent(colorIdx = colorIdx, savedRoutes = savedRoutes, onColorSelected = { colorIdx = it }, onClose = { optionsPaneOpen = false },
                        onRoutesChanged = { savedRoutes = RouteStorage.loadRoutes(context) },
                        userName = userName,
                        onUserNameChanged = { newName ->
                            userName = newName
                            prefs.edit().putString("user_name", newName).apply()
                        },
                        currentLanguage = appLanguage,
                        onLanguageChanged = { appLanguage = it; saveLanguage(context, it) },
                        currentTheme = appTheme, onThemeChanged = { appTheme = it; com.example.joggingapp.ui.theme.saveTheme(context, it) },
                        darkMode = darkMode, onDarkModeChanged = { darkChoice = it; com.example.joggingapp.ui.theme.saveDarkMode(context, it) },
                        buddyController = buddyController,
                        buddyInviteMessage = buddyInviteMessage,
                        onBuddyInviteMessageShown = { buddyInviteMessage = null },
                        onOpenExerciseTargets = { optionsPaneOpen = false; showExerciseTargets = true },
                        activityMode = activityMode)
                }
                }
            }

            // ── Welcome bubble — show once per session, auto-dismiss after 3s ──
            // Use a stable remember(Unit) so this is set once at composition and
            // never re-evaluated on subsequent recompositions.
            var showWelcome by remember { mutableStateOf(userName.isNotEmpty()) }

            LaunchedEffect(Unit) {
                if (showWelcome) { delay(3000L); showWelcome = false }
            }

            // ── Auto update-check on launch (throttled ~once/day) ─────────────
            // Fails silently: no UI on network/parse/rate-limit errors, just skips.
            LaunchedEffect(Unit) {
                if (BuildConfig.SELF_UPDATE && UpdateChecker.isAutoCheckDue(context)) {
                    val result = UpdateChecker.checkLatest(context, BuildConfig.VERSION_NAME)
                    if (result.updateAvailable && result.latestVersion != null) {
                        updatePromptVersion = result.latestVersion
                    }
                }
            }
            // Dismissable "Update available" prompt from the auto-check.
            updatePromptVersion?.let { newVersion ->
                UpdatePromptDialog(
                    newVersion = newVersion,
                    onUpdate = { UpdateChecker.openUpdate(context); updatePromptVersion = null },
                    onDismiss = { updatePromptVersion = null }
                )
            }
            if (showWelcome && !showNameEntry && !showAchievements && !showSummary && !showExerciseTargets) {
                Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.primary)
                    .shadow(8.dp, RoundedCornerShape(50))
                    .padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(S.welcomeUser(userName), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                }
            }

            // ── Buddy invite Accept/Ignore dialog ────────────────────────────
            // Shown to the RECIPIENT once an invite is opened AND Buddy Link is on.
            // Accept drives recipient-side pairing (both become buddies); Ignore
            // discards cleanly. Held across the enable flow so it is never dropped.
            val inviteFrom = pendingInviteFrom
            if (inviteFrom != null && buddyController.enabled) {
                BuddyInviteDialog(
                    senderLabel = buddyShortId(inviteFrom),
                    onAccept = {
                        // V1.49: links are never born accepted. Accept the inviter's
                        // pending request if it exists, else send them a request back.
                        val inviterLabel = buddyShortId(inviteFrom)
                        buddyController.acceptInvite(inviteFrom, fromName = userName) { result ->
                            buddyInviteMessage = when (result) {
                                is BuddyResult.Success -> when (result.value) {
                                    InviteOutcome.CONNECTED -> S.buddyInviteAcceptedToast
                                    InviteOutcome.REQUEST_SENT -> S.buddyInviteRequestSent(inviterLabel)
                                }
                                is BuddyResult.Failure -> when (result.reason) {
                                    BuddyResult.Reason.NOT_FOUND -> S.buddyLinkInvalid
                                    else -> S.buddyUnavailableBackend
                                }
                            }
                        }
                        pendingInviteFrom = null
                    },
                    onIgnore = { pendingInviteFrom = null }
                )
            }

            if (showRoutePrompt) {
                RouteConsentDialog(
                    onAgree = { buddyController.enableRouteMode(); showRoutePrompt = false },
                    onDecline = { showRoutePrompt = false }
                )
            }

            // Opened from the home tab, a buddy's row or page, or "Start a multiwalk".
            buddyController.runInviteSelection?.let { selection ->
                LaunchedEffect(Unit) { optionsPaneOpen = false }
                RunTogetherSendDialog(
                    buddies = buddyController.invitableBuddies,
                    photos = buddyController.buddyPhotos,
                    preselected = selection,
                    activityType = activityMode,
                    onSend = { picked, type ->
                        buddyController.inviteToRun(picked, type, userName)
                        buddyController.clearRunInviteTarget()
                    },
                    onCancel = { buddyController.clearRunInviteTarget() }
                )
            }

            buddyController.incomingRun?.let { invite ->
                RunTogetherInviteDialog(
                    invite = invite,
                    otherBuddies = buddyController.buddyNamesIn(invite),
                    strangers = buddyController.strangersIn(invite),
                    onAccept = { buddyController.acceptRunInvite(invite.inviteId) },
                    onDecline = { buddyController.declineRunInvite() }
                )
            }
            DimScreen(active = saveBattery && trackState == TrackState.TRACKING, lastTouchMs = lastTouchMs,
                time = fmtTime(elapsedSeconds), distance = String.format("%.2f %s", Units.current.fromKm(distKm), Units.current.distLabel(S)))
        }
      }
    }
}

/**
 * Recent Runs summary panel — a tabular, row-per-run overview shown as an overlay on the
 * Activity History screen (📊 button). `routes` is the already-sorted list so the header's
 * sort control drives the table too. Defaults to the most recent 10 with a Show all control;
 * content scrolls within the panel. Clear-all lives at the bottom.
 *
 * Layout: compact two-line row per run — line 1 = activity emoji+label header (left);
 * line 2 = date (left) then ⏱ dur  📍 dist  ⚡ speed  🔥 kcal. Chosen over a 6-column grid
 * because the date string alone is too wide to read cleanly alongside 5 more columns at ~390dp.
 */
@Composable
fun RecentRunsPanel(routes: List<SavedRoute>, onClearAll: () -> Unit, modifier: Modifier = Modifier) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    var showAll by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(StatsTab.RECENT) }

    Box(modifier = modifier.fillMaxWidth().padding(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            backgroundColor = c.surface,
            elevation = 8.dp,
            // Fixed neutral grey (same as AppToggle ToggleOffGrey) so the panel's bounding
            // border reads grey on every theme (the `divider` token is theme-tinted — green on Forest).
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF9AA0A6))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Recent / Records / Trends tabs (Records + Trends: StatsPanels.kt).
                Box(Modifier.padding(bottom = 8.dp)) { StatsTabRow(tab) { tab = it } }
                Divider(color = c.divider)
                if (tab != StatsTab.RECENT) {
                    Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                        if (tab == StatsTab.RECORDS) RecordsTab(routes) else TrendsTab(routes)
                    }
                } else if (routes.isEmpty()) {
                    Text(S.noRunsYet.substringBefore("\n"), fontSize = 13.sp, color = c.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    val shown = if (showAll) routes else routes.take(10)
                    Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        shown.forEachIndexed { index, route ->
                            RecentRunsRow(route, zebraOdd = index % 2 == 1)
                        }
                    }
                    if (routes.size > 10) {
                        Text(if (showAll) S.showRecentOnly else S.showAllRuns,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.highlight,
                            modifier = Modifier.padding(top = 10.dp).clickable { showAll = !showAll })
                    }
                }
                // Clear-all belongs to the run list, so only the Recent tab offers it.
                if (tab == StatsTab.RECENT) {
                    Spacer(Modifier.height(12.dp))
                    Divider(color = c.divider)
                    Text(S.clearAllRuns, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.error,
                        modifier = Modifier.padding(top = 12.dp).clickable { onClearAll() })
                }
            }
        }
    }
}

/**
 * A single compact two-line summary row for the Recent Runs panel.
 * [zebraOdd] drives the Excel-style alternating background: even rows are white, odd rows
 * get a light tint of the theme's main colour (never a dark band).
 */
@Composable
private fun RecentRunsRow(route: SavedRoute, zebraOdd: Boolean) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    // Zebra striping: both stripes are the theme's main colour, alternating a stronger
    // tint with a lighter one, composited over the themed surface so it adapts to light
    // AND dark mode (no hardcoded white that reads harsh / glaring in dark mode).
    val rowBg = if (zebraOdd) {
        c.primary.copy(alpha = 0.14f).compositeOver(c.surface)
    } else {
        c.primary.copy(alpha = 0.05f).compositeOver(c.surface)
    }
    // Memoize per-route derived values (points immutable per id).
    val durSec = remember(route.id) { calcDurationSeconds(route.points) }
    val distKm = remember(route.id) { calcDistanceKm(route.points) }
    // Date only (no time) — the row's data line leads with this; see DATE_FMT_DATE.
    // Formatter remembered (not rebuilt per composition); format pattern unchanged.
    val dateFmt = remember { SimpleDateFormat(DATE_FMT_DATE, Locale.getDefault()) }
    val dateStr = remember(route.id) { dateFmt.format(Date(route.timestamp)) }
    val isBlended = (route.activityTypes ?: emptyList()).distinct().size > 1
    val actEmoji = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString("") { emojiForMode(it) }
        route.activityType == 2 -> "🚴"
        route.activityType == 1 -> "🏃"
        route.activityType == 0 && route.avgSpeed * 3.6f > WALK_RUN_THRESHOLD_KMH -> "🏃"
        else -> "🚶"
    }
    val actLabel = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString(" + ") { labelForMode(it, S) }
        route.activityType == 2 -> S.cycle
        route.activityType == 1 -> S.run
        route.activityType == 0 && route.avgSpeed * 3.6f > WALK_RUN_THRESHOLD_KMH -> S.run
        else -> S.walk
    }
    Column(modifier = Modifier.fillMaxWidth().background(rowBg).padding(horizontal = 8.dp, vertical = 8.dp)) {
        // Line 1 — activity-type header (emoji + label, incl. blended types): unchanged.
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (route.isManual) "$actEmoji $actLabel  •  ✍️ ${S.manualBadge}" else "$actEmoji $actLabel",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.onSurface,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
        }
        // Line 2 — data: DATE first, then ⏱ duration, 📍 distance, ⚡ avg speed, 🔥 kcal, ⛰ climb.
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(dateStr, fontSize = 12.sp, color = c.textSecondary)
            Text("⏱ ${if (route.isManual) "≈ " else ""}${fmtTime(durSec)}", fontSize = 12.sp, color = c.onSurface.copy(alpha = 0.85f))
            Text("📍 ${if (route.isManual) "≈ " else ""}${String.format("%.2f %s", Units.current.fromKm(distKm), Units.current.distLabel(S))}", fontSize = 12.sp, color = c.onSurface.copy(alpha = 0.85f))
            // A hand-drawn route has no measured figures.
            if (!route.isManual) {
            Text("⚡ ${String.format("%.1f", Units.current.speedFromMs(route.avgSpeed))} ${Units.current.speedLabel(S)}", fontSize = 12.sp, color = c.onSurface.copy(alpha = 0.85f))
            Text("🔥 ${String.format("%.0f", route.calories)}", fontSize = 12.sp, color = c.onSurface.copy(alpha = 0.85f))
            Text("⛰ ${route.elevGain?.let { String.format("%.0f %s", it, S.unitMetres) } ?: "—"}",
                fontSize = 12.sp, color = c.onSurface.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
fun HistoryRunCard(route: SavedRoute, onDelete: () -> Unit, onTitleChanged: (String) -> Unit = {}, medal: Int? = null, onShared: () -> Unit = {}, onEdit: (() -> Unit)? = null) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    // Title editing state — reset when this card's route changes
    var editingTitle by remember(route.id) { mutableStateOf(false) }
    var titleInput by remember(route.id) { mutableStateOf(route.title ?: "") }
    // Memoize per-route metrics (points are immutable per id) so toggling sort/recompositions
    // don't re-iterate every point of every route.
    val distKm = remember(route.id) { calcDistanceKm(route.points) }
    // Use calcDurationSeconds so NaN sentinel pause-break points are excluded
    val dur = remember(route.id) { calcDurationSeconds(route.points) }
    // Formatters remembered (not rebuilt per composition); patterns unchanged.
    val fullFmt = remember { SimpleDateFormat(DATE_FMT_FULL, Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat(DATE_FMT_DAY, Locale.getDefault()) }
    val dateStr = remember(route.id) { fullFmt.format(Date(route.timestamp)) }
    val isBlended = (route.activityTypes ?: emptyList()).distinct().size > 1
    val actEmoji = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString("") { emojiForMode(it) }
        route.activityType == 2 -> "🚴"
        route.activityType == 1 -> "🏃"
        // Infer for walk-mode / old routes without an explicit type (see WALK_RUN_THRESHOLD_KMH).
        route.activityType == 0 && route.avgSpeed * 3.6f > WALK_RUN_THRESHOLD_KMH -> "🏃"
        else -> "🚶"
    }
    val actLabel = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString(" + ") { labelForMode(it, S) }
        route.activityType == 2 -> S.cycle
        route.activityType == 1 -> S.run
        route.activityType == 0 && route.avgSpeed * 3.6f > WALK_RUN_THRESHOLD_KMH -> S.run
        else -> S.walk
    }

    val activityColor = when {
        isBlended -> c.blend
        route.activityType == 2 -> c.cycling
        route.activityType == 1 -> c.running
        route.activityType == 0 && route.avgSpeed * 3.6f > WALK_RUN_THRESHOLD_KMH -> c.running
        else -> c.walking
    }

    val hasGpsData = route.points.size >= 2 && !(route.points.first().lat == 0.0 && route.points.first().lon == 0.0)

    val manualColor = Color(0xFF6A1B9A)
    val approx = if (route.isManual) "≈ " else ""
    Card(modifier = Modifier.fillMaxWidth().border(5.dp, if (route.isManual) manualColor else activityColor, RoundedCornerShape(16.dp)),
        elevation = 4.dp, shape = RoundedCornerShape(16.dp), backgroundColor = c.surface) {
        Column {
            if (route.isManual) {
                Text("✍️ ${S.manualBanner}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().background(manualColor).padding(horizontal = 12.dp, vertical = 8.dp))
            }
            // ── Editable title bar (above the map) ──────────────────────────────
            if (editingTitle) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material.TextField(
                        value = titleInput,
                        onValueChange = { if (it.length <= RouteStorage.MAX_TITLE_LEN) titleInput = it },
                        singleLine = true,
                        placeholder = { Text(S.titlePlaceholder, fontSize = 14.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                        modifier = Modifier.weight(1f)
                    )
                    // Save (✓) and Cancel (✕)
                    Text("✓", fontSize = 20.sp, color = c.success, modifier = Modifier
                        .clickable { onTitleChanged(titleInput.trim()); editingTitle = false }
                        .padding(4.dp))
                    Text("✕", fontSize = 18.sp, color = c.textSecondary, modifier = Modifier
                        .clickable { titleInput = route.title ?: ""; editingTitle = false }
                        .padding(4.dp))
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    // If the user hasn't named the run, leave the bar blank (no placeholder text).
                    Text(
                        text = route.title?.takeIf { it.isNotBlank() } ?: "",
                        fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = c.onBackground,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Pencil edit icon, top-right
                    Text("✏️", fontSize = 16.sp, modifier = Modifier
                        .clickable { titleInput = route.title ?: ""; editingTitle = true }
                        .padding(4.dp))
                }
            }
            // Static map snapshot (only if GPS data available). The line thumbnail shows
            // INSTANTLY as the placeholder; a real osmdroid map bitmap is generated/cached
            // off the main thread and swapped in when ready. No live MapView, no map/tile/
            // decode work on the main thread during scroll (see RouteSnapshotCache).
            // Tapping it opens the one live, free-moving map, full screen.
            var fullMap by androidx.compose.runtime.saveable.rememberSaveable(route.id) { mutableStateOf(false) }
            // The spot picked on the height graph below, marked on this map.
            var scrubAt by remember(route.id) { mutableStateOf<ProfilePoint?>(null) }
            // Pinch to zoom the card's map; a tap still opens it full screen.
            val zoomState = remember(route.id) { ZoomState() }
            if (fullMap) FullScreenRouteMap(route) { fullMap = false }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(180.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .then(if (hasGpsData) Modifier.pinchZoom(zoomState) else Modifier)
                .clickable(enabled = hasGpsData) { fullMap = true }) {
                if (hasGpsData) {
                    // Instant placeholder — pure Canvas line, no I/O.
                    RouteThumbnail(points = route.points, modifier = Modifier.fillMaxSize().zoomed(zoomState), partners = partnerRoutesOf(route))
                    // Target bitmap size = this box in pixels (sized to the card: no OOM).
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.roundToPx() }
                    val heightPx = with(density) { maxHeight.roundToPx() }
                    // On-theme route-line colour for the snapshot (matches the placeholder
                    // RouteThumbnail line and the detail-view map polyline). Part of the
                    // cache key, so switching theme regenerates the snapshot on-theme.
                    val routeLineArgb = c.running.toArgb()
                    val key = RouteSnapshotCache.keyFor(route.id, widthPx, heightPx, routeLineArgb)
                    // Start from a synchronous memory hit (zero main-thread decode); if
                    // absent, generate/decode OFF the main thread and swap in when ready.
                    val mapBitmap by produceState<android.graphics.Bitmap?>(
                        initialValue = RouteSnapshotCache.peek(key),
                        keys = arrayOf(route.id, widthPx, heightPx, routeLineArgb)
                    ) {
                        if (value == null && widthPx > 0 && heightPx > 0) {
                            value = RouteSnapshotCache.getOrGenerate(context, route, widthPx, heightPx, routeLineArgb)
                        }
                    }
                    // The generated bitmap already contains the polyline/markers, so we
                    // draw it ON TOP of the line placeholder — no redundant second line.
                    mapBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().zoomed(zoomState)
                        )
                    }
                    // The spot picked on the height graph, as a dot on the picture. Drawn
                    // outside the zoom so the line and dot keep their size when zoomed in.
                    val frame = mapBitmap?.let { RouteSnapshotCache.frame(key) }
                    val spot = scrubAt?.takeIf { !it.lat.isNaN() && !it.lon.isNaN() }
                    if (frame != null && spot != null) {
                        val dotColor = c.highlight
                        val profile = remember(route.points) { elevationProfile(route.points) }
                        Canvas(Modifier.fillMaxSize()) {
                            // The route covered so far, so an overlapping route shows which pass.
                            val done = androidx.compose.ui.graphics.Path()
                            var started = false
                            var last: ProfilePoint? = null
                            for (p in profile) {
                                if (p.km > spot.km) break
                                val (x, y) = frame.toPx(p.lat, p.lon).let { (a, b) -> zoomState.toScreen(a, b, size.width, size.height) }
                                // Distance stands still across a pause break: don't join it.
                                val gap = last != null && p.km == last.km && (p.lat != last.lat || p.lon != last.lon)
                                if (!started || gap) done.moveTo(x, y) else done.lineTo(x, y)
                                started = true; last = p
                            }
                            val (px, py) = frame.toPx(spot.lat, spot.lon).let { (a, b) -> zoomState.toScreen(a, b, size.width, size.height) }
                            if (started) done.lineTo(px, py)
                            val cap = androidx.compose.ui.graphics.StrokeCap.Round
                            val join = androidx.compose.ui.graphics.StrokeJoin.Round
                            drawPath(done, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx(), cap = cap, join = join))
                            drawPath(done, dotColor, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = cap, join = join))
                            drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(px, py))
                            drawCircle(dotColor, radius = 6.dp.toPx(), center = Offset(px, py))
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(c.surface),
                        contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📡", fontSize = 32.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(S.noGpsData, fontSize = 13.sp, color = c.textSecondary)
                            Text(S.timerBasedActivity, fontSize = 11.sp, color = c.textSecondary.copy(alpha = 0.7f))
                        }
                    }
                }
                CornerMedal(medal, Modifier.align(Alignment.TopEnd))
                if (hasGpsData) Text("⛶", fontSize = 18.sp, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 2.dp))
                // Semi-opaque daily total overlay (only when map is showing)
                if (hasGpsData) {
                Box(modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Column {
                        Text("$actEmoji $actLabel", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("$approx${String.format("%.2f", Units.current.fromKm(distKm))} ${Units.current.distLabel(S)} • $approx${fmtTime(dur)}", fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f))
                    }
                }
                }
            }
            Column(modifier = Modifier.padding(16.dp)) {
                BuddyRouteLegend(route, Modifier.padding(bottom = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(actEmoji, fontSize = 18.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(dateStr, fontSize = 12.sp, color = c.textSecondary)
                    }
                    // "Today" badge if the run was today (reuse remembered dayFmt).
                    val isToday = dayFmt.format(Date(route.timestamp)) == dayFmt.format(Date())
                    if (isToday) {
                        Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(c.primary).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text(S.today, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.onPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // Tapping the stats opens the height graph, when the activity has one.
                val hasGraph = remember(route.id, route.points) {
                    !route.isManual && route.elevGain != null && elevationProfile(route.points).isNotEmpty()
                }
                var showGraph by remember(route.id) { mutableStateOf(false) }
                Row(modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = hasGraph) { showGraph = !showGraph; scrubAt = null },
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    MiniStat("⏱", approx + fmtDuration(dur), S.duration)
                    MiniStat("📍", if (hasGpsData) approx + String.format("%.2f", Units.current.fromKm(distKm)) else S.na, Units.current.distLabel(S))
                    if (!route.isManual) {
                    MiniStat("⚡", if (hasGpsData) String.format("%.1f", Units.current.speedFromMs(route.avgSpeed)) else S.na, Units.current.speedLabel(S))
                    MiniStat("🔥", String.format("%.0f", route.calories), S.kcal)
                    MiniStat("⛰", route.elevGain?.let { String.format("%.0f", it) } ?: "—", S.statClimbM)
                    }
                }
                if (route.steps > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(S.stepsCount(route.steps), fontSize = 11.sp, color = c.textSecondary)
                }
                if (route.elevGain != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(String.format("↘ %s %.0f %s", S.descent, route.elevLoss ?: 0f, S.unitMetres) +
                            if (hasGraph) "   ⛰ ${if (showGraph) "▴" else "▾"}" else "",
                        fontSize = 11.sp, color = c.textSecondary,
                        modifier = Modifier.clickable(enabled = hasGraph) { showGraph = !showGraph; scrubAt = null })
                }
                if (showGraph) {
                    Spacer(Modifier.height(10.dp))
                    ElevationGraph(route.points, flat = true) { scrubAt = it }
                }
                Spacer(Modifier.height(12.dp)); Divider(color = c.divider); Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("📤  ${S.share}", fontSize = 13.sp, color = c.highlight,
                        modifier = Modifier.clickable { shareRoute(context, route, c.running.toArgb()); onShared() }.padding(4.dp))
                    if (onEdit != null) {
                        Text("🛠  ${S.manualEditRoute}", fontSize = 13.sp, color = c.highlight,
                            modifier = Modifier.clickable { onEdit() }.padding(4.dp))
                    }
                    Text("🗑  ${S.remove}", fontSize = 13.sp, color = c.error,
                        modifier = Modifier.clickable { onDelete() }.padding(4.dp))
                }
            }
        }
    }
}

/** A saved route on a map that pans and zooms. Back or ✕ closes it. */
@Composable
fun FullScreenRouteMap(route: SavedRoute, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val context = LocalContext.current
    // The same earlier best, and the same show/hide choice, as on the summary screen.
    val result by produceState<RouteResult?>(null, route.id) {
        value = withContext(Dispatchers.Default) { routeResult(route, RouteStorage.loadRoutes(context)) }
    }
    val prefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }
    var showOld by remember { mutableStateOf(prefs.getBoolean("show_old_route", true)) }
    Dialog(onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        // Measured: this window can reach under the phone's buttons (and past the screen's edge).
        Column(Modifier.fillMaxSize().background(c.surface).clearOfNavBar()) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                RouteMap(points = route.points, interactive = true, modifier = Modifier.fillMaxSize(), heightToggle = true, heightPanel = true,
                    partners = partnerRoutesOf(route), oldPoints = result?.best?.points?.takeIf { showOld })
                Text("✕", fontSize = 22.sp, color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                        .clickable(onClick = onClose).padding(horizontal = 16.dp, vertical = 8.dp))
                // On the map itself, clear of ✕, so it can't end up off the bottom of the screen.
                result?.let {
                    Box(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp, end = 76.dp)
                        .clip(RoundedCornerShape(12.dp)).background(c.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)) {
                        OldRouteLegend(it.best, showOld) {
                            showOld = !showOld
                            prefs.edit().putBoolean("show_old_route", showOld).apply()
                        }
                    }
                }
            }
            BuddyRouteLegend(route, Modifier.padding(16.dp))
        }
    }
}

@Composable
fun MiniStat(emoji: String, value: String, label: String) {
    val c = JogginTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 16.sp)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
        Text(label, fontSize = 10.sp, color = c.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun SummaryScreen(route: SavedRoute, history: List<SavedRoute>, steps: Int, activityLabel: String, onShared: () -> Unit, onDone: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    val distKm = calcDistanceKm(route.points)
    // Use calcDurationSeconds so NaN sentinel pause-break points are excluded
    val dur = calcDurationSeconds(route.points)
    val dateStr = SimpleDateFormat(DATE_FMT_FULL, Locale.getDefault()).format(Date(route.timestamp))

    // Activity type derived from the saved route (truth), handling blended runs. This is
    // more accurate than the passed-in activityLabel, which reflects the current UI mode.
    val routeModes = (route.activityTypes ?: listOf(route.activityType)).distinct()
    val routeActivityLabel = routeModes.joinToString(" + ") { labelForMode(it, S) }
    val routeActivityEmoji = routeModes.joinToString("") { emojiForMode(it) }
    // Compared with earlier activities on the same route; spoken once if voice coaching is on.
    val result by produceState<RouteResult?>(null, route.id) {
        value = withContext(Dispatchers.Default) { routeResult(route, history) }
    }
    val language = LocalLanguage.current
    var coach by remember { mutableStateOf<VoiceCoach?>(null) }
    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        val voiceOn = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).getBoolean(PREF_VOICE_COACH, false)
        if (voiceOn && coach == null) coach = VoiceCoach(context, language).also { c ->
            c.speakWhenReady { spokenRouteText(it, r.deltaSec, finished = true) }
        }
    }
    DisposableEffect(Unit) { onDispose { coach?.shutdown() } }
    // Whether the earlier best is drawn on the map; remembered for next time.
    val prefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }
    var showOld by remember { mutableStateOf(prefs.getBoolean("show_old_route", true)) }
    Box(modifier = Modifier.fillMaxSize().background(c.surface)) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(S.complete(activityLabel), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
            Text(dateStr, fontSize = 13.sp, color = c.textSecondary)
            result?.let {
                RouteBanner(finalRouteText(S, it.deltaSec), ahead = it.deltaSec <= 0, modifier = Modifier.fillMaxWidth())
            }
            Card(modifier = Modifier.fillMaxWidth().height(220.dp), elevation = 4.dp, shape = RoundedCornerShape(12.dp)) {
                Box {
                    RouteMap(points = route.points, interactive = false, modifier = Modifier.fillMaxSize(), heightToggle = true,
                        partners = partnerRoutesOf(route),
                        oldPoints = result?.best?.points?.takeIf { showOld })
                    CornerMedal(result?.rank, Modifier.align(Alignment.TopEnd))
                }
            }
            result?.let {
                OldRouteLegend(it.best, showOld) {
                    showOld = !showOld
                    prefs.edit().putBoolean("show_old_route", showOld).apply()
                }
            }
            BuddyRouteLegend(route)
            Card(modifier = Modifier.fillMaxWidth(), elevation = 2.dp, shape = RoundedCornerShape(12.dp), backgroundColor = c.surface) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SumRow("$routeActivityEmoji  ${S.activity}", routeActivityLabel); Divider(color = c.divider)
                    SumRow("⏱  ${S.time}", fmtTime(dur)); Divider(color = c.divider)
                    SumRow("📍  ${S.distance}", String.format("%.2f %s", Units.current.fromKm(distKm), Units.current.distLabel(S))); Divider(color = c.divider)
                    SumRow("⚡  ${S.avgSpeed}", String.format("%.1f %s", Units.current.speedFromMs(route.avgSpeed), Units.current.speedLabel(S))); Divider(color = c.divider)
                    SumRow("🔼  ${S.maxSpeed}", String.format("%.1f %s", Units.current.speedFromMs(route.maxSpeed), Units.current.speedLabel(S))); Divider(color = c.divider)
                    SumRow("🔽  ${S.minSpeed}", String.format("%.1f %s", Units.current.speedFromMs(route.minSpeed), Units.current.speedLabel(S))); Divider(color = c.divider)
                    // Always listed, with a dash when no height was recorded.
                    SumRow("↗  ${S.climb}", route.elevGain?.let { String.format("%.0f %s", it, S.unitMetres) } ?: "—"); Divider(color = c.divider)
                    SumRow("↘  ${S.descent}", route.elevLoss?.let { String.format("%.0f %s", it, S.unitMetres) } ?: "—"); Divider(color = c.divider)
                    val boostKm = hillBoostKm(route.elevGain)
                    if (boostKm > 0f) {
                        SumRow("⛰  ${S.hillBoost}", String.format("+%.2f %s", Units.current.fromKm(boostKm), Units.current.distLabel(S))); Divider(color = c.divider)
                    }
                    SumRow("👟  ${S.steps.replaceFirstChar { it.uppercase() }}", "$steps"); Divider(color = c.divider)
                    SumRow("🔥  ${S.calories}", String.format("%.0f ${S.kcal}", route.calories))
                }
            }
            ElevationGraph(route.points)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Share button
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(c.primaryDark).clickable { shareRoute(context, route, c.running.toArgb()); onShared() }
                    .padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    Text("📤 ${S.share}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                }
                // Done button
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(c.primary).clickable { onDone() }
                    .padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    Text(S.done, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                }
            }
        }
    }
}

/** "••• Ana's route" under a map with run-together dotted lines: one per partner, in their colour. */
@Composable
fun BuddyRouteLegend(route: SavedRoute, modifier: Modifier = Modifier) {
    val partners = partnerRoutesOf(route)
    if (partners.isEmpty()) return
    val S = LocalStrings.current
    Column(modifier) {
        partners.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("•••", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(BuddyRouteOverlay.partnerColour(i)))
                Text(S.buddyRouteLegend(p.name.ifBlank { S.buddyBuddies }),
                    fontSize = 12.sp, color = JogginTheme.colors.textSecondary)
            }
        }
    }
}

@Composable
fun SumRow(label: String, value: String) {
    val c = JogginTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = c.textSecondary)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.onBackground)
    }
}

// Shared OpenStreetMap tile source — one definition used by every map in the app.
// Shared tile source — provider chosen in MapTiles.kt (Carto by default, OSM fallback).
private fun jogginTileSource() = MapTiles.tileSource()

// One-time osmdroid configuration (user agent + tile cache location).
private fun configureOsmdroid(context: Context) {
    org.osmdroid.config.Configuration.getInstance().apply {
        userAgentValue = MapTiles.USER_AGENT
        osmdroidTileCache = java.io.File(context.cacheDir, "osmdroid")
    }
}

/**
 * Lightweight route preview for the Activity History list cards.
 *
 * Pure Compose [Canvas] drawing — O(points) once per draw, with no osmdroid MapView,
 * tiles, GL, or network. This exists specifically to avoid the ANR caused by spinning
 * up a live interactive MapView per list item while scrolling the history LazyColumn.
 *
 * NaN pause-sentinel points are filtered out (mirrors calcDurationSeconds), the route's
 * bounding box is mapped into the canvas with a uniform aspect-preserving scale and
 * centred with padding, then stroked in the active theme's activity hue (c.running) over a
 * themed surfaceVariant background. With fewer than two real points it draws background only
 * (the card's upstream hasGpsData gate already shows the "no GPS data" placeholder).
 */
@Composable
fun RouteThumbnail(points: List<Point>, modifier: Modifier = Modifier, partners: List<PartnerRoute> = emptyList()) {
    val c = JogginTheme.colors
    val real = points.filter { !it.lat.isNaN() }
    val others = partners.map { p -> p.points.filter { !it.lat.isNaN() } }
    val buddy = others.flatten()
    Canvas(modifier = modifier.background(c.surfaceVariant)) {
        if (real.size >= 2) {
            val framed = real + buddy
            val minLat = framed.minOf { it.lat }; val maxLat = framed.maxOf { it.lat }
            val minLon = framed.minOf { it.lon }; val maxLon = framed.maxOf { it.lon }
            val lonSpan = (maxLon - minLon).coerceAtLeast(1e-9)
            val latSpan = (maxLat - minLat).coerceAtLeast(1e-9)

            val pad = size.minDimension * 0.12f
            val w = size.width - 2 * pad
            val h = size.height - 2 * pad
            val scale = minOf(w / lonSpan, h / latSpan).toFloat()
            val drawW = (lonSpan * scale).toFloat()
            val drawH = (latSpan * scale).toFloat()
            val offX = pad + (w - drawW) / 2f
            val offY = pad + (h - drawH) / 2f

            fun mapX(lon: Double) = offX + ((lon - minLon) * scale).toFloat()
            fun mapY(lat: Double) = offY + ((maxLat - lat) * scale).toFloat()

            val strokePx = 4.dp.toPx()
            others.forEachIndexed { n, line ->
                if (line.size < 2) return@forEachIndexed
                val buddyPath = Path().apply {
                    moveTo(mapX(line.first().lon), mapY(line.first().lat))
                    for (i in 1 until line.size) lineTo(mapX(line[i].lon), mapY(line[i].lat))
                }
                drawPath(buddyPath, Color(BuddyRouteOverlay.partnerColour(n)), style = Stroke(
                    width = strokePx * 0.8f, cap = StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(0.1f, strokePx * 2.2f))))
            }
            val path = Path().apply {
                routeSegments(points).forEach { segment ->
                    moveTo(mapX(segment.first().lon), mapY(segment.first().lat))
                    segment.drop(1).forEach { lineTo(mapX(it.lon), mapY(it.lat)) }
                }
            }
            drawPath(
                path = path,
                color = c.running,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            val dotRadius = strokePx * 1.2f
            drawCircle(c.accent, dotRadius, Offset(mapX(real.first().lon), mapY(real.first().lat)))
            drawCircle(c.primary, dotRadius, Offset(mapX(real.last().lon), mapY(real.last().lat)))
        }
    }
}

/**
 * Single map composable used for both the post-run summary (interactive = false)
 * and the history cards (interactive = true). Draws the route polyline plus
 * start/finish markers and frames the whole route.
 */
@Composable
fun RouteMap(points: List<Point>, interactive: Boolean, modifier: Modifier = Modifier, partners: List<PartnerRoute> = emptyList(),
             oldPoints: List<Point>? = null, heightToggle: Boolean = false, heightPanel: Boolean = false) {
    val context = LocalContext.current
    // Height colours (V1.78): off by default; the chip only shows when the route has heights.
    val heights = remember(points, heightToggle) { if (heightToggle) heightColouring(points) else null }
    var byHeight by remember(points) { mutableStateOf(false) }
    // Route line tracks the active theme's activity hue; keyed so it rebuilds on theme change.
    val routeLineArgb = JogginTheme.colors.running.toArgb()
    val mapView = remember(points, interactive, routeLineArgb, partners) {
        configureOsmdroid(context)
        org.osmdroid.views.MapView(context).apply {
            setTileSource(jogginTileSource())
            setMultiTouchControls(interactive)
            isClickable = interactive
            isFocusable = interactive
            if (interactive) {
                // Stop the parent scroll from stealing pan/zoom gestures
                setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
            }
            if (points.size >= 2) {
                // Frame every route, so a buddy who went further isn't cut off.
                val others = partners.map { p -> p.points.filter { !it.lat.isNaN() } }
                val framed = points + others.flatten()
                val minLat = framed.minOf { it.lat }; val maxLat = framed.maxOf { it.lat }
                val minLon = framed.minOf { it.lon }; val maxLon = framed.maxOf { it.lon }
                others.forEachIndexed { i, line ->
                    if (line.size >= 2) overlays.add(BuddyRouteOverlay(line.map { org.osmdroid.util.GeoPoint(it.lat, it.lon) },
                        colour = BuddyRouteOverlay.partnerColour(i), side = BuddyRouteOverlay.partnerSide(i)))
                }
                val lines = routeSegments(points).map { segment ->
                    org.osmdroid.views.overlay.Polyline(this).apply {
                        id = ROUTE_LINE_ID
                        outlinePaint.color = routeLineArgb
                        outlinePaint.strokeWidth = 10f
                        outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                        outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                        setPoints(segment.map { org.osmdroid.util.GeoPoint(it.lat, it.lon) })
                    }
                }
                val bearing = bearingDeg(points[0], points[1])
                val bubbleMap = this
                val startM = org.osmdroid.views.overlay.Marker(this).apply {
                    position = org.osmdroid.util.GeoPoint(points.first().lat, points.first().lon)
                    setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER)
                    icon = makeStartArrowDrawable(context, bearing); title = "Start"; infoWindow = MarkerBubble(bubbleMap)
                }
                val endM = org.osmdroid.views.overlay.Marker(this).apply {
                    position = org.osmdroid.util.GeoPoint(points.last().lat, points.last().lon)
                    setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER)
                    icon = makeFinishFlagDrawable(context); title = "Finish"; infoWindow = MarkerBubble(bubbleMap)
                }
                overlays.addAll(lines + startM + endM)
                post { zoomToBoundingBox(org.osmdroid.util.BoundingBox(
                    maxLat + 0.001, maxLon + 0.001, minLat - 0.001, minLon - 0.001), false, 48) }
            } else if (points.isNotEmpty()) {
                controller.setZoom(16.0)
                controller.setCenter(org.osmdroid.util.GeoPoint(points[0].lat, points[0].lon))
            }
        }
    }
    DisposableEffect(Unit) { mapView.onResume(); onDispose { mapView.onPause() } }
    // Added to and removed from the existing map, so showing or hiding it keeps the framing.
    DisposableEffect(mapView, oldPoints) {
        val old = oldPoints.orEmpty().filter { !it.lat.isNaN() }
        val overlay = if (old.size < 2) null else BuddyRouteOverlay(
            old.map { org.osmdroid.util.GeoPoint(it.lat, it.lon) },
            colour = BuddyRouteOverlay.OLD_ROUTE_ARGB, side = -1)
        overlay?.let { mapView.overlays.add(0, it) }
        mapView.invalidate()
        onDispose { overlay?.let { mapView.overlays.remove(it) }; mapView.invalidate() }
    }
    // Height colours replace my plain line while on, and put it back when off.
    DisposableEffect(mapView, byHeight, heights) {
        val on = byHeight && heights != null
        val plain = mapView.overlays.filterIsInstance<org.osmdroid.views.overlay.Polyline>().filter { it.id == ROUTE_LINE_ID }
        plain.forEach { it.isEnabled = !on }
        val coloured = if (!on) emptyList() else heights!!.pieces.map { piece ->
            org.osmdroid.views.overlay.Polyline(mapView).apply {
                outlinePaint.color = heightArgb(piece.level)
                outlinePaint.strokeWidth = 10f
                outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                setPoints(piece.points.map { (lat, lon) -> org.osmdroid.util.GeoPoint(lat, lon) })
            }
        }
        // Under the start arrow and finish flag, above everything else.
        val at = mapView.overlays.indexOfFirst { it is org.osmdroid.views.overlay.Marker }.let { if (it < 0) mapView.overlays.size else it }
        mapView.overlays.addAll(at, coloured)
        mapView.invalidate()
        onDispose { mapView.overlays.removeAll(coloured); plain.forEach { it.isEnabled = true }; mapView.invalidate() }
    }
    FollowDarkMode(mapView)
    Box(modifier) {
        androidx.compose.ui.viewinterop.AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (heights != null) {
            // Bottom right, level with the Height switch.
            if (byHeight && heightPanel) HeightPanel(points, heights, Modifier.align(Alignment.BottomEnd).padding(8.dp))
            HeightChip(on = byHeight, heights = heights, onToggle = { byHeight = !byHeight },
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
    }
}

private const val ROUTE_LINE_ID = "joggin-route"

/** Green (lowest) through yellow to red (highest), for [HEIGHT_LEVELS] steps. */
fun heightArgb(level: Int): Int {
    val t = level.toFloat() / (HEIGHT_LEVELS - 1).coerceAtLeast(1)
    val low = Color(0xFF2E7D32); val mid = Color(0xFFFBC02D); val high = Color(0xFFC62828)
    val c = if (t < 0.5f) androidx.compose.ui.graphics.lerp(low, mid, t * 2f)
            else androidx.compose.ui.graphics.lerp(mid, high, (t - 0.5f) * 2f)
    return c.toArgb()
}

/** The "⛰ Height" switch on a map, with the low-to-high key when it's on. */
@Composable
private fun HeightChip(on: Boolean, heights: HeightColouring, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val S = LocalStrings.current
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f))
        .clickable(onClick = onToggle).semantics { contentDescription = S.heightColours }
        .padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⛰", fontSize = 13.sp)
            Text(S.heightColours, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Box(Modifier.size(width = 26.dp, height = 14.dp).clip(RoundedCornerShape(7.dp))
                .background(if (on) Color(0xFF66BB6A) else Color.White.copy(alpha = 0.35f))) {
                Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).padding(2.dp)
                    .size(10.dp).clip(RoundedCornerShape(50)).background(Color.White))
            }
        }
        if (on) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${relativeToStart(heights.lowM, heights.startM)} ${S.unitMetres}", fontSize = 10.sp, color = Color.White)
                Box(Modifier.size(width = 60.dp, height = 6.dp).clip(RoundedCornerShape(3.dp)).background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient((0 until HEIGHT_LEVELS).map { Color(heightArgb(it)) })))
                Text("${relativeToStart(heights.highM, heights.startM)} ${S.unitMetres}", fontSize = 10.sp, color = Color.White)
            }
            Text(S.heightFromStart, fontSize = 10.sp, color = Color.White)
        }
    }
}

/**
 * A collapsible options section: a tappable header (title + chevron) that shows/hides
 * its [content]. Collapsed by default. The header can carry an optional [leadingEmoji].
 * Includes the standard section divider above the header so callers don't repeat it.
 */
@Composable
fun CollapsibleSection(
    title: String,
    leadingEmoji: String? = null,
    initiallyExpanded: Boolean = false,
    /** A sub-section inside another one: indented, smaller, no divider line. */
    sub: Boolean = false,
    content: @Composable () -> Unit
) {
    val c = JogginTheme.colors
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    if (sub) Spacer(Modifier.height(10.dp))
    else { Spacer(Modifier.height(20.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp)) }
    val indent = if (sub) 24.dp else 0.dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = indent)
            .clip(RoundedCornerShape(8.dp))
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leadingEmoji != null) Text(leadingEmoji, fontSize = 16.sp)
            Text(title, fontSize = if (sub) 13.sp else 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
        }
        // Chevron indicates state (▸ collapsed, ▾ expanded)
        Text(if (expanded) "▾" else "▸", fontSize = 24.sp, color = c.onSecondary.copy(alpha = 0.85f))
    }
    if (expanded) {
        Spacer(Modifier.height(12.dp))
        if (sub) Column(Modifier.padding(start = indent)) { content() } else content()
    }
}

/**
 * The Profile / Bio content (avatar + rotate + name edit). Extracted so it can be
 * placed at the TOP of the options pane inside a CollapsibleSection. Holds its own
 * photo/name-edit state; only the user name + change callback come from outside.
 */
@Composable
fun ProfileSection(userName: String, onUserNameChanged: (String) -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }

    // Profile picture path stored in prefs; loaded as a Bitmap
    var profilePicPath by remember { mutableStateOf(prefs.getString("profile_pic_path", null)) }

    // Image picker launcher — copies selected image into app-private storage
    val pickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@rememberLauncherForActivityResult
            val dest = java.io.File(context.filesDir, "profile_pic.jpg")
            dest.outputStream().use { out -> input.copyTo(out) }
            input.close()
            profilePicPath = dest.absolutePath
            prefs.edit().putString("profile_pic_path", dest.absolutePath).apply()
            ProfilePhoto.version++
            BuddyLinkController.get(context).syncPhoto()
            AppLogger.log(context, LogCategory.PROFILE, "Profile picture updated")
        } catch (e: Exception) {
            AppLogger.log(context, LogCategory.ERROR, "Failed to save profile picture: ${e.message}")
        }
    }

    var editingName by remember { mutableStateOf(false) }
    var nameInput  by remember { mutableStateOf(userName) }
    // Bumped whenever the profile picture file changes on disk (e.g. after a rotate)
    // so the displayed bitmap is re-decoded even though the file path is unchanged.
    var picVersion by remember { mutableStateOf(0) }

    // Rotates the saved profile picture 90° clockwise, in place, and rewrites the
    // JPEG so the new orientation is used everywhere (avatar + share image).
    fun rotateProfilePicture() {
        val path = profilePicPath ?: return
        try {
            val src = BitmapFactory.decodeFile(path) ?: return
            val matrix = android.graphics.Matrix().apply { postRotate(90f) }
            val rotated = android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            java.io.File(path).outputStream().use { out ->
                rotated.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (rotated != src) src.recycle()
            picVersion++
            ProfilePhoto.version++
            BuddyLinkController.get(context).syncPhoto()
            AppLogger.log(context, LogCategory.PROFILE, "Profile picture rotated 90°")
        } catch (e: Exception) {
            AppLogger.log(context, LogCategory.ERROR, "Failed to rotate profile picture: ${e.message}")
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // ── Avatar circle ─────────────────────────────────────────────────
        Box(
            modifier = Modifier.size(88.dp).clip(CircleShape)
                .background(c.primaryDark.copy(alpha = 0.15f))
                .border(3.dp, c.primaryDark, CircleShape)
                .clickable { pickerLauncher.launch("image/*") },
            contentAlignment = Alignment.Center
        ) {
            val bmp = remember(profilePicPath, picVersion) {
                profilePicPath?.let { path -> try { BitmapFactory.decodeFile(path) } catch (_: Exception) { null } }
            }
            if (bmp != null) {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = S.profilePicture,
                    modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            } else {
                val initials = userName.trim().split(" ")
                    .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }.take(2).joinToString("")
                if (initials.isNotEmpty()) Text(initials, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.primaryDark)
                else Text("📷", fontSize = 28.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(S.tapToChangePhoto, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.5f))
        // ── Rotate button — only shown when a photo exists ─────────────────
        if (profilePicPath != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .background(c.primary.copy(alpha = 0.15f))
                    .clickable { rotateProfilePicture() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🔄", fontSize = 14.sp)
                Text(S.rotatePhoto, fontSize = 12.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(14.dp))

        // ── Name field ────────────────────────────────────────────────────
        if (editingName) {
            androidx.compose.material.TextField(
                value = nameInput, onValueChange = { nameInput = it },
                singleLine = true, placeholder = { Text(S.yourName) },
                modifier = Modifier.fillMaxWidth(0.85f)
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.primary)
                        .clickable {
                            if (nameInput.isNotBlank()) {
                                AppLogger.log(context, LogCategory.PROFILE, "Name changed")
                                onUserNameChanged(nameInput.trim()); editingName = false
                            }
                        }.padding(horizontal = 20.dp, vertical = 10.dp)
                ) { Text(S.save, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary) }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.divider)
                        .clickable { nameInput = userName; editingName = false }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) { Text(S.cancel, fontSize = 13.sp, color = c.onBackground) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (userName.isNotBlank()) userName else S.tapToSetName,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = if (userName.isNotBlank()) c.onSecondary else c.onSecondary.copy(alpha = 0.45f)
                )
                Text("✏️", fontSize = 16.sp, modifier = Modifier.clickable { nameInput = userName; editingName = true })
            }
            val memberSince = BuddyLinkController.get(context).memberSince
            if (memberSince > 0L) {
                Spacer(Modifier.height(4.dp))
                Text(S.buddyMemberSince(formatMemberDate(memberSince)), fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun OptionsPaneContent(colorIdx: Int, savedRoutes: List<SavedRoute>, onColorSelected: (Int) -> Unit, onClose: () -> Unit, onRoutesChanged: () -> Unit = {}, userName: String = "", onUserNameChanged: (String) -> Unit = {}, currentTheme: com.example.joggingapp.ui.theme.AppTheme = com.example.joggingapp.ui.theme.AppTheme.FOREST, onThemeChanged: (com.example.joggingapp.ui.theme.AppTheme) -> Unit = {}, currentLanguage: Language = Language.ENGLISH, onLanguageChanged: (Language) -> Unit = {}, buddyController: BuddyLinkController? = null, buddyInviteMessage: String? = null, onBuddyInviteMessageShown: () -> Unit = {}, onOpenExerciseTargets: () -> Unit = {}, darkMode: Boolean = false, onDarkModeChanged: (Boolean) -> Unit = {}, activityMode: Int = 0) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    // Localized route colour names, index-aligned with ROUTE_COLORS
    val colorNames = listOf(S.colorLightGreen, S.colorBlue, S.colorOrange, S.colorRed, S.colorPurple, S.colorWhite)
    // Debug console is hidden by default. It's revealed only by triple-tapping the
    // version number at the very bottom of this pane. Reset each time the pane reopens.
    var showDebugConsole by remember { mutableStateOf(false) }
    var versionTapCount  by remember { mutableStateOf(0) }
    var lastVersionTapMs by remember { mutableStateOf(0L) }
    // Language picker is opened by the 🌐 icon on the version-number row.
    var showLanguagePicker by remember { mutableStateOf(false) }
    // restoreMessage is keyed on Unit so it survives recompositions but resets when the
    // composable leaves and re-enters composition (i.e. each time the pane is opened).
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    var restoreSuccess by remember { mutableStateOf(false) }
    // Buddy identity found in a restored backup, waiting for the user to confirm it's theirs.
    var pendingBuddyAdopt by remember { mutableStateOf<Pair<String, String?>?>(null) }
    pendingBuddyAdopt?.let { (adoptId, adoptKey) ->
        RestoreBuddyIdentityDialog(
            appId = adoptId,
            onAdopt = {
                if (!BuddyIdentity.hasId(context)) BuddyIdentity.adoptId(context, adoptId, adoptKey)
                AppLogger.log(context, LogCategory.BACKUP, "Restore: buddy identity adopted after confirmation")
                pendingBuddyAdopt = null
            },
            onSkip = {
                AppLogger.log(context, LogCategory.BACKUP, "Restore: buddy identity skipped")
                pendingBuddyAdopt = null
            }
        )
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            AppLogger.log(context, LogCategory.BACKUP, "Restore cancelled — no file selected")
            return@rememberLauncherForActivityResult
        }
        try {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: return@rememberLauncherForActivityResult
            // Handles both v2 envelope (routes + buddyAppId) and legacy v1 bare arrays.
            val backup = BackupData.parse(json) ?: run {
                restoreMessage = S.restoreFailed
                restoreSuccess = false
                AppLogger.log(context, LogCategory.ERROR, "Restore failed: unrecognized backup format")
                return@rememberLauncherForActivityResult
            }
            val routes = backup.routes
            val existing = RouteStorage.loadRoutes(context).map { it.id }.toSet()
            val imported = routes.filter { it.id !in existing }
            imported.forEach { RouteStorage.saveRoute(context, it) }
            if (imported.isNotEmpty()) onRoutesChanged()
            // Restore Buddy Link identity ONLY if this install has none yet, so we never
            // clobber an already-provisioned local identity (Req 2.3, D4).
            backup.buddyAppId?.takeIf { it.isNotBlank() }?.let { restoredId ->
                // SECURITY (2026-11-25): ask first; see RestoreBuddyIdentityDialog.
                if (!BuddyIdentity.hasId(context)) {
                    pendingBuddyAdopt = restoredId to backup.buddyRecoveryKey
                }
            }
            // Exercise data (v3+). For older backups these lists are empty, so nothing is
            // imported and the message never falsely claims exercise data was restored.
            val exerciseImported =
                ExerciseTargetStorage.importTargets(context, backup.exerciseTargets) +
                    ExerciseTargetStorage.importRepLog(context, backup.repLog) +
                    ExerciseTargetStorage.importCompleted(context, backup.completedTargets)
            restoreMessage =
                if (exerciseImported > 0) S.restoredWithExercise(imported.size, exerciseImported)
                else S.restoredCount(imported.size)
            restoreSuccess = true
            AppLogger.log(context, LogCategory.BACKUP,
                "Restore complete (v${backup.version}) — ${imported.size} routes imported, " +
                    "${routes.size - imported.size} already existed, $exerciseImported exercise entries imported" +
                    (if (backup.buddyAppId != null) ", buddy identity present" else ""))
        } catch (e: Exception) {
            restoreMessage = S.restoreFailed
            restoreSuccess = false
            AppLogger.log(context, LogCategory.ERROR, "Restore failed: ${e.message}")
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
    // heightIn(min = maxHeight) forces the scrolling Column to be at least as tall as the
    // pane viewport, so the single weighted Spacer below has bounded space to expand and can
    // push the App-Theme-through-About-me block down; when content is taller than the
    // viewport the Column grows past it and the whole pane scrolls as one unit.
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = this@BoxWithConstraints.maxHeight).verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(S.options, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
            // ✕ button: close pane AND clear any stale restore message
            Text("✕", fontSize = 22.sp, color = c.onSecondary.copy(alpha = 0.7f), modifier = Modifier.clickable { restoreMessage = null; onClose() })
        }

        // ── Profile / Bio (pinned at TOP, NOT collapsible) ────────────────────
        Spacer(Modifier.height(20.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("👤", fontSize = 16.sp)
            Text(S.myProfile, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
        }
        Spacer(Modifier.height(16.dp))
        ProfileSection(userName = userName, onUserNameChanged = onUserNameChanged)

        // Flexible gap: pins the Bio block above at the TOP and pushes everything below
        // (App Theme → … → version row → diagnostics) toward the BOTTOM when the pane is
        // taller than its content. Collapses to 0 when content exceeds the viewport.
        Spacer(Modifier.weight(1f))

        // ── App Theme ─────────────────────────────────────────────────────────
        CollapsibleSection(title = S.appTheme, leadingEmoji = "🎨") {
        com.example.joggingapp.ui.theme.AppTheme.values().forEach { theme ->
            val (p, s, a) = com.example.joggingapp.ui.theme.getPreviewColors(theme)
            val selected = theme == currentTheme
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(if (selected) c.primary.copy(alpha = 0.25f) else Color.Transparent)
                .clickable { AppLogger.log(context, LogCategory.UI, "Theme changed to ${theme.displayName}"); onThemeChanged(theme) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Color strip preview — thin white ring around each dot so they stand
                // out against the pane and don't bleed into each other.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(p).border(1.dp, Color.White, CircleShape))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(s).border(1.dp, Color.White, CircleShape))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(a).border(1.dp, Color.White, CircleShape))
                }
                Text("${theme.emoji} ${theme.displayName}", fontSize = 13.sp,
                    color = c.onSecondary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                if (selected) Text("✓", fontSize = 14.sp, color = c.onSecondary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
        }

        // ── Route Colour (inside App Theme) ───────────────────────────────────
        CollapsibleSection(title = S.routeColour, leadingEmoji = "🖌️", sub = true) {
        ROUTE_COLORS.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (name, color) -> val idx = ROUTE_COLORS.indexOfFirst { it.first == name }
                    Row(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (idx == colorIdx) c.primary.copy(alpha = 0.25f) else Color.Transparent).clickable { onColorSelected(idx) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(color)); Text(colorNames.getOrElse(idx) { name }, fontSize = 12.sp, color = c.onSecondary)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }; Spacer(Modifier.height(4.dp))
        }
        } // end Route Colour

        // ── Dark mode (inside App Theme) ──────────────────────────────────────
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🌙", fontSize = 16.sp)
                Text(S.darkMode, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
            }
            com.example.joggingapp.ui.theme.AppToggle(
                checked = darkMode,
                onToggle = {
                    AppLogger.log(context, LogCategory.UI, "Dark mode ${if (!darkMode) "on" else "off"}")
                    onDarkModeChanged(!darkMode)
                },
                onLabel = S.darkMode,
                offLabel = S.darkMode,
                contentDescriptionText = S.darkMode,
            )
        }
        } // end App Theme

        // ── Units: miles (default, UK) or kilometres ──────────────────────────
        // Own section: title row, then "Miles [switch] Kilometres". Switch on = kilometres;
        // the active side's label is bold. Saved in jog_prefs; every screen, the tracking
        // notification, voice cues and share text follow it (see Units.kt).
        Spacer(Modifier.height(20.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📏", fontSize = 16.sp)
            Text(S.unitsTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
        }
        Spacer(Modifier.height(10.dp))
        run {
            val isKm = Units.current == DistanceUnit.KILOMETRES
            Row(modifier = Modifier.fillMaxWidth().padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(S.unitsMiles, fontSize = 13.sp, color = c.onSecondary.copy(alpha = if (isKm) 0.6f else 1f),
                    fontWeight = if (isKm) FontWeight.Normal else FontWeight.Bold)
                com.example.joggingapp.ui.theme.AppToggle(
                    checked = isKm,
                    onToggle = {
                        val next = if (isKm) DistanceUnit.MILES else DistanceUnit.KILOMETRES
                        Units.set(context, next)
                        AppLogger.log(context, LogCategory.UI, "Units set to ${next.code}")
                    },
                    onLabel = S.unitsKilometres,
                    offLabel = S.unitsMiles,
                    onExplanation = S.unitsKmExplain,
                    contentDescriptionText = "${S.unitsTitle}: ${if (isKm) S.unitsKilometres else S.unitsMiles}",
                )
                Text(S.unitsKilometres, fontSize = 13.sp, color = c.onSecondary.copy(alpha = if (isKm) 1f else 0.6f),
                    fontWeight = if (isKm) FontWeight.Bold else FontWeight.Normal)
            }
        }

        // ── Voice coaching (spoken km cues, read by ForegroundLocationService) ──────
        // Top-level row like Exercise Targets below: emoji + title, AppToggle on the right.
        Spacer(Modifier.height(20.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp))
        run {
            val coachPrefs = remember { context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE) }
            var coachOn by remember { mutableStateOf(coachPrefs.getBoolean(PREF_VOICE_COACH, false)) }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔊", fontSize = 16.sp)
                    Text(S.voiceCoachTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
                }
                com.example.joggingapp.ui.theme.AppToggle(
                    checked = coachOn,
                    onToggle = {
                        coachOn = !coachOn
                        coachPrefs.edit().putBoolean(PREF_VOICE_COACH, coachOn).apply()
                        AppLogger.log(context, LogCategory.UI, "Voice coaching ${if (coachOn) "on" else "off"}")
                    },
                    onLabel = S.voiceCoachOn,
                    offLabel = S.voiceCoachOff,
                    onExplanation = if (Units.current == DistanceUnit.MILES) S.voiceCoachExplainMiles else S.voiceCoachExplain,
                    contentDescriptionText = S.voiceCoachTitle,
                )
            }
        }

        // ── Exercise Targets (opens a full screen) ────────────────────────────
        // Rendered as a top-level section header (emoji + 14sp SemiBold title), matching
        // the CollapsibleSection headers above/below, so it reads as its own section rather
        // than an indented sub-item of Route Colour. The whole row navigates to the full
        // screen (› chevron) since this section has no inline content to expand.
        Spacer(Modifier.height(20.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { AppLogger.log(context, LogCategory.UI, "Exercise Targets opened"); onOpenExerciseTargets() }
            .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🎯", fontSize = 16.sp)
                Text(S.exerciseTargets, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
            }
            Text("›", fontSize = 24.sp, color = c.onSecondary.copy(alpha = 0.85f))
        }
        // Rings on the home card: on by default, the user can hide them (V1.71).
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(S.targetRingsHomeTitle, fontSize = 13.sp, color = c.onSecondary,
                modifier = Modifier.weight(1f).padding(start = 24.dp, end = 8.dp))
            val ringsOn = TargetRingsPref.shown(context)
            com.example.joggingapp.ui.theme.AppToggle(
                checked = ringsOn,
                onToggle = {
                    TargetRingsPref.set(context, !ringsOn)
                    AppLogger.log(context, LogCategory.UI, "Home exercise rings ${if (!ringsOn) "shown" else "hidden"}")
                },
                onLabel = S.targetRingsHomeOn,
                offLabel = S.targetRingsHomeOff,
                onExplanation = S.targetRingsHomeExplain,
                contentDescriptionText = S.targetRingsHomeTitle,
            )
        }

        // (Sharing section moved: the "include map when sharing" toggle now lives on each
        // activity-history card, between the Share and Remove buttons — see HistoryRunCard.)

        // ── Share App + Backup/Restore ────────────────────────────────────────
        CollapsibleSection(title = S.shareApp, leadingEmoji = "📲") {
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(c.primary.copy(alpha = 0.15f))
            .clickable { AppLogger.log(context, LogCategory.UI, "Share app tapped"); shareApp(context, userName) }
            .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("📲", fontSize = 20.sp)
            Column {
                Text(S.shareAppWithFriends, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
                Text(S.shareAppSubtitle, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
        }

        // Backup section
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(c.success.copy(alpha = 0.15f))
            .clickable { AppLogger.log(context, LogCategory.BACKUP, "Backup tapped — ${savedRoutes.size} routes"); backupRuns(context) }
            .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("💾", fontSize = 20.sp)
            Column {
                Text(S.backupRuns, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
                Text(S.backupRunsSubtitle, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(c.accent.copy(alpha = 0.15f))
            .clickable { restoreLauncher.launch(arrayOf("application/json", "*/*")) }
            .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("📂", fontSize = 20.sp)
            Column {
                Text(S.restoreRuns, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
                Text(S.restoreRunsSubtitle, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
        }
        restoreMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            // Solid success/error chip + white text: green/red TEXT on the pane colour
            // was hard to read.
            Text(
                "${if (restoreSuccess) "✓" else "⚠️"}  $msg", fontSize = 12.sp,
                color = Color.White, fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (restoreSuccess) c.success else c.error)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        } // end Share App + Backup/Restore

        // Language picker dialog — opened by the 🌐 icon on the version-number row
        // (the standalone Language section was collapsed into that icon). Uses the pane's
        // c.secondary background so the white c.onSecondary text stays legible, matching the
        // old in-pane Language section (c.surface is white on light themes → invisible text).
        if (showLanguagePicker) {
            Dialog(onDismissRequest = { showLanguagePicker = false }) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.secondary)
                        .padding(20.dp)
                ) {
                    Text(S.language, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
                    Spacer(Modifier.height(14.dp))
                    Language.values().forEach { lang ->
                        val selected = lang == currentLanguage
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) c.primary.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable {
                                    AppLogger.log(context, LogCategory.UI, "Language changed to ${lang.displayName}")
                                    onLanguageChanged(lang)
                                    showLanguagePicker = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Flag graphic in a circle
                            Box(
                                modifier = Modifier.size(32.dp).clip(CircleShape)
                                    .background(c.surface.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lang.flag, fontSize = 20.sp)
                            }
                            Text(
                                lang.nativeName,
                                fontSize = 14.sp,
                                color = c.onSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) Text("✓", fontSize = 16.sp, color = c.onSecondary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }

        // ── Buddy Link (then Your data, the last regular section) ─────────────
        if (buddyController != null) {
            BuddyLinkSection(controller = buddyController, userName = userName,
                activityType = activityMode, savedRoutes = savedRoutes)
            // Surface a transient invite-handling result (expired / invalid / pending).
            buddyInviteMessage?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(msg, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.8f))
                LaunchedEffect(msg) { delay(6000L); onBuddyInviteMessageShown() }
            }
        }

        // ── Your data (privacy statement, read-only) ──────────────────────────
        CollapsibleSection(title = S.privacyTitle, leadingEmoji = "🔒") {
            val body = c.onSecondary.copy(alpha = 0.9f)
            Text(S.privacyLead, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(S.privacyCollectsIntro, fontSize = 12.sp, color = body)
            S.privacyPoints.forEach { (label, rest) ->
                Spacer(Modifier.height(6.dp))
                Row {
                    Text("•", fontSize = 12.sp, color = body, modifier = Modifier.padding(end = 6.dp))
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(label) }
                        append(" "); append(rest)
                    }, fontSize = 12.sp, color = body)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(S.privacyNoTracking, fontSize = 12.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(S.privacyWhy, fontSize = 12.sp, color = body)
            Spacer(Modifier.height(10.dp))
            Text(S.privacyDelete, fontSize = 12.sp, color = body)
        }

        CollapsibleSection(title = S.aboutMeTitle, leadingEmoji = "👋") {
            Text(S.aboutMeBody, fontSize = 13.sp, lineHeight = 19.sp, color = c.onSecondary)
        }

        // ── Diagnostics / App Log (SECRET: hidden until version triple-tapped) ─
        if (showDebugConsole) {
        Spacer(Modifier.height(14.dp)); Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(16.dp))

        // Category filter state — hoisted so it survives recompositions
        var logFilter by remember { mutableStateOf<LogCategory?>(null) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(S.diagnostics, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // "All" chip
                val allSelected = logFilter == null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (allSelected) c.primary else c.primary.copy(alpha = 0.15f))
                        .clickable { logFilter = null }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(S.all, fontSize = 9.sp,
                        color = if (allSelected) c.onPrimary else c.onSecondary,
                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Normal)
                }
                // One chip per category
                LogCategory.values().forEach { cat ->
                    val sel = logFilter == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) c.primary else c.primary.copy(alpha = 0.15f))
                            .clickable { logFilter = cat }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(cat.emoji, fontSize = 10.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Live log entries — refresh every 2 seconds while pane is open
        var logEntries by remember { mutableStateOf(AppLogger.getEntries(100)) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(2000L)
                logEntries = AppLogger.getEntries(100)
            }
        }

        // Determine which entries to show based on filter
        val visibleEntries = remember(logEntries, logFilter) {
            val base = if (logFilter == null) logEntries else logEntries.filter { it.category == logFilter }
            base.takeLast(100).reversed() // newest first
        }

        // Colour per category
        fun categoryColor(cat: LogCategory): Color = when (cat) {
            LogCategory.GPS      -> Color(0xFF29B6F6)
            LogCategory.TRACKING -> Color(0xFF66BB6A)
            LogCategory.SERVICE  -> Color(0xFFFFB74D)
            LogCategory.SAVE     -> Color(0xFF81C784)
            LogCategory.NOTIF    -> Color(0xFFBA68C8)
            LogCategory.UI       -> Color(0xFF4FC3F7)
            LogCategory.BACKUP   -> Color(0xFFFFD54F)
            LogCategory.PROFILE  -> Color(0xFFF48FB1)
            LogCategory.ERROR    -> Color(0xFFEF5350)
            LogCategory.INFO     -> Color(0xFFB0BEC5)
        }

        if (visibleEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.primary.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center
            ) {
                Text(S.noLogEntries, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.5f))
            }
        } else {
            // Fixed-height scrollable log box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1117)) // dark terminal background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    visibleEntries.forEach { entry ->
                        val catColor = categoryColor(entry.category)
                        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                            .format(java.util.Date(entry.timestamp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Timestamp
                            Text(ts, fontSize = 9.sp, color = Color(0xFF6E7681),
                                modifier = Modifier.width(56.dp))
                            // Category pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(catColor.copy(alpha = 0.2f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(entry.category.label, fontSize = 8.sp, color = catColor,
                                    fontWeight = FontWeight.Bold)
                            }
                            // Message
                            Text(
                                entry.message,
                                fontSize = 9.sp,
                                color = if (entry.category == LogCategory.ERROR) Color(0xFFEF5350) else Color(0xFFCDD9E5),
                                modifier = Modifier.weight(1f),
                                lineHeight = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Action buttons row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Share log
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.primary.copy(alpha = 0.15f))
                    .clickable {
                        AppLogger.log(context, LogCategory.UI, "Log shared by user")
                        AppLogger.share(context)
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(S.shareLog, fontSize = 12.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
            }
            // Clear log
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.error)
                    .clickable {
                        AppLogger.clear(context)
                        logEntries = emptyList()
                        AppLogger.log(context, LogCategory.UI, "Log cleared by user")
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(S.clearLog, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        } // end if (showDebugConsole)
    }
    } // end BoxWithConstraints (scrolling area)

    // ── Version + language + manual update check: a FIXED footer under the scrolling
    // area, so it is always visible at the very bottom of the pane. The 🌐 icon opens the
    // language picker; the 🔄 icon runs a manual (non-throttled) update check.
    Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
            Divider(color = c.onSecondary.copy(alpha = 0.2f)); Spacer(Modifier.height(8.dp))
            val updateScope = rememberCoroutineScope()
            // null = idle, true = checking, false = done. Result text held separately.
            var checking by remember { mutableStateOf(false) }
            var resultText by remember { mutableStateOf<String?>(null) }
            var availableVersion by remember { mutableStateOf<String?>(null) }

            // Single bottom row: version number (white + bold, also the SECRET triple-tap
            // debug-console target) pinned left, the 🔄 manual-update icon CENTRED, and the
            // 🌐 language icon pinned right. Equal-weight spacers on each side of 🔄 keep it
            // centred between the version and the language icon. c.onSecondary is
            // Color.White on every theme (see JogginTheme), the near-white token for the label.
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    S.appVersionLabel(BuildConfig.VERSION_NAME),
                    fontSize = 13.sp,
                    color = c.onSecondary, // = Color.White across themes
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        val now = System.currentTimeMillis()
                        versionTapCount = if (now - lastVersionTapMs <= 1500L) versionTapCount + 1 else 1
                        lastVersionTapMs = now
                        if (versionTapCount >= 3) {
                            versionTapCount = 0
                            showDebugConsole = !showDebugConsole
                            AppLogger.log(context, LogCategory.UI,
                                "Debug console ${if (showDebugConsole) "revealed" else "hidden"} via version triple-tap")
                        }
                    }
                )
                Spacer(Modifier.weight(1f))
                // 🔄 icon + label — runs the manual (non-throttled) update check. Centred by
                // the equal-weight spacers either side; min 48dp gives a ≥48dp touch target.
                // NOTE: no `color`/tint on the glyphs — a solid tint flattens a colour-emoji
                // to a blank box on this device's font (other emoji here also set no colour).
                // Sideload build only: the Play build updates through Play, so no 🔄 here.
                if (BuildConfig.SELF_UPDATE) Column(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !checking) {
                            checking = true
                            resultText = null
                            availableVersion = null
                            updateScope.launch {
                                // Manual check is NON-throttled (persistTimestamp = false).
                                val res = UpdateChecker.checkLatest(context, BuildConfig.VERSION_NAME, persistTimestamp = false)
                                checking = false
                                when {
                                    res.failed -> resultText = S.updateCheckFailed
                                    res.updateAvailable && res.latestVersion != null -> {
                                        availableVersion = res.latestVersion
                                        resultText = S.updateVersionAvailable(res.latestVersion)
                                    }
                                    else -> resultText = S.upToDate
                                }
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("🔄", fontSize = 20.sp)
                    // Short label (full "Check for updates" overflowed the row in Greek);
                    // single line with ellipsis as a guard for any future longer language.
                    Text(if (checking) S.checkingIconLabel else S.updateIconLabel,
                        fontSize = 10.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                // 🌐 icon + label — opens the language picker (replaces the old Language section).
                Column(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showLanguagePicker = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("🌐", fontSize = 20.sp)
                    Text(S.language, fontSize = 10.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // The result text is TEMPORARY: it expands below the row on a check and
            // auto-dismisses after ~4s. When an update is actually available we keep it
            // (and its tappable Update action) visible rather than hiding an actionable
            // prompt — only the transient "up to date"/"failed" message auto-clears.
            if (resultText != null && availableVersion == null) {
                LaunchedEffect(resultText) {
                    delay(4000L)
                    resultText = null
                }
            }
            resultText?.let { msg ->
                Spacer(Modifier.height(10.dp))
                Text(msg, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.85f))
                // Offer the Update action inline when a newer version was found.
                if (availableVersion != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.primary)
                        .clickable { UpdateChecker.openUpdate(context) }
                        .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Text(S.updateAction, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                    }
                }
            }
        }
    } // end pane Column
}

@Composable fun StatItem(value: String, label: String) { val c = JogginTheme.colors; Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onBackground); Text(label, fontSize = 11.sp, color = c.textSecondary, textAlign = TextAlign.Center) } }
@Composable fun VDivider() { val c = JogginTheme.colors; Box(modifier = Modifier.width(1.dp).height(40.dp).background(c.divider)) }
@Composable fun BigButton(label: String, bgColor: Color, onClick: () -> Unit) { val c = JogginTheme.colors; Box(modifier = Modifier.height(52.dp).width(140.dp).clip(RoundedCornerShape(26.dp)).background(bgColor).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary) } }

/**
 * "Update available" prompt (v1.47). A themed overlay+card (matching the app's custom
 * dialog idiom) naming the new version, with an Update action and a Later/dismiss action.
 */
@Composable
fun UpdatePromptDialog(newVersion: String, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f).clip(RoundedCornerShape(16.dp))
                .background(c.secondary).padding(20.dp)
                .clickable(enabled = false) {}
        ) {
            Text(S.updateAvailable, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
            Spacer(Modifier.height(12.dp))
            Text(S.updateVersionAvailable(newVersion), fontSize = 13.sp,
                color = c.onSecondary.copy(alpha = 0.85f), lineHeight = 18.sp)
            Spacer(Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.divider.copy(alpha = 0.3f))
                        .clickable(onClick = onDismiss).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(S.updateLater, fontSize = 13.sp, color = c.onSecondary) }
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.primary)
                        .clickable(onClick = onUpdate).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(S.updateAction, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary) }
            }
        }
    }
}


// ── Share route via WhatsApp / intent ─────────────────────────────────────────

fun shareRoute(context: Context, route: SavedRoute, routeColorArgb: Int) {
    val unit = Units.read(context)
    val dist = unit.fromKm(calcDistanceKm(route.points))
    val du = unit.code
    val su = if (unit == DistanceUnit.MILES) "mph" else "km/h"
    // Use calcDurationSeconds so pause sentinels don't inflate the duration
    val dur = calcDurationSeconds(route.points)
    // Respect blended activity types if the run mixed modes
    val isBlended = (route.activityTypes ?: emptyList()).distinct().size > 1
    val actLabel = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString(" + ") { labelForMode(it) }
        else -> when (route.activityType) { 1 -> "Run"; 2 -> "Cycle"; else -> "Walk" }
    }
    val actEmoji = when {
        isBlended -> (route.activityTypes ?: emptyList()).distinct().joinToString("") { emojiForMode(it) }
        else -> when (route.activityType) { 1 -> "🏃"; 2 -> "🚴"; else -> "🚶" }
    }
    val dateStr = SimpleDateFormat(DATE_FMT_FULL, Locale.getDefault()).format(Date(route.timestamp))

    val text = if (route.isManual) buildString {
        appendLine("✍️ *$actLabel added by hand* — Joggin App")
        appendLine("Drawn on the map, NOT tracked by GPS")
        appendLine("$dateStr")
        appendLine("━━━━━━━━━━━━━━━")
        appendLine("⏱ Rough time: ≈ ${fmtTime(dur)}")
        appendLine("📍 Distance on map: ≈ ${String.format("%.2f", dist)} $du")
    } else buildString {
        appendLine("$actEmoji *$actLabel Complete* — Joggin App")
        appendLine("$dateStr")
        appendLine("━━━━━━━━━━━━━━━")
        appendLine("⏱ Time: ${fmtTime(dur)}")
        appendLine("📍 Distance: ${String.format("%.2f", dist)} $du")
        appendLine("⚡ Avg Speed: ${String.format("%.1f", unit.speedFromMs(route.avgSpeed))} $su")
        appendLine("🔼 Max Speed: ${String.format("%.1f", unit.speedFromMs(route.maxSpeed))} $su")
        appendLine("🔽 Min Speed: ${String.format("%.1f", unit.speedFromMs(route.minSpeed))} $su")
        if (route.elevGain != null) {
            appendLine("↗ Climb: ${String.format("%.0f", route.elevGain)} m")
            appendLine("↘ Descent: ${String.format("%.0f", route.elevLoss ?: 0f)} m")
        }
        if (route.steps > 0) appendLine("👟 Steps: ${route.steps}")
        appendLine("🔥 Calories: ${String.format("%.0f", route.calories)} kcal")
        appendLine("━━━━━━━━━━━━━━━")
        appendLine("Tracked with Joggin 🏃‍♂️")
    }

    // Check if user wants map included
    val prefs = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
    val includeMap = prefs.getBoolean("share_with_map", true)

    if (includeMap && route.points.size >= 2) {
        // Run tile download on background thread to avoid NetworkOnMainThreadException
        Thread {
            val bmpUri = generateRouteBitmap(context, route.points, routeColorArgb,
                stamp = if (route.isManual) "ADDED BY HAND • NOT GPS TRACKED" else null)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (bmpUri != null) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_TEXT, text)
                        putExtra(Intent.EXTRA_STREAM, bmpUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(ShareSentReceiver.chooser(context, intent, "Share run via…", route.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                } else {
                    // Fallback: text only if bitmap generation failed
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    try {
                        context.startActivity(ShareSentReceiver.chooser(context, intent, "Share run via…", route.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                }
            }
        }.start()
        return
    }

    // Fallback: text only
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(ShareSentReceiver.chooser(context, intent, "Share run via…", route.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

/** Generates a map bitmap for sharing by downloading map tiles (provider set in MapTiles) */
fun generateRouteBitmap(context: Context, points: List<Point>, routeColorArgb: Int, stamp: String? = null): android.net.Uri? {
    if (points.size < 2) return null
    return try {
        val width = 600; val height = 400

        val minLat = points.minOf { it.lat }; val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }; val maxLon = points.maxOf { it.lon }
        val centerLat = (minLat + maxLat) / 2
        val centerLon = (minLon + maxLon) / 2

        // Calculate zoom level. Widen the capture window by 10% (margin around the
        // route) so the start/end dots never sit against the edge and get clipped
        // when the route span lands just under a zoom threshold.
        val latSpan = maxLat - minLat; val lonSpan = maxLon - minLon
        val maxSpan = maxOf(latSpan, lonSpan) * 1.1
        val zoom = when {
            maxSpan > 0.1  -> 12; maxSpan > 0.05 -> 13; maxSpan > 0.02 -> 14
            maxSpan > 0.01 -> 15; maxSpan > 0.005 -> 16; else -> 17
        }

        // Download tiles and stitch them into a bitmap
        val bmp = downloadTileBitmap(centerLat, centerLon, zoom, width, height)
        val canvas = android.graphics.Canvas(bmp)

        // Convert geo coords to pixel positions on this bitmap
        // Inset the route projection by `pad` on every edge so the stroke + 12px dot
        // radius never touch the bitmap edge (fixes top/bottom clip when sharing).
        val n = Math.pow(2.0, zoom.toDouble())
        val pad = 24f
        fun lonToPixX(lon: Double): Float {
            val tileX = (lon + 180.0) / 360.0 * n
            val centerTileX = (centerLon + 180.0) / 360.0 * n
            return (width / 2f + ((tileX - centerTileX) * 256).toFloat() * ((width - 2 * pad) / width))
        }
        fun latToPixY(lat: Double): Float {
            val latRad = Math.toRadians(lat)
            val tileY = (1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * n
            val centerLatRad = Math.toRadians(centerLat)
            val centerTileY = (1.0 - Math.log(Math.tan(centerLatRad) + 1.0 / Math.cos(centerLatRad)) / Math.PI) / 2.0 * n
            return (height / 2f + ((tileY - centerTileY) * 256).toFloat() * ((height - 2 * pad) / height))
        }

        // Draw route shadow
        val shadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(80, 0, 0, 0)
            strokeWidth = 10f; style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val shadowPath = android.graphics.Path()
        val segments = routeSegments(points)
        segments.forEach { segment ->
            shadowPath.moveTo(lonToPixX(segment.first().lon) + 2, latToPixY(segment.first().lat) + 2)
            segment.drop(1).forEach { shadowPath.lineTo(lonToPixX(it.lon) + 2, latToPixY(it.lat) + 2) }
        }
        canvas.drawPath(shadowPath, shadowPaint)

        // Draw route line
        val routePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = routeColorArgb
            strokeWidth = 8f; style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
            if (stamp != null) pathEffect = android.graphics.DashPathEffect(floatArrayOf(18f, 16f), 0f)
        }
        val routePath = android.graphics.Path()
        segments.forEach { segment ->
            routePath.moveTo(lonToPixX(segment.first().lon), latToPixY(segment.first().lat))
            segment.drop(1).forEach { routePath.lineTo(lonToPixX(it.lon), latToPixY(it.lat)) }
        }
        canvas.drawPath(routePath, routePaint)

        // Start dot
        val fx = lonToPixX(points.first().lon); val fy = latToPixY(points.first().lat)
        val gp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#43A047") }
        canvas.drawCircle(fx, fy, 12f, gp)
        gp.color = android.graphics.Color.WHITE; canvas.drawCircle(fx, fy, 6f, gp)

        // End dot
        val lx = lonToPixX(points.last().lon); val ly = latToPixY(points.last().lat)
        val rp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#E53935") }
        canvas.drawCircle(lx, ly, 12f, rp)
        rp.color = android.graphics.Color.WHITE; canvas.drawCircle(lx, ly, 6f, rp)

        // Watermark
        val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(200, 50, 50, 50); textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        canvas.drawText("Joggin 🏃", width - 140f, height - 14f, tp)

        // Save
        // The "added by hand" banner goes above the map, so it never hides part of the route.
        val picture = if (stamp == null) bmp else {
            val banner = 44
            android.graphics.Bitmap.createBitmap(width, height + banner, android.graphics.Bitmap.Config.ARGB_8888).also {
                val top = android.graphics.Canvas(it)
                top.drawColor(android.graphics.Color.parseColor("#6A1B9A"))
                top.drawBitmap(bmp, 0f, banner.toFloat(), null)
                val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE; textSize = 24f
                    textAlign = android.graphics.Paint.Align.CENTER
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                top.drawText(stamp, width / 2f, 31f, label)
            }
        }
        val file = java.io.File(context.cacheDir, "share_route.png")
        file.outputStream().use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        bmp.recycle()
        androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    } catch (_: Exception) { null }
}

/** Downloads and stitches map tiles into a single bitmap (provider set in MapTiles) */
private fun downloadTileBitmap(centerLat: Double, centerLon: Double, zoom: Int, width: Int, height: Int): android.graphics.Bitmap {
    val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.parseColor("#F2EFE9"))

    val n = Math.pow(2.0, zoom.toDouble())
    val centerLatRad = Math.toRadians(centerLat)
    val centerTileXd = (centerLon + 180.0) / 360.0 * n
    val centerTileYd = (1.0 - Math.log(Math.tan(centerLatRad) + 1.0 / Math.cos(centerLatRad)) / Math.PI) / 2.0 * n

    val tilesX = (width / 256) + 2
    val tilesY = (height / 256) + 2
    val startTileX = centerTileXd.toInt() - tilesX / 2
    val startTileY = centerTileYd.toInt() - tilesY / 2

    for (ty in 0 until tilesY) {
        for (tx in 0 until tilesX) {
            val tileX = startTileX + tx
            val tileY = startTileY + ty
            if (tileX < 0 || tileY < 0 || tileX >= n.toInt() || tileY >= n.toInt()) continue

            val pixX = ((tileX - centerTileXd) * 256 + width / 2).toInt()
            val pixY = ((tileY - centerTileYd) * 256 + height / 2).toInt()

            try {
                // URL + subdomain round-robin come from the central MapTiles config
                val url = java.net.URL(MapTiles.rawTileUrl(zoom, tileX, tileY))
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 4000; conn.readTimeout = 4000
                conn.setRequestProperty("User-Agent", MapTiles.USER_AGENT)
                conn.setRequestProperty("Accept", "image/png,image/*")
                if (conn.responseCode == 200) {
                    val tile = android.graphics.BitmapFactory.decodeStream(conn.inputStream)
                    if (tile != null) {
                        canvas.drawBitmap(tile, pixX.toFloat(), pixY.toFloat(), null)
                        tile.recycle()
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }
    return bmp
}


// ── Interactive route map for history cards ────────────────────────────────────

// ── Share App ─────────────────────────────────────────────────────────────────

// Public download page (Firebase Hosting). Sharing a LINK — not the raw .apk file —
// avoids messaging apps (WhatsApp, etc.) corrupting/blocking the attachment, which was
// causing "App not installed" on the receiving phone.
// Play build: the Play Store page. GitHub build: the Firebase-hosted APK install page.
val JOGGIN_DOWNLOAD_URL: String = BuildConfig.DOWNLOAD_URL

fun shareApp(context: Context, userName: String = "") {
    val greeting = if (userName.isNotBlank())
        "Hey! $userName has invited you to join them on Joggin' 🏃‍♂️"
    else
        "Hey! Join me on Joggin' 🏃‍♂️"

    val subject = if (userName.isNotBlank())
        "$userName is sharing the Joggin' app with you"
    else
        "Someone is sharing the Joggin' app with you"

    // Share a clean download LINK rather than attaching the APK. Play build: the Play
    // Store page. GitHub build: the Firebase-hosted install page serving the APK.
    val message = "$greeting\n\n" +
        "Joggin' is a free GPS fitness tracker for walking, running & cycling. " +
        "Track your routes, earn achievements, and stay active together!\n\n" +
        "📲 Install it here:\n$JOGGIN_DOWNLOAD_URL"

    AppLogger.log(context, LogCategory.UI, "Share app: sharing download link")
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    try {
        context.startActivity(
            Intent.createChooser(intent, subject)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        AppLogger.log(context, LogCategory.ERROR, "Share app failed: ${e.message}")
    }
}


// ── Backup & Restore ──────────────────────────────────────────────────────────

fun backupRuns(context: Context) {
    try {
        val routes = RouteStorage.loadRoutes(context)
        // Exercise data travels in the backup too (v3). Gather it alongside routes.
        val targets = ExerciseTargetStorage.loadTargets(context)
        val repLog = ExerciseTargetStorage.loadRepLog(context)
        val completed = ExerciseTargetStorage.loadCompleted(context)
        if (routes.isEmpty() && targets.isEmpty() && repLog.isEmpty() && completed.isEmpty()) {
            android.widget.Toast.makeText(context, "Nothing to backup", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        // Backup format v3: versioned envelope carrying the routes, the Buddy Link App ID
        // (if provisioned, so identity/links survive reinstall or a new device), and the
        // user's exercise data (targets + rep log + completed targets).
        // The recovery key lets a restore prove it owns the App ID (only when one exists).
        val buddyId = BuddyIdentity.getId(context)
        val recoveryKey = buddyId?.let { BuddyIdentity.ensureRecoveryKey(context) }
        val json = BackupData.toJson(routes, buddyId, targets, repLog, completed, recoveryKey)

        // SECURITY (2026-11-25): the file holds the live recovery key, so stage it in the
        // private cache (never readable by other apps; served via the cache-path provider
        // entry) instead of external files, which other apps could read on Android 7-10.
        // Also remove the copy older versions left in external storage.
        runCatching { context.getExternalFilesDir(null)?.let { java.io.File(it, "joggin_backup.json").delete() } }
        val file = java.io.File(context.cacheDir, "joggin_backup.json")
        file.writeText(json)

        // Share via intent so the user can save it wherever they like (Drive, Files, etc.)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Joggin backup — ${routes.size} run(s)")
            putExtra(Intent.EXTRA_TEXT, "Joggin run backup — ${routes.size} run(s) saved")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "Save backup via…")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Backup failed: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
    }
}


