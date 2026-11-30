package com.example.joggingapp

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.joggingapp.ui.theme.JogginTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Latest ahead/behind figure for the activity in progress; written by the tracking service. */
object RouteStatusBus {
    var deltaSec by mutableStateOf<Long?>(null)
}

private val AHEAD_GREEN = Color(0xFF2E7D32)
private val BEHIND_ORANGE = Color(0xFFD84315)
private val GOLD = Color(0xFFFFC107)
private val SILVER = Color(0xFFB0BEC5)

/** "25s" / "1m 05s". */
fun fmtDelta(sec: Long): String {
    val s = abs(sec)
    return if (s < 60) "${s}s" else "%dm %02ds".format(s / 60, s % 60)
}

/** "25s ahead of your best", for the banner and run notification. */
fun liveRouteText(S: AppStrings, deltaSec: Long): String = when {
    deltaSec < 0 -> S.routeAhead(fmtDelta(deltaSec))
    deltaSec > 0 -> S.routeBehind(fmtDelta(deltaSec))
    else -> S.routeLevel
}

fun finalRouteText(S: AppStrings, deltaSec: Long): String = when {
    deltaSec < 0 -> S.routeNewBest(fmtDelta(deltaSec))
    deltaSec > 0 -> S.routeSlower(fmtDelta(deltaSec))
    else -> S.routeTied
}

/** The same, worded for speech. */
fun spokenRouteText(S: AppStrings, deltaSec: Long, finished: Boolean): String {
    val s = abs(deltaSec)
    val amount = if (s < 60) S.coachSeconds(s.toInt()) else CoachCues.spokenDuration(S, s)
    val body = when {
        deltaSec < 0 -> if (finished) S.routeNewBest(amount) else S.routeAhead(amount)
        deltaSec > 0 -> if (finished) S.routeSlower(amount) else S.routeBehind(amount)
        else -> if (finished) S.routeTied else S.routeLevel
    }
    return "${S.sameRoute}. $body."
}

@Composable
fun RouteBanner(text: String, ahead: Boolean, modifier: Modifier = Modifier) {
    val S = LocalStrings.current
    Column(modifier = modifier.clip(RoundedCornerShape(14.dp))
        .background(if (ahead) AHEAD_GREEN else BEHIND_ORANGE)
        .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🔁 ${S.sameRoute}", fontSize = 11.sp, color = Color.White)
        Text("${if (ahead) "▲" else "▼"} $text", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Says which earlier activity was compared with, and shows or hides its dotted line. */
@Composable
fun OldRouteLegend(best: SavedRoute, shown: Boolean, onToggle: () -> Unit) {
    val S = LocalStrings.current
    val c = JogginTheme.colors
    val date = remember(best.id) { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(best.timestamp)) }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(28.dp).height(6.dp)) {
            val colour = Color(BuddyRouteOverlay.OLD_ROUTE_ARGB)
            for (i in 0..2) drawCircle(colour, 3.dp.toPx(), Offset((4 + i * 10).dp.toPx(), size.height / 2f))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(S.oldRouteTitle, fontSize = 12.sp, color = c.textSecondary)
            Text("$date · ${fmtTime(movingDurationSec(best.points).toInt())}", fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, color = c.onBackground)
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onToggle) {
            Text(if (shown) S.oldRouteHide else S.oldRouteShow, fontSize = 12.sp, color = c.highlight)
        }
    }
}

/** Gold or silver triangle cut across a top-right corner; tap it to see what it means. Draws nothing for other ranks. */
@Composable
fun CornerMedal(rank: Int?, modifier: Modifier = Modifier) {
    if (rank != 1 && rank != 2) return
    val S = LocalStrings.current
    val colour = if (rank == 1) GOLD else SILVER
    val meaning = if (rank == 1) S.medalGold else S.medalSilver
    val context = LocalContext.current
    Box(modifier = modifier.size(64.dp)
        .clickable { Toast.makeText(context, meaning, Toast.LENGTH_LONG).show() }
        .semantics { contentDescription = meaning }) {
        Canvas(Modifier.fillMaxSize()) {
            drawPath(Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); close()
            }, colour)
        }
        Text(if (rank == 1) "🥇" else "🥈", fontSize = 24.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 4.dp))
    }
}
