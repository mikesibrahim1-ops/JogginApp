package com.example.joggingapp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.joggingapp.ui.theme.JogginTheme
import kotlinx.coroutines.delay

/**
 * The app's own "Save battery" switch, and checks on the phone's power saving. Route recording
 * is never changed by either: only the screen, buddy updates and the notification are.
 */
object BatterySaver {
    const val PREF = "battery_saver"
    const val BUDDY_INTERVAL_MS = 30_000L
    const val NOTIF_INTERVAL_MS = 5_000L
    /** Seconds without a touch before an activity's screen dims. */
    const val DIM_AFTER_MS = 15_000L

    fun isOn(context: Context) =
        context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).getBoolean(PREF, false)

    fun set(context: Context, on: Boolean) {
        context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE).edit().putBoolean(PREF, on).apply()
        AppLogger.log(context, LogCategory.UI, "Save battery ${if (on) "on" else "off"}")
    }

    /**
     * Whether the phone's power saving can interrupt GPS with the screen off. [mode] is
     * PowerManager.getLocationPowerSaveMode(), or null before Android 9, which can't say.
     * 0 changes nothing and 3 spares apps with a foreground service, as a recording has.
     */
    fun mayStopRoute(powerSaving: Boolean, mode: Int?): Boolean = powerSaving && mode != 0 && mode != 3

    fun phoneMayStopRoute(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pm.locationPowerSaveMode else null
        val risk = mayStopRoute(pm.isPowerSaveMode, mode)
        if (pm.isPowerSaveMode) AppLogger.log(context, LogCategory.SERVICE,
            "Phone power saving is on — locationMode=$mode routeAtRisk=$risk")
        return risk
    }

    fun openPhoneSettings(context: Context) {
        for (action in listOf(Settings.ACTION_BATTERY_SAVER_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
                AppLogger.log(context, LogCategory.ERROR, "Could not open $action: ${e.message}")
            }
        }
    }
}

/** The button that shows whether saving is on and opens the explanation. */
@Composable
fun BatterySaverChip(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    Text(if (on) "🔋 ${S.saverChipOn}" else "🔋 ${S.saverChip}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        color = if (on) c.onPrimary else c.onSurface,
        modifier = modifier.clip(CircleShape).background(if (on) c.success else c.surface)
            .border(1.dp, c.success, CircleShape).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable
fun BatterySaverDialog(on: Boolean, onToggle: (Boolean) -> Unit, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onClose, backgroundColor = c.surface,
        title = { Text("🔋 ${S.saverTitle}", fontWeight = FontWeight.Bold, color = c.onSurface) },
        text = { Text(S.saverExplain, fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurface) },
        buttons = {
            Column(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onToggle(!on); onClose() }) {
                    Text(if (on) S.saverTurnOff else S.saverTurnOn, color = c.highlight, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { BatterySaver.openPhoneSettings(context) }) {
                    Text(S.saverPhoneSettings, color = c.highlight)
                }
                TextButton(onClick = onClose) { Text(S.dismiss, color = c.textSecondary) }
            }
        })
}

/** Shown before starting when the phone's power saving could break the recording. */
@Composable
fun PowerSavingWarningDialog(onStartAnyway: () -> Unit, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onClose, backgroundColor = c.surface,
        title = { Text("⚠️ ${S.powerWarnTitle}", fontWeight = FontWeight.Bold, color = c.onSurface) },
        text = { Text(S.powerWarnBody, fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurface) },
        buttons = {
            Column(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onClose(); BatterySaver.openPhoneSettings(context) }) {
                    Text(S.powerWarnSettings, color = c.highlight, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { onClose(); onStartAnyway() }) { Text(S.powerWarnStart, color = c.highlight) }
                TextButton(onClick = onClose) { Text(S.dismiss, color = c.textSecondary) }
            }
        })
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * While [active], covers the screen in black with just time and distance, at low brightness,
 * after a spell with no touches. Any touch ([lastTouchMs] changing) brings the map back.
 */
@Composable
fun DimScreen(active: Boolean, lastTouchMs: Long, time: String, distance: String) {
    var dim by remember { mutableStateOf(false) }
    LaunchedEffect(active, lastTouchMs) {
        dim = false
        if (active) {
            delay(BatterySaver.DIM_AFTER_MS)
            dim = true
        }
    }
    if (!active || !dim) return
    val S = LocalStrings.current
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        fun brightness(value: Float) {
            val window = activity?.window ?: return
            window.attributes = window.attributes.apply { screenBrightness = value }
        }
        brightness(0.05f)
        activity?.let { AppLogger.log(it, LogCategory.UI, "Save battery: screen dimmed") }
        onDispose {
            brightness(-1f)   // -1 hands brightness back to the phone
            activity?.let { AppLogger.log(it, LogCategory.UI, "Save battery: screen restored") }
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(Color.Black).clickable { },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(time, fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB0B0B0))
        Spacer(Modifier.height(12.dp))
        Text(distance, fontSize = 32.sp, color = Color(0xFFB0B0B0))
        Spacer(Modifier.height(40.dp))
        Text(S.saverTapForMap, fontSize = 13.sp, color = Color(0xFF707070), textAlign = TextAlign.Center)
    }
}
