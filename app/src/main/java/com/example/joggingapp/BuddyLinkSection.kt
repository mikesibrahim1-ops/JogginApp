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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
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
fun BuddyLinkSection(
    controller: BuddyLinkController,
    userName: String,
    activityType: Int = 0,
    savedRoutes: List<SavedRoute> = emptyList()
) {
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
    // The buddy whose page is open (V1.76), by App ID.
    var openBuddyId by remember { mutableStateOf<String?>(null) }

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
                // ── Share live location (S2 public link for non-app viewers) ──────
                // The card owns its own leading Spacer(12.dp).
                ShareLiveLocationCard(controller)

                // ── Multiwalk: the Buddy code tools, folded away until wanted ─────
                CollapsibleSection(S.multiwalkTitle, leadingEmoji = "👥", sub = true) {
                Text(S.multiwalkCaption, fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.75f))
                Spacer(Modifier.height(10.dp))
                // Pick several buddies to walk with in one go.
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.onSecondary)
                        .clickable(enabled = controller.outgoingRun == null) { controller.askToRunWith(emptyList()) }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("👥  ${S.multiwalkStart}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.secondary)
                }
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
                } // end Multiwalk sub-section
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

            // ── Buddies (V1.76): a short row each; tap it for the buddy's page ──
            BuddyGroupHeader(S.buddyBuddies)
            if (controller.activeBuddies.isEmpty()) {
                Text("—", fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.5f))
            } else {
                // The latest line for one buddy (why the invite can't go, or the cheer result): App ID → text.
                var rowMsg by remember { mutableStateOf<Pair<String, String>?>(null) }
                LaunchedEffect(rowMsg) { if (rowMsg != null) { delay(8000L); rowMsg = null } }
                controller.activeBuddies.forEach { view ->
                    val appId = view.user.appId
                    // Reads the controller's 3s livenessTick, so the row follows the buddy going live.
                    val isLive = controller.isBuddyLive(view)
                    val name = view.user.displayName.ifBlank { shortId(appId) }
                    // A cheer from this buddy stays for 10 seconds, counted from when the card is on screen.
                    val cheerAt = controller.cheersToShow[appId]
                    var cheerSpotOnScreen by remember(appId) { mutableStateOf(false) }
                    val showCheer = cheerAt != null && cheerSpotOnScreen
                    LaunchedEffect(appId, cheerAt, cheerSpotOnScreen) {
                        if (cheerAt != null && cheerSpotOnScreen) {
                            delay(CHEER_SHOWN_MS)
                            controller.cheerShown(appId, cheerAt)
                        }
                    }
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
                        // Picture, name and status: the whole line opens the buddy's page.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { openBuddyId = appId }
                                .semantics { contentDescription = S.buddyOpenPageDesc(name) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BuddyAvatar(name, controller.buddyPhotos[appId], 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontSize = 16.sp, color = c.onSecondary, fontWeight = FontWeight.Bold, maxLines = 1)
                                Spacer(Modifier.height(2.dp))
                                BuddyStatusLine(view, isLive)
                            }
                            CheerBubble(cheerAt.takeIf { showCheer }) { cheerSpotOnScreen = it }
                            Text("›", fontSize = 24.sp, color = c.onSecondary.copy(alpha = 0.7f))
                        }
                        AnimatedVisibility(showCheer) {
                            Text(S.buddyCheerReceived(name), fontSize = 13.sp, color = c.onSecondary,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 4.dp))
                        }
                        // The priority: invite them to an activity. Then the quick cheer.
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InviteButton(controller, view, isLive, activityType, Modifier.weight(1f),
                                onInvite = { rowMsg = null; controller.askToRun(view) },
                                onBlocked = { rowMsg = appId to it })
                            CheerButton(controller, view, userName) { rowMsg = appId to it }
                        }
                        rowMsg?.takeIf { it.first == appId }?.let { (_, msg) ->
                            Text(msg, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.9f),
                                modifier = Modifier.padding(bottom = 8.dp))
                        }
                    }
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

    // ── A buddy's page (V1.76) ────────────────────────────────────────────────
    openBuddyId?.let { id ->
        BuddyPage(
            controller = controller, appId = id, userName = userName, activityType = activityType,
            savedRoutes = savedRoutes, nowTick = nowTick,
            // The send box lives on the home screen, so the page closes first.
            onInvite = { view -> openBuddyId = null; controller.askToRun(view) },
            onClose = { openBuddyId = null }
        )
    }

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
 * The home-card entry point for walking together: a half-circle tab with two people, glued to
 * the screen's left edge. A tap slides it open to show the action; tapping that text invites.
 * It stays open while an invite is out, and shows a declined / no-answer note the same way.
 * Its own composable because the controller's buddy state must not recompose JogApp.
 */
