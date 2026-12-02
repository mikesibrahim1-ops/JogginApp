package com.example.joggingapp

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Told by Android's share sheet when the user actually picks an app to share an activity
 * with. Only then does the activity count as shared (Social Butterfly): opening the share
 * sheet and backing out no longer does.
 */
class ShareSentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val routeId = intent.getStringExtra(EXTRA_ROUTE_ID) ?: return
        RouteStorage.markShared(context, routeId)
        AppLogger.log(context, LogCategory.UI, "Activity shared to another app")
        ShareSentBus.pending = routeId
    }

    companion object {
        private const val EXTRA_ROUTE_ID = "com.example.joggingapp.extra.SHARED_ROUTE_ID"

        /** The share sheet for [send], reporting back here when an app is chosen. */
        fun chooser(context: Context, send: Intent, title: String, routeId: String): Intent {
            val back = Intent(context, ShareSentReceiver::class.java).putExtra(EXTRA_ROUTE_ID, routeId)
            // Mutable: the share sheet adds the chosen app to it. Explicit, to our own receiver.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, routeId.hashCode(), back, flags)
            return Intent.createChooser(send, title, pending.intentSender)
        }
    }
}

/** A route that was just shared, for the screen to reload the history (and medals). */
object ShareSentBus {
    @Volatile var pending: String? = null
}
