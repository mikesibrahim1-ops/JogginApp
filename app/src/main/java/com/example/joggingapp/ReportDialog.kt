package com.example.joggingapp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.joggingapp.ui.theme.JogginTheme

/** Someone who can be blocked or reported, with the name they were seen under. */
data class UserRef(val appId: String, val name: String)

/** The text links under a person: Report, and Block where there is no Block button already. */
@Composable
internal fun ReportBlockLinks(person: UserRef, onBlock: (() -> Unit)?, onReport: () -> Unit) {
    val S = LocalStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        listOfNotNull(S.reportAction to onReport, onBlock?.let { S.buddyBlock to it }).forEach { (label, action) ->
            Text(label, fontSize = 11.sp, color = JogginTheme.colors.onSecondary, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable(onClickLabel = S.buddyActionDesc(label, person.name), onClick = action)
                    .padding(vertical = 8.dp))
        }
    }
}

/** Pick a reason: the report is sent and, once it is in, the person is blocked. */
@Composable
internal fun ReportDialog(controller: BuddyLinkController, person: UserRef, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.secondary).padding(20.dp)) {
            Text(S.reportTitle(person.name), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSecondary)
            Spacer(Modifier.height(12.dp))
            Text(if (sent) S.reportSent else S.reportExplain, fontSize = 13.sp, color = c.onSecondary,
                lineHeight = 18.sp)
            if (!sent) listOf(
                ReportReason.NAME to S.reportName, ReportReason.PICTURE to S.reportPicture,
                ReportReason.HARASSMENT to S.reportHarassment, ReportReason.OTHER to S.reportOther
            ).forEach { (reason, label) ->
                Spacer(Modifier.height(8.dp))
                Text(label, fontSize = 13.sp, color = c.onPrimary, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.primary)
                        // The outline keeps the button visible: the fill can match the card.
                        .border(1.dp, c.onSecondary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !busy) {
                            busy = true; failed = false
                            controller.reportAndBlock(person.appId, person.name, reason) { result ->
                                busy = false
                                if (result is BuddyResult.Success) sent = true else failed = true
                            }
                        }.padding(12.dp))
            }
            if (failed) Text(S.reportFailed, fontSize = 11.sp, color = c.onSecondary,
                modifier = Modifier.padding(top = 8.dp))
            Text(if (sent) S.reportClose else S.usernameCancel, fontSize = 13.sp, color = c.onSecondary,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClose).padding(top = 16.dp, bottom = 4.dp))
        }
    }
}
