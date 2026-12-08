package com.example.joggingapp

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.graphics.Bitmap
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Buddy Link controller / state holder. Plain class (not an AndroidX ViewModel — the
 * app has no lifecycle-viewmodel dependency and keeps state in Compose) that owns the
 * Buddy Link UI state and mediates the [BuddyRepository]. Get the process-wide instance
 * with [get] and call [start] once the UI is up. It lives as long as the process, not the
 * screen: a rebuilt screen (rotation, theme change, closing and reopening) must not drop a
 * run-together invite in flight, because a received signal is deleted from the server.
 * (Named Controller to avoid clashing with the BuddyLinkState enum in BuddyModels.kt.)
 *
 * The master toggle is persisted locally in prefs so the UI reflects it instantly and
 * offline; the repository is updated when reachable. Enforces CONDITION-1 client-side
 * by deriving `sharing = buddyEnabled && gpsOn`.
 */
class BuddyLinkController(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
    private val repo: BuddyRepository = BuddyRepositoryProvider.get(appContext)
    private val scope = CoroutineScope(SupervisorJob())
    /** Walk-only share switch-offs under way (also the lock for that list), see restoreRunShare. */
    private val restoresInFlight = HashSet<String>()
    /** inviteId → fellow invitees seen accepting it (they may accept before I do). Last few only. */
    private val groupAccepts = LinkedHashMap<String, Set<String>>()

    // ── Observable UI state (Compose mutableState) ──────────────────────────────
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false)); private set
    var appId by mutableStateOf<String?>(BuddyIdentity.getId(appContext)); private set
    var gpsOn by mutableStateOf(false); private set
    var deleteDataFailed by mutableStateOf(false); private set
    var backendAvailable by mutableStateOf(false); private set
    var buddies by mutableStateOf<List<BuddyView>>(emptyList()); private set
    /**
     * Compose-observable liveness tick. Holds the current wall-clock time in millis and
     * is bumped every [LIVENESS_TICK_MS] by a coroutine started in [beginObserving] and
     * cancelled in [disable]/[dispose] (tied to the same lifecycle as the Firestore
     * listeners, so it never leaks and stops when the controller stops observing).
     *
     * Because [BuddyView.isLiveNow] is a function of wall-clock time — a value Compose
     * cannot observe directly — any derived "is this buddy live?" read must touch this
     * state to be re-evaluated as time passes AND as the separate user/location
     * emissions land. Reading it inside [primaryBuddyView]/[isBuddyLive] subscribes the
     * caller, so the map and the buddy list refresh within one tick of a buddy going
     * live, with no swipe/restart. The value IS a timestamp, so it's also passed
     * straight to isLiveNow(nowMs) — reactive and correct at once.
     */
    var livenessTick by mutableStateOf(System.currentTimeMillis()); private set
    var pending by mutableStateOf<List<BuddyLink>>(emptyList()); private set
    var blocked by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var watchers by mutableStateOf<List<BuddyUser>>(emptyList()); private set
    /** Sparse breadcrumb trails of the live buddies in Route mode, by App ID (7-day window). */
    val buddyTrails = mutableStateMapOf<String, List<BuddyTrailPoint>>()
    /** Whether the user has opted to show the buddy's history trail on the map (Req 5b). */
    var showHistory by mutableStateOf(false); private set

    /**
     * Persisted sharer location-sharing mode; PING by default (design §3). Single
     * source of truth for write-gating (the service reads the same prefs key). Persists
     * across Buddy Link enable/disable — only [deleteAllData] resets it.
     */
    var shareMode by mutableStateOf(
        BuddyShareMode.fromWire(prefs.getString(BuddyConstants.PREFS_SHARE_MODE_KEY, null))
    ); private set

    /** Raised once each time Buddy Link is enabled while mode == ROUTE, so the UI can re-alert (req 5b). */
    var routeActiveAlertPending by mutableStateOf(false); private set
    fun consumeRouteActiveAlert() { routeActiveAlertPending = false }

    /**
     * The trail to draw on the map for a live buddy: their current route by default (so a shared
     * activity needs no extra tap), or everything loaded when the user has opted into "History".
     */
    fun visibleTrailFor(appId: String): List<BuddyTrailPoint> {
        val trail = buddyTrails[appId].orEmpty()
        val since = runTogetherStartedAt
        return when {
            showHistory -> trail
            // Walking together: just the part walked together, as the invite promised.
            appId in runPartners && since > 0L -> runPartnerPointsSince(appId, since)
            else -> BuddyLiveRoute.currentSegment(trail, livenessTick)
        }
    }

    /** Toggle the buddy history trail overlay (task 6.4). */
    fun toggleHistory() { showHistory = !showHistory }

    /** Switch to ROUTE (called only AFTER the consent dialog is confirmed, §6). */
    fun enableRouteMode() { applyShareMode(BuddyShareMode.ROUTE) }

    /** Switch back to PING. Stops NEW trail writes; does NOT delete already-written points (§4). */
    fun disableRouteMode() { applyShareMode(BuddyShareMode.PING) }

    // Renamed from setShareMode to avoid a JVM signature clash with the auto-generated
    // setter for `var shareMode` (both would be setShareMode(BuddyShareMode)).
    private fun applyShareMode(mode: BuddyShareMode) {
        if (shareMode == mode) return
        shareMode = mode
        // Any explicit change makes the mode permanent, so it clears the this-run-only marker.
        prefs.edit().putString(BuddyConstants.PREFS_SHARE_MODE_KEY, mode.wire)
            .remove(BuddyConstants.PREFS_RUN_ROUTE_TEMPORARY).apply()
        AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link share mode -> ${mode.wire}")
        scope.launch { repo.updateMyUser(shareMode = mode) }
    }

    /** Whether accepted buddies may see my profile picture. Off until switched on. */
    var showPhoto by mutableStateOf(prefs.getBoolean(KEY_SHOW_PHOTO, false)); private set

    fun applyShowPhoto(on: Boolean) {
        showPhoto = on
        prefs.edit().putBoolean(KEY_SHOW_PHOTO, on).apply()
        AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link picture sharing ${if (on) "on" else "off"}")
        syncPhoto(removeIfOff = true)
    }

    // ── Username (public / private) ─────────────────────────────────────────────

    /** My claimed username and whether it can be searched; null until the server has said. */
    var username by mutableStateOf<MyUsername?>(null); private set

    fun loadUsername() = scope.launch {
        val result = withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.myUsername() }
        if (result is BuddyResult.Success) username = result.value
    }

    fun goPublic(name: String, onResult: (BuddyResult<Unit>?) -> Unit) = scope.launch {
        val result = withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.goPublic(name, pictureToShow(), statsToShow()) }
        if (result is BuddyResult.Success) {
            username = MyUsername(Usernames.clean(name), isPublic = true)
            AppLogger.log(appContext, LogCategory.PROFILE, "Username search: public")
        }
        onResult(result)
    }

    fun goPrivate(onResult: (BuddyResult<Unit>?) -> Unit) = scope.launch {
        val result = withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.goPrivate() }
        if (result is BuddyResult.Success) {
            username = username?.copy(isPublic = false)
            AppLogger.log(appContext, LogCategory.PROFILE, "Username search: private")
        }
        onResult(result)
    }

    /** Looking someone up sends them nothing. A null result means it timed out. */
    fun findUser(name: String, onResult: (BuddyResult<PublicProfile?>?) -> Unit) = scope.launch {
        onResult(withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.findPublicUser(name) })
    }

    /** Uploads the current picture (or removes it) after it, or the switch, changes. */
    fun syncPhoto(removeIfOff: Boolean = false) {
        if (!enabled) return
        // Every time, so a public profile never keeps a picture the switch has since hidden.
        scope.launch { repo.refreshPublicProfile(pictureToShow(), statsToShow()) }
        if (!showPhoto && !removeIfOff) return
        scope.launch {
            val thumbnail = pictureToShow()
            val result = repo.setMyPhoto(thumbnail)
            AppLogger.log(appContext, LogCategory.SERVICE, "Buddy picture sync: ${result::class.simpleName}")
        }
    }

    /** Whether a search shows my stats badge. Off until switched on. */
    var showStats by mutableStateOf(prefs.getBoolean(KEY_SHOW_STATS, false)); private set

    /** Switches the badge and tells the server; a failed switch-on is undone and reported. */
    fun applyShowStats(on: Boolean, onResult: (Boolean) -> Unit) {
        saveShowStats(on)
        scope.launch {
            val result = withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.refreshPublicProfile(pictureToShow(), statsToShow()) }
            val sent = result is BuddyResult.Success
            // A failed switch-on stays off. SECURITY (audit run-4): a failed switch-off is
            // remembered and retried (app start, next activity) until the numbers are gone.
            if (!sent && on) saveShowStats(false)
            if (!on) prefs.edit().putBoolean(KEY_STATS_REMOVAL_PENDING, !sent).apply()
            AppLogger.log(appContext, LogCategory.PROFILE, "Stats badge ${if (on) "on" else "off"}, sent=$sent")
            onResult(sent)
        }
    }

    private fun saveShowStats(on: Boolean) {
        showStats = on
        prefs.edit().putBoolean(KEY_SHOW_STATS, on).apply()
    }

    /** Keeps the badge up to date after activities are saved or removed. */
    fun refreshStats() {
        if (enabled && showStats) scope.launch { repo.refreshPublicProfile(pictureToShow(), statsToShow()) }
        else retryStatsRemoval()
    }

    /** Removes the badge numbers from my public profile if an earlier switch-off didn't get through. */
    private fun retryStatsRemoval() {
        if (!enabled || showStats || !prefs.getBoolean(KEY_STATS_REMOVAL_PENDING, false)) return
        scope.launch {
            val sent = repo.refreshPublicProfile(pictureToShow(), null) is BuddyResult.Success
            AppLogger.log(appContext, LogCategory.PROFILE, "Stats badge removal retried, sent=$sent")
            if (sent && !showStats) prefs.edit().putBoolean(KEY_STATS_REMOVAL_PENDING, false).apply()
        }
    }

    private suspend fun statsToShow(): BadgeStats? =
        if (showStats) withContext(Dispatchers.IO) { badgeStats(RouteStorage.loadRoutes(appContext)) } else null

    /** The picture others may see, on buddies' maps and in search: none while the switch is off. */
    private suspend fun pictureToShow(): String? =
        if (showPhoto) withContext(Dispatchers.IO) { ProfilePhoto.thumbnail(appContext) } else null

    /** Every listed buddy's picture by App ID, for the buddy rows and pages (V1.76). */
    val buddyPhotos = mutableStateMapOf<String, Bitmap?>()
    private val buddyPhotoJobs = mutableMapOf<String, Job>()

    /** One picture listener per listed buddy: new buddies get one, gone ones are dropped. */
    private fun refreshBuddyPhotos() {
        val ids = buddies.map { it.user.appId }.toSet()
        (buddyPhotoJobs.keys - ids).forEach { id ->
            buddyPhotoJobs.remove(id)?.cancel(); buddyPhotos.remove(id)
        }
        (ids - buddyPhotoJobs.keys).forEach { id ->
            buddyPhotoJobs[id] = repo.observeBuddyPhoto(id)
                .onEach { buddyPhotos[id] = it?.let(ProfilePhoto::decode) }
                .launchIn(scope)
        }
    }

    private fun clearBuddyPhotos() {
        buddyPhotoJobs.values.forEach { it.cancel() }; buddyPhotoJobs.clear(); buddyPhotos.clear()
    }

    /** True while [view]'s position is recent enough to count as live GPS. */
    fun isGpsActive(view: BuddyView): Boolean =
        view.location?.let { livenessTick - it.at < BuddyConstants.GPS_ACTIVE_MS } == true

    /** Derived: am I currently sharing? (mutual-on gate, CONDITION-1 — my side.) */
    val sharing: Boolean get() = enabled && gpsOn

    /** True when at least one buddy can currently see me (drives the eye indicator). */
    val hasWatchers: Boolean get() = sharing &&
        watchers.any { w -> buddies.any { it.user.appId == w.appId && it.bothShare } }

    /** My position is visible to someone: a buddy switched on both ways, or a web link. */
    val visibleToSomeone: Boolean get() = sharing &&
        (activeBuddies.any { it.bothShare } || activeShare != null)

    /** The per-buddy switch. */
    fun setShareWith(view: BuddyView, on: Boolean) {
        val link = view.link ?: return
        AppLogger.log(appContext, LogCategory.PROFILE,
            "Buddy Link: sharing with ${buddyShortId(view.user.appId)} switched ${if (on) "on" else "off"}")
        // The user's own choice: no longer undone when a walk together ends.
        forgetRunShare(link.linkId)
        // Opting out of a partner first stops their live route being kept from now on.
        if (!on) dropRunPartner(view.user.appId)
        scope.launch { repo.setShareWith(link.linkId, on) }
    }

    /**
     * Accepted buddies to show in the active list — those I have NOT blocked. Derived
     * reactively from the Compose-observable [buddies] + [blocked] via the pure
     * [BuddyListFilter], so blocking/unblocking moves a buddy between lists within one
     * recomposition. The raw [buddies] (and the transition baseline) stay unfiltered so
     * block fires no false "unlinked" notification.
     */
    val activeBuddies: List<BuddyView>
        get() = BuddyListFilter.activeBuddies(buddies, blocked.keys)

    /** Accepted buddies I HAVE blocked (link preserved), rendered in the Blocked group with their name. */
    val blockedBuddies: List<BuddyView>
        get() = BuddyListFilter.blockedBuddies(buddies, blocked.keys)

    /** Requests waiting for me, leaving out anyone I have blocked. */
    val incomingRequests: List<BuddyLink>
        get() = BuddyListFilter.incomingRequests(pending, blocked.keys)

    /** Blocked people with no accepted link: strangers, or buddies since removed. */
    val blockedOnlyIds: List<String>
        get() = blocked.keys.filter { id -> buddies.none { it.user.appId == id } }

    /**
     * The buddies to show on the home map: every one currently live (mutually sharing + a fix
     * newer than 15 min), the people I'm walking with first. Empty draws no buddy at all.
     */
    val liveBuddyViews: List<BuddyView> get() =
        buddies.filter { it.isLiveNow(livenessTick) }.sortedBy { if (it.user.appId in runPartners) 0 else 1 }

    /** The first of [liveBuddyViews], for the places that show a single buddy. */
    val primaryBuddyView: BuddyView? get() = liveBuddyViews.firstOrNull()

    /** Buddies I could invite to walk together: any I haven't blocked. Sharing isn't needed. */
    val invitableBuddies: List<BuddyView>
        get() = activeBuddies

    /**
     * Tick-driven liveness check for the buddy list rows. Reads [livenessTick] so the
     * calling composable re-evaluates on every tick (and on each buddies emission),
     * then checks liveness at that instant. The tick IS a current-millis snapshot, so
     * passing it as nowMs to [BuddyView.isLiveNow] is both reactive and correct.
     */
    fun isBuddyLive(view: BuddyView): Boolean = view.isLiveNow(livenessTick)

    // Separate from [observing]: [started] guards the one-time launch entry so the
    // DisposableEffect only kicks the session once, while [observing] guards whether
    // listeners are currently attached (so enable/re-enable can re-attach cleanly).
    private var started = false
    private var observing = false

    /** Begin observing the repository on app launch. Safe to call once per composition. */
    fun start() {
        if (started) return
        started = true
        observeRunRouteLifetime()
        observeActivityForSharing()
        if (!enabled) return   // nothing to observe until enabled
        ensureSession()
        refreshSharingOnLaunch()   // FR6: assert sharing on launch (belt-and-suspenders)
    }

    /** Live sharing runs only while an activity is on: start the service when one begins. */
    private fun observeActivityForSharing() {
        LiveActivityBus.state
            .map { it != LiveActivityState.IDLE }
            .distinctUntilChanged()
            .onEach { active -> if (active) applySharingState() }
            .launchIn(scope)
    }

    private var lastOpenPingAt = 0L

    /** One ping when the app comes on screen, so buddies see where I am without GPS staying on. */
    fun onAppOpened() {
        if (!enabled || LiveActivityBus.state.value != LiveActivityState.IDLE) return
        val now = System.currentTimeMillis()
        if (now - lastOpenPingAt < OPEN_PING_MIN_INTERVAL_MS) return
        lastOpenPingAt = now
        scope.launch { pingBuddies("app opened") }
    }

    private suspend fun pingBuddies(reason: String): Boolean {
        val id = appId ?: return false
        val (lat, lon) = BuddyPing.currentFix(appContext, reason) ?: return false
        if (!enabled) return false
        repo.ensureSession(id)
        val result = repo.writeMyLocation(lat, lon, System.currentTimeMillis(), false)
        AppLogger.log(appContext, LogCategory.SERVICE, "Buddy ping ($reason): ${result::class.simpleName}")
        return result is BuddyResult.Success
    }

    private var lastOnDemandFixAt = 0L

    /** A buddy asked where I am: answer with one fix, only while the app is open or recording. */
    private fun answerLocationRequests(requesters: List<String>) {
        if (requesters.isEmpty()) return
        val recording = LiveActivityBus.state.value != LiveActivityState.IDLE
        if (!AppForeground.isForeground && !recording) return
        val now = System.currentTimeMillis()
        if (now - lastOnDemandFixAt < BuddyConstants.ON_DEMAND_RESPONSE_MIN_INTERVAL_MS) return
        lastOnDemandFixAt = now
        scope.launch {
            if (pingBuddies("on-demand")) BuddyNotifier.notifyLocationShared(appContext)
        }
    }

    /** Sends one fix to the live web link. [onResult] gets false if nothing was sent. */
    fun pingShareLink(onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val fix = BuddyPing.currentFix(appContext, "web link")
            // Offline, a write only returns once back online, so don't leave the user waiting.
            val sent = fix != null && withTimeoutOrNull(BuddyConstants.RUN_SIGNAL_SEND_TIMEOUT_MS) {
                BuddyPing.writeToShareLink(appContext, repo, fix.first, fix.second, System.currentTimeMillis())
            } is BuddyResult.Success
            AppLogger.log(appContext, LogCategory.SERVICE, "Web link ping ${if (sent) "sent" else "not sent"}")
            onResult(sent)
        }
    }

    /**
     * Belt-and-suspenders launch-time sharing assertion (FR6). On a fresh process launch
     * with Buddy Link on, assert `sharing` to the backend and (re)apply the broadcast
     * service state immediately, rather than waiting for the foreground GPS poll's first
     * tick. Mirrors the MainActivity poll's gate (`providerOn && hasFine()`) using the
     * controller's own [appContext]. Idempotent: [updateGpsState] early-returns when the
     * value is unchanged, so this does not double-start the service with the poll that
     * follows a few seconds later.
     *
     * The dominant staleness case — a fully killed/backgrounded app with no open at all —
     * is explicitly NOT solved here (needs BOOT_COMPLETED/WorkManager/FCM) and remains
     * out of scope; the tap-to-locate reason strings keep that case honest.
     */
    private fun refreshSharingOnLaunch() {
        val (providerOn, fine) = readGpsState()
        updateGpsState(providerOn && fine)
    }

    /** (location switched on, fine-location permission granted) right now. */
    private fun readGpsState(): Pair<Boolean, Boolean> {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE)
            as? android.location.LocationManager
        val providerOn = try {
            lm != null && (androidx.core.location.LocationManagerCompat.isLocationEnabled(lm) ||
                lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER))
        } catch (_: Exception) {
            false
        }
        val fine = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return providerOn to fine
    }

    /**
     * 2026-11-25: the GPS-state poll lives here, not in a screen, so it keeps running whatever
     * the UI shows (a UI-bound poll left sharing OFF for 15 min after one bad reading, which
     * froze the buddy's position: the rules hide it unless BOTH sides share). Turning sharing
     * OFF needs [GPS_OFF_READINGS] off readings in a row; turning it ON is immediate.
     */
    private var gpsPollJob: Job? = null
    private var gpsOffStreak = 0
    private fun startGpsPoll() {
        if (gpsPollJob != null) return
        gpsPollJob = scope.launch {
            while (true) {
                val (providerOn, fine) = readGpsState()
                if (providerOn && fine) {
                    gpsOffStreak = 0
                    updateGpsState(true)
                } else if (gpsOn) {
                    gpsOffStreak++
                    if (gpsOffStreak >= GPS_OFF_READINGS) {
                        AppLogger.log(appContext, LogCategory.SERVICE,
                            "Buddy GPS state off for $gpsOffStreak readings — locationOn=$providerOn finePermission=$fine")
                        updateGpsState(false)
                    }
                }
                delay(GPS_POLL_MS)
            }
        }
    }

    /**
     * Single idempotent entry point that establishes the backend session (with bounded
     * retry) and attaches the Firestore listeners. Shared by [start] (launch) and
     * [enableConfirmed] (consent completion) so enabling Buddy Link begins the live
     * session IMMEDIATELY — no app restart required. Safe to call repeatedly:
     * [beginObserving] early-returns while already observing.
     */
    private fun ensureSession(displayName: String? = null) {
        // V1.58: provisioning is now UNCONDITIONAL. Whenever Buddy Link is enabled we
        // ALWAYS run ensureSessionWithRetry(id) BEFORE attaching listeners — even when a
        // cached anon session already exists (needsSession()==false). ensureSession
        // reuses the existing anon session (no forced new sign-in, no loop) and only
        // re-runs the idempotent subdoc set-merge, so a returning / pre-V1.52 device
        // backfills users/{appId}/private/self before any owner-gated buddy read/write —
        // the migration hole that caused PERMISSION_DENIED. Off the main thread on scope.
        // NoOp backend returns an inert Failure and shouldRetry stops the loop.
        val id = appId
        if (id != null) {
            scope.launch {
                // Publish my state BEFORE attaching listeners. The rules deny location reads
                // until my `sharing` is true, and the earlier write in updateGpsState can
                // fail if it beats the session. shareMode gates the buddy's trail read.
                if (ensureSessionWithRetry(id) && enabled) {
                    repo.updateMyUser(
                        displayName = displayName, buddyEnabled = true, gpsOn = gpsOn,
                        sharing = sharing, shareMode = shareMode
                    )
                    pruneOldTrail()
                    syncPhoto()
                    // A name is only passed when Buddy Link was just switched on: ping now,
                    // so buddies see me without waiting for the app to be reopened.
                    if (displayName != null) launch { pingBuddies("switched on") }
                }
                if (enabled) beginObserving()
            }
        } else {
            beginObserving()
        }
    }

    /** Enforces the retention promise here: the Firestore TTL policy isn't relied on. */
    private fun pruneOldTrail() {
        scope.launch {
            val old = repo.pruneMyLocation(System.currentTimeMillis() - BuddyConstants.LOCATION_RETENTION_MS)
            if (old is BuddyResult.Success && old.value) {
                AppLogger.log(appContext, LogCategory.PROFILE, "Buddy last position removed: over a day old")
            }
            val cutoff = System.currentTimeMillis() - BuddyConstants.RETENTION_MS
            when (val r = repo.pruneMyTrail(cutoff)) {
                is BuddyResult.Success -> if (r.value > 0) {
                    AppLogger.log(appContext, LogCategory.PROFILE, "Buddy trail pruned: ${r.value} old points")
                }
                is BuddyResult.Failure ->
                    AppLogger.log(appContext, LogCategory.ERROR, "Buddy trail prune failed: ${r.reason}")
            }
        }
    }

    /**
     * Calls [BuddyRepository.ensureSession] up to [BuddySessionRetry.MAX_ATTEMPTS] times
     * with a growing delay. Suspends (never blocks the UI). Returns true on success.
     */
    private suspend fun ensureSessionWithRetry(startId: String): Boolean {
        var id = startId
        var attempt = 1
        while (true) {
            val ok = repo.ensureSession(id) is BuddyResult.Success
            if (ok) {
                AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link session established (attempt $attempt)")
                return true
            }
            // A restored ID the server refused (no/old recovery key) is replaced with a fresh
            // one by the repository. Switch to it and try again straight away, once.
            val current = BuddyIdentity.getId(appContext)
            if (current != null && current != id) {
                AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link switched to a new identity after a refused restore")
                id = current
                appId = current
                continue
            }
            AppLogger.log(appContext, LogCategory.ERROR, "Buddy Link session attempt $attempt failed")
            if (!BuddySessionRetry.shouldRetry(attempt, ok, repo.needsSession())) return false
            delay(BuddySessionRetry.delayAfterAttemptMs(attempt))
            attempt++
        }
    }

    // One trail listener per live Route-mode buddy, with the "since" it was opened for, so a
    // buddy is only re-subscribed when that changes.
    private val trailJobs = mutableMapOf<String, Pair<Long, Job>>()

    // Previous-snapshot baselines used to detect *transitions* between Firestore
    // emissions so we notify once per event (Req 7). Null until the first emission,
    // so the initial load never fires a notification for pre-existing state.
    // Pending is tracked as linkId -> reqCount so we can honour the "≤2 alerts / 24h"
    // cap (Req 3.8): a re-request bumps reqCount, and we alert only while within the cap.
    private var prevPendingCounts: Map<String, Int>? = null
    private var prevBuddyIds: Set<String>? = null
    // Baseline of currently-online (live) buddy appIds, used to fire a one-shot
    // "buddy came online" notification only on a genuine offline->online transition.
    // Null until the first emission so the initial snapshot never alerts.
    private var prevOnlineIds: Set<String>? = null

    // Jobs for the attached listeners, so [disable] can cancel them and a later
    // re-enable re-attaches a fresh set rather than doubling up.
    private val observeJobs = ArrayList<Job>()

    // The liveness-tick coroutine. Started alongside the listeners in [beginObserving]
    // and cancelled in [disable]/[dispose] so it shares the listeners' lifecycle and
    // never outlives the observing session. Guarded (null) so a re-observe doesn't
    // start a second ticker.
    private var livenessTickJob: Job? = null

    /** When my account was created, for "Member since" in my profile. 0 while unknown or off. */
    var memberSince by mutableStateOf(0L); private set

    private fun beginObserving() {
        if (observing) return   // already attached — avoid duplicate listeners/diffs
        observing = true
        observeJobs += scope.launch { memberSince = repo.myMemberSince() }
        retryStatsRemoval()
        observeJobs += repo.observeAvailability().onEach { backendAvailable = it }.launchIn(scope)
        observeJobs += repo.observeBuddies().onEach {
            detectBuddyTransitions(it)
            buddies = it
            retryLeftoverRunShares()
            // Sharing switches on just after both agree, so only a switch-off after that drops
            // a partner (the others carry on).
            runPartners.keys.forEach { id ->
                it.firstOrNull { b -> b.user.appId == id }?.let { p ->
                    if (p.bothShare) runPartnerShareSeen = runPartnerShareSeen + id
                    else if (id in runPartnerShareSeen) dropRunPartner(id)
                }
            }
            refreshTrailSubscription()
            refreshBuddyPhotos()
        }.launchIn(scope)
        observeJobs += repo.observePendingRequests().onEach {
            detectPendingTransitions(it)
            pending = it
        }.launchIn(scope)
        observeJobs += repo.observeBlocked().onEach { blocked = it }.launchIn(scope)
        observeJobs += repo.observeWatchers().onEach { watchers = it }.launchIn(scope)
        // Live Cheer (S1)
        observeJobs += repo.observeCheers().onEach { handleIncomingCheers(it) }.launchIn(scope)
        observeJobs += repo.observeRunSignals().onEach { handleRunSignals(it) }.launchIn(scope)
        observeJobs += repo.observeLocationRequests().onEach { answerLocationRequests(it) }.launchIn(scope)
        // Liveness ticker: bump the Compose-observable tick every few seconds so the
        // time-based isLiveNow() reads in primaryBuddyView/isBuddyLive re-evaluate as
        // time passes (and after later partial emissions), making the map + buddy list
        // refresh reactively. Tied to this observing session's lifecycle (cancelled in
        // disable()/dispose()) so it can't leak. Only re-reads in-memory state — not a
        // network poll; the Firestore listeners above remain push-based.
        startGpsPoll()
        if (livenessTickJob == null) {
            livenessTickJob = scope.launch {
                while (true) {
                    delay(LIVENESS_TICK_MS)
                    livenessTick = System.currentTimeMillis()
                }
            }
        }
        // Store the FCM token for future server-side push (best-effort, non-blocking).
        scope.launch { repo.refreshFcmToken() }
    }

    /**
     * Fire a notification for an incoming link request (Req 7.1), honouring the
     * frequency rule (Req 3.8): a given pending request may raise at most
     * [BuddyConstants.REQUEST_ALERT_MAX_PER_24H] alerts within its 24h window. A new
     * request alerts; a re-request (same linkId, bumped reqCount) alerts again only
     * while still within the cap. Beyond the cap the request stays visible in the
     * pending list but no longer alerts.
     */
    private fun detectPendingTransitions(newPending: List<BuddyLink>) {
        BuddyTransitions.pendingEvents(prevPendingCounts, newPending).forEach { ev ->
            if (ev is BuddyTransitions.Event.RequestReceived && mayAlertRequest(ev.link.linkId)) {
                BuddyNotifier.notifyRequestReceived(
                    appContext, linkId = ev.link.linkId, fromName = ev.link.fromName
                )
            }
        }
        prevPendingCounts = BuddyTransitions.pendingSnapshot(newPending)
    }

    private fun mayAlertRequest(linkId: String): Boolean = mayAlertRequest(appContext, linkId)

    /**
     * Fire notifications when the accepted-buddy set changes (Req 7.2, 7.4):
     *  - a buddy that appeared → a request was accepted;
     *  - a buddy that vanished → they unlinked / stopped sharing.
     */
    private fun detectBuddyTransitions(newBuddies: List<BuddyView>) {
        BuddyTransitions.buddyEvents(prevBuddyIds, newBuddies, prevBuddies = buddies).forEach { ev ->
            when (ev) {
                is BuddyTransitions.Event.Accepted -> scope.launch {
                    // Their name loads just after the link does, so give it a moment.
                    delay(NEW_BUDDY_NAME_WAIT_MS)
                    val view = buddies.firstOrNull { it.user.appId == ev.appId } ?: return@launch
                    BuddyNotifier.notifyRequestAccepted(appContext, view.user.displayName.ifBlank { ev.name })
                }
                is BuddyTransitions.Event.Unlinked -> BuddyNotifier.notifyUnlinked(appContext, ev.name)
                else -> {}
            }
        }
        prevBuddyIds = BuddyTransitions.buddySnapshot(newBuddies)
        // A buddy turning THEIR sharing on -> a local "buddy online" notification, but
        // only on a genuine offline->online transition after the baseline (prevOnlineIds
        // null = first emission = silent baseline). The carried-forward snapshot dedupes
        // so a buddy staying online across emissions alerts exactly once.
        BuddyTransitions.onlineEvents(prevOnlineIds, newBuddies).forEach { ev ->
            if (ev is BuddyTransitions.Event.CameOnline) BuddyNotifier.notifyBuddyOnline(appContext, ev.name, ev.appId)
        }
        prevOnlineIds = BuddyTransitions.onlineSnapshot(newBuddies)
    }

    /**
     * (Re)subscribes to the trail of every live buddy in Route mode. The rules only allow that
     * read in ROUTE mode, so a buddy switching to ROUTE subscribes here and switching back
     * clears their trail.
     */
    private fun refreshTrailSubscription() {
        // Only what was recorded since both switched on. Resubscribes if that time changes.
        val wanted = liveBuddyViews.filter { it.user.shareMode == BuddyShareMode.ROUTE }
            .associate { v -> v.user.appId to maxOf(v.link?.shareA ?: 0L, v.link?.shareB ?: 0L) }
        trailJobs.keys.toList().forEach { id ->
            if (wanted[id] != trailJobs[id]?.first) {
                trailJobs.remove(id)?.second?.cancel(); buddyTrails.remove(id)
                if (id in runPartners) runLog("stopped reading ${buddyShortId(id)}'s trail")
            }
        }
        wanted.forEach { (id, since) ->
            if (id in trailJobs) return@forEach
            if (id in runPartners) runLog("reading ${buddyShortId(id)}'s trail")
            trailJobs[id] = since to repo.observeBuddyTrail(id, since).onEach { pts ->
                buddyTrails[id] = pts
                // Kept apart from buddyTrails, which empties when a partner ends first and
                // switches Route back off: their part of the walk must survive until I save.
                if (id in runGroup) {
                    runPartnerTrails = runPartnerTrails +
                        (id to (runPartnerTrails[id].orEmpty() + pts).distinctBy { it.at }.sortedBy { it.at })
                }
            }.launchIn(scope)
        }
    }

    private fun clearTrails() {
        trailJobs.values.forEach { it.second.cancel() }; trailJobs.clear(); buddyTrails.clear()
    }

    /** Report the current device GPS/location-enabled state (drives CONDITION-1). */
    fun updateGpsState(on: Boolean) {
        if (gpsOn == on) return
        gpsOn = on
        scope.launch { repo.updateMyUser(gpsOn = on, sharing = sharing) }
        applySharingState()
    }

    /**
     * Starts [BuddyLocationService] while Buddy Link is on and an activity is running, and
     * stops it when Buddy Link is switched off. It stops itself when the activity ends, and
     * is deliberately not stopped on a lost GPS reading (it could not be restarted from the
     * background). Idempotent.
     */
    private fun applySharingState() {
        val intent = Intent(appContext, BuddyLocationService::class.java)
        if (enabled && LiveActivityBus.state.value != LiveActivityState.IDLE) {
            intent.action = BuddyLocationService.ACTION_START
            AppLogger.log(appContext, LogCategory.SERVICE, "Buddy sharing ON — starting BuddyLocationService")
            try { ContextCompat.startForegroundService(appContext, intent) } catch (_: Exception) {}
        } else if (!enabled) {
            intent.action = BuddyLocationService.ACTION_STOP
            AppLogger.log(appContext, LogCategory.SERVICE, "Buddy sharing OFF — stopping BuddyLocationService")
            try { appContext.startService(intent) } catch (_: Exception) {}
        }
    }

    /**
     * Called AFTER the consent + permission flow has succeeded (see the UI flow, G3).
     * Provisions the App ID, opens the backend session, and flips the toggle ON.
     */
    fun enableConfirmed(displayName: String) {
        val id = BuddyIdentity.ensureId(appContext)
        appId = id
        deleteDataFailed = false
        enabled = true
        prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link enabled")
        // Re-alert on EVERY enable while ROUTE is the persisted mode (req 5b): raise a
        // one-shot flag the UI consumes. Set here (not a LaunchedEffect) so it fires once
        // per explicit enable, not on every recomposition.
        if (shareMode == BuddyShareMode.ROUTE) routeActiveAlertPending = true
        // Starts the session through the same path as app launch, so listeners and sharing come
        // up without a restart. The profile, including the name, is written once it succeeds:
        // the rules refuse a brand-new identity's profile before then.
        ensureSession(displayName)
        applySharingState()   // start the location foreground service when CONDITION-1 holds
    }

    /** Turns Buddy Link OFF: stops sharing immediately (Req 1.6). */
    fun disable() {
        restoreRunRoute()
        scope.launch { repo.updateMyUser(buddyEnabled = false, sharing = false) }
        stopLocally()
    }

    /** Stops sharing and clears local state, without writing anything to the backend. */
    private fun stopLocally() {
        enabled = false
        prefs.edit().putBoolean(KEY_ENABLED, false).apply()
        AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link disabled")
        // Cancel the attached listeners and reset the observing flag so a later
        // re-enable re-attaches a fresh set (no duplicate listeners / doubled diffs).
        observeJobs.forEach { it.cancel() }; observeJobs.clear(); observing = false
        livenessTickJob?.cancel(); livenessTickJob = null
        gpsPollJob?.cancel(); gpsPollJob = null; gpsOffStreak = 0
        memberSince = 0L
        // Clear observed lists so the UI doesn't show stale buddies while off.
        buddies = emptyList(); pending = emptyList(); watchers = emptyList()
        clearTrails()
        clearBuddyPhotos()
        prevPendingCounts = null; prevBuddyIds = null; prevOnlineIds = null
        lastOnDemandRequestAt = emptyMap()
        // Live Cheer (S1) state reset alongside the rest.
        lastCheerSentAt = emptyMap(); cheersSentToday.clear(); cheerDayStart = 0L
        saveCheersToShow(emptyMap()); seenCheerIds = emptySet()
        resetRunTogether()
        showHistory = false
        applySharingState()   // sharing is now false -> stops the broadcast service
    }

    // ── Actions (fire-and-forget; failures surface via backendAvailable/status) ──
    fun requestLink(
        targetAppId: String,
        fromName: String? = null,
        onResult: (BuddyResult<Unit>) -> Unit = {}
    ) = scope.launch { onResult(repo.requestLink(targetAppId, fromName)) }
    /**
     * Accepts an opened invite from [fromAppId]: accepts the inviter's pending request
     * if one exists (CONNECTED), otherwise sends a request back (REQUEST_SENT).
     */
    fun acceptInvite(
        fromAppId: String,
        fromName: String? = null,
        onResult: (BuddyResult<InviteOutcome>) -> Unit = {}
    ) = scope.launch { onResult(repo.acceptInvite(fromAppId, fromName)) }
    fun accept(linkId: String) = scope.launch { repo.acceptLink(linkId) }
    fun decline(linkId: String) = scope.launch { repo.declineLink(linkId) }
    fun remove(linkId: String) = scope.launch { repo.removeLink(linkId) }
    /** Blocks, and removes any request from them that is still waiting. */
    fun block(appId: String, name: String) = scope.launch {
        val waiting = pending.filter { it.a == appId }
        if (repo.blockUser(appId, name) is BuddyResult.Success) waiting.forEach { repo.removeLink(it.linkId) }
    }

    /**
     * Blocks someone and reports them: the block never depends on the report getting through.
     * The result is the report's; null means it timed out.
     */
    fun reportAndBlock(
        appId: String, name: String, reason: ReportReason, onResult: (BuddyResult<Unit>?) -> Unit
    ) = scope.launch {
        block(appId, name)
        val result = withTimeoutOrNull(USERNAME_TIMEOUT_MS) { repo.reportUser(appId, name, reason) }
        if (result is BuddyResult.Success) {
            AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link: reported a user")
        }
        onResult(result)
    }
    fun unblock(appId: String) = scope.launch { repo.unblockUser(appId) }

    // Per-buddy timestamp of the last on-demand "request location now" call, so the
    // viewer can't spam a broadcaster (client rate-limit, Req 6.1b / G6). Compose state
    // so the button can reflect the cooldown; paired with a UI tick to re-evaluate.
    var lastOnDemandRequestAt by mutableStateOf<Map<String, Long>>(emptyMap()); private set

    /** True if enough time has passed to allow another on-demand request for [buddyAppId]. */
    fun canRequestLocation(buddyAppId: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        BuddyTransitions.canRequestLocation(lastOnDemandRequestAt, buddyAppId, nowMs)

    // ── Live Cheer (S1) ─────────────────────────────────────────────────────────

    /**
     * Cheers not yet seen in the buddy list: sender's App ID → when it arrived. Kept in prefs, as
     * the app may be closed between the notification and the user opening the list.
     */
    var cheersToShow by mutableStateOf(loadCheersToShow()); private set

    /** The buddy card has shown this cheer. A newer one from the same buddy stays. */
    fun cheerShown(appId: String, at: Long) {
        if (cheersToShow[appId] == at) saveCheersToShow(cheersToShow - appId)
    }

    private fun saveCheersToShow(cheers: Map<String, Long>) {
        cheersToShow = cheers
        prefs.edit().putStringSet(KEY_CHEERS_TO_SHOW, cheers.map { "${it.key}@${it.value}" }.toSet()).apply()
    }

    private fun loadCheersToShow(): Map<String, Long> =
        prefs.getStringSet(KEY_CHEERS_TO_SHOW, null).orEmpty().mapNotNull { entry ->
            val at = entry.substringAfterLast('@').toLongOrNull() ?: return@mapNotNull null
            if (System.currentTimeMillis() - at > BuddyConstants.CHEER_RETENTION_MS) null
            else entry.substringBeforeLast('@') to at
        }.toMap()

    // Per-buddy timestamp of the last cheer SENT, feeding the pure CheerRateLimit
    // cooldown. Compose state so the UI can reflect a rate-limited hint.
    var lastCheerSentAt by mutableStateOf<Map<String, Long>>(emptyMap()); private set
    // Per-buddy count of cheers sent in the current day window, feeding the daily cap.
    private val cheersSentToday = mutableMapOf<String, Int>()
    // Epoch-ms start of the current cheer day window; a rollover resets the counts.
    private var cheerDayStart = 0L
    // Cheers already handled, so a repeated emission does not show one twice.
    private var seenCheerIds = emptySet<String>()

    // Cheers shown per sender, for the limit on incoming ones.
    private val lastCheerShownAt = HashMap<String, Long>()
    private val cheersShownToday = HashMap<String, Int>()

    /**
     * Show each new cheer as a notification, plus a circle in their buddy card. There is no push
     * function, so this is the only place a cheer is shown, whether or not the app is on screen.
     * Cheers sent while the app was closed arrive in the first emission and are shown too.
     */
    private fun handleIncomingCheers(list: List<BuddyCheer>) {
        val now = System.currentTimeMillis()
        rollCheerDayIfNeeded(now)
        list.filter { it.id !in seenCheerIds }.forEach { cheer ->
            seenCheerIds = seenCheerIds + cheer.id
            // The sender's app limits cheers, but a modified one may not, so the same limit applies
            // here. The slack is for two cheers arriving closer together than they were sent.
            val decision = CheerRateLimit.decide(
                lastCheerShownAt, cheersShownToday, cheer.fromAppId, now + CHEER_ARRIVAL_SLACK_MS
            )
            AppLogger.log(appContext, LogCategory.NOTIF, "Cheer received from ${buddyShortId(cheer.fromAppId)}: ${decision.reason}")
            if (!decision.allowed) return@forEach
            lastCheerShownAt[cheer.fromAppId] = now
            cheersShownToday[cheer.fromAppId] = (cheersShownToday[cheer.fromAppId] ?: 0) + 1
            // My own buddy list's name first; the sender-written one only before that list loads.
            val name = buddies.firstOrNull { it.user.appId == cheer.fromAppId }?.user?.displayName?.ifBlank { null }
                // Never the sender-written name (audit run-4), as for run invites.
                ?: buddyShortId(cheer.fromAppId)
            saveCheersToShow(cheersToShow + (cheer.fromAppId to now))
            BuddyNotifier.notifyCheerReceived(appContext, name)
        }
    }

    /** Reset the per-day cheer counts when the rolling day window has advanced. */
    private fun rollCheerDayIfNeeded(now: Long) {
        if (now - cheerDayStart >= BuddyConstants.CHEER_RETENTION_MS) {
            cheerDayStart = now
            cheersSentToday.clear()
            cheersShownToday.clear()
        }
    }

    /**
     * Send a Live Cheer to [buddyAppId] (display name [fromName]), rate-limited per
     * buddy. Returns the pure [CheerRateLimit.Decision] so the UI can show a hint; the
     * actual backend write happens fire-and-forget only when the decision is allowed
     * (same low-stakes pattern as [requestBuddyLocation]).
     */
    fun sendCheer(buddyAppId: String, fromName: String): CheerRateLimit.Decision {
        val now = System.currentTimeMillis()
        rollCheerDayIfNeeded(now)
        val decision = CheerRateLimit.decide(lastCheerSentAt, cheersSentToday, buddyAppId, now)
        if (decision.allowed) {
            lastCheerSentAt = lastCheerSentAt + (buddyAppId to now)
            cheersSentToday[buddyAppId] = (cheersSentToday[buddyAppId] ?: 0) + 1
            scope.launch {
                val result = repo.sendCheer(buddyAppId, fromName)
                AppLogger.log(
                    appContext, if (result is BuddyResult.Failure) LogCategory.ERROR else LogCategory.NOTIF,
                    "Cheer to ${buddyShortId(buddyAppId)}: " + if (result is BuddyResult.Failure) "failed, ${result.reason}" else "sent"
                )
            }
        }
        return decision
    }

    // ── Run together ────────────────────────────────────────────────────────────

    /** The invite I sent and am waiting on, or null. */
    var outgoingRun by mutableStateOf<OutgoingRunInvite?>(null); private set
    /** The invite waiting for my answer, or null. */
    var incomingRun by mutableStateOf<RunSignal?>(null); private set
    /** Set when both sides agreed; the UI starts tracking, then calls [consumeRunStart]. */
    var runStart by mutableStateOf<RunStart?>(null); private set
    var runNotice by mutableStateOf<RunNotice?>(null); private set
    fun consumeRunStart() { runStart = null }
    fun consumeRunNotice() { runNotice = null }

    private var outgoingTimeout: Job? = null
    private var incomingTimeout: Job? = null
    private var seenRunSignalIds = emptySet<String>()
    /**
     * The people I'm walking with now, App ID → name, from "agreed" until the activity ends.
     * One for a walk together, several for a multiwalk (V1.77). One who stops sharing leaves.
     */
    var runPartners by mutableStateOf<Map<String, String>>(emptyMap()); private set
    /** Everyone who walked with me in this activity, including any who have left: for saving. */
    private var runGroup = emptyMap<String, String>()
    /** Bumped for each new walk together, so late work from an earlier one can tell it's stale. */
    private var runSession = 0L
    fun isRunPartner(appId: String): Boolean = appId in runPartners
    /** When the joint run started tracking here; 0 before it starts. */
    var runTogetherStartedAt by mutableStateOf(0L); private set
    /**
     * Buddies picked to invite (row, buddy page, home tab or "Start a multiwalk"); the UI shows
     * the send box while this is non-null. Empty means "let me pick".
     */
    var runInviteSelection by mutableStateOf<List<String>?>(null); private set
    fun askToRun(view: BuddyView) = askToRunWith(listOf(view.user.appId))
    fun askToRunWith(appIds: List<String>) { if (outgoingRun == null) runInviteSelection = appIds }
    fun clearRunInviteTarget() { runInviteSelection = null }

    /** A partner's trail points from [sinceMs] on, oldest first. */
    fun runPartnerPointsSince(appId: String, sinceMs: Long): List<BuddyTrailPoint> =
        runPartnerTrails[appId].orEmpty().filter { it.at >= sinceMs }

    /** Every trail point of each partner seen during this walk, oldest first. */
    private var runPartnerTrails by mutableStateOf<Map<String, List<BuddyTrailPoint>>>(emptyMap())

    /**
     * Each partner's route for the activity being saved, empty when this wasn't a walk together
     * or nothing of theirs arrived (V1.71: kept in history; V1.77: every partner).
     */
    fun runPartnerRoutesForSave(): List<PartnerRoute> {
        val since = runTogetherStartedAt
        if (runGroup.isEmpty() || since <= 0L) return emptyList()
        return runGroup.mapNotNull { (id, name) ->
            val pts = runPartnerPointsSince(id, since - RUN_PARTNER_SAVE_SLACK_MS)
            runLog("saving ${buddyShortId(id)}'s route — ${pts.size} points")
            if (pts.size < 2) null else PartnerRoute(id, name, pts.map { Point(it.lat, it.lon, it.at, 0f) })
        }
    }

    /** A walk together was agreed but tracking hasn't started here yet. */
    val runTogetherWaitingToStart: Boolean
        get() = runGroup.isNotEmpty() && runTogetherStartedAt == 0L &&
            LiveActivityBus.state.value == LiveActivityState.IDLE

    /** The user backed out of starting (warning closed, permission refused): end the walk together. */
    fun endWalkTogetherIfNotStarted() {
        if (!runTogetherWaitingToStart) return
        runLog("start backed out — ending the walk together")
        endRunTogether()
    }

    /** Ends the walk together (activity over, or it never started). */
    fun endRunTogether() {
        if (runGroup.isEmpty() && runPartners.isEmpty()) return
        runLog("run together over")
        runRouteDeadline = 0L
        runPartners = emptyMap(); runGroup = emptyMap(); runTogetherStartedAt = 0L
        joinedInviteId = null; waitingGroupBuddies = emptyMap()
        runPartnerShareSeen = emptySet()
        runSession++
        restoreRunShare()
        runPartnerTrails = emptyMap()
        refreshTrailSubscription()
    }

    /**
     * One partner leaves (they, or I, switched sharing off). The others carry on, and what they
     * walked with me so far is still saved with the activity.
     */
    private fun dropRunPartner(appId: String) {
        if (appId !in runPartners) return
        runLog("${buddyShortId(appId)} left the walk together")
        runPartners = runPartners - appId
        runPartnerShareSeen = runPartnerShareSeen - appId
        buddies.firstOrNull { it.user.appId == appId }?.link?.linkId?.let { restoreRunShare(it) }
    }

    // The run hasn't started yet: its first tracking state turns Route on, until this time.
    private var runRouteDeadline = 0L

    /** True while a joint run is starting, so the UI doesn't also ask for Route consent. */
    val runRoutePending: Boolean get() = System.currentTimeMillis() < runRouteDeadline

    /** Invites [buddies] (one, or up to [MULTIWALK_MAX_INVITEES] for a multiwalk) in one go. */
    fun inviteToRun(buddies: List<BuddyView>, activityType: Int, fromName: String) {
        if (outgoingRun != null || buddies.isEmpty()) return
        val invitees = buddies.distinctBy { it.user.appId }.take(MULTIWALK_MAX_INVITEES).map {
            Invitee(it.user.appId, it.user.displayName.ifBlank { buddyShortId(it.user.appId) })
        }
        val invite = OutgoingRunInvite(java.util.UUID.randomUUID().toString(), invitees, activityType)
        // Members learn who else is invited; a single invite carries no list (older rules/apps).
        val group = if (invitees.size > 1) invitees.map { it.appId } + listOfNotNull(appId) else emptyList()
        outgoingRun = invite
        runNotice = null
        runLog("invite created for ${invitees.joinToString { buddyShortId(it.appId) }} — type=$activityType invite=${invite.inviteId.take(8)}")
        outgoingTimeout = scope.launch {
            delay(BuddyConstants.RUN_INVITE_TTL_MS)
            val still = outgoingRun?.takeIf { it.inviteId == invite.inviteId } ?: return@launch
            runLog("invite ${invite.inviteId.take(8)} — no answer from ${still.pending.size}, cancelling for them")
            closeOutgoing()
            runNotice = RunNotice(RunNotice.Kind.NO_ANSWER, still.pending.joinToString { it.name })
            still.pending.forEach { sendRunSignal(it.appId, RunSignalKind.CANCEL, invite.inviteId, activityType) }
        }
        invitees.forEach { invitee ->
            scope.launch {
                // Offline the write only queues, and arrives too late to be shown: report it now.
                val result = withTimeoutOrNull(BuddyConstants.RUN_SIGNAL_SEND_TIMEOUT_MS) {
                    repo.sendRunSignal(invitee.appId, RunSignalKind.INVITE, invite.inviteId, activityType, fromName,
                        MultiwalkGroup.forRecipient(group, invite.inviteId, appId, invitee.appId))
                }
                if (result is BuddyResult.Success) runLog("invite ${invite.inviteId.take(8)} sent to ${buddyShortId(invitee.appId)}")
                else if (outgoingRun?.inviteId == invite.inviteId) {
                    val why = (result as? BuddyResult.Failure)?.reason ?: "timed out"
                    AppLogger.log(appContext, LogCategory.ERROR, "Run-together invite to ${buddyShortId(invitee.appId)} not sent: $why")
                    outgoingRun?.let { updateOutgoing(it.answered(invitee.appId, InviteAnswer.DECLINED)) }
                    runNotice = RunNotice(RunNotice.Kind.SEND_FAILED, invitee.name)
                }
            }
        }
    }

    /** Keeps the invite open while anyone hasn't answered; closes it once all have. */
    private fun updateOutgoing(updated: OutgoingRunInvite) {
        if (updated.finished) closeOutgoing() else outgoingRun = updated
    }

    fun cancelRunInvite() {
        val invite = outgoingRun ?: return
        runLog("invite ${invite.inviteId.take(8)} cancelled by me")
        closeOutgoing()
        invite.pending.forEach { sendRunSignal(it.appId, RunSignalKind.CANCEL, invite.inviteId, invite.activityType) }
    }

    /** [inviteId]: the invite the user was shown, so a newer one can't be accepted by mistake. */
    fun acceptRunInvite(inviteId: String? = null) {
        val invite = incomingRun ?: return
        if (inviteId != null && invite.inviteId != inviteId) {
            runLog("accept ignored: shown invite ${inviteId.take(8)} is no longer the open one")
            return
        }
        runLog("invite ${invite.inviteId.take(8)} accepted by me")
        closeIncoming()
        sendRunSignal(invite.fromAppId, RunSignalKind.ACCEPT, invite.inviteId, invite.activityType)
        // SECURITY (audit run-4): the others in a multiwalk are only walked with (shared with)
        // once they have accepted too. Tell my buddies among them that I'm in; theirs tell me.
        val others = groupBuddies(invite)
        others.keys.forEach { sendRunSignal(it, RunSignalKind.ACCEPT, invite.inviteId, invite.activityType) }
        val alreadyIn = synchronized(groupAccepts) { groupAccepts[invite.inviteId].orEmpty() }
        joinedInviteId = invite.inviteId
        joinedActivityType = invite.activityType
        waitingGroupBuddies = others.filterKeys { it !in alreadyIn }
        beginRunTogether(invite.activityType, mapOf(invite.fromAppId to invite.fromName) + others.filterKeys { it in alreadyIn })
    }

    /** The multiwalk invite I accepted, and those in it (my buddies) not yet seen accepting. */
    private var joinedInviteId: String? = null
    private var joinedActivityType = 0
    private var waitingGroupBuddies = emptyMap<String, String>()

    /**
     * An ACCEPT for an invite that isn't mine: a fellow invitee of a multiwalk saying they're in.
     * Only my buddies (the server only lets buddies signal each other) and only for an invite
     * I was in, so this can't add anyone the invite didn't already name.
     */
    private fun handleGroupAccept(signal: RunSignal, nowMs: Long) {
        if (nowMs - signal.at > 2 * BuddyConstants.RUN_INVITE_TTL_MS) return
        synchronized(groupAccepts) {
            groupAccepts[signal.inviteId] = groupAccepts[signal.inviteId].orEmpty() + signal.fromAppId
            while (groupAccepts.size > 5) groupAccepts.remove(groupAccepts.keys.first())
        }
        if (signal.inviteId != joinedInviteId) return
        val name = waitingGroupBuddies[signal.fromAppId] ?: return
        waitingGroupBuddies = waitingGroupBuddies - signal.fromAppId
        // Join only a walk still under way (or about to start), never start a new one from here.
        if (runGroup.isEmpty() || (runPartners.isEmpty() && !runRoutePending)) return
        runLog("${buddyShortId(signal.fromAppId)} accepted the multiwalk too")
        beginRunTogether(joinedActivityType, mapOf(signal.fromAppId to name))
    }

    /**
     * The other people in a multiwalk invite who are also my buddies: I walk with them too.
     * The rest stay invisible to me (the server only shows buddies to each other).
     */
    private fun groupBuddies(invite: RunSignal): Map<String, String> =
        activeBuddies.asSequence().map { it.user.appId }.distinct()
            .filter { it != appId && it != invite.fromAppId }
            .filter { MultiwalkGroup.contains(invite.group, invite.inviteId, it) }
            .associateWith { trustedBuddyName(it) }

    /** The others in [invite] I'm not buddies with, counted for the invite text. */
    fun strangersIn(invite: RunSignal): Int =
        invite.group.count { it != invite.fromAppId && !MultiwalkGroup.contains(listOf(it), invite.inviteId, appId.orEmpty()) } -
            groupBuddies(invite).size

    /** Names of the others in [invite] who are my buddies. */
    fun buddyNamesIn(invite: RunSignal): List<String> = groupBuddies(invite).values.toList()

    fun declineRunInvite() {
        val invite = incomingRun ?: return
        runLog("invite ${invite.inviteId.take(8)} declined by me")
        closeIncoming()
        sendRunSignal(invite.fromAppId, RunSignalKind.DECLINE, invite.inviteId, invite.activityType)
    }

    private fun handleRunSignals(signals: List<RunSignal>) {
        val now = System.currentTimeMillis()
        signals.filter { it.id !in seenRunSignalIds }.forEach { signal ->
            seenRunSignalIds = seenRunSignalIds + signal.id
            val outgoing = outgoingRun
            if (signal.kind == RunSignalKind.ACCEPT && outgoing?.inviteId != signal.inviteId) {
                runLog("received accept from ${buddyShortId(signal.fromAppId)} for invite ${signal.inviteId.take(8)} (a multiwalk I'm invited to)")
                handleGroupAccept(signal, now)
                return@forEach
            }
            val action = RunTogether.decide(signal, outgoing, incomingRun, now)
            runLog("received ${signal.kind.wire} from ${buddyShortId(signal.fromAppId)} invite=${signal.inviteId.take(8)} " +
                "age=${(now - signal.at) / 1000}s waitingOnMine=${outgoing != null} → $action")
            val inviteeName = outgoing?.invitees?.firstOrNull { it.appId == signal.fromAppId }?.name
                ?: trustedBuddyName(signal.fromAppId)
            when (action) {
                RunTogether.Action.SHOW_INVITE -> showIncomingInvite(signal)
                RunTogether.Action.ACCEPT_CROSSED_INVITE -> {
                    // They invited me while I was inviting them: both have agreed.
                    outgoing?.let { updateOutgoing(it.answered(signal.fromAppId, InviteAnswer.ACCEPTED)) }
                    sendRunSignal(signal.fromAppId, RunSignalKind.ACCEPT, signal.inviteId, signal.activityType)
                    beginRunTogether(outgoing?.activityType ?: signal.activityType, mapOf(signal.fromAppId to inviteeName))
                }
                RunTogether.Action.OUTGOING_ACCEPTED -> if (outgoing != null) {
                    updateOutgoing(outgoing.answered(signal.fromAppId, InviteAnswer.ACCEPTED))
                    if (!AppForeground.isForeground) BuddyNotifier.notifyRunAccepted(appContext, inviteeName)
                    beginRunTogether(outgoing.activityType, mapOf(signal.fromAppId to inviteeName))
                }
                RunTogether.Action.OUTGOING_DECLINED -> if (outgoing != null) {
                    updateOutgoing(outgoing.answered(signal.fromAppId, InviteAnswer.DECLINED))
                    runNotice = RunNotice(RunNotice.Kind.DECLINED, inviteeName)
                }
                RunTogether.Action.INCOMING_CANCELLED -> closeIncoming()
                RunTogether.Action.IGNORE -> Unit
            }
        }
    }

    /**
     * SECURITY (2026-11-25): the name a run-together invite shows comes from MY buddy list,
     * never from the sender-written fromName, so a buddy can't pose as another buddy.
     */
    private fun trustedBuddyName(appId: String): String =
        buddies.firstOrNull { it.user.appId == appId }?.user?.displayName?.ifBlank { null }
            ?: buddyShortId(appId)

    private fun showIncomingInvite(signal: RunSignal) {
        // SECURITY (2026-11-25): an open invite from one buddy is never swapped for another
        // buddy's while the user is looking at it.
        val open = incomingRun
        if (open != null && open.fromAppId != signal.fromAppId) {
            runLog("invite ${signal.inviteId.take(8)} ignored: invite ${open.inviteId.take(8)} from another buddy is open")
            return
        }
        closeIncoming()
        val name = trustedBuddyName(signal.fromAppId)
        incomingRun = signal.copy(fromName = name)
        val background = !AppForeground.isForeground
        if (background) BuddyNotifier.notifyRunInvite(appContext, name, signal.activityType)
        runLog("invite ${signal.inviteId.take(8)} shown " + (if (background) "as a notification" else "in the app") +
            if (signal.group.isNotEmpty()) " (multiwalk of ${signal.group.size})" else "")
        incomingTimeout = scope.launch {
            delay(BuddyConstants.RUN_INVITE_TTL_MS)
            if (incomingRun?.id == signal.id) {
                runLog("invite ${signal.inviteId.take(8)} expired unanswered")
                incomingRun = null
            }
        }
    }

    private fun closeOutgoing() {
        outgoingTimeout?.cancel(); outgoingTimeout = null
        outgoingRun = null
    }

    private fun closeIncoming() {
        incomingTimeout?.cancel(); incomingTimeout = null
        incomingRun = null
    }

    private fun sendRunSignal(buddyAppId: String, kind: RunSignalKind, inviteId: String, activityType: Int) {
        scope.launch {
            val result = repo.sendRunSignal(buddyAppId, kind, inviteId, activityType, null)
            if (result is BuddyResult.Success) runLog("${kind.wire} sent for invite ${inviteId.take(8)}")
            if (result is BuddyResult.Failure) {
                AppLogger.log(appContext, LogCategory.ERROR, "Run-together ${kind.wire} not sent: ${result.reason}")
            }
        }
    }

    /**
     * Agreement reached with [partners]. The first agreement starts the walk together (and the
     * tracking); a later one, in a multiwalk, adds people to the walk already under way.
     */
    private fun beginRunTogether(activityType: Int, partners: Map<String, String>) {
        val now = System.currentTimeMillis()
        val joining = runPartners.isNotEmpty() || runRoutePending
        if (!joining) {
            runSession++
            runTogetherStartedAt = 0L
            runGroup = emptyMap()
            runPartnerTrails = emptyMap()
            runPartnerShareSeen = emptySet()
        }
        partners.forEach { (id, name) ->
            val shown = name.ifBlank { buddyShortId(id) }
            runPartners = runPartners + (id to shown)
            runGroup = runGroup + (id to shown)
            turnOnRunShare(id)
        }
        refreshTrailSubscription()
        if (joining) {
            runLog("${partners.keys.joinToString { buddyShortId(it) }} joined the walk together")
            return
        }
        if (LiveActivityBus.state.value == LiveActivityState.IDLE) {
            runLog("agreed — asking the app to start tracking (type=$activityType)")
            runRouteDeadline = now + 2 * BuddyConstants.RUN_INVITE_TTL_MS
            runStart = RunStart(activityType, now)
            // SECURITY (audit run-4): if tracking never starts (power-saving warning closed,
            // location permission refused...), the walk-only sharing must not stay on.
            val session = runSession
            scope.launch {
                delay(runRouteDeadline - now)
                if (session == runSession && runTogetherWaitingToStart) {
                    runLog("tracking never started — ending the walk together")
                    endRunTogether()
                }
            }
        } else {
            runLog("agreed — already tracking, sharing Route for this run")
            runTogetherStartedAt = now
            turnOnRunRoute()   // already tracking: nothing to start, just share the route
        }
    }

    /** Partners whose two share switches were both seen on during this walk together. */
    private var runPartnerShareSeen = emptySet<String>()

    /** Link IDs whose share switch is on only for the current walk together (also the old key). */
    private fun tempShares(): Set<String> =
        prefs.getStringSet(BuddyConstants.PREFS_RUN_SHARES_TEMPORARY, null).orEmpty() +
            listOfNotNull(prefs.getString(BuddyConstants.PREFS_RUN_SHARE_TEMPORARY, null))

    private fun saveTempShares(ids: Set<String>) {
        prefs.edit().putStringSet(BuddyConstants.PREFS_RUN_SHARES_TEMPORARY, ids)
            .remove(BuddyConstants.PREFS_RUN_SHARE_TEMPORARY).apply()
    }

    /** The user set this switch themselves: a walk ending no longer undoes it. */
    private fun forgetRunShare(linkId: String) {
        val ids = tempShares()
        if (linkId in ids) synchronized(restoresInFlight) { saveTempShares(tempShares() - linkId) }
    }

    /**
     * Sharing with a partner for this walk only, when my switch for them is off: sending or
     * accepting the invite is the agreement. The server still needs both switches on, so the
     * partner's app does the same on its side. Undone by [restoreRunShare].
     */
    private fun turnOnRunShare(partnerId: String) {
        val view = buddies.firstOrNull { it.user.appId == partnerId } ?: return
        val link = view.link ?: return
        if (view.iShare) return
        synchronized(restoresInFlight) { saveTempShares(tempShares() + link.linkId) }
        scope.launch { runLog("sharing with ${buddyShortId(partnerId)} on for this walk only: ${repo.setShareWith(link.linkId, true)}") }
    }

    /** Switches back off the shares turned on only for the walk (just [onlyLinkId] if given). */
    private fun restoreRunShare(onlyLinkId: String? = null) {
        val all = tempShares()
        val targets = if (onlyLinkId == null) all else all.filter { it == onlyLinkId }.toSet()
        if (targets.isEmpty()) return
        // SECURITY (audit run-4): a link stays on the list until its switch-off has reached the
        // server, so a walk that ends offline is retried (next IDLE, which includes each app start)
        // instead of leaving sharing on for good.
        targets.forEach { linkId ->
            if (!synchronized(restoresInFlight) { restoresInFlight.add(linkId) }) return@forEach
            scope.launch {
                try {
                    val result = repo.setShareWith(linkId, false)
                    runLog("walk over — sharing switched back off: $result")
                    if (result is BuddyResult.Success) synchronized(restoresInFlight) { saveTempShares(tempShares() - linkId) }
                } finally {
                    synchronized(restoresInFlight) { restoresInFlight.remove(linkId) }
                }
            }
        }
    }

    /** Retry a walk-only share whose switch-off didn't get through, once no walk is on. */
    private fun retryLeftoverRunShares() {
        if (runGroup.isEmpty() && LiveActivityBus.state.value == LiveActivityState.IDLE) restoreRunShare()
    }

    /** Route for this run only: the person's agreement to the invite covers just this run. */
    private fun turnOnRunRoute() {
        runRouteDeadline = 0L
        if (shareMode != BuddyShareMode.PING) {
            runLog("Route already on — nothing to turn on for this run")
            return
        }
        // SECURITY (2026-11-25): delete my earlier trail points first, so turning Route on for
        // this run shows buddies this run only, not up to 7 days of older routes.
        val session = runSession
        scope.launch {
            val cleared = repo.pruneMyTrail(System.currentTimeMillis())
            runLog("old trail cleared before this run: $cleared")
            // SECURITY (2026-12-01): the clear can fail, or finish after the run is over.
            if (!BuddyLinkDecisions.mayShareRunRoute(
                    cleared = cleared is BuddyResult.Success, enabled = enabled,
                    tracking = LiveActivityBus.state.value != LiveActivityState.IDLE,
                    samePartner = session == runSession && runGroup.isNotEmpty()
                )
            ) {
                runLog("Route not turned on for this run")
                return@launch
            }
            enableRouteMode()
            prefs.edit().putBoolean(BuddyConstants.PREFS_RUN_ROUTE_TEMPORARY, true).apply()
            runLog("Route turned on for this run only")
        }
    }

    private fun restoreRunRoute() {
        if (prefs.getBoolean(BuddyConstants.PREFS_RUN_ROUTE_TEMPORARY, false)) {
            disableRouteMode()
            // The run's points were only shared for this run: remove them from the server.
            scope.launch { runLog("run trail cleared: ${repo.pruneMyTrail(System.currentTimeMillis() + 60_000L)}") }
            runLog("run over — Route turned back off")
        }
    }

    private fun runLog(msg: String) = AppLogger.log(appContext, LogCategory.PROFILE, "Run together: $msg")

    /**
     * Follows the tracking service, the source of truth for when a run starts and ends. The
     * first value also undoes a this-run-only Route left behind if the app died mid-run.
     */
    private fun observeRunRouteLifetime() {
        var wasActive = false
        LiveActivityBus.state.onEach { state ->
            if (state == LiveActivityState.IDLE) {
                restoreRunRoute()
                // Not while a walk together is about to start: its sharing has only just gone on.
                if (runGroup.isEmpty()) restoreRunShare()
                // Only a run that actually ran ends the pairing; IDLE also shows before it starts.
                if (wasActive) endRunTogether()
                wasActive = false
            } else {
                wasActive = true
                if (runRoutePending) turnOnRunRoute()
                if (runGroup.isNotEmpty() && runTogetherStartedAt == 0L) {
                    runTogetherStartedAt = System.currentTimeMillis()
                    runLog("run started with ${runGroup.keys.joinToString { buddyShortId(it) }}")
                }
            }
        }.launchIn(scope)
    }

    private fun resetRunTogether() {
        closeOutgoing(); closeIncoming()
        runStart = null; runNotice = null
        runRouteDeadline = 0L
        runPartners = emptyMap(); runGroup = emptyMap(); runTogetherStartedAt = 0L; runInviteSelection = null
        joinedInviteId = null; waitingGroupBuddies = emptyMap()
        runPartnerShareSeen = emptySet()
        runPartnerTrails = emptyMap()
        seenRunSignalIds = emptySet()
    }

    /**
     * Asks a buddy for a fresh fix now, rate-limited per buddy (Req 6.1b / G6). Returns
     * false (and does nothing) if still within the cooldown window, so callers can
     * surface a "please wait" hint instead of silently spamming the backend.
     */
    fun requestBuddyLocation(buddyAppId: String): Boolean {
        if (!canRequestLocation(buddyAppId)) return false
        lastOnDemandRequestAt = lastOnDemandRequestAt + (buddyAppId to System.currentTimeMillis())
        scope.launch { repo.requestBuddyLocation(buddyAppId) }
        return true
    }

    // ── Live-tracking share link for non-app users (S2) ──────────────────────────

    /**
     * The currently live public share link (S2), or null when none is active. Restored
     * on init from the prefs the Firebase impl persists (token + verbatim expiry): null
     * unless a token is present AND it has not already expired (so a stale prefs entry
     * from a previous run never shows a dead share as live).
     */
    var activeShare by mutableStateOf<ShareLink?>(restoreActiveShare()); private set

    private fun restoreActiveShare(): ShareLink? {
        val token = prefs.getString(BuddyConstants.PREFS_ACTIVE_SHARE_TOKEN, null) ?: return null
        val expiresAt = prefs.getLong(BuddyConstants.PREFS_ACTIVE_SHARE_EXPIRES_AT, 0L)
        if (System.currentTimeMillis() >= expiresAt) return null
        return ShareLink(token, expiresAt)
    }

    /**
     * Create a public share link (S2). If a still-valid [activeShare] already exists it
     * is returned without minting a second (one-active-share UX invariant). Otherwise a
     * new link is created fire-and-forget; on success [activeShare] is set and the
     * broadcast service is (re)asserted via [applySharingState] so the active share doc
     * starts receiving fixes while CONDITION-1 holds — no new permission flow. [label]
     * is trimmed and capped to 40 chars (the repository caps again defensively).
     */
    fun createShareLink(label: String?, onResult: (BuddyResult<ShareLink>) -> Unit = {}) {
        val existing = activeShare
        if (existing != null && System.currentTimeMillis() < existing.expiresAtMs) {
            onResult(BuddyResult.Success(existing)); return
        }
        scope.launch {
            val r = repo.createShareLink(label?.trim()?.take(40))
            if (r is BuddyResult.Success) {
                activeShare = r.value
                pingShareLink()   // the link's first position; live updates follow only during an activity
            }
            onResult(r)
        }
    }

    /**
     * Revoke the active public share link (S2). No-op when nothing is active. Clears
     * [activeShare] ONLY on success, so a failed revoke keeps the card showing the live
     * share rather than falsely claiming it stopped.
     */
    fun revokeShareLink(onResult: (BuddyResult<Unit>) -> Unit = {}) {
        val t = activeShare?.token ?: return
        scope.launch {
            val r = repo.revokeShareLink(t)
            if (r is BuddyResult.Success) activeShare = null
            onResult(r)
        }
    }

    /** The public viewer URL for a share [token] (reuses the invite host; S2). */
    fun shareUrl(token: String): String =
        "https://" + BuddyConstants.INVITE_HTTPS_HOST + "/" + BuddyConstants.SHARE_PATH_PREFIX + "?t=" + token

    /**
     * Delete all my Buddy Link data + reset identity (Req 8.4). The identity is the only way
     * back to the data, so it's kept on failure and the user can turn Buddy Link on and retry.
     */
    fun deleteAllData() = scope.launch {
        deleteDataFailed = false
        val id = appId
        // A this-run-only Route ends here too, also without a write (see below).
        if (prefs.getBoolean(BuddyConstants.PREFS_RUN_ROUTE_TEMPORARY, false)) {
            shareMode = BuddyShareMode.PING
            prefs.edit().putString(BuddyConstants.PREFS_SHARE_MODE_KEY, BuddyShareMode.PING.wire)
                .remove(BuddyConstants.PREFS_RUN_ROUTE_TEMPORARY).apply()
        }
        // Stop first without a profile write, which would recreate the doc being deleted.
        stopLocally()
        val result = withTimeoutOrNull(DELETE_TIMEOUT_MS) {
            // The last write of an earlier attempt may have landed: then there is nothing left.
            if (id != null && repo.isRetired(id)) return@withTimeoutOrNull BuddyResult.Success(Unit)
            // Restores a session if needed, and ownership if an earlier attempt got partway.
            if (id != null) repo.ensureSession(id)
            activeShare?.token?.let { repo.revokeShareLink(it) }
            repo.deleteAllMyData()
        }
        if (result !is BuddyResult.Success) {
            val why = (result as? BuddyResult.Failure)?.reason ?: "timed out"
            AppLogger.log(appContext, LogCategory.ERROR, "Buddy Link data delete failed: $why")
            deleteDataFailed = true
            return@launch
        }
        AppLogger.log(appContext, LogCategory.PROFILE, "Buddy Link data deleted")
        username = null
        saveShowStats(false)
        activeShare = null
        BuddyIdentity.reset(appContext)
        // Fresh identity -> fresh account state: reset the share mode to the default
        // (design §3). This is the ONE place the mode resets; disable() must not.
        prefs.edit().remove(BuddyConstants.PREFS_SHARE_MODE_KEY).remove(KEY_REQUEST_ALERTS).apply()
        shareMode = BuddyShareMode.DEFAULT
        appId = null
    }

    /** The invite link message to share (Req 2.4, 3.1). */
    fun buildInviteShareText(
        userName: String,
        messageBuilder: ((name: String, appLink: String, httpsLink: String) -> String)? = null
    ): String? {
        val id = appId ?: return null
        return BuddyInvite.buildShareText(id, userName, messageBuilder)
    }

    fun dispose() { livenessTickJob?.cancel(); livenessTickJob = null; gpsPollJob?.cancel(); gpsPollJob = null; scope.cancel() }

    companion object {
        private const val KEY_ENABLED = "buddy_enabled"
        private const val KEY_SHOW_PHOTO = "buddy_show_photo"
        private const val KEY_SHOW_STATS = "buddy_show_stats"
        private const val KEY_STATS_REMOVAL_PENDING = "buddy_stats_removal_pending"
        private const val NEW_BUDDY_NAME_WAIT_MS = 3_000L
        /** When each requester last raised an alert (see BuddyTransitions.recordRequestAlert). */
        private const val KEY_REQUEST_ALERTS = "buddy_request_alerts"
        private const val KEY_CHEERS_TO_SHOW = "buddy_cheers_to_show"
        private const val CHEER_ARRIVAL_SLACK_MS = 5_000L
        // Interval for the Compose-observable liveness tick. 3s keeps the perceived
        // latency for a buddy appearing low while costing only in-memory re-reads.
        private const val LIVENESS_TICK_MS = 3000L
        private const val GPS_POLL_MS = 5000L
        private const val OPEN_PING_MIN_INTERVAL_MS = 60_000L
        private const val GPS_OFF_READINGS = 3
        private const val USERNAME_TIMEOUT_MS = 15_000L
        private const val DELETE_TIMEOUT_MS = 60_000L
        // A partner fix written just before my tracking started still belongs to the run.
        private const val RUN_PARTNER_SAVE_SLACK_MS = 60_000L

        /** Key used for push alerts that carry no linkId (older Cloud Function). */
        const val PUSH_REQUEST_ALERT_KEY = "push"

        /**
         * The phone-side request alert cap, shared by the in-app path and the push path
         * (BuddyFirebaseMessagingService), so a requester can't get past it while the app
         * is closed. Counts [key] in jog_prefs; false once it has used up its alerts.
         */
        @Synchronized
        fun mayAlertRequest(context: Context, key: String): Boolean {
            val prefs = context.applicationContext.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
            val log = prefs.getStringSet(KEY_REQUEST_ALERTS, null).orEmpty()
            val updated = BuddyTransitions.recordRequestAlert(log, key, System.currentTimeMillis())
                ?: return false
            prefs.edit().putStringSet(KEY_REQUEST_ALERTS, updated).apply()
            return true
        }

        @Volatile private var instance: BuddyLinkController? = null

        /** The one controller for this process (V1.71: survives screen rebuilds). */
        fun get(context: Context): BuddyLinkController =
            instance ?: synchronized(this) {
                instance ?: BuddyLinkController(context.applicationContext).also { instance = it }
            }
    }
}
