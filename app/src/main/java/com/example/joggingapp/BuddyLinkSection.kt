package com.example.joggingapp

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.EmptyCoroutineContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.joggingapp.ui.theme.JogginTheme

/**
 * The Buddy Link options section (Phase 3-4). Rendered LAST among the regular
 * collapsible sections in the options pane, above the secret debug console.
 *
 * Owns the G3 first-enable flow: consent dialog -> BuddyIdentity.ensureId (inside
 * controller.enableConfirmed) -> background-location permission -> activate, or
 * revert if the user declines / denies permission. The master toggle is the sole
 * on/off control (G4 — no separate "pause").
 *
 * All data comes from [BuddyLinkController], which reads NoOpBuddyRepository until
 * Firebase is configured; until then backendAvailable is false and the section shows
 * a non-blocking "temporarily unavailable" note (Req 10).
 */
@Composable
fun BuddyLinkSection(controller: BuddyLinkController, userName: String) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current

    // Drives the consent dialog (step 1 of the G3 enable flow).
    var showConsent by remember { mutableStateOf(false) }
    // Holds a link pending an "unlink" confirmation dialog.
    var confirmRemove by remember { mutableStateOf<BuddyLink?>(null) }
    // Holds the person pending a "block" confirmation dialog, and the one being reported.
    var confirmBlock by remember { mutableStateOf<UserRef?>(null) }
    var reporting by remember { mutableStateOf<UserRef?>(null) }
    // Drives the "delete all my data" confirmation dialog.
    var confirmDelete by remember { mutableStateOf(false) }
    // Drives the consent dialog when switching the share mode PING -> ROUTE (req 5a).
    var showRouteConsent by remember { mutableStateOf(false) }

    // Foreground (fine/coarse) location: all Buddy Link needs to be switched on.
    fun fgLocationGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    // True after location was refused during an enable attempt: shows why, plus Open Settings.
    var permissionDenied by remember { mutableStateOf(false) }

    // Ticks periodically so the on-demand request cooldown (below) re-evaluates and the
    // button re-enables once the cooldown elapses, without needing a backend event.
    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(5000L); nowTick = System.currentTimeMillis() }
    }

    val fgPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionDenied = !granted
        if (granted) controller.enableConfirmed(userName)
        else AppLogger.log(context, LogCategory.PROFILE, "Buddy Link enable: location denied")
    }

    // Step 2 of enable: consent (G3) accepted, so make sure location is allowed.
    fun proceedAfterConsent() {
        showConsent = false
        if (fgLocationGranted()) {
            permissionDenied = false
            controller.enableConfirmed(userName)
        } else fgPermLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    CollapsibleSection(title = S.buddyLink, leadingEmoji = "🛰️") {
        // ── Master toggle (G4: sole on/off) ──────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(c.primary.copy(alpha = 0.15f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(S.buddyLinkEnable, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
            val on = controller.enabled
            // The REAL "on" confirmation is the pill's green state, which is bound to
            // `controller.enabled` and only turns green once enableConfirmed runs. A tap
            // that turns the toggle ON merely opens the consent dialog and may still fail
            // (permission denied), so we must NOT flash a misleading "Buddy Link on"
            // label. AppToggle always flashes its `onLabel` on an off->on tap, so for the
            // enable path we pass a neutral "Checking permissions…" label instead of the
            // "on" string. (AppToggle itself is the shared standard component and is left
            // unchanged per apptoggle-standard-switch.)
            com.example.joggingapp.ui.theme.AppToggle(
                checked = on,
                onToggle = { if (on) controller.disable() else showConsent = true },
                onLabel = if (on) S.toggleBuddyLinkOn else S.buddyEnablePending,
                offLabel = S.toggleBuddyLinkOff,
                // onExplanation (S.buddyLinkExplain) is intentionally NOT passed here: the raw
                // ON tap only opens the consent dialog and may still fail, so flashing a
                // success-implying explanation would promise enablement prematurely. The neutral
                // pending label above is kept for honesty.
                contentDescriptionText = S.buddyToggleDesc(on),
            )
        }

        if (controller.deleteDataFailed) {
            Spacer(Modifier.height(10.dp))
            WarningNote(S.buddyDeleteFailed)
        }

        // ── Enable-failed feedback (non-silent, Req: no silent failure) ───────
        // Shown when location was refused: a message and an Open Settings link.
        if (permissionDenied && !controller.enabled) {
            Spacer(Modifier.height(10.dp))
            WarningNote(S.buddyPermissionNeeded)
            Spacer(Modifier.height(6.dp))
            Text(
                "⚙️ ${S.buddyOpenSettings}",
                fontSize = 12.sp,
                color = c.onSecondary, // c.primary == the pane colour (invisible)
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        context.startActivity(appSettingsIntent(context.packageName))
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics { contentDescription = S.buddyOpenSettings }
            )
        }

        if (controller.enabled) {
            // ── My picture on buddies' maps ──────────────────────────────────
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(c.primary.copy(alpha = 0.15f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(S.buddyPhotoLabel, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
                    Text(S.buddyPhotoExplain, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
                }
                com.example.joggingapp.ui.theme.AppToggle(
                    checked = controller.showPhoto,
                    onToggle = { controller.applyShowPhoto(!controller.showPhoto) },
                    onLabel = S.buddyPhotoOn,
                    offLabel = S.buddyPhotoOff,
                    contentDescriptionText = S.buddyPhotoLabel,
                )
            }

            // ── Username: public or private, and finding others ──────────────
            Spacer(Modifier.height(10.dp))
            UsernameCards(controller, userName, onBlock = { confirmBlock = it }, onReport = { reporting = it })

            // ── Share-mode switch (Ping / Route) — design §11 ─────────────────
            // Mirrors the master toggle's chrome. Turning ON (PING -> ROUTE) opens a
            // consent dialog first; turning OFF (ROUTE -> PING) is immediate.
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(c.primary.copy(alpha = 0.15f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(S.buddyShareModeLabel, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
                    Text(
                        if (controller.shareMode == BuddyShareMode.ROUTE) S.buddyShareModeRoute else S.buddyShareModePing,
                        fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f)
                    )
                }
                val isRoute = controller.shareMode == BuddyShareMode.ROUTE
                com.example.joggingapp.ui.theme.AppToggle(
                    checked = isRoute,
                    onToggle = { if (isRoute) controller.disableRouteMode() else showRouteConsent = true },
                    onLabel = S.toggleShareRouteOn,
                    offLabel = S.toggleShareRouteOff,
                    onExplanation = S.shareRouteExplain,
                    contentDescriptionText = S.buddyShareModeDesc(isRoute),
                )
            }

            // Backend status note (non-blocking, Req 10).
            if (!controller.backendAvailable) {
                Spacer(Modifier.height(10.dp))
                WarningNote(S.buddyUnavailableBackend)
            }

            // ── My Buddy code card (Copy / Share) + member-since ──────────────
            val myId = controller.appId
            if (myId != null) {
                Spacer(Modifier.height(12.dp))
                // Transient status line under the card (copied / connect result).
                var codeMsg by remember { mutableStateOf<String?>(null) }
                // Buddy code is HIDDEN by default; revealed only on double-tap of the
                // "Show Buddy Code" control (saves space / keeps the code private).
                var codeRevealed by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.primary.copy(alpha = 0.10f)).padding(14.dp)
                ) {
                    // Tapping the title toggles the code: reveals when collapsed,
                    // collapses when already revealed (vertical padding enlarges the
                    // touch target beyond the small text bounds). Same size/weight/colour as
                    // the "Share my route" label above so the section titles are uniform.
                    Text(S.buddyYourCode, fontSize = 13.sp, color = c.onSecondary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { codeRevealed = !codeRevealed }
                            .padding(vertical = 6.dp)
                            .semantics { contentDescription = S.buddyYourCode })
                    Spacer(Modifier.height(6.dp))
                    if (!codeRevealed) {
                        // Default: a tappable PILL (obvious it's clickable) that reveals the
                        // code. Reveal-only — tapping the pill shows the code and swaps the pill
                        // out, so there's no accidental hide-again. Same pill chrome as Copy/Share.
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.primary)
                                .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                                .clickable { codeRevealed = true }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .semantics { contentDescription = S.buddyShowCode }
                        ) {
                            Text(
                                "👁 ${S.buddyShowCode}", fontSize = 12.sp, color = c.onPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                    // Revealed code (full width — the 32-char code is too long to share a row
                    // with a button). Tapping the code copies it to the clipboard (replaces the
                    // old Copy pill); tap the title above to collapse.
                        Text(
                            formatBuddyCode(myId), fontSize = 15.sp, color = c.onSecondary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Buddy code", myId))
                                    AppLogger.log(context, LogCategory.UI, "Buddy Link code copied")
                                    codeMsg = S.buddyCodeCopied
                                }
                                .padding(vertical = 6.dp)
                                .semantics { contentDescription = "${S.buddyYourCode}: ${S.buddyCodeCopy}" }
                        )
                        Spacer(Modifier.height(10.dp))
                        // Share: filled PILL button (c.primary bg / c.onPrimary text) with a
                        // contrasting c.onSurface border so the outline is visible in every theme.
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.primary)
                                .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                                .clickable {
                                    AppLogger.log(context, LogCategory.UI, "Buddy Link code shared")
                                    val shareText = controller.buildInviteShareText(userName) { name, appLink, httpsLink ->
                                        S.buddyInviteShareBody(name, appLink, httpsLink)
                                    }
                                    val body = if (shareText != null) shareText else myId
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, S.buddyShareSubject)
                                        putExtra(Intent.EXTRA_TEXT, body)
                                    }
                                    context.startActivity(Intent.createChooser(send, S.buddyCodeShare))
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .semantics { contentDescription = S.buddyCodeShare }
                        ) {
                            Text("↗ ${S.buddyCodeShare}", fontSize = 12.sp, color = c.onPrimary,
                                fontWeight = FontWeight.SemiBold)
                        }
                    } // end codeRevealed else-branch
                }

                // ── Share live location (S2 public link for non-app viewers) ──────
                // Sits directly under the buddy-code card (user request). The card owns
                // its own leading Spacer(12.dp), which is the only gap to the code card.
                ShareLiveLocationCard(controller)

                // ── Add a buddy: enter a friend's code ─────────────────────────
                // Hidden by default behind a reveal control to save space.
                Spacer(Modifier.height(12.dp))
                var addByCodeRevealed by remember { mutableStateOf(false) }
                var codeInput by remember { mutableStateOf("") }
                if (!addByCodeRevealed) {
                    Text(
                        // c.onSecondary, not c.primary: primary == the pane colour (secondary)
                        // in every theme, which made this link invisible.
                        "＋ ${S.buddyAddByCode}", fontSize = 13.sp, color = c.onSecondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { addByCodeRevealed = true }
                            .semantics { contentDescription = S.buddyAddByCode }
                    )
                } else {
                androidx.compose.material.TextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    singleLine = true,
                    placeholder = { Text(S.buddyEnterCodeHint, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.primary.copy(alpha = 0.15f))
                        .clickable {
                            val normalized = normalizeBuddyCode(codeInput)
                            if (normalized == myId) {
                                codeMsg = S.buddySelfInvite
                            } else if (!isValidBuddyCode(normalized)) {
                                codeMsg = S.buddyCodeInvalid
                            } else {
                                codeMsg = S.buddyInviteSent  // optimistic; corrected on result
                                controller.requestLink(normalized, fromName = userName) { result ->
                                    codeMsg = when (result) {
                                        is BuddyResult.Success -> {
                                            codeInput = ""
                                            S.buddyInviteSent
                                        }
                                        is BuddyResult.Failure -> when (result.reason) {
                                            BuddyResult.Reason.NOT_FOUND -> S.buddyCodeUnknown
                                            BuddyResult.Reason.DUPLICATE -> S.buddyAlreadyConnected
                                            else -> S.buddyUnavailableBackend
                                        }
                                    }
                                }
                            }
                        }
                        .padding(14.dp)
                        .semantics { contentDescription = S.buddyConnect },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("🔗", fontSize = 20.sp)
                    Text(S.buddyConnect, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold)
                }
                } // end addByCodeRevealed else-branch
                codeMsg?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.85f))
                }
            }

            // ── Invites (incoming/pending; dismissable at any time, Req #4) ───
            if (controller.incomingRequests.isNotEmpty()) {
                BuddyGroupHeader(S.buddyInvites)
                controller.incomingRequests.forEach { link ->
                    val senderLabel = link.fromName.ifBlank { shortId(link.a) }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(S.buddyInviteFrom(senderLabel), fontSize = 12.sp, color = c.onSecondary,
                            modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(S.buddyAccept, fontSize = 12.sp, color = c.success,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { controller.accept(link.linkId) }
                                    .semantics { contentDescription = S.buddyActionDesc(S.buddyAccept, senderLabel) })
                            DangerPill(S.buddyInviteRemove, S.buddyActionDesc(S.buddyInviteRemove, senderLabel)) {
                                controller.remove(link.linkId)
                            }
                        }
                    }
                    val sender = UserRef(link.a, senderLabel)
                    ReportBlockLinks(sender, onBlock = { confirmBlock = sender }, onReport = { reporting = sender })
                    Divider(color = c.onSecondary.copy(alpha = 0.12f))
                }
            }

            // ── Buddies ──────────────────────────────────────────────────────
            BuddyGroupHeader(S.buddyBuddies)
            if (controller.activeBuddies.isNotEmpty()) {
                Text(S.shareSwitchExplain, fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.75f))
            }
            if (controller.activeBuddies.isEmpty()) {
                Text("—", fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.5f))
            } else {
                // Transient reason line for the tap-to-locate action, mirroring the
                // existing `codeMsg` pattern. Declared ONCE here (outside the forEach):
                // correct only under the verified v1 1:1 invariant (controller.activeBuddies has
                // at most one accepted buddy). If v1 ever becomes multi-buddy, move this
                // into the row keyed by view.user.appId.
                var locateMsg by remember { mutableStateOf<String?>(null) }
                // The result of the last cheer I sent, shown in that buddy's card (App ID → text).
                var cheerMsg by remember { mutableStateOf<Pair<String, String>?>(null) }
                controller.activeBuddies.forEach { view ->
                    // Reads the controller's 3s livenessTick (inside isBuddyLive) so this
                    // row re-evaluates time-based liveness reactively — the list now
                    // refreshes within ~3s of a buddy going live, no swipe/restart.
                    val isLive = controller.isBuddyLive(view)
                    val name = view.user.displayName.ifBlank { shortId(view.user.appId) }
                    // A cheer from this buddy stays for 10 seconds, counted from when the card is on screen.
                    val cheerAt = controller.cheersToShow[view.user.appId]
                    var cheerSpotOnScreen by remember(view.user.appId) { mutableStateOf(false) }
                    val showCheer = cheerAt != null && cheerSpotOnScreen
                    LaunchedEffect(view.user.appId, cheerAt, cheerSpotOnScreen) {
                        if (cheerAt != null && cheerSpotOnScreen) {
                            delay(CHEER_SHOWN_MS)
                            controller.cheerShown(view.user.appId, cheerAt)
                        }
                    }
                    // Each buddy is its own bordered card, so it is clear whose buttons are whose.
                    val cardShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(cardShape)
                            .background(c.onSecondary.copy(alpha = 0.10f))
                            .border(BorderStroke(1.dp, c.onSecondary.copy(alpha = 0.35f)), cardShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Tap-to-locate: tapping the buddy's name/status column either
                            // centres the map on them (LOCATE, via the existing BuddyFocusBus
                            // focus path) or surfaces a specific reason. Reads `view` from
                            // controller.buddies (NOT primaryBuddyView) so a non-live buddy is
                            // still classified and explained. .padding(vertical = 8.dp) keeps
                            // the touch target ≥ 48dp.
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        when (BuddyLocate.decide(view)) {
                                            BuddyLocate.Outcome.LOCATE -> {
                                                AppLogger.log(context, LogCategory.UI, "Buddy Link: locate buddy tapped (live)")
                                                BuddyFocusBus.pending = view.user.appId
                                                locateMsg = null
                                            }
                                            BuddyLocate.Outcome.REASON_BUDDY_LINK_OFF -> locateMsg = S.buddyLocateLinkOff(name)
                                            BuddyLocate.Outcome.REASON_SHARING_OFF -> locateMsg = S.buddyLocateSharingOff(name)
                                            BuddyLocate.Outcome.REASON_STALE_OR_NO_FIX -> locateMsg = S.buddyLocateUnavailable(name)
                                            BuddyLocate.Outcome.REASON_SWITCH_OFF -> locateMsg =
                                                if (view.iShare) S.shareWaiting(name) else S.shareSwitchOnFirst(name)
                                        }
                                    }
                                    .semantics { contentDescription = S.buddyLocateDesc(name) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(name, fontSize = 15.sp, color = c.onSecondary, fontWeight = FontWeight.Bold)
                                val status = when {
                                    isLive -> S.buddyStatusSharing
                                    view.link?.state == BuddyLinkState.PENDING -> S.buddyStatusPending
                                    else -> S.buddyStatusUnavailable
                                }
                                Text(status, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.6f))
                            }
                            CheerBubble(cheerAt.takeIf { showCheer }) { cheerSpotOnScreen = it }
                            // Live Cheer (S1): one-tap 💪 encouragement. A separate ≥48dp
                            // target with its own contentDescription, kept distinct from the
                            // name column (tap-to-locate) so neither action steals the other's
                            // tap. Theme-token colours only (c.primary) — no hardcoded colours.
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.primary.copy(alpha = 0.15f))
                                    .clickable {
                                        val decision = controller.sendCheer(view.user.appId, userName)   // fromName: my name, not theirs
                                        cheerMsg = view.user.appId to when (decision.reason) {
                                            CheerRateLimit.Reason.OK -> S.buddyCheerSent(name)
                                            CheerRateLimit.Reason.COOLDOWN -> S.buddyCheerCooldown
                                            CheerRateLimit.Reason.DAILY_CAP -> S.buddyCheerDailyCap
                                        }
                                    }
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .padding(horizontal = 12.dp)
                                    .semantics { contentDescription = S.buddyCheerDesc(name) },
                                contentAlignment = Alignment.Center
                            ) { Text("💪", fontSize = 20.sp) }
                        }
                        AnimatedVisibility(showCheer) {
                            Text(S.buddyCheerReceived(name), fontSize = 13.sp, color = c.onSecondary,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 4.dp))
                        }
                        cheerMsg?.takeIf { it.first == view.user.appId }?.let { (_, msg) ->
                            Text(msg, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.85f))
                        }
                        // Report, Remove (unlink) and Block share a line, so the name has room above. The
                        // solid c.error pills are there because red TEXT on the pane colour was hard to read.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ReportBlockLinks(UserRef(view.user.appId, name), onBlock = null,
                                onReport = { reporting = UserRef(view.user.appId, name) })
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                view.link?.let { link ->
                                    DangerPill(S.buddyRemove, S.buddyActionDesc(S.buddyRemove, name)) { confirmRemove = link }
                                }
                                DangerPill(S.buddyBlock, S.buddyActionDesc(S.buddyBlock, name)) { confirmBlock = UserRef(view.user.appId, name) }
                            }
                        }
                        // The two-way sharing switch for this buddy, with where it stands.
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(S.shareSwitchLabel, fontSize = 12.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
                                Text(
                                    when {
                                        view.bothShare -> S.shareBothOn
                                        view.iShare -> S.shareWaiting(name)
                                        view.theyShare -> S.shareTheyAsk(name)
                                        else -> S.shareOff
                                    },
                                    fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f)
                                )
                            }
                            androidx.compose.material.Switch(
                                checked = view.iShare,
                                onCheckedChange = { controller.setShareWith(view, it) },
                                colors = androidx.compose.material.SwitchDefaults.colors(
                                    checkedThumbColor = c.success, checkedTrackColor = c.success,
                                    uncheckedThumbColor = Color(0xFF9AA0A6), uncheckedTrackColor = Color(0xFF9AA0A6)
                                ),
                                modifier = Modifier.semantics { contentDescription = S.buddyActionDesc(S.shareSwitchLabel, name) }
                            )
                        }
                        // Secondary actions: request-now + history, only useful when live.
                        if (isLive) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                val canRequest = controller.canRequestLocation(view.user.appId, nowTick)
                                Text(
                                    if (canRequest) "📍 ${S.buddyRequestLocation}" else "⏳ ${S.buddyRequestCooldown}",
                                    fontSize = 11.sp,
                                    color = if (canRequest) c.onSecondary else c.onSecondary.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .then(
                                            if (canRequest) Modifier.clickable {
                                                AppLogger.log(context, LogCategory.UI, "Buddy Link: requested buddy location")
                                                controller.requestBuddyLocation(view.user.appId)
                                            } else Modifier
                                        )
                                        .semantics { contentDescription = S.buddyRequestLocation }
                                )
                                Text(
                                    if (controller.showHistory) "🧭 ${S.buddyHistoryHide}" else "🧭 ${S.buddyHistoryShow}",
                                    fontSize = 11.sp, color = c.onSecondary,
                                    modifier = Modifier.clickable { controller.toggleHistory() }
                                )
                                // Run together from the buddy's own row (V1.71), when not already
                                // on an activity or waiting on another invite.
                                val activity by LiveActivityBus.state.collectAsState()
                                if (activity == LiveActivityState.IDLE && controller.outgoingRun == null) {
                                    Text(
                                        "🤝 ${S.runTogetherRowAction}",
                                        fontSize = 11.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clickable { controller.askToRun(view) }
                                            .semantics { contentDescription = S.runTogetherRowAction }
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
                // Tap-to-locate reason line, rendered ONCE below the list (same small
                // treatment as `codeMsg`). Valid as a single line only under the v1 1:1
                // invariant noted where `locateMsg` is declared above.
                locateMsg?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.85f))
                }
            }

            // ── Blocked ──────────────────────────────────────────────────────
            // Block is reversible: the accepted link is preserved, so a blocked buddy
            // still arrives as a named BuddyView (controller.blockedBuddies) and is shown
            // with its real display name. Legacy blocks whose link was torn down under the
            // old build survive only as ids (controller.blockedOnlyIds) and render short.
            // A single tap unblocks immediately (no confirm dialog) and the buddy returns
            // to the active list via the reactive observeBuddies flow.
            if (controller.blockedBuddies.isNotEmpty() || controller.blockedOnlyIds.isNotEmpty()) {
                BuddyGroupHeader(S.buddyBlocked)
                controller.blockedBuddies.forEach { view ->
                    val blockedName = view.user.displayName
                        .ifBlank { controller.blocked[view.user.appId].orEmpty() }
                        .ifBlank { shortId(view.user.appId) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // One-tap unblock — tapping reinstates the buddy immediately.
                        // .padding(vertical = 8.dp) keeps the touch target ≥ 48dp.
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppLogger.log(context, LogCategory.PROFILE, "Buddy Link: unblocked a buddy")
                                    controller.unblock(view.user.appId)
                                }
                                .semantics { contentDescription = S.buddyActionDesc(S.buddyUnblock, blockedName) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(blockedName, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.7f))
                            Text(S.buddyBlocked, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.6f))
                        }
                    }
                    Divider(color = c.onSecondary.copy(alpha = 0.12f))
                }
                controller.blockedOnlyIds.forEach { appId ->
                    val blockedName = controller.blocked[appId].orEmpty().ifBlank { shortId(appId) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppLogger.log(context, LogCategory.PROFILE, "Buddy Link: unblocked a buddy")
                                    controller.unblock(appId)
                                }
                                .semantics { contentDescription = S.buddyActionDesc(S.buddyUnblock, blockedName) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(blockedName, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.7f))
                            Text(S.buddyBlocked, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.6f))
                        }
                    }
                    Divider(color = c.onSecondary.copy(alpha = 0.12f))
                }
            }

            // ── Danger zone: delete all Buddy Link data (Req 8.4) ──────────────
            // Solid c.error bar + white text: a 12% red tint with red text was
            // near-unreadable on the pane colour.
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(c.error)
                    .clickable { confirmDelete = true }
                    .padding(14.dp)
                    .semantics { contentDescription = S.buddyDeleteData },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("🗑", fontSize = 18.sp)
                Text(S.buddyDeleteData, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // ── Consent dialog (step 1 of enable, G3) ────────────────────────────────
    if (showConsent) {
        BuddyDialog(
            title = S.buddyLinkConsentTitle,
            body = S.buddyLinkConsentBody,
            confirmLabel = S.buddyLinkConsentAgree,
            dismissLabel = S.buddyLinkConsentDecline,
            onConfirm = { proceedAfterConsent() },
            onDismiss = { showConsent = false }
        )
    }


    // ── Unlink confirmation ──────────────────────────────────────────────────
    confirmRemove?.let { link ->
        BuddyDialog(
            title = S.buddyRemove,
            body = S.buddyRemoveConfirm,
            confirmLabel = S.buddyRemove,
            dismissLabel = S.buddyDecline,
            onConfirm = { controller.remove(link.linkId); confirmRemove = null },
            onDismiss = { confirmRemove = null }
        )
    }

    // ── Block confirmation ─────────────────────────────────────────────────────
    confirmBlock?.let { person ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirmBlock = null }) {
            BuddyDialog(
                title = S.buddyBlock,
                body = S.buddyBlockConfirm,
                confirmLabel = S.buddyBlock,
                dismissLabel = S.usernameCancel,
                onConfirm = {
                    AppLogger.log(context, LogCategory.PROFILE, "Buddy Link: blocked a user")
                    controller.block(person.appId, person.name); confirmBlock = null
                },
                onDismiss = { confirmBlock = null }
            )
        }
    }

    reporting?.let { person -> ReportDialog(controller, person) { reporting = null } }

    // ── Delete-all confirmation (Req 8.4) ──────────────────────────────────────
    if (confirmDelete) {
        BuddyDialog(
            title = S.buddyDeleteData,
            body = S.buddyDeleteConfirm,
            confirmLabel = S.buddyDeleteData,
            dismissLabel = S.buddyDecline,
            onConfirm = {
                AppLogger.log(context, LogCategory.PROFILE, "Buddy Link: delete-all-data invoked")
                controller.deleteAllData(); confirmDelete = false
            },
            onDismiss = { confirmDelete = false }
        )
    }

    // ── Route-share consent (switch PING -> ROUTE, req 5a) ───────────────────
    if (showRouteConsent) {
        RouteConsentDialog(
            onAgree = { controller.enableRouteMode(); showRouteConsent = false },
            onDecline = { showRouteConsent = false }
        )
    }

    // ── Route-active re-alert (fires on each enable while ROUTE, req 5b) ──────
    // A notice, not a choice: both actions just dismiss (consume the one-shot flag).
    if (controller.routeActiveAlertPending) {
        BuddyDialog(
            title = S.buddyRouteActiveTitle,
            body = S.buddyRouteActiveBody,
            confirmLabel = S.buddyRouteActiveAck,
            dismissLabel = S.buddyRouteActiveAck,
            onConfirm = { controller.consumeRouteActiveAlert() },
            onDismiss = { controller.consumeRouteActiveAlert() }
        )
    }
}

