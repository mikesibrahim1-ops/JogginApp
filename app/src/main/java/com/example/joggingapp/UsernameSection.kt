package com.example.joggingapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.material.TextField
import androidx.compose.material.TextFieldColors
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.joggingapp.ui.theme.JogginTheme

/** Buddy Link options: my username with its Public switch, and finding someone else's. */
@Composable
fun UsernameCards(
    controller: BuddyLinkController, userName: String,
    onBlock: (UserRef) -> Unit, onReport: (UserRef) -> Unit
) {
    // Asked again once the server connection is up, in case the first try was too early.
    LaunchedEffect(controller.backendAvailable) { controller.loadUsername() }
    MyUsernameCard(controller)
    Spacer(Modifier.height(10.dp))
    FindUserCard(controller, userName, onBlock, onReport)
}

@Composable
private fun MyUsernameCard(controller: BuddyLinkController) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    // Until the server has answered, a switch could overwrite a name it doesn't know about.
    val mine = controller.username ?: return
    var input by remember(mine.name) { mutableStateOf(mine.name.orEmpty()) }
    var confirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun publish() {
        busy = true; message = null
        controller.goPublic(input) { result ->
            busy = false
            if (result !is BuddyResult.Success) message = if ((result as? BuddyResult.Failure)?.reason == BuddyResult.Reason.PERMISSION)
                S.usernameTaken else S.usernameFailed
        }
    }

    OptionCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (mine.name == null) S.usernameTitle else "@${mine.name}", fontSize = 13.sp,
                    color = c.onSecondary, fontWeight = FontWeight.Medium)
                Text(if (mine.isPublic) S.usernamePublic else S.usernamePrivate,
                    fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
            com.example.joggingapp.ui.theme.AppToggle(
                checked = mine.isPublic,
                onToggle = {
                    if (busy) return@AppToggle
                    message = null
                    if (mine.isPublic) {
                        busy = true
                        controller.goPrivate { busy = false; if (it !is BuddyResult.Success) message = S.usernameFailed }
                    } else {
                        val key = Usernames.key(input)
                        when {
                            key == null -> message = S.usernameRules
                            // A name already held is not judged again.
                            mine.name == null && !Usernames.allowed(key) -> message = S.usernameTaken
                            else -> confirm = true
                        }
                    }
                },
                // Flashed on tap, when nothing has changed yet: the dialog comes first.
                onLabel = S.usernameConfirmTitle,
                offLabel = S.usernamePrivate,
                contentDescriptionText = S.usernamePublicLabel,
            )
        }
        // Chosen once: after that there is only the switch.
        if (mine.name == null) {
            Spacer(Modifier.height(8.dp))
            TextField(value = input, onValueChange = { if (it.length <= Usernames.MAX_LENGTH + 1) input = it },
                singleLine = true, colors = fieldColors(), placeholder = { Text(S.usernameHint, fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth())
            Text(S.usernameRules, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
        }
        message?.let { Text(it, fontSize = 11.sp, color = c.onSecondary) }
    }

    // Only a public profile has anywhere to show it.
    if (mine.isPublic) {
        Spacer(Modifier.height(10.dp))
        StatsBadgeSwitch(controller)
    }

    if (confirm) Dialog(onDismissRequest = { confirm = false }) {
        BuddyDialog(
            title = S.usernameConfirmTitle,
            body = Usernames.clean(input).let { name ->
                if (mine.name != null) S.usernameConfirmBody(name)
                else S.usernamePermanent(name) + "\n\n" + S.usernameConfirmBody(name)
            },
            confirmLabel = S.usernameConfirm,
            dismissLabel = S.usernameCancel,
            onConfirm = { confirm = false; publish() },
            onDismiss = { confirm = false }
        )
    }
}

@Composable
private fun StatsBadgeSwitch(controller: BuddyLinkController) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    OptionCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(S.statsBadgeSwitch, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
                Text(S.statsBadgeExplain, fontSize = 10.sp, color = c.onSecondary.copy(alpha = 0.7f))
            }
            com.example.joggingapp.ui.theme.AppToggle(
                checked = controller.showStats,
                onToggle = {
                    if (busy) return@AppToggle
                    busy = true; failed = false
                    controller.applyShowStats(!controller.showStats) { sent -> busy = false; failed = !sent }
                },
                onLabel = S.statsBadgeTitle,
                offLabel = S.usernamePrivate,
                contentDescriptionText = S.statsBadgeSwitch,
            )
        }
        if (failed) Note(S.usernameFailed)
    }
}

