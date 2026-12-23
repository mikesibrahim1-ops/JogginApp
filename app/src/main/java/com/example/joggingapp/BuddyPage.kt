package com.example.joggingapp

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.joggingapp.ui.theme.JogginTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * V1.76 Buddy Link redesign: each buddy is a short row (picture, name, status, Invite, 💪) and
 * everything else lives on the buddy's own page, opened by tapping the row.
 */

/** An activity picked on a buddy's page: the history page scrolls to its card (V1.76). */
object HistoryFocusBus {
    @Volatile var pendingRouteId: String? = null
}

/** The buddy's picture, or their initial. */
@Composable
internal fun BuddyAvatar(name: String, picture: Bitmap?, size: Dp) {
    val c = JogginTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape).background(c.onSecondary.copy(alpha = 0.25f))
            .border(2.dp, c.onSecondary, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (picture != null) Image(picture.asImageBitmap(), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(name.take(1).uppercase(), fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold,
            color = c.onSecondary)
    }
}

/** Where this buddy stands, as one short line, and whether to show it as online. */
internal fun buddyStatus(view: BuddyView, isLive: Boolean, S: AppStrings): Pair<String, Boolean> = when {
    isLive -> S.buddyStatusOnline to true
    view.link?.state == BuddyLinkState.PENDING -> S.buddyStatusPending to false
    !view.iShare -> S.buddyStatusIDontShare to false
    !view.theyShare -> S.buddyStatusTheyDontShare to false
    else -> S.buddyStatusOffline to false
}

@Composable
internal fun BuddyStatusLine(view: BuddyView, isLive: Boolean, fontSize: Int = 11) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val (text, online) = buddyStatus(view, isLive, S)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape)
            .background(if (online) c.success else c.onSecondary.copy(alpha = 0.35f)))
        Text(text, fontSize = fontSize.sp, color = c.onSecondary.copy(alpha = 0.8f))
    }
}

/** The text explaining why [block] stops an invite to [name]. */
internal fun inviteBlockText(block: InviteBlock, name: String, S: AppStrings): String = when (block) {
    InviteBlock.WAITING_ON_THIS -> S.runTogetherWaiting(name)
    InviteBlock.OTHER_INVITE_OUT -> S.inviteBlockOther
    InviteBlock.BUSY -> S.inviteBlockBusy
}

/**
 * The big "Invite to a walk" button. Always shown: when the invite can't go now it is greyed,
 * and a tap says why ([onBlocked]) instead of opening the send box ([onInvite]). While my
 * invite to this buddy is out it turns into "Waiting for … · Cancel".
 */