/**
 * The "Share live location" card (S2). Rendered below the buddy-code card, gated by
 * `controller.enabled` like the rest of the section. Two states:
 *  - no active share: an optional opt-in label (reveal pattern) above a create pill;
 *  - active share: a status row (live dot + "Live for …" + destructive Stop pill), then
 *    Copy + Share pills (reusing the Clipboard + ACTION_SEND pattern). The raw URL is
 *    not displayed. A failed revoke keeps the active state (the controller clears
 *    activeShare only on success). All colours come from JogginTheme.colors.
 */
@Composable
private fun ShareLiveLocationCard(controller: BuddyLinkController) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current

    // Transient status line mirroring codeMsg/cheerMsg.
    var shareMsg by remember { mutableStateOf<String?>(null) }
    // A web link is one-way, so it is only created after this warning is accepted.
    var confirmCreate by remember { mutableStateOf(false) }
    // Opt-in optional label field (hidden until the user reveals it), like the
    // add-by-code reveal pattern.
    var labelRevealed by remember { mutableStateOf(false) }
    var labelInput by remember { mutableStateOf("") }
    // Ticks so the "Live for …" remaining-time line counts down without a backend event.
    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(controller.activeShare) {
        while (true) { nowTick = System.currentTimeMillis(); kotlinx.coroutines.delay(30_000L) }
    }

    if (confirmCreate) {
        BuddyDialog(
            title = S.shareWarnTitle,
            body = S.shareWarnBody,
            confirmLabel = S.shareLiveCreate,
            dismissLabel = S.buddyDecline,
            onConfirm = {
                confirmCreate = false
                controller.createShareLink(labelInput.ifBlank { null }) { result ->
                    shareMsg = when (result) {
                        is BuddyResult.Success -> {
                            labelInput = ""; labelRevealed = false
                            S.shareLinkCreated
                        }
                        is BuddyResult.Failure -> S.shareLinkCreateFailed
                    }
                }
            },
            onDismiss = { confirmCreate = false }
        )
    }

    Spacer(Modifier.height(4.dp))
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(c.primary.copy(alpha = 0.10f)).padding(14.dp)
    ) {
        // Same size/weight/colour as the "Your Buddy code" / "Share my route" titles.
        Text(S.shareLiveTitle, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))

        val share = controller.activeShare
        if (share == null) {
            // No active share: an optional label (link → themed field), then the create pill.
            if (!labelRevealed) {
                // c.onSecondary, not c.primary: primary == the pane colour in every theme.
                Text(
                    "✏️ ${S.shareLiveLabelHint}", fontSize = 12.sp,
                    color = c.onSecondary.copy(alpha = 0.75f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { labelRevealed = true }
                        .padding(vertical = 4.dp)
                        .semantics { contentDescription = S.shareLiveLabelHint }
                )
            } else {
                androidx.compose.material.TextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    singleLine = true,
                    placeholder = { Text(S.shareLiveLabelHint, fontSize = 12.sp) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                    colors = androidx.compose.material.TextFieldDefaults.textFieldColors(
                        textColor = c.onSecondary,
                        backgroundColor = Color.Transparent,
                        cursorColor = c.onSecondary,
                        focusedIndicatorColor = c.onSecondary,
                        unfocusedIndicatorColor = c.onSecondary.copy(alpha = 0.5f),
                        placeholderColor = c.onSecondary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.primary)
                    .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                    .clickable { confirmCreate = true }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { contentDescription = S.shareLiveCreate }
            ) {
                Text("🔗 ${S.shareLiveCreate}", fontSize = 12.sp, color = c.onPrimary,
                    fontWeight = FontWeight.SemiBold)
            }
        } else {
            // Active share: one status row (live dot + time left · Stop pill), then
            // Copy / Share pills. The long raw URL is not shown — Copy/Share carry it.
            val url = controller.shareUrl(share.token)
            val remaining = formatShareRemaining(ShareLifetime.remainingMs(share.expiresAtMs, nowTick))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c.success))
                Spacer(Modifier.width(8.dp))
                Text(S.shareLiveRemaining(remaining), fontSize = 13.sp, color = c.onSecondary,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                DangerPill(S.shareLiveStopPill, S.shareLiveStop) {
                    controller.revokeShareLink { result ->
                        shareMsg = when (result) {
                            is BuddyResult.Success -> S.shareLinkStopped
                            is BuddyResult.Failure -> S.shareLinkStopFailed
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Outside an activity the link only moves when a new ping is sent.
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.primary)
                    .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                    .clickable {
                        controller.pingShareLink { sent ->
                            shareMsg = if (sent) S.shareLinkPingSent else S.shareLinkPingFailed
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { contentDescription = S.shareLinkPing }
            ) {
                Text("📍 ${S.shareLinkPing}", fontSize = 12.sp, color = c.onPrimary,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Copy pill.
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.primary)
                        .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Share link", url))
                            AppLogger.log(context, LogCategory.UI, "Buddy Link: share link copied")
                            shareMsg = S.shareLinkCopied
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { contentDescription = S.shareLiveCopy }
                ) {
                    Text("📋 ${S.buddyCodeCopy}", fontSize = 12.sp, color = c.onPrimary,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                // Share pill (ACTION_SEND chooser).
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.primary)
                        .border(BorderStroke(1.dp, c.onSurface.copy(alpha = 0.5f)), CircleShape)
                        .clickable {
                            AppLogger.log(context, LogCategory.UI, "Buddy Link: share link shared")
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, S.shareLiveShareSubject)
                                putExtra(Intent.EXTRA_TEXT, S.shareLiveShareBody(url))
                            }
                            context.startActivity(Intent.createChooser(send, S.shareLiveShareSubject))
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { contentDescription = S.shareLiveShareSubject }
                ) {
                    Text("↗ ${S.shareLiveSharePill}", fontSize = 12.sp, color = c.onPrimary,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        // Backend status note (non-blocking, Req 10) — same as the code card.
        if (!controller.backendAvailable) {
            Spacer(Modifier.height(10.dp))
            WarningNote(S.buddyUnavailableBackend)
        }

        shareMsg?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(msg, fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.85f))
        }
    }
}

/** Format a remaining-millis duration as a compact "Hh Mm" (e.g. "3h 40m"), minute "0m". */
internal fun formatShareRemaining(remainingMs: Long): String {
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

/**
 * A compact destructive action pill: solid c.error background + white text, so it stays
 * legible on the pane colour (red text on the pane was hard to read).
 */
@Composable
private fun DangerPill(label: String, description: String, onClick: () -> Unit) {
    val c = JogginTheme.colors
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(c.error)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .semantics { contentDescription = description }
    ) {
        Text(label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * A warning/status note: solid c.error box + white text with a ⚠️, so it stays legible on
 * the pane colour (small red text on the pane was hard to read). Same treatment as
 * [DangerPill] and the delete-data bar.
 */
@Composable
private fun WarningNote(text: String) {
    val c = JogginTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.error)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("⚠️", fontSize = 13.sp)
        Text(text, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

private const val CHEER_SHOWN_MS = 10_000L

private object NormalSpeed : MotionDurationScale {
    override val scaleFactor = 1f
}

/** Falls faster and faster, then bounces three times, each lower than the last. */
private val GravityBounce = Easing { t ->
    val k = 7.5625f
    when {
        t < 1f / 2.75f -> k * t * t
        t < 2f / 2.75f -> { val u = t - 1.5f / 2.75f; k * u * u + 0.75f }
        t < 2.5f / 2.75f -> { val u = t - 2.25f / 2.75f; k * u * u + 0.9375f }
        else -> { val u = t - 2.625f / 2.75f; k * u * u + 0.984375f }
    }
}

/**
 * A cheer received from this buddy ([cheerAt], null when there is none to show): a small bubble
 * drops in and bounces, swells into a larger one, then the emoji pops up inside it. It floats
 * until the cheer is over, then bursts. The spot is always laid out, so nothing jumps and it can
 * report when all of it is on screen: the options pane stays composed while it is closed, so
 * being composed does not mean being seen.
 */
@Composable
private fun CheerBubble(cheerAt: Long?, onScreenChanged: (Boolean) -> Unit) {
    val c = JogginTheme.colors
    val drop = remember { Animatable(0f) }      // 0 = above the card, 1 = landed
    val size = remember { Animatable(0f) }      // 1 = the large bubble
    val emoji = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }      // the bubble's opacity
    val float = remember { Animatable(0f) }     // 0..1, the gentle bobbing
    LaunchedEffect(cheerAt) {
        // Runs at the same speed whatever the phone's animation scale. Off (0) stays off: that is
        // the accessibility setting, and the finished bubble then simply appears.
        val off = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        withContext(if (off) EmptyCoroutineContext else NormalSpeed) {
            if (cheerAt != null) {
                drop.snapTo(0f); size.snapTo(0.35f); emoji.snapTo(0f); float.snapTo(0f); fade.snapTo(1f)
                drop.animateTo(1f, tween(1100, easing = GravityBounce))
                size.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow, visibilityThreshold = 0.02f))
                emoji.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
                if (!off) float.animateTo(1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse))
            } else if (fade.value > 0f) {
                launch { size.animateTo(1.35f, tween(220)) }
                fade.animateTo(0f, tween(220))
            }
        }
    }
    Box(
        modifier = Modifier.size(52.dp).onGloballyPositioned {
            val seen = it.boundsInWindow()
            onScreenChanged(seen.width >= it.size.width - 1 && seen.height >= it.size.height - 1)
        },
        contentAlignment = Alignment.Center
    ) {
        if (fade.value > 0f) {
            Box(
                modifier = Modifier.size(48.dp)
                    .graphicsLayer {
                        translationY = (drop.value - 1f) * 70.dp.toPx() - float.value * 4.dp.toPx()
                        scaleX = size.value
                        scaleY = size.value
                        alpha = fade.value
                    }
                    .clip(CircleShape)
                    .background(c.onSecondary.copy(alpha = 0.30f))
                    .border(BorderStroke(2.dp, c.onSecondary.copy(alpha = 0.9f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                // The shine that makes it read as a bubble.
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 11.dp, top = 8.dp).size(9.dp, 6.dp)
                        .clip(CircleShape).background(c.onSecondary.copy(alpha = 0.9f))
                )
                Text("👏", fontSize = 22.sp, modifier = Modifier.graphicsLayer {
                    scaleX = emoji.value
                    scaleY = emoji.value
                    alpha = emoji.value.coerceIn(0f, 1f)
                })
            }
        }
    }
}

/** A small section sub-header used inside the Buddy Link section. */
@Composable
private fun BuddyGroupHeader(title: String) {
    val c = JogginTheme.colors
    Spacer(Modifier.height(14.dp))
    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
    Spacer(Modifier.height(4.dp))
}

/** Compact display form of an App ID (UUIDs are long) for lists without a name. */
internal fun buddyShortId(appId: String): String =
    if (appId.length <= 10) appId else appId.take(6) + "…" + appId.takeLast(4)

/**
 * Pure helpers for the V1.48 code-based invite flow. The "code" IS the raw appId (a
 * UUID with dashes removed → 32 lowercase hex chars); these only format/parse it for
 * display and entry, and are unit-tested in BuddyCodeTest.
 */

/** Group a raw appId into readable 4-char chunks for display (never used as the key). */
internal fun formatBuddyCode(rawId: String): String =
    rawId.chunked(4).joinToString(" ")

/** Normalize a pasted/typed code to the appId form: strip spaces + dashes, lowercase. */
internal fun normalizeBuddyCode(input: String): String =
    input.filterNot { it == ' ' || it == '-' }.lowercase()

/** A valid appId code is exactly 32 hex characters (a dash-stripped UUID). */
internal fun isValidBuddyCode(normalized: String): Boolean =
    normalized.length == 32 && normalized.all { it in '0'..'9' || it in 'a'..'f' }

/** Format a "member since" epoch-ms time the same way the Achievements screen does. */
internal fun formatMemberDate(epochMs: Long): String =
    java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
        .format(java.util.Date(epochMs))

// Local alias so existing call sites in this file stay unchanged.
private fun shortId(appId: String): String = buddyShortId(appId)

/**
 * The Accept/Ignore invite dialog shown to the RECIPIENT when they open an invite link
 * (required behavior #2). [senderLabel] identifies the sender (display name if known,
 * else a short id). Accept drives the recipient-side pairing; Ignore discards cleanly.
 */
@Composable
fun BuddyInviteDialog(senderLabel: String, onAccept: () -> Unit, onIgnore: () -> Unit) {
    val S = LocalStrings.current
    BuddyDialog(
        title = S.buddyInviteDialogTitle,
        body = S.buddyInviteDialogBody(senderLabel),
        confirmLabel = S.buddyInviteAccept,
        dismissLabel = S.buddyInviteIgnore,
        onConfirm = onAccept,
        onDismiss = onIgnore
    )
}

/** Consent to share my route, from the Share-my-route toggle or the start-of-activity prompt. */
@Composable
fun RouteConsentDialog(onAgree: () -> Unit, onDecline: () -> Unit) {
    val S = LocalStrings.current
    BuddyDialog(
        title = S.buddyRouteConsentTitle,
        body = S.buddyRouteConsentBody,
        confirmLabel = S.buddyRouteConsentAgree,
        dismissLabel = S.buddyRouteConsentDecline,
        onConfirm = onAgree,
        onDismiss = onDecline
    )
}

/**
 * The home-card entry point for running together. Its own composable because
 * [BuddyLinkController.primaryBuddyView] reads the 3s tick, which must not recompose JogApp.
 */
@Composable
fun RunTogetherRow(controller: BuddyLinkController, activityType: Int, onPickBuddy: () -> Unit) {
    val S = LocalStrings.current
    val c = JogginTheme.colors
    val waiting = controller.outgoingRun
    val live = controller.liveBuddies
    val buddy = live.singleOrNull()
    val label = when {
        waiting != null -> S.runTogetherWaiting(waiting.buddyName)
        buddy != null -> S.runTogetherJoin(activityType, buddy.user.displayName.ifBlank { buddyShortId(buddy.user.appId) })
        live.size > 1 -> S.runTogetherChoose(activityType)
        else -> null
    }
    if (label != null) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.primary)
                    .clickable(enabled = waiting == null && live.isNotEmpty()) {
                        if (buddy != null) controller.askToRun(buddy) else onPickBuddy()
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.onPrimary, textAlign = TextAlign.Center)
            }
            if (waiting != null) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.divider.copy(alpha = 0.3f))
                        .clickable { controller.cancelRunInvite() }.padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(S.buddyRouteConsentDecline, fontSize = 13.sp, color = c.onSurface) }
            }
        }
    }
    controller.runNotice?.let { notice ->
        Spacer(Modifier.height(8.dp))
        Text(
            when (notice.kind) {
                RunNotice.Kind.DECLINED -> S.runTogetherDeclined(notice.buddyName)
                RunNotice.Kind.NO_ANSWER -> S.runTogetherNoAnswer(notice.buddyName)
                RunNotice.Kind.SEND_FAILED -> S.runTogetherSendFailed
            },
            fontSize = 12.sp, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        LaunchedEffect(notice) { delay(6000L); controller.consumeRunNotice() }
    }
}

