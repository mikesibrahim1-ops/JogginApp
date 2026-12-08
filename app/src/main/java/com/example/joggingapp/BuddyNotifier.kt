package com.example.joggingapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Posts one-shot local notifications for Buddy Link social events — a link request
 * received, a request accepted, and a buddy who unlinked / stopped sharing (Req 7.1–7.4).
 *
 * This is the v1 in-app delivery path (design open item B7): [BuddyLinkController]
 * observes the Firestore link flows while the app process is alive and calls these
 * methods when it detects a change. It does NOT require Cloud Functions or a
 * FirebaseMessagingService; server-side push for events that arrive while the app is
 * killed is a future enhancement (see design §12 / tasks 7.3).
 *
 * Distinct from the ongoing "broadcast on" service notification: that lives on the
 * low-importance `joggin_buddy` channel; these transient social alerts use a separate
 * default-importance channel so they actually surface, and are dismissible.
 *
 * All calls are safe no-ops when POST_NOTIFICATIONS is not granted (API 33+), so the
 * caller never needs to guard.
 */
object BuddyNotifier {

    private const val CHANNEL_ID = "joggin_buddy_events"
    private const val CHANNEL_ID_LOW = "joggin_buddy_events_low"
    private const val CHANNEL_ID_ACHIEVEMENTS = "joggin_achievements"
    // High importance, so a cheer pops up at the top of the screen, even with the app open.
    // A new id: Android never raises the importance of a channel that already exists.
    private const val CHANNEL_ID_CHEERS = "joggin_cheers"
    // Distinct id space from the broadcast service (NOTIF_ID = 2) and workout notifs.
    // `internal` so BuddyInviteActionReceiver can cancel the request notification.
    internal const val NOTIF_ID_REQUEST = 3001
    private const val NOTIF_ID_ACCEPTED = 3002
    private const val NOTIF_ID_UNLINKED = 3003
    private const val NOTIF_ID_LOCATION_SHARED = 3004
    private const val NOTIF_ID_ONLINE = 3005
    private const val NOTIF_ID_CHEER = 3006
    private const val NOTIF_ID_RUN_TOGETHER = 3007
    // Distinct id space from the buddy social notifs (3001–3005); a per-achievement
    // offset keeps multiple unlocks in one session from overwriting each other.
    private const val NOTIF_ID_ACHIEVEMENT = 4001

    /** Intent extra carrying the appId of the buddy to focus on the map when a
     *  "buddy online" notification is tapped. Read by MainActivity.handleIntent. */
    const val EXTRA_FOCUS_BUDDY_ID = "com.example.joggingapp.extra.FOCUS_BUDDY_ID"
    /** The medal a "medal unlocked" notification opens (handled in MainActivity). */
    const val EXTRA_ACHIEVEMENT_ID = "com.example.joggingapp.extra.ACHIEVEMENT_ID"
    const val EXTRA_ACCEPT_LINK_ID = "com.example.joggingapp.extra.ACCEPT_LINK_ID"

    /**
     * A link request was received. When a [linkId] is supplied the notification carries
     * Accept / Ignore action buttons wired to [BuddyInviteActionReceiver]; the title uses
     * the sender's [fromName] ("<name> wants to buddy up"), falling back to a short code
     * form of the linkId when the name is blank.
     */
    fun notifyRequestReceived(context: Context, linkId: String? = null, fromName: String? = null) {
        val s = stringsFor(loadLanguage(context))
        val name = fromName?.ifBlank { null }
        val title = if (name != null || linkId != null) {
            s.buddyNotifRequestFrom(name ?: buddyShortId(linkId ?: ""))
        } else {
            s.buddyNotifRequestTitle
        }
        val actions = if (linkId != null) {
            listOf(
                acceptAction(context, linkId, s.buddyInviteAccept),
                action(context, BuddyInviteActionReceiver.ACTION_IGNORE, linkId, s.buddyInviteIgnore)
            )
        } else emptyList()
        post(context, NOTIF_ID_REQUEST, title, s.buddyNotifRequestBody, actions = actions)
    }

