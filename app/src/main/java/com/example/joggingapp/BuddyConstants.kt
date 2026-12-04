package com.example.joggingapp

/**
 * Central Buddy Link tuning constants. Kept in one place so timings/limits can be
 * adjusted without hunting through the code. See .kiro/specs/buddy-link/.
 */
object BuddyConstants {

    /** A location fix older than this is treated as stale / not-live. Req 5.8. */
    const val STALE_MS: Long = 15 * 60 * 1000L

    /** Max age for stored location + trail data before it is purged. Req 8.1. */
    const val RETENTION_DAYS: Int = 7
    const val RETENTION_MS: Long = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    /** My last position is deleted once this old; the rules hide it from buddies by then too. */
    const val LOCATION_RETENTION_MS: Long = 24L * 60L * 60L * 1000L
    /** Documents deleted per round when clearing a collection. */
    const val DELETE_PAGE_SIZE: Long = 400L

    /** Invite links expire this long after generation. Req 3.5b. */
    const val INVITE_EXPIRY_DAYS: Int = 7
    const val INVITE_EXPIRY_MS: Long = INVITE_EXPIRY_DAYS * 24L * 60L * 60L * 1000L

    /** A re-requested link may raise at most this many alerts per 24h. Req 3.8. */
    const val REQUEST_ALERT_MAX_PER_24H: Int = 2
    const val REQUEST_ALERT_WINDOW_MS: Long = 24L * 60L * 60L * 1000L

    /**
     * Minimum spacing between successive on-demand "request location now" calls to the
     * SAME buddy (client-side rate-limit, Req 6.1b / G6). Prevents a viewer from
     * spamming a broadcaster with location pushes. 2 minutes balances "fresh enough"
     * against nuisance.
     */
    const val ON_DEMAND_REQUEST_COOLDOWN_MS: Long = 2 * 60 * 1000L

    /**
     * SECURITY (2026-11-25): the responding phone takes at most one on-demand fix per minute,
     * whoever asks. The requester-side cooldown above lives in the requester's app, which a
     * modified client can skip.
     */
    const val ON_DEMAND_RESPONSE_MIN_INTERVAL_MS: Long = 60 * 1000L

    /**
     * Minimum spacing between successive Live Cheers (S1) to the SAME buddy
     * (client-side anti-spam). Mirrors [ON_DEMAND_REQUEST_COOLDOWN_MS] but tighter —
     * a cheer is a low-stakes social ping, so 30s balances "send again soon" against
     * nuisance. Best-effort only (not a security boundary; see CheerRateLimit).
     */
    const val CHEER_COOLDOWN_MS: Long = 30 * 1000L

    /** Max Live Cheers (S1) to the SAME buddy per rolling day window (client-side cap). */
    const val CHEER_DAILY_CAP: Int = 20

    /** How long a cheer inbox doc lives before Firestore TTL purges it (S1). 1 day. */
    const val CHEER_RETENTION_MS: Long = 24L * 60L * 60L * 1000L

    /** A buddy's fix newer than this shows as live GPS (blue ring); older shows grey. */
    const val GPS_ACTIVE_MS: Long = 90 * 1000L

    /** GPS update interval while sharing live during a workout. */
    const val LIVE_INTERVAL_MS: Long = 10 * 1000L

    /** Live movement below this is skipped, limiting Firestore writes when standing still. */
    const val LIVE_MIN_MOVE_M: Float = 10f

    /** A stationary sharer still refreshes their fix this often, so they stay live. */
    const val LIVE_HEARTBEAT_MS: Long = 60 * 1000L

    /** A trail gap longer than this separates two routes (a drink stop stays within one). */
    const val LIVE_ROUTE_GAP_MS: Long = 30 * 60 * 1000L

    /** Most trail points a viewer loads, bounding Firestore reads per attach. */
    const val TRAIL_QUERY_LIMIT: Long = 1500L

    /** Delay before re-attaching a location/trail listener the rules denied. */
    const val LISTENER_RETRY_MS: Long = 30 * 1000L

    /** How long a "run together" invite waits for an answer. */
    const val RUN_INVITE_TTL_MS: Long = 2 * 60 * 1000L

    /** Longest wait for the backend to take an invite before telling the sender it failed. */
    const val RUN_SIGNAL_SEND_TIMEOUT_MS: Long = 15 * 1000L

    /** Set while Route mode is on only for the current run, so it can be undone afterwards. */
    const val PREFS_RUN_ROUTE_TEMPORARY = "buddy_run_route_temporary"

    /** The link whose share switch is on only for the current walk together, to switch back off. */
    const val PREFS_RUN_SHARE_TEMPORARY = "buddy_run_share_temporary"

    /** V1.77: the links (a set, for a multiwalk) whose switch is on only for this walk together. */
    const val PREFS_RUN_SHARES_TEMPORARY = "buddy_run_shares_temporary"

    /**
     * SharedPreferences key (in `jog_prefs`) storing the sharer's [BuddyShareMode] wire
     * value ("ping"/"route"). Single home referenced by BOTH [BuddyLinkController] and
     * [BuddyLocationService] so the key never drifts.
     */
    const val PREFS_SHARE_MODE_KEY = "buddy_share_mode"

    /** Invite link scheme/host used by the deep link. Req 2.4, 3.1. */
    const val INVITE_SCHEME = "joggin"
    const val INVITE_PATH_PREFIX = "buddy/v1"
    // Firebase Hosting fallback page (free Spark plan; no GitHub account needed).
    // Served from the `joggin-a69a7` project → firebase-hosting/public/buddy/index.html.
    const val INVITE_HTTPS_FALLBACK = "https://joggin-a69a7.web.app/buddy"
    const val INVITE_HTTPS_HOST = "joggin-a69a7.web.app"

    // ── Live-tracking share link for non-app users (S2) ──────────────────────────

    /**
     * How long a public share link stays live after creation (1h). The Firestore rule's
     * create-time ceiling (2h) MUST stay >= SHARE_LIFETIME_MS so a freshly created share
     * is never rejected by the rule's upper bound.
     */
    const val SHARE_LIFETIME_MS: Long = 60 * 60 * 1000L

    /** Hosting rewrite prefix for the public reader page ("/s/{token}"). */
    const val SHARE_PATH_PREFIX = "s"

    /** jog_prefs key: the active public share token (null when no share is live). */
    const val PREFS_ACTIVE_SHARE_TOKEN = "buddy_share_token"

    /** jog_prefs key: epoch-ms the active share expires at (verbatim, never recomputed). */
    const val PREFS_ACTIVE_SHARE_EXPIRES_AT = "buddy_share_expires_at"

    /** jog_prefs key: optional viewer-facing label for the active share. */
    const val PREFS_ACTIVE_SHARE_LABEL = "buddy_share_label"
}