/** Several buddies are online: pick who to invite. */
@Composable
fun RunTogetherPickDialog(buddies: List<BuddyView>, activityType: Int, onPick: (BuddyView) -> Unit, onCancel: () -> Unit) {
    val S = LocalStrings.current
    val c = JogginTheme.colors
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f).clip(RoundedCornerShape(16.dp))
                .background(c.secondary).padding(20.dp)
                .clickable(enabled = false) {}
        ) {
            Text(S.runTogetherPickTitle(activityType), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
            Spacer(Modifier.height(12.dp))
            if (buddies.isEmpty()) {
                Text(S.runTogetherNobodyOnline, fontSize = 13.sp, color = c.onSecondary.copy(alpha = 0.85f))
            }
            buddies.forEach { view ->
                val name = view.user.displayName.ifBlank { buddyShortId(view.user.appId) }
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                        // c.primary == c.secondary (this card) in every theme: tint with onSecondary.
                        .background(c.onSecondary.copy(alpha = 0.15f)).clickable { onPick(view) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) { Text("🤝  $name", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.onSecondary) }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(c.divider.copy(alpha = 0.3f)).clickable(onClick = onCancel).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) { Text(S.buddyRouteConsentDecline, fontSize = 13.sp, color = c.onSecondary) }
        }
    }
}