@Composable
fun RunTogetherTab(
    controller: BuddyLinkController, activityType: Int, modifier: Modifier = Modifier,
    /** Centre line (px, in the parent's coordinates) to sit on while folded: the Walk/Start row. */
    restCenterY: Float = 0f,
    /** Centre line (px) while open: the idle stats row, so the pill never covers Start. */
    openCenterY: Float = 0f,
) {
    val S = LocalStrings.current
    val c = JogginTheme.colors
    val waiting = controller.outgoingRun
    val notice = controller.runNotice
    val buddies = controller.invitableBuddies
    if (waiting == null && notice == null && buddies.isEmpty()) return
    val buddy = buddies.singleOrNull()
    val action = if (buddy != null) S.runTogetherJoin(activityType, buddy.user.displayName.ifBlank { buddyShortId(buddy.user.appId) })
        else S.runTogetherChoose(activityType)
    var open by remember { mutableStateOf(false) }
    val text = when {
        waiting != null -> "⏳ " + waitingText(waiting, S)
        notice != null -> when (notice.kind) {
            RunNotice.Kind.DECLINED -> S.runTogetherDeclined(notice.buddyName)
            RunNotice.Kind.NO_ANSWER -> S.runTogetherNoAnswer(notice.buddyName)
            RunNotice.Kind.SEND_FAILED -> S.runTogetherSendFailed
        }
        else -> action
    }
    val shown = open || waiting != null || notice != null
    // Folds itself away again if left alone.
    LaunchedEffect(open) { if (open) { delay(6000L); open = false } }
    if (notice != null) LaunchedEffect(notice) { delay(6000L); controller.consumeRunNotice() }

    val half = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    val anim = tween<androidx.compose.ui.unit.IntSize>(250)
    // Floats over the card (no row of its own, so no gap): level with the Walk/Start row,
    // sliding up to the stats row while open or waiting.
    val half48 = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    val top by androidx.compose.animation.core.animateFloatAsState(
        (if (shown) openCenterY else restCenterY) - half48, tween(250), label = "runTogetherY")
    Box(modifier.fillMaxWidth().height(48.dp)
        .offset { androidx.compose.ui.unit.IntOffset(0, top.toInt()) }) {
        Row(
            // The card's 24 dp side padding is undone, so the flat side sits on the screen edge.
            Modifier.align(Alignment.CenterStart).offset(x = (-24).dp).height(48.dp)
                .shadow(4.dp, half).clip(half).background(c.primary)
                .semantics { contentDescription = action },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.fillMaxHeight().clickable { open = !open }.padding(start = 6.dp, end = 8.dp),
                contentAlignment = Alignment.Center) {
                TwoPeopleIcon(c.onPrimary, Modifier.size(24.dp))
            }
            AnimatedVisibility(
                visible = shown,
                enter = expandHorizontally(anim, expandFrom = Alignment.Start) + fadeIn(),
                exit = shrinkHorizontally(anim, shrinkTowards = Alignment.Start) + fadeOut()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.onPrimary,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 250.dp)
                            .clickable(enabled = waiting == null && notice == null) {
                                open = false
                                // One buddy: ticked already. Several: pick in the send box.
                                controller.askToRunWith(listOfNotNull(buddy?.user?.appId))
                            }
                            .padding(vertical = 14.dp).padding(end = if (waiting != null) 2.dp else 20.dp))
                    if (waiting != null) {
                        Box(Modifier.fillMaxHeight().clickable { controller.cancelRunInvite() }
                            .padding(start = 8.dp, end = 18.dp), contentAlignment = Alignment.Center) {
                            Text("✕", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

/** Two people, one in front of the other: drawn, as the app has no icon library. */
@Composable
private fun TwoPeopleIcon(color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        fun person(cx: Float, scale: Float, tint: Color) {
            val r = w * 0.15f * scale
            val headY = h * (0.62f - 0.34f * scale)
            drawCircle(tint, r, androidx.compose.ui.geometry.Offset(cx, headY))
            val bw = w * 0.52f * scale
            val top = headY + r * 1.25f
            drawArc(tint, 180f, 180f, useCenter = true,
                topLeft = androidx.compose.ui.geometry.Offset(cx - bw / 2f, top),
                size = androidx.compose.ui.geometry.Size(bw, (h - top) * 2f))
        }
        person(w * 0.64f, 0.85f, color.copy(alpha = 0.7f))   // behind
        person(w * 0.38f, 1f, color)                          // in front
    }
}

/** "Waiting for Peach…", or for a multiwalk "1 joined · waiting for 2". */
internal fun waitingText(invite: OutgoingRunInvite, S: AppStrings): String =
    if (invite.invitees.size == 1) S.runTogetherWaiting(invite.invitees.first().name)
    else S.runTogetherWaitingGroup(invite.joined.size, invite.pending.size)

/**
 * The send box (V1.77): tick one buddy, or up to [MULTIWALK_MAX_INVITEES] for a multiwalk, pick
 * Walk / Run / Cycle (starting from the home screen's choice), and say what it will share.
 */
@Composable
fun RunTogetherSendDialog(
    buddies: List<BuddyView>,
    photos: Map<String, android.graphics.Bitmap?>,
    preselected: List<String>,
    activityType: Int,
    onSend: (List<BuddyView>, Int) -> Unit,
    onCancel: () -> Unit
) {
    val S = LocalStrings.current
    val c = JogginTheme.colors
    var type by remember { mutableStateOf(activityType) }
    var picked by remember { mutableStateOf(preselected.filter { id -> buddies.any { it.user.appId == id } }.toSet()) }
    fun nameOf(v: BuddyView) = v.user.displayName.ifBlank { buddyShortId(v.user.appId) }
    val chosen = buddies.filter { it.user.appId in picked }
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.88f).heightIn(max = 640.dp).clip(RoundedCornerShape(16.dp))
                .background(c.secondary).clickable(enabled = false) {}
                .verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Text(
                if (chosen.size == 1) S.runTogetherJoin(type, nameOf(chosen.first())) else S.runTogetherPickTitle(type),
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary
            )
            Spacer(Modifier.height(12.dp))
            if (buddies.isEmpty()) {
                Text(S.runTogetherNobodyOnline, fontSize = 13.sp, color = c.onSecondary.copy(alpha = 0.85f))
            }
            // Who: tick one, or several for a multiwalk.
            buddies.forEach { view ->
                val id = view.user.appId
                val on = id in picked
                val full = !on && picked.size >= MULTIWALK_MAX_INVITEES
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                        // c.primary == c.secondary (this card) in every theme: tint with onSecondary.
                        .background(c.onSecondary.copy(alpha = if (on) 0.22f else 0.08f))
                        .clickable(enabled = !full) { picked = if (on) picked - id else picked + id }
                        .semantics { contentDescription = nameOf(view) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BuddyAvatar(nameOf(view), photos[id], 34.dp)
                    Text(nameOf(view), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = c.onSecondary.copy(alpha = if (full) 0.45f else 1f), modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (on) c.onSecondary else Color.Transparent)
                            .border(BorderStroke(2.dp, c.onSecondary.copy(alpha = if (full) 0.35f else 0.8f)), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) { if (on) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.secondary) }
                }
            }
            if (buddies.size > MULTIWALK_MAX_INVITEES) {
                Text(S.runTogetherMaxPicked(MULTIWALK_MAX_INVITEES), fontSize = 11.sp,
                    color = c.onSecondary.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2).forEach { t ->
                    val sel = t == type
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) c.onSecondary else c.onSecondary.copy(alpha = 0.12f))
                            .border(BorderStroke(1.dp, c.onSecondary.copy(alpha = 0.45f)), RoundedCornerShape(12.dp))
                            .clickable { type = t }
                            .semantics { contentDescription = labelForMode(t, S) }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(emojiForMode(t), fontSize = 22.sp)
                        Text(labelForMode(t, S), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (sel) c.secondary else c.onSecondary, maxLines = 1)
                    }
                }
            }
            if (chosen.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(S.runTogetherSendBody(chosen.joinToString { nameOf(it) }), fontSize = 13.sp,
                    color = c.onSecondary.copy(alpha = 0.85f), lineHeight = 18.sp)
            }
            Spacer(Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.divider.copy(alpha = 0.3f))
                        .clickable(onClick = onCancel).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(S.buddyRouteConsentDecline, fontSize = 13.sp, color = c.onSecondary) }
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(c.onSecondary.copy(alpha = if (chosen.isEmpty()) 0.35f else 1f))
                        .clickable(enabled = chosen.isNotEmpty()) { onSend(chosen, type) }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (chosen.size > 1) S.runTogetherSendTo(chosen.size) else S.runTogetherSend,
                        fontSize = 13.sp, color = c.secondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Asks the invited buddy to join, stating what accepting will share. For a multiwalk it also
 * says who else is invited: [otherBuddies] by name, the [strangers] (not my buddies) counted.
 */
@Composable
fun RunTogetherInviteDialog(
    invite: RunSignal,
    otherBuddies: List<String> = emptyList(),
    strangers: Int = 0,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val S = LocalStrings.current
    val name = invite.fromName.ifBlank { buddyShortId(invite.fromAppId) }
    val others = if (otherBuddies.isEmpty() && strangers == 0) "" else S.runTogetherAlsoInvited(otherBuddies, strangers) + "\n\n"
    BuddyDialog(
        title = S.runTogetherInviteTitle(invite.activityType, name),
        body = others + S.runTogetherInviteBody(name),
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