@Composable
internal fun InviteButton(
    controller: BuddyLinkController,
    view: BuddyView,
    isLive: Boolean,
    activityType: Int,
    modifier: Modifier = Modifier,
    onInvite: () -> Unit,
    onBlocked: (String) -> Unit
) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val name = view.user.displayName.ifBlank { buddyShortId(view.user.appId) }
    val activity by LiveActivityBus.state.collectAsState()
    val block = InviteRules.blockReason(
        view.user.appId, controller.outgoingRun, activity == LiveActivityState.IDLE
    )
    val shape = RoundedCornerShape(12.dp)
    if (block == InviteBlock.WAITING_ON_THIS) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).clip(shape).background(c.onSecondary.copy(alpha = 0.25f))
                .padding(horizontal = 10.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
                Text("⏳ ${S.runTogetherWaiting(name)}", fontSize = 13.sp, color = c.onSecondary,
                    fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Box(Modifier.clip(shape).background(c.error).clickable { controller.cancelRunInvite() }
                .padding(horizontal = 14.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
                Text(S.buddyRouteConsentDecline, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }
    val ready = block == null
    // Inverted colours (pane text colour as the fill) so it stands out on the pane in every theme:
    // c.primary is the same colour as the pane.
    Box(
        modifier.clip(shape)
            .background(if (ready) c.onSecondary else c.onSecondary.copy(alpha = 0.18f))
            .clickable { if (block == null) onInvite() else onBlocked(inviteBlockText(block, name, S)) }
            .semantics { contentDescription = "${S.runTogetherInvite(activityType)}: $name" }
            .padding(horizontal = 10.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("🤝  ${S.runTogetherInvite(activityType)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (ready) c.secondary else c.onSecondary.copy(alpha = 0.6f), maxLines = 1)
    }
}

/** The one-tap 💪 cheer. [onResult] gets the line to show under the buttons. */
@Composable
internal fun CheerButton(controller: BuddyLinkController, view: BuddyView, userName: String, onResult: (String) -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val name = view.user.displayName.ifBlank { buddyShortId(view.user.appId) }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.onSecondary.copy(alpha = 0.15f))
            .border(BorderStroke(1.dp, c.onSecondary.copy(alpha = 0.4f)), RoundedCornerShape(12.dp))
            .clickable {
                // fromName is MY name: it is what the buddy is told.
                val decision = controller.sendCheer(view.user.appId, userName)
                onResult(when (decision.reason) {
                    CheerRateLimit.Reason.OK -> S.buddyCheerSent(name)
                    CheerRateLimit.Reason.COOLDOWN -> S.buddyCheerCooldown
                    CheerRateLimit.Reason.DAILY_CAP -> S.buddyCheerDailyCap
                })
            }
            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
            .semantics { contentDescription = S.buddyCheerDesc(name) },
        contentAlignment = Alignment.Center
    ) { Text("💪", fontSize = 20.sp) }
}

/**
 * A buddy's own page, full screen over the options pane: header with Invite and 💪, stats,
 * sharing and location, recent activities together, then Report / Remove / Block.
 * Reads the buddy afresh from the controller on every recomposition, so it stays current and
 * closes itself when the buddy leaves the list (removed, blocked, unlinked by them).
 */
@Composable
internal fun BuddyPage(
    controller: BuddyLinkController,
    appId: String,
    userName: String,
    activityType: Int,
    savedRoutes: List<SavedRoute>,
    nowTick: Long,
    onInvite: (BuddyView) -> Unit,
    onClose: () -> Unit
) {
    val view = controller.activeBuddies.firstOrNull { it.user.appId == appId }
    if (view == null) { LaunchedEffect(Unit) { onClose() }; return }
    // A run invite to me, or a run starting, is shown on the home screen: this page would hide it.
    if (controller.incomingRun != null || controller.runStart != null) { LaunchedEffect(Unit) { onClose() }; return }
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    val name = view.user.displayName.ifBlank { buddyShortId(appId) }
    val isLive = controller.isBuddyLive(view)
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val runs = remember(savedRoutes, appId, name) { InviteRules.runsWith(savedRoutes, appId, name) }
    // The page is its own window, which the app's safe-area padding doesn't reach and which
    // reports no insets of its own here. So the status bar and the phone's back/home buttons
    // are measured on the main screen, read before the Dialog takes over LocalView.
    val bars = rememberSystemBarsDp()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(c.secondary)) {
            Column(Modifier.fillMaxSize().padding(top = bars.first, bottom = bars.second).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                // ── Top bar ──
                Text("‹  ${S.buddyPageBack}", fontSize = 15.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose).padding(vertical = 10.dp, horizontal = 4.dp))

                // ── Header ──
                Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BuddyAvatar(name, controller.buddyPhotos[appId], 88.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    BuddyStatusLine(view, isLive, fontSize = 12)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    InviteButton(controller, view, isLive, activityType, Modifier.weight(1f),
                        onInvite = { onInvite(view) }, onBlocked = { message = it })
                    CheerButton(controller, view, userName) { message = it }
                }
                message?.let {
                    Text(it, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.9f), modifier = Modifier.padding(top = 8.dp))
                }

                // ── Stats ──
                PageCard(S.buddyPageStats) {
                    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
                    val km = remember(runs) { runs.sumOf { calcDistanceKm(it.points) } }
                    StatRow(S.buddyStatMemberSince,
                        view.user.createdAt.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) } ?: "—")
                    StatRow(S.buddyStatBuddiesSince,
                        view.link?.createdAt?.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) } ?: "—")
                    StatRow(S.buddyStatRunsTogether,
                        if (runs.isEmpty()) "—" else "${S.buddyTogetherCount(runs.size)} · ${String.format(Locale.getDefault(), "%.1f", Units.current.fromKm(km))} ${Units.current.distLabel(S)}")
                }

                // ── Sharing & location ──
                PageCard(S.buddyPageSharing) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(S.shareSwitchLabel, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
                            Text(
                                when {
                                    view.bothShare -> S.shareBothOn
                                    view.iShare -> S.shareWaiting(name)
                                    view.theyShare -> S.shareTheyAsk(name)
                                    else -> S.shareOff
                                },
                                fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.75f)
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
                    Text(S.shareSwitchExplain, fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    if (isLive) {
                        val canRequest = controller.canRequestLocation(appId, nowTick)
                        PageAction(if (canRequest) "📍  ${S.buddyRequestLocation}" else "⏳  ${S.buddyRequestCooldown}",
                            enabled = canRequest) {
                            AppLogger.log(context, LogCategory.UI, "Buddy Link: requested buddy location")
                            controller.requestBuddyLocation(appId)
                        }
                        PageAction("🗺  ${S.buddyShowOnMap}") {
                            AppLogger.log(context, LogCategory.UI, "Buddy Link: show buddy on map tapped")
                            BuddyFocusBus.pending = appId
                            onClose()
                        }
                        PageAction(if (controller.showHistory) "🧭  ${S.buddyHistoryHide}" else "🧭  ${S.buddyHistoryShow}") {
                            controller.toggleHistory()
                        }
                    } else {
                        // Why there is no location: the same reasons the old name tap gave.
                        val reason = when (BuddyLocate.decide(view)) {
                            BuddyLocate.Outcome.LOCATE -> null
                            BuddyLocate.Outcome.REASON_BUDDY_LINK_OFF -> S.buddyLocateLinkOff(name)
                            BuddyLocate.Outcome.REASON_SHARING_OFF -> S.buddyLocateSharingOff(name)
                            BuddyLocate.Outcome.REASON_STALE_OR_NO_FIX -> S.buddyLocateUnavailable(name)
                            BuddyLocate.Outcome.REASON_SWITCH_OFF ->
                                if (view.iShare) S.shareWaiting(name) else S.shareSwitchOnFirst(name)
                        }
                        reason?.let { Text(it, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.85f)) }
                    }
                }

                // ── Recent activities together ──
                PageCard(S.buddyPageRecentRuns) {
                    if (runs.isEmpty()) {
                        Text(S.buddyPageNoRuns, fontSize = 12.sp, color = c.onSecondary.copy(alpha = 0.8f))
                    }
                    val fmt = remember { SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()) }
                    runs.take(5).forEach { r ->
                        val km = remember(r.id) { calcDistanceKm(r.points) }
                        val dur = remember(r.id) { calcDurationSeconds(r.points) }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                                .background(c.onSecondary.copy(alpha = 0.10f))
                                .clickable {
                                    HistoryFocusBus.pendingRouteId = r.id
                                    onClose()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(emojiForMode(r.activityType), fontSize = 18.sp)
                            Column(Modifier.weight(1f)) {
                                Text(r.title ?: fmt.format(Date(r.timestamp)), fontSize = 13.sp, color = c.onSecondary,
                                    fontWeight = FontWeight.Medium, maxLines = 1)
                                Text("${String.format(Locale.getDefault(), "%.2f", Units.current.fromKm(km))} ${Units.current.distLabel(S)} · ${fmtDuration(dur)}",
                                    fontSize = 11.sp, color = c.onSecondary.copy(alpha = 0.75f))
                            }
                            Text("›", fontSize = 18.sp, color = c.onSecondary.copy(alpha = 0.7f))
                        }
                    }
                }

                // ── Report, remove or block ──
                PageCard(S.buddyPageManage) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        ReportBlockLinks(UserRef(appId, name), onBlock = null, onReport = { reporting = true })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (view.link != null) PageDanger(S.buddyRemove, S.buddyActionDesc(S.buddyRemove, name)) { confirmRemove = true }
                            PageDanger(S.buddyBlock, S.buddyActionDesc(S.buddyBlock, name)) { confirmBlock = true }
                        }
                    }
                }
                // Room under the last card, so it never sits behind the phone's back/home buttons.
                Spacer(Modifier.height(56.dp))
            }

            // Confirm boxes, drawn over the page.
            if (confirmRemove) view.link?.let { link ->
                BuddyDialog(
                    title = S.buddyRemove, body = S.buddyRemoveConfirm,
                    confirmLabel = S.buddyRemove, dismissLabel = S.buddyDecline,
                    onConfirm = { controller.remove(link.linkId); confirmRemove = false; onClose() },
                    onDismiss = { confirmRemove = false }
                )
            }
            if (confirmBlock) {
                BuddyDialog(
                    title = S.buddyBlock, body = S.buddyBlockConfirm,
                    confirmLabel = S.buddyBlock, dismissLabel = S.usernameCancel,
                    onConfirm = {
                        AppLogger.log(context, LogCategory.PROFILE, "Buddy Link: blocked a user")
                        controller.block(appId, name); confirmBlock = false; onClose()
                    },
                    onDismiss = { confirmBlock = false }
                )
            }
        }
        if (reporting) ReportDialog(controller, UserRef(appId, name)) { reporting = false }
    }
}