/** Confirms sending a run-together invite, stating what it will share. */
@Composable
fun RunTogetherSendDialog(buddy: BuddyView, activityType: Int, onSend: () -> Unit, onCancel: () -> Unit) {
    val S = LocalStrings.current
    val name = buddy.user.displayName.ifBlank { buddyShortId(buddy.user.appId) }
    BuddyDialog(
        title = S.runTogetherJoin(activityType, name),
        body = S.runTogetherSendBody(name),
        confirmLabel = S.runTogetherSend,
        dismissLabel = S.buddyRouteConsentDecline,
        onConfirm = onSend,
        onDismiss = onCancel
    )
}

/** Asks the invited buddy to join, stating what accepting will share. */
@Composable
fun RunTogetherInviteDialog(invite: RunSignal, onAccept: () -> Unit, onDecline: () -> Unit) {
    val S = LocalStrings.current
    val name = invite.fromName.ifBlank { buddyShortId(invite.fromAppId) }
    BuddyDialog(
        title = S.runTogetherInviteTitle(invite.activityType, name),
        body = S.runTogetherInviteBody(name),
        confirmLabel = S.runTogetherAccept,
        dismissLabel = S.runTogetherNotNow,
        onConfirm = onAccept,
        onDismiss = onDecline
    )
}

