package com.example.joggingapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accept tapped on a buddy-request notification: accepts, then opens the app.
 *
 * SECURITY (2026-12-01): not exported, so only this app's own notification can start it (the
 * exported MainActivity would accept for any app that sent it the extra). It is still an
 * activity, so Android asks for the unlock first (see BuddyNotifier.acceptAction).
 */
class BuddyAcceptActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val linkId = intent.getStringExtra(BuddyNotifier.EXTRA_ACCEPT_LINK_ID)
        if (savedInstanceState == null && !linkId.isNullOrBlank()) accept(linkId)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }

    private fun accept(linkId: String) {
        val appContext = applicationContext
        NotificationManagerCompat.from(appContext).cancel(BuddyNotifier.NOTIF_ID_REQUEST)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { BuddyRepositoryProvider.get(appContext).acceptLink(linkId) }
                .onSuccess { AppLogger.log(appContext, LogCategory.PROFILE, "Buddy invite accept from notification: ${it::class.simpleName}") }
                .onFailure { AppLogger.log(appContext, LogCategory.ERROR, "Buddy invite accept failed: ${it.message}") }
        }
    }
}
