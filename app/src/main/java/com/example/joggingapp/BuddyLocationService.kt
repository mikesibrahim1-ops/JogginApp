package com.example.joggingapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Buddy Link live sharing while an activity is running: fixes every ~10s, plus the route in
 * ROUTE mode (see [BuddyLiveRoute.decide]), mirrored to the web link when one is live. GPS is
 * off while the activity is paused, and the service stops itself when the activity ends.
 *
 * It is only ever started while the app is on screen or already recording, so it needs no
 * background-location permission. One-off fixes outside an activity are [BuddyPing]'s job.
 */
class BuddyLocationService : Service() {

    private lateinit var fusedClient: FusedLocationProviderClient
    private val repo: BuddyRepository by lazy { BuddyRepositoryProvider.get(applicationContext) }
    private val scope = CoroutineScope(SupervisorJob())
    private var stateJob: Job? = null

    // Live sharing state; only touched from the main-thread location callback.
    private var lastLiveFix: Location? = null
    private var lastLiveTrail: Location? = null
    private var liveUpdatesOn = false
    private var lastLiveFailure: BuddyResult.Reason? = null
    // Counts for the "live sharing stopped" log line (V1.72 diagnostics); written from writeFix.
    private val liveFixesSent = java.util.concurrent.atomic.AtomicInteger()
    private val liveTrailSent = java.util.concurrent.atomic.AtomicInteger()
    private val liveFailed = java.util.concurrent.atomic.AtomicInteger()
    private val liveCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { onLiveFix(it) }
        }
    }

    companion object {
        const val ACTION_START = "com.example.joggingapp.BUDDY_START"
        const val ACTION_STOP  = "com.example.joggingapp.BUDDY_STOP"
        private const val NOTIF_ID = 2
        private const val CHANNEL_ID = "joggin_buddy"
    }

    // Held in a field: the preferences only keep a weak reference to listeners.
    private val saverListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == BatterySaver.PREF && liveUpdatesOn) requestLiveFixes()
    }

    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(saverListener)
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        AppLogger.log(this, LogCategory.SERVICE, "BuddyLocationService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLogger.log(this, LogCategory.SERVICE,
            "BuddyLocationService onStartCommand — action=${intent?.action ?: "null"}")

        // CONTRACT (V1.59 crash fix): startForegroundService() requires the service to
        // call startForeground() within ~5s or the OS kills the app with
        // ForegroundServiceDidNotStartInTimeException. Satisfy it IMMEDIATELY and
        // UNCONDITIONALLY — before any early-return branch — so a start that then stops
        // (STOP action) can never trip the contract.
        //
        // The service declares foregroundServiceType="location" in the manifest, so on
        // API 34+ startForeground must be passed the LOCATION type; and if the location
        // permission is missing Android can throw (ForegroundServiceStartNotAllowed /
        // SecurityException). Wrap it so a throw here cleanly stops the service instead
        // of crashing the app.
        if (!enterForeground()) {
            stopEverything()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_STOP) {
            AppLogger.log(this, LogCategory.SERVICE, "BuddyLocationService stop requested")
            stopEverything()
            return START_NOT_STICKY
        }

        if (stateJob == null) observeActivityState()
        // Not sticky: after a process death there is no activity to share.
        return START_NOT_STICKY
    }

    /**
     * Enters the foreground, satisfying the startForegroundService() contract. On API
     * 34+ the manifest's foregroundServiceType="location" is passed explicitly via
     * [ServiceCompat.startForeground]. Any failure (e.g. a SecurityException when the
     * location permission is absent) is logged and reported as false so the caller can
     * stop cleanly — the app must NEVER crash on service start. Returns true on success.
     */
    private fun enterForeground(): Boolean {
        return try {
            val notif = buildNotification()
            // foregroundServiceType="location" is declared in the manifest; on API 29+
            // pass the matching type explicitly (required on API 34+/targetSdk 34),
            // otherwise use the plain 2-arg overload for older platforms.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            AppLogger.log(this, LogCategory.SERVICE, "BuddyLocationService entered foreground")
            true
        } catch (e: Exception) {
            AppLogger.log(this, LogCategory.ERROR,
                "BuddyLocationService startForeground failed: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    /** GPS while tracking, off while paused, and the whole service ends with the activity. */
    private fun observeActivityState() {
        // Not awaited: offline it only returns once back online, and GPS must start now.
        scope.launch { BuddyIdentity.getId(applicationContext)?.let { repo.ensureSession(it) } }
        stateJob = scope.launch(Dispatchers.Main) {
            LiveActivityBus.state.collect { state ->
                when (state) {
                    LiveActivityState.TRACKING -> startLiveUpdates()
                    LiveActivityState.PAUSED -> stopLiveUpdates()
                    LiveActivityState.IDLE -> stopEverything()
                }
            }
        }
    }

    private fun startLiveUpdates() {
        if (liveUpdatesOn) return
        if (!hasFineLocation()) {
            AppLogger.log(this, LogCategory.GPS, "Buddy live sharing skipped — no fine-location permission")
            return
        }
        if (!requestLiveFixes()) return
        liveUpdatesOn = true
        liveFixesSent.set(0); liveTrailSent.set(0); liveFailed.set(0)
        AppLogger.log(this, LogCategory.SERVICE, "Buddy live sharing started — mode=${currentShareMode().wire}")
    }

    /** Asks for fixes, less often when saving battery. Asking again replaces the old request. */
    private fun requestLiveFixes(): Boolean {
        val interval = if (BatterySaver.isOn(this)) BatterySaver.BUDDY_INTERVAL_MS else BuddyConstants.LIVE_INTERVAL_MS
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval).build()
        return try {
            fusedClient.requestLocationUpdates(request, liveCallback, Looper.getMainLooper())
            AppLogger.log(this, LogCategory.SERVICE, "Buddy live fixes every ${interval / 1000}s")
            true
        } catch (e: SecurityException) {
            AppLogger.log(this, LogCategory.ERROR, "Buddy live sharing SecurityException: ${e.message}")
            false
        }
    }

    private fun stopLiveUpdates() {
        if (!liveUpdatesOn) return
        fusedClient.removeLocationUpdates(liveCallback)
        liveUpdatesOn = false
        lastLiveFix = null
        lastLiveTrail = null
        lastLiveFailure = null
        AppLogger.log(this, LogCategory.SERVICE, "Buddy live sharing stopped — sent ${liveFixesSent.get()} fixes, " +
            "${liveTrailSent.get()} trail points, ${liveFailed.get()} failed; mode now=${currentShareMode().wire}")
    }

    private fun onLiveFix(loc: Location) {
        val decision = BuddyLiveRoute.decide(
            state = LiveActivityBus.state.value,
            mode = currentShareMode(),
            movedFromLastFixM = lastLiveFix?.distanceTo(loc),
            movedFromLastTrailM = lastLiveTrail?.distanceTo(loc),
            msSinceLastFix = lastLiveFix?.let { loc.time - it.time } ?: 0L
        )
        if (!decision.writeFix) return
        lastLiveFix = loc
        if (decision.appendTrail) lastLiveTrail = loc
        writeFix(loc, decision.appendTrail)
    }

    /** Absent/unknown -> PING (fail-safe to the privacy-preserving mode). */
    private fun currentShareMode(): BuddyShareMode = BuddyShareMode.fromWire(
        getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
            .getString(BuddyConstants.PREFS_SHARE_MODE_KEY, null)
    )

    private fun writeFix(loc: Location, appendTrail: Boolean) {
        scope.launch {
            val now = System.currentTimeMillis()
            when (val res = repo.writeMyLocation(loc.latitude, loc.longitude, now, appendTrail)) {
                is BuddyResult.Success -> {
                    // Fixes arrive every ~10s, so only failures are logged.
                    lastLiveFailure = null
                    liveFixesSent.incrementAndGet()
                    if (appendTrail) liveTrailSent.incrementAndGet()
                }
                is BuddyResult.Failure -> {
                    // Non-fatal (offline / NoOp). Logged once per reason.
                    if (lastLiveFailure != res.reason) AppLogger.log(this@BuddyLocationService,
                        LogCategory.SERVICE, "Buddy live fix not sent — backend ${res.reason}")
                    lastLiveFailure = res.reason
                    liveFailed.incrementAndGet()
                }
            }
            val share = BuddyPing.writeToShareLink(applicationContext, repo, loc.latitude, loc.longitude, now)
            if (share is BuddyResult.Failure) AppLogger.log(this@BuddyLocationService,
                LogCategory.SERVICE, "Share-link live fix not sent — backend ${share.reason}")
        }
    }

    private fun stopEverything() {
        stopLiveUpdates()
        stopForeground(STOP_FOREGROUND_REMOVE)
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(saverListener)
        stopLiveUpdates()
        scope.cancel()
        AppLogger.log(this, LogCategory.SERVICE, "BuddyLocationService destroyed (stopped/killed)")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ── Permissions ───────────────────────────────────────────────────────────

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    // ── Notification (broadcast-on disclosure, Req 6.2) ─────────────────────────

    private fun buildNotification(): Notification {
        val S = stringsFor(loadLanguage(this))
        val channelId = createChannel(S.buddyChannelName)
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle(S.buddyBroadcastOn)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(openAppPending)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun createChannel(name: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_LOW).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
        return CHANNEL_ID
    }
}