    /**
     * SECURITY (2026-11-25): Accept opens the app (an activity), never a background broadcast.
     * Android asks for the unlock before it starts an activity from the lock screen, so a
     * request can't be accepted by someone holding a locked phone. Ignore stays one-tap.
     */
    private fun acceptAction(context: Context, linkId: String, label: String): NotificationCompat.Action {
        val intent = Intent(context, BuddyAcceptActivity::class.java).apply {
            putExtra(EXTRA_ACCEPT_LINK_ID, linkId)
        }
        val pending = PendingIntent.getActivity(
            context, ("accept".hashCode() * 31) xor linkId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(0, label, pending).build()
    }

    /** Build an explicit-intent broadcast action for the Ignore button. */
    private fun action(
        context: Context, intentAction: String, linkId: String, label: String
    ): NotificationCompat.Action {
        val intent = Intent(context, BuddyInviteActionReceiver::class.java).apply {
            action = intentAction
            putExtra(BuddyInviteActionReceiver.EXTRA_LINK_ID, linkId)
        }
        // Distinct request codes per (action, link) so Accept and Ignore don't collide.
        val requestCode = (intentAction.hashCode() * 31) xor linkId.hashCode()
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(0, label, pending).build()
    }

    /** A buddy accepted my link request. */
    fun notifyRequestAccepted(context: Context, buddyName: String) {
        val s = stringsFor(loadLanguage(context))
        post(context, NOTIF_ID_ACCEPTED, s.buddyNotifAcceptedTitle, s.buddyNotifAcceptedBody(buddyName))
    }

    /** A buddy unlinked / stopped sharing (Req 4.5, 7.4). */
    fun notifyUnlinked(context: Context, buddyName: String) {
        val s = stringsFor(loadLanguage(context))
        post(context, NOTIF_ID_UNLINKED, s.buddyNotifUnlinkedTitle, s.buddyUnlinkedWarning(buddyName))
    }

    /**
     * A buddy pulled my location on demand (G6 decision: notify, not silent). Kept
     * low-key on a separate low-importance channel so it's transparent without being a
     * nuisance — the located party sees that someone actively requested their position.
     */
    fun notifyLocationShared(context: Context) {
        val s = stringsFor(loadLanguage(context))
        post(
            context, NOTIF_ID_LOCATION_SHARED,
            s.buddyNotifLocationSharedTitle, s.buddyNotifLocationSharedBody,
            channelId = createLowChannel(context), lowKey = true
        )
    }

    /**
     * A buddy came online (started sharing a live fix). Reuses the default-importance
     * [CHANNEL_ID] (same as request/accepted/unlinked). Tapping it opens the app and
     * routes to the map focused on this buddy via [EXTRA_FOCUS_BUDDY_ID] (handled in
     * MainActivity.onNewIntent/handleIntent — same mechanism as the invite deep-link).
     */
    fun notifyBuddyOnline(context: Context, buddyName: String, buddyAppId: String? = null) {
        val s = stringsFor(loadLanguage(context))
        post(
            context, NOTIF_ID_ONLINE,
            s.buddyNotifOnlineTitle, s.buddyNotifOnlineBody(buddyName),
            focusBuddyId = buddyAppId
        )
    }

    /**
     * A buddy sent a Live Cheer (S1). Reuses the default-importance [CHANNEL_ID] (same
     * social-alert class as request/accepted/unlinked/online), so no new channel is
     * introduced. Posted by [BuddyLinkController] for every cheer it receives.
     */
    fun notifyCheerReceived(context: Context, buddyName: String) {
        val s = stringsFor(loadLanguage(context))
        post(context, NOTIF_ID_CHEER, s.buddyNotifCheerTitle(buddyName), s.buddyNotifCheerBody,
            channelId = createCheerChannel(context), popUp = true)
    }

    /** A buddy invited me to run together while the app wasn't on screen. */
    fun notifyRunInvite(context: Context, buddyName: String, activityType: Int) {
        val s = stringsFor(loadLanguage(context))
        post(context, NOTIF_ID_RUN_TOGETHER, s.runTogetherInviteTitle(activityType, buddyName), s.buddyNotifCheerBody)
    }

    /** My buddy accepted while the app wasn't on screen; tracking starts when it's reopened. */
    fun notifyRunAccepted(context: Context, buddyName: String) {
        val s = stringsFor(loadLanguage(context))
        post(context, NOTIF_ID_RUN_TOGETHER, s.runTogetherNotifAccepted(buddyName), s.buddyNotifCheerBody)
    }

    /**
     * An achievement was just unlocked. Posts on a dedicated default-importance
     * achievements channel (separate from the buddy-events channel so medal alerts are
     * distinguishable and separately controllable). Reuses the existing [post] path, so
     * the POST_NOTIFICATIONS no-op guard, tap-opens-app, and auto-cancel come for free.
     * A per-achievement notif id (derived from [achievementId]) avoids collapsing
     * multiple unlocks earned in the same session into one.
     */
    fun notifyAchievementUnlocked(context: Context, achievementName: String, achievementId: String) {
        val s = stringsFor(loadLanguage(context))
        val id = NOTIF_ID_ACHIEVEMENT + (achievementId.hashCode() and 0xFFFF)
        post(
            context, id,
            s.achievementNotifTitle, s.achievementNotifBody(achievementName),
            channelId = createAchievementChannel(context),
            achievementId = achievementId
        )
    }

    // ── Internals ───────────────────────────────────────────────────────────────

    private fun post(
        context: Context, id: Int, title: String, body: String,
        channelId: String = createChannel(context), lowKey: Boolean = false,
        actions: List<NotificationCompat.Action> = emptyList(),
        focusBuddyId: String? = null,
        achievementId: String? = null,
        popUp: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (focusBuddyId != null) putExtra(EXTRA_FOCUS_BUDDY_ID, focusBuddyId)
            if (achievementId != null) putExtra(EXTRA_ACHIEVEMENT_ID, achievementId)
        }
        val pending = PendingIntent.getActivity(
            context, id, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channelId)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            // SECURITY (audit run-4): buddy names, cheers and invites stay off the lock screen;
            // it shows only this generic version until the phone is unlocked.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, channelId)
                    .setContentTitle("Joggin")
                    .setContentText(stringsFor(loadLanguage(context)).buddyNotifLockScreen)
                    .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                    .build()
            )
            .setPriority(when {
                lowKey -> NotificationCompat.PRIORITY_LOW
                popUp -> NotificationCompat.PRIORITY_HIGH   // pop-up on Android 7 and older
                else -> NotificationCompat.PRIORITY_DEFAULT
            })
            .setOnlyAlertOnce(lowKey)
        actions.forEach { builder.addAction(it) }
        val notif = builder.build()
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(id, notif)
        } catch (_: Exception) {
            // Never let a notification failure affect feature logic (Req 10).
        }
    }

    private fun createChannel(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = stringsFor(loadLanguage(context))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID, s.buddyEventsChannelName, NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
        return CHANNEL_ID
    }

    /** Default-importance channel for achievement-unlock alerts (mirrors [createChannel]). */
    private fun createAchievementChannel(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = stringsFor(loadLanguage(context))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID_ACHIEVEMENTS, s.achievementChannelName, NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
        return CHANNEL_ID_ACHIEVEMENTS
    }

    /** High-importance channel for cheers: shown as a pop-up at the top of the screen. */
    private fun createCheerChannel(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = stringsFor(loadLanguage(context))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID_CHEERS, s.cheerChannelName, NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
        return CHANNEL_ID_CHEERS
    }

    /** Low-importance channel for transparent, non-nuisance alerts (on-demand share). */
    private fun createLowChannel(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = stringsFor(loadLanguage(context))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID_LOW, s.buddyEventsLowChannelName, NotificationManager.IMPORTANCE_LOW
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
        return CHANNEL_ID_LOW
    }

    private fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        else true
}