/** Another user's walking and running totals, as they chose to show them. */
@Composable
private fun StatsBadge(stats: BadgeStats) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
        .background(c.surface).padding(12.dp)) {
        Text("🏅  ${S.statsBadgeTitle}", fontSize = 13.sp, color = c.onSurface, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            // Totals are published in km; shown here in the viewer's unit.
            val u = Units.current
            val dist = u.fromKm(stats.km.toDouble()).toInt()
            listOf(dist to (if (u == DistanceUnit.MILES) S.statsBadgeMi else S.statsBadgeKm), stats.activities to S.statsBadgeActivities,
                stats.achievements to S.statsBadgeAchievements).forEach { (value, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$value", fontSize = 22.sp, color = c.onSurface, fontWeight = FontWeight.Bold)
                    Text(label, fontSize = 10.sp, color = c.onSurface, textAlign = TextAlign.Center)
                }
            }
        }
        Text(S.statsBadgeOnFoot, fontSize = 10.sp, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun FindUserCard(
    controller: BuddyLinkController, userName: String,
    onBlock: (UserRef) -> Unit, onReport: (UserRef) -> Unit
) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    var input by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<PublicProfile?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    OptionCard {
        Text(S.usernameFindTitle, fontSize = 13.sp, color = c.onSecondary, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        TextField(value = input, onValueChange = { input = it; found = null; message = null },
            singleLine = true, colors = fieldColors(), placeholder = { Text("@username", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth())
        CardButton(S.usernameSearch) {
            found = null
            val asked = input
            message = S.usernameSearching
            controller.findUser(asked) { result ->
                if (input != asked) return@findUser   // typed something else meanwhile
                found = (result as? BuddyResult.Success)?.value
                message = when {
                    result !is BuddyResult.Success -> S.buddyUnavailableBackend
                    found == null -> S.usernameNotFound
                    else -> null
                }
            }
        }
        // Once blocked, a result disappears: I can no longer find them.
        found?.takeIf { it.appId !in controller.blocked }?.let { person ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileAvatar(person)
                Text("@${person.username}", fontSize = 14.sp, color = c.onSecondary,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            person.stats?.let { StatsBadge(it) }
            when {
                person.appId == controller.appId -> Note(S.usernameIsYou)
                controller.buddies.any { it.user.appId == person.appId } -> Note(S.usernameAlreadyBuddy)
                // Only this button sends anything to the person found.
                message == null -> CardButton(S.usernameAddBuddy) {
                    message = S.usernameSearching
                    controller.acceptInvite(person.appId, userName) { result ->
                        message = when (result) {
                            is BuddyResult.Success ->
                                if (result.value == InviteOutcome.CONNECTED) S.usernameConnected
                                else S.usernameRequestSent
                            is BuddyResult.Failure -> S.buddyUnavailableBackend
                        }
                    }
                }
            }
            if (person.appId != controller.appId) {
                val ref = UserRef(person.appId, "@${person.username}")
                ReportBlockLinks(ref, onBlock = { onBlock(ref) }, onReport = { onReport(ref) })
            }
        }
        message?.let { Note(it) }
    }
}

/** The person's picture, or their initial when they have none. */
@Composable
private fun ProfileAvatar(person: PublicProfile) {
    val c = JogginTheme.colors
    val picture = remember(person) { person.jpeg?.let(ProfilePhoto::decode) }
    // The ring sets it apart: in every theme the primary fill matches the pane behind it.
    Box(Modifier.size(48.dp).clip(CircleShape).background(c.primary).border(2.dp, c.onSecondary, CircleShape),
        contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture.asImageBitmap(), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(person.username.take(1).uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = c.onPrimary)
    }
}

@Composable
private fun OptionCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(JogginTheme.colors.primary.copy(alpha = 0.15f)).padding(12.dp), content = content)
}

/** Typed and hint text in the pane's own text colour: the default is black. */
@Composable
private fun fieldColors(): TextFieldColors {
    val text = JogginTheme.colors.onSecondary
    return TextFieldDefaults.textFieldColors(
        textColor = text, placeholderColor = text.copy(alpha = 0.7f),
        cursorColor = text, focusedIndicatorColor = text
    )
}

@Composable
private fun CardButton(label: String, onClick: () -> Unit) {
    val c = JogginTheme.colors
    Spacer(Modifier.height(8.dp))
    // Outlined like the other Buddy Link pills: the fill matches the pane behind it.
    Box(Modifier.fillMaxWidth().clip(CircleShape).background(c.primary)
        .border(1.dp, c.onSurface.copy(alpha = 0.5f), CircleShape)
        .clickable(onClick = onClick).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 13.sp, color = c.onPrimary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 11.sp, color = JogginTheme.colors.onSecondary,
        modifier = Modifier.padding(top = 8.dp))
}
