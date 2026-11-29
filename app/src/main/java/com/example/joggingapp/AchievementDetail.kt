package com.example.joggingapp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.joggingapp.ui.theme.JogginTheme

private fun levelColor(tier: AchievementTier) = when (tier) {
    AchievementTier.BRONZE -> Color(0xFFCD7F32)
    AchievementTier.SILVER -> Color(0xFFA8A8A8)
    AchievementTier.GOLD, AchievementTier.SPECIAL -> Color(0xFFFFB300)
}

/**
 * One dot per level of the card's ladder: filled when earned, hollow when still to go, and
 * larger with a dark ring for this card's own level. Draws nothing for one-off medals.
 */
@Composable
fun LevelDots(current: Achievement, progressList: List<AchievementProgress>) {
    val ladder = achievementLadder(current)
    if (ladder.isEmpty()) return
    val S = LocalStrings.current
    val earned = progressList.filter { it.earnedDate != null }.map { it.achievement.id }.toSet()
    // White backing so the dots stay visible on the bronze, silver and gold card colours.
    Row(modifier = Modifier.padding(top = 3.dp).clip(CircleShape).background(Color.White)
        .padding(horizontal = 6.dp, vertical = 2.dp)
        .semantics { contentDescription = S.levelsEarned(ladder.count { it.id in earned }, ladder.size) },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ladder.forEach { level ->
            val colour = levelColor(level.tier)
            val own = level.id == current.id
            Box(modifier = Modifier.size(if (own) 11.dp else 8.dp).clip(CircleShape)
                .background(if (level.id in earned) colour else Color.White)
                .border(if (own) 2.dp else 1.5.dp, if (own) Color(0xFF2A2A2A) else colour, CircleShape))
        }
    }
}

/** What a medal's levels are, how far along the next one is, and what counts towards it. */
@Composable
fun AchievementDetailDialog(ap: AchievementProgress, progressList: List<AchievementProgress>, onClose: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val lang = LocalLanguage.current
    val a = ap.achievement
    val byId = progressList.associateBy { it.achievement.id }
    val ladder = achievementLadder(a)
    val levels = if (ladder.isEmpty()) listOf(ap) else ladder.mapNotNull { byId[it.id] }
    val next = if (ladder.isEmpty()) null else levels.firstOrNull { it.earnedDate == null }
    fun title(x: Achievement) = localizedAchievementTitle(lang, x.id, x.title)
    fun amount(x: Achievement, value: Float) = when {
        x.requirementUnit.startsWith("m_") -> String.format("%.0f %s", value, S.unitMetres)
        x.requirementUnit.startsWith("km") -> String.format("%.1f %s", value, S.unitKm)
        else -> String.format("%.0f %s", value, S.unitDays)
    }

    Dialog(onDismissRequest = onClose) {
        Column(modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(c.surface)
            .verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text("${a.icon}  ${title(a)}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
            Spacer(Modifier.height(12.dp))

            // The ladder, easiest first.
            levels.forEach { level ->
                val x = level.achievement
                val done = level.earnedDate != null
                val own = x.id == a.id
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (own) c.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.size(38.dp).clip(CircleShape)
                        .background(if (done) levelColor(x.tier) else Color.Transparent)
                        .border(2.dp, levelColor(x.tier), CircleShape), contentAlignment = Alignment.Center) {
                        Text(if (done) "✓" else "🔒", fontSize = 16.sp, color = Color.White,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${tierLabel(S, x.tier)} · ${title(x)}", fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, color = c.onSurface)
                        Text(localizedAchievementDescription(lang, x.id, x.description), fontSize = 12.sp,
                            color = c.textSecondary)
                        Text(level.earnedDate?.let { S.earnedOn(it) } ?: S.levelNotYet, fontSize = 11.sp,
                            color = if (done) c.success else c.textSecondary)
                    }
                }
            }

            if (next != null) {
                val x = next.achievement
                val soFar = x.requirement * next.progress.coerceIn(0f, 1f)
                Spacer(Modifier.height(6.dp))
                // Totals build up, so say what is left; the others are a best to beat.
                Text(if (x.requirementUnit.endsWith("total"))
                        S.levelToGo(amount(x, x.requirement - soFar), title(x))
                    else S.levelBestSoFar(amount(x, soFar), amount(x, x.requirement), title(x)),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = next.progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = levelColor(x.tier), backgroundColor = c.divider)
            } else if (ladder.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(S.levelAllEarned, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.success)
            }

            Spacer(Modifier.height(12.dp))
            Text(S.levelWhatCounts, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.onSurface)
            Text(S.levelRule(if (ladder.isEmpty()) "special" else a.requirementUnit), fontSize = 12.sp,
                color = c.textSecondary, lineHeight = 17.sp)

            Spacer(Modifier.height(14.dp))
            Text(S.dismiss, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.highlight,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().clickable { onClose() }.padding(6.dp))
        }
    }
}