@Composable
private fun PageCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = JogginTheme.colors
    Spacer(Modifier.height(18.dp))
    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
    Spacer(Modifier.height(6.dp))
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.onSecondary.copy(alpha = 0.08f))
            .border(BorderStroke(1.dp, c.onSecondary.copy(alpha = 0.3f)), shape)
            .padding(12.dp),
        content = content
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    val c = JogginTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = c.onSecondary.copy(alpha = 0.75f))
        Text(value, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun PageAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = JogginTheme.colors
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        color = if (enabled) c.onSecondary else c.onSecondary.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 11.dp, horizontal = 4.dp))
}

@Composable
private fun PageDanger(label: String, description: String, onClick: () -> Unit) {
    val c = JogginTheme.colors
    Box(
        Modifier.clip(CircleShape).background(c.error).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp).semantics { contentDescription = description }
    ) { Text(label, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** Heights of the status bar (first) and the navigation bar (second) on the main screen. */
@Composable
internal fun rememberSystemBarsDp(): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
    val localView = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(localView, density) {
        // The activity's own window: inside another Dialog (History) LocalView reports no bars.
        var ctx = context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val view = (ctx as? android.app.Activity)?.window?.decorView ?: localView
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        with(density) { (insets?.top ?: 0).toDp() to (insets?.bottom ?: 0).toDp() }
    }
}

/**
 * For a full-screen Dialog: lifts the content clear of the navigation bar by however far the
 * window's bottom actually reaches into it. Measured, because Android places a Dialog opened
 * from inside another one lower than one opened from the main screen.
 */
@Composable
internal fun Modifier.clearOfNavBar(): Modifier {
    val dialogView = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var pad by remember { mutableStateOf(0.dp) }
    return this.onGloballyPositioned { coords ->
        var ctx = context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val decor = (ctx as? android.app.Activity)?.window?.decorView ?: return@onGloballyPositioned
        val nav = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val loc = IntArray(2); dialogView.getLocationOnScreen(loc)
        val bottomOnScreen = loc[1] + coords.boundsInWindow().bottom
        val overlap = (bottomOnScreen - (decor.height - nav)).coerceAtLeast(0f)
        val want = with(density) { overlap.toDp() }
        if (want != pad) pad = want
    }.padding(bottom = pad)
}