/**
 * SECURITY (2026-11-25): asks before a restore takes on the Buddy Link identity in a backup
 * file, since a backup from someone else would bring their buddies (who then see you).
 */
@Composable
fun RestoreBuddyIdentityDialog(appId: String, onAdopt: () -> Unit, onSkip: () -> Unit) {
    val S = LocalStrings.current
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onSkip,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BuddyDialog(
            title = S.restoreBuddyTitle,
            body = S.restoreBuddyBody(buddyShortId(appId)),
            confirmLabel = S.restoreBuddyAdopt,
            dismissLabel = S.restoreBuddySkip,
            onConfirm = onAdopt,
            onDismiss = onSkip
        )
    }
}

/**
 * A lightweight themed confirm/cancel dialog. Uses a plain overlay + card rather than
 * Material AlertDialog so it matches the app's custom theme colours.
 */
@Composable
internal fun BuddyDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = JogginTheme.colors
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f).clip(RoundedCornerShape(16.dp))
                .background(c.secondary).padding(20.dp)
                // Absorb clicks so tapping the card doesn't dismiss.
                .clickable(enabled = false) {}
        ) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
            Spacer(Modifier.height(12.dp))
            Text(body, fontSize = 13.sp, color = c.onSecondary.copy(alpha = 0.85f), lineHeight = 18.sp)
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.divider.copy(alpha = 0.3f))
                        .clickable(onClick = onDismiss).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(dismissLabel, fontSize = 13.sp, color = c.onSecondary) }
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.primary)
                        .clickable(onClick = onConfirm).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(confirmLabel, fontSize = 13.sp, color = c.onPrimary, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** This app's page in system Settings, where a refused location permission can be granted. */
private fun appSettingsIntent(packageName: String): Intent =
    Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.fromParts("package", packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
