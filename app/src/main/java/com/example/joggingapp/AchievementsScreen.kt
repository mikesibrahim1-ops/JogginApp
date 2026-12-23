package com.example.joggingapp

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Card
import androidx.compose.material.Divider
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.joggingapp.ui.theme.JogginTheme
import com.example.joggingapp.ui.theme.JogginColorTokens

// ── Palette helpers ───────────────────────────────────────────────────────────

private val GoldGradient   = Brush.linearGradient(listOf(Color(0xFFFFD700), Color(0xFFFFA000)))
private val SilverGradient = Brush.linearGradient(listOf(Color(0xFFE0E0E0), Color(0xFF9E9E9E)))
private val BronzeGradient = Brush.linearGradient(listOf(Color(0xFFCD7F32), Color(0xFF8D5524)))
private val LockedColor    = Color(0xFFB0BEC5)

private fun tierGradient(tier: AchievementTier) = when (tier) {
    AchievementTier.GOLD    -> GoldGradient
    AchievementTier.SILVER  -> SilverGradient
    AchievementTier.BRONZE  -> BronzeGradient
    AchievementTier.SPECIAL -> GoldGradient // uses gold as fallback; hero gradient applied via theme
}

private fun categoryColorFromTokens(cat: AchievementCategory, c: JogginColorTokens): Color {
    return when (cat) {
        AchievementCategory.RUNNING  -> c.running
        AchievementCategory.CYCLING  -> c.cycling
        AchievementCategory.WALKING  -> c.walking
        AchievementCategory.CLIMBING -> c.success
        AchievementCategory.STREAKS  -> c.gold
        AchievementCategory.SPECIAL  -> c.highlight
    }
}

/**
 * The page title. It may wrap between words, but on narrow screens (or with large text) the
 * longest word can be wider than the space beside the badge, and Compose would then break it
 * mid-word ("Achieveme/nts"). In that case the text is made just small enough for it to fit.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun HeaderTitle(text: String, modifier: Modifier = Modifier) {
    val style = LocalTextStyle.current.merge(
        TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White))
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val available = constraints.maxWidth
        val fitted = remember(text, style, available, measurer) {
            val words = text.split(' ')
            fun fits(size: Float) = words.all {
                measurer.measure(AnnotatedString(it), style.copy(fontSize = size.sp), softWrap = false)
                    .size.width <= available
            }
            var size = 24f
            while (size > 10f && !fits(size)) size -= 0.5f
            style.copy(fontSize = size.sp)
        }
        Text(text, style = fitted)
    }
}

// ── Main screen ───────────────────────────────────────────────────────────────

@Composable
fun AchievementsScreen(routes: List<SavedRoute>, onBack: () -> Unit, openId: String? = null, onOpened: () -> Unit = {}) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val lang = LocalLanguage.current
    val progressList = remember(routes) { evaluateAchievements(routes) }
    val totalCount   = progressList.size
    val earnedCount  = progressList.count { it.earnedDate != null }
    val pct          = if (totalCount > 0) earnedCount.toFloat() / totalCount else 0f

    // Pick a random motivational quote, re-picked if the language changes
    val motivation = remember(S) { S.motivations.random() }

    var selectedCategory by remember { mutableStateOf<AchievementCategory?>(null) }
    // The card whose levels are being shown, if any.
    var detail by remember { mutableStateOf<AchievementProgress?>(null) }
    detail?.let { AchievementDetailDialog(it, progressList) { detail = null } }
    // Opened from a "medal unlocked" notification: show that medal straight away.
    LaunchedEffect(openId, progressList) {
        val ap = openId?.let { id -> progressList.firstOrNull { it.achievement.id == id } } ?: return@LaunchedEffect
        detail = ap
        onOpened()
    }
    var sortMode by remember { mutableStateOf(0) } // 0=Default, 1=Almost Complete, 2=Newest Earned, 3=Longest Outstanding
    var sortAscending by remember { mutableStateOf(false) } // false=descending (default), true=ascending

    // Personal Targets view: a separate section toggled by the top-right badge.
    val context = androidx.compose.ui.platform.LocalContext.current
    var showPersonal by remember { mutableStateOf(false) }
    val completedTargets = remember(showPersonal) { ExerciseTargetStorage.loadCompleted(context) }

    // `filtered` only applies the category filter. Ordering is handled per-bucket in the
    // grid below so that the Earned/Outstanding section membership (fixed by earnedDate) can
    // never be crossed by any sort/ascending combination. Key includes progressList so the
    // list recomputes if routes/achievements change while the screen is composed.
    val filtered = remember(progressList, selectedCategory) {
        if (selectedCategory == null) progressList
        else progressList.filter { it.achievement.category == selectedCategory }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.background)
        .pointerInput(Unit) {
            detectHorizontalDragGestures { _, dragAmount ->
                if (dragAmount > 20) onBack()  // swipe right → back to tracker
            }
        }
    ) {

        // ── Header ────────────────────────────────────────────────────────────
        Box(modifier = Modifier.fillMaxWidth()
            .background(c.heroGradient)
            .padding(top = 48.dp, bottom = 24.dp, start = 20.dp, end = 20.dp)) {

            // Start padding leaves room for the Map tab on the left edge (added by MainActivity).
            Column(Modifier.padding(start = 42.dp)) {
                // Badge: toggle between Medals (achievements) and Personal Targets.
                val badge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable { showPersonal = !showPersonal }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (showPersonal) S.exBadgeAchievements else S.exBadgePersonal,
                            fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                // With large text or a very narrow screen the badge goes under the title,
                // which would otherwise have to shrink until it is hard to read.
                val config = LocalConfiguration.current
                val badgeBelow = config.screenWidthDp / config.fontScale < 330f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏆", fontSize = 28.sp)
                    Spacer(Modifier.width(8.dp))
                    HeaderTitle(S.myAchievements, modifier = Modifier.weight(1f))
                    if (!badgeBelow) {
                        Spacer(Modifier.width(8.dp))
                        badge()
                    }
                }
                if (badgeBelow) {
                    Spacer(Modifier.height(8.dp))
                    badge()
                }
                Spacer(Modifier.height(4.dp))
                Text(motivation, fontSize = 13.sp, color = c.onSecondary)
                Spacer(Modifier.height(16.dp))

                // Progress bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f).height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(c.surfaceVariant)) {
                        Box(modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(pct)
                            .clip(RoundedCornerShape(50))
                            .background(c.heroGradient))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(S.progressCount(earnedCount, totalCount), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                Spacer(Modifier.height(4.dp))
                Text(S.percentComplete((pct * 100).toInt()),
                    fontSize = 11.sp, color = c.onSecondary)
            }
        }

        // NOTE: do NOT early-return out of this Column content lambda (e.g. `return@Column`).
        // The Compose compiler wraps the lambda body in balanced start/end group calls; an
        // early return skips the trailing endGroup calls and corrupts the composer's group
        // stack, which later throws IndexOutOfBoundsException in Stack.pop on recomposition.
        // Use a plain if/else so both branches are structurally balanced.
        if (showPersonal) {
            // ── Personal Targets section (user's completed exercise targets) ──
            PersonalTargetsSection(completed = completedTargets)
        } else {

        // ── Completed medals showcase ─────────────────────────────────────────
        // Strictly earned = has an earned date. Near-complete items (progress > 0f but
        // earnedDate == null) belong ONLY to the grid below, never the medals showcase.
        fun isEarned(ap: AchievementProgress) = ap.earnedDate != null
        val earned = progressList.filter { isEarned(it) }
        var selectedMedal by remember { mutableStateOf<AchievementProgress?>(null) }
        if (earned.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(S.completedMedals(earned.size), fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = c.onBackground)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    earned.forEach { ap ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(56.dp).clickable { selectedMedal = ap }) {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape)
                                .background(tierGradient(ap.achievement.tier)),
                                contentAlignment = Alignment.Center) {
                                Text(ap.achievement.icon, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(localizedAchievementTitle(lang, ap.achievement.id, ap.achievement.title), fontSize = 8.sp,
                                color = c.textSecondary, textAlign = TextAlign.Center,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                // Detail popup when a medal is tapped. Capture into a local non-null val and
                // guard with a nested balanced if (no early return) to remove the NPE risk.
                val m = selectedMedal
                if (m != null) {
                    Spacer(Modifier.height(12.dp))
                    Card(modifier = Modifier.fillMaxWidth(),
                        elevation = 4.dp, shape = RoundedCornerShape(12.dp),
                        backgroundColor = c.surfaceVariant) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(36.dp).clip(CircleShape)
                                    .background(tierGradient(m.achievement.tier)),
                                    contentAlignment = Alignment.Center) {
                                    Text(m.achievement.icon, fontSize = 18.sp)
                                }
                                Column {
                                    Text(localizedAchievementTitle(lang, m.achievement.id, m.achievement.title), fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold, color = c.onBackground)
                                    Text(tierLabel(S, m.achievement.tier), fontSize = 10.sp, color = c.textSecondary)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(localizedAchievementDescription(lang, m.achievement.id, m.achievement.description), fontSize = 13.sp, color = c.onBackground)
                            Spacer(Modifier.height(6.dp))
                            Text(S.earnedOn(m.earnedDate ?: ""), fontSize = 11.sp, color = c.success)
                            Spacer(Modifier.height(10.dp))
                            Text(S.dismiss, fontSize = 12.sp, color = c.highlight,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { selectedMedal = null })
                        }
                    }
                }
            }
            Divider(color = c.divider)
        }

        // ── Category filter tabs ───────────────────────────────────────────────
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .background(c.surface).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {

            FilterTab(S.catAll, null, selectedCategory) { selectedCategory = null }
            AchievementCategory.values().forEach { cat ->
                FilterTab(categoryLabel(S, cat),
                    cat, selectedCategory) { selectedCategory = cat }
            }
        }

        // ── Sort options ──────────────────────────────────────────────────────
        // Scrolls sideways, like the filter tabs, so labels never get squeezed on narrow screens.
        Row(modifier = Modifier.fillMaxWidth().background(c.surface)
            .horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(S.sortLabel, fontSize = 11.sp, color = c.textSecondary)
            val sortOptions = listOf(S.sortDefault, S.sortAlmostDone, S.sortEarned, S.sortOutstanding)
            sortOptions.forEachIndexed { idx, label ->
                val selected = sortMode == idx
                val arrow = if (selected && idx != 0) (if (sortAscending) " ↑" else " ↓") else ""
                Box(modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) c.primary.copy(alpha = 0.15f) else Color.Transparent)
                    .clickable {
                        if (sortMode == idx && idx != 0) {
                            sortAscending = !sortAscending  // toggle direction on re-tap
                        } else {
                            sortMode = idx
                            sortAscending = false  // reset to descending when switching sort
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("$label$arrow", fontSize = 10.sp,
                        color = if (selected) c.highlight else c.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        // ── Grid ──────────────────────────────────────────────────────────────
        if (filtered.isEmpty()) {
            EmptyState()
        } else {
            val gridState = rememberLazyGridState()
            // Scroll to top when sort changes
            LaunchedEffect(sortMode, sortAscending) {
                gridState.animateScrollToItem(0)
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // The slicers FILTER the list to a single group (membership fixed by
                // earnedDate / progress); only Default shows both groups. Within the shown
                // group the ascending toggle reverses order.
                //   0 Default      → Earned bucket + Outstanding bucket (both headers).
                //   1 Almost Done  → ONLY in-progress items (unearned AND progress > 0),
                //                     closest-to-done first. No earned, no zero-progress locked.
                //   2 Earned       → ONLY earned items (earnedDate != null), newest earned first.
                //   3 Outstanding  → ONLY not-yet-earned items (earnedDate == null),
                //                     least-progress / longest-outstanding first.
                val earnedBase = filtered.filter { it.earnedDate != null }
                val outstandingBase = filtered.filter { it.earnedDate == null }

                when (sortMode) {
                    0 -> {
                        // Default: both groups, each in default order.
                        if (earnedBase.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(S.achEarnedHeader) }
                            items(earnedBase, key = { "earned-" + it.achievement.id }) { ap -> AchievementCard(ap, progressList) { detail = ap } }
                        }
                        if (outstandingBase.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(S.achOutstandingHeader) }
                            items(outstandingBase, key = { "outstanding-" + it.achievement.id }) { ap -> AchievementCard(ap, progressList) { detail = ap } }
                        }
                    }
                    else -> {
                        // A single filtered group. Build it, then apply the ascending toggle.
                        var shownItems = when (sortMode) {
                            1 -> outstandingBase.filter { it.progress > 0f }.sortedByDescending { it.progress }
                            2 -> earnedBase.sortedWith(
                                compareByDescending<AchievementProgress> { it.earnedDate ?: "" }
                                    .thenByDescending { it.progress })
                            3 -> outstandingBase.sortedBy { it.progress }
                            else -> emptyList()
                        }
                        if (sortAscending) shownItems = shownItems.reversed()
                        val header = if (sortMode == 2) S.achEarnedHeader else S.achOutstandingHeader
                        if (shownItems.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(header) }
                            items(shownItems, key = { "sorted-" + it.achievement.id }) { ap -> AchievementCard(ap, progressList) { detail = ap } }
                        } else {
                            // Filtered group is empty (e.g. nothing in progress for Almost Done).
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(S.achNoneInCategory, fontSize = 13.sp, color = c.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
                            }
                        }
                    }
                }
            }
        }
        } // end else (medals view)
    }
}

// ── Section header (full-width bucket label in the grid) ───────────────────────

@Composable
private fun SectionHeader(text: String) {
    val c = JogginTheme.colors
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.onBackground,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp))
}

// ── Filter tab ────────────────────────────────────────────────────────────────

@Composable
private fun FilterTab(
    label: String,
    category: AchievementCategory?,
    selected: AchievementCategory?,
    onClick: () -> Unit
) {
    val isSelected = selected == category
    val c = JogginTheme.colors
    val bg = if (isSelected) {
        if (category == null) c.heroGradient
        else Brush.horizontalGradient(listOf(categoryColorFromTokens(category, c), categoryColorFromTokens(category, c)))
    } else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))

    Box(modifier = Modifier
        .clip(RoundedCornerShape(50))
        .then(if (!isSelected) Modifier.border(1.dp, c.textSecondary, RoundedCornerShape(50)) else Modifier)
        .background(bg)
        .clickable { onClick() }
        .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(label, fontSize = 13.sp,
            color = if (isSelected) Color.White else c.textSecondary,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

// ── Personal Targets section (shown on the Achievements page via the badge) ─────

@Composable
private fun PersonalTargetsSection(completed: List<CompletedTarget>) {
    val c = JogginTheme.colors
    val S = LocalStrings.current

    // Group-by granularity (Day / Week / Month), defaulting to Day. Buckets the achieved
    // targets by when they were completed (achievedAt), newest group first.
    var grouping by remember { mutableStateOf(CompletionGrouping.DAY) }

    // Date formatters per granularity for the group headers.
    val dayFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }
    val monthFmt = remember { java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()) }
    val itemDateFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 16.dp)) {
        Text("🎯 ${S.exPersonalTargets}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onBackground)
        Spacer(Modifier.height(12.dp))

        if (completed.isEmpty()) {
            Text(S.exPersonalTargetsEmpty, fontSize = 13.sp, color = c.textSecondary, lineHeight = 20.sp)
        } else {
            // ── Group-by control ──
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S.exGroupBy, fontSize = 11.sp, color = c.textSecondary)
                val options = listOf(
                    CompletionGrouping.DAY to S.exGroupDay,
                    CompletionGrouping.WEEK to S.exGroupWeek,
                    CompletionGrouping.MONTH to S.exGroupMonth
                )
                options.forEach { (g, label) ->
                    val selected = grouping == g
                    Box(modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (selected) c.primary.copy(alpha = 0.18f) else Color.Transparent)
                        .then(if (!selected) Modifier.border(1.dp, c.divider, RoundedCornerShape(50)) else Modifier)
                        .clickable { grouping = g }
                        .padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Text(label, fontSize = 11.sp,
                            color = if (selected) c.highlight else c.textSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            // ── Grouped buckets (newest first) ──
            val groups = groupCompleted(completed, grouping)
            groups.forEach { group ->
                val headerDate = java.util.Date(group.bucketStart)
                val header = when (grouping) {
                    CompletionGrouping.DAY -> dayFmt.format(headerDate)
                    CompletionGrouping.WEEK -> S.exWeekOf(dayFmt.format(headerDate))
                    CompletionGrouping.MONTH -> monthFmt.format(headerDate)
                }
                Text(header, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = c.onBackground, modifier = Modifier.padding(bottom = 8.dp, top = 4.dp))

                group.items.forEach { ct ->
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceVariant).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(modifier = Modifier.size(40.dp).clip(CircleShape)
                            .background(targetColor(ct.type, c).copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Text(ct.type.defaultEmoji, fontSize = 20.sp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val amount = if (ct.type.isDistance) "${Units.current.amountText(ct.amount)} ${Units.current.distLabel(S)}" else "${ct.amount.toInt()}"
                            Text(S.exTargetSummary(amount, exerciseTypeLabel(S, ct.type), periodLabel(S, ct.period)),
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onBackground)
                            Text(S.exAchievedOn(itemDateFmt.format(java.util.Date(ct.achievedAt))),
                                fontSize = 11.sp, color = c.success)
                        }
                        Text("🏅", fontSize = 20.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

// ── Achievement card ──────────────────────────────────────────────────────────

@Composable
private fun AchievementCard(ap: AchievementProgress, progressList: List<AchievementProgress>, onClick: () -> Unit) {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    val lang = LocalLanguage.current
    val a = ap.achievement
    val isUnlocked  = ap.earnedDate != null
    val isInProgress = !isUnlocked && ap.progress > 0f

    // Bounce-in animation
    val animatedScale = remember { Animatable(0.7f) }
    LaunchedEffect(a.id) {
        animatedScale.animateTo(1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow))
    }

    // Pulse animation for in-progress
    val pulseAnim = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseAnim.animateFloat(
        initialValue = 1f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Card(
        modifier = Modifier.fillMaxWidth().height(240.dp).scale(animatedScale.value)
            .clickable { onClick() }
            .border(2.dp, if (isUnlocked) c.success else c.divider, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        elevation = if (isUnlocked) 6.dp else 2.dp,
        backgroundColor = if (isUnlocked) Color.Transparent else c.surface.copy(alpha = 0.6f)
    ) {
        Box(modifier = Modifier.fillMaxSize()
            .then(if (isUnlocked) Modifier.background(
                when (a.tier) {
                    AchievementTier.GOLD -> Brush.verticalGradient(listOf(Color(0xFFFFF8E1), Color(0xFFFFD700), Color(0xFFFFA000)))
                    AchievementTier.SILVER -> Brush.verticalGradient(listOf(Color(0xFFF5F5F5), Color(0xFFE0E0E0), Color(0xFF9E9E9E)))
                    AchievementTier.BRONZE -> Brush.verticalGradient(listOf(Color(0xFFFFF3E0), Color(0xFFCD7F32), Color(0xFF8D5524)))
                    AchievementTier.SPECIAL -> Brush.verticalGradient(listOf(Color(0xFFFFF8E1), Color(0xFFFFD700), Color(0xFFFFA000)))
                }
            ) else Modifier)
        ) {
        Column(modifier = Modifier.padding(12.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally) {

            Spacer(Modifier.height(4.dp))

            // Badge medallion
            Box(contentAlignment = Alignment.Center,
                modifier = Modifier.size(64.dp).scale(if (isInProgress) pulseScale else 1f)) {

                // Outer glow ring
                if (isUnlocked) {
                    Box(modifier = Modifier.size(64.dp).clip(CircleShape)
                        .background(tierGradient(a.tier)))
                    Box(modifier = Modifier.size(56.dp).clip(CircleShape)
                        .background(c.surface))
                }

                // Progress ring for in-progress
                if (isInProgress) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(64.dp)) {
                        val stroke = Stroke(width = 5f, cap = StrokeCap.Round)
                        drawArc(color = c.divider, startAngle = -90f,
                            sweepAngle = 360f, useCenter = false, style = stroke)
                        drawArc(brush = tierGradient(a.tier), startAngle = -90f,
                            sweepAngle = 360f * ap.progress, useCenter = false, style = stroke)
                    }
                    // percentage in centre
                    Text("${(ap.progress * 100).toInt()}%",
                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = c.textSecondary,
                        modifier = Modifier.offset(y = 20.dp))
                }

                // Locked
                if (!isUnlocked && !isInProgress) {
                    Box(modifier = Modifier.size(64.dp).clip(CircleShape)
                        .background(c.divider))
                    Text("🔒", fontSize = 16.sp, modifier = Modifier.offset(y = 10.dp))
                }

                // Emoji icon
                Text(if (isUnlocked) a.icon else a.icon,
                    fontSize = if (isUnlocked) 28.sp else 22.sp,
                    modifier = Modifier.graphicsLayer(
                        alpha = if (isUnlocked) 1f else 0.4f
                    )
                )
            }

            // Bronze / silver / gold dots for this medal's levels
            LevelDots(a, progressList)

            Spacer(Modifier.height(8.dp))

            // Tier badge pill
            Box(modifier = Modifier.clip(RoundedCornerShape(50))
                .background(if (isUnlocked) tierGradient(a.tier) else Brush.horizontalGradient(listOf(LockedColor, LockedColor)))
                .padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(tierLabel(S, a.tier), fontSize = 10.sp, color = Color.White,
                    fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }

            Spacer(Modifier.height(6.dp))

            Text(localizedAchievementTitle(lang, a.id, a.title),
                fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = if (isUnlocked) Color(0xFF2A2A2A) else c.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                lineHeight = 17.sp,
                overflow = TextOverflow.Ellipsis)

            Spacer(Modifier.height(3.dp))

            Text(localizedAchievementDescription(lang, a.id, a.description),
                fontSize = 12.sp, color = if (isUnlocked) Color(0xFF2A2A2A) else c.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 3,
                lineHeight = 15.sp,
                overflow = TextOverflow.Ellipsis)

            if (isUnlocked && ap.earnedDate != null) {
                Spacer(Modifier.height(6.dp))
                Text("✓ ${ap.earnedDate}", fontSize = 14.sp,
                    color = if (isUnlocked) Color(0xFF2A2A2A) else c.success, fontWeight = FontWeight.Medium)
            }

            if (isInProgress || (!isUnlocked && a.requirementUnit != "special")) {
                Spacer(Modifier.height(8.dp))
                val progressPct = ap.progress.coerceIn(0f, 1f)
                val current = (a.requirement * progressPct)
                val metres = a.requirementUnit.startsWith("m_")
                val unit = when {
                    a.requirementUnit.startsWith("km") -> S.unitKm
                    metres -> S.unitMetres
                    else -> S.unitDays
                }
                Text("${String.format(if (metres) "%.0f" else "%.1f", current)} / ${String.format("%.0f", a.requirement)} $unit",
                    fontSize = 11.sp, color = c.textSecondary)
                Spacer(Modifier.height(4.dp))

                // Shimmering blue bar when progress > 75%
                if (progressPct > 0.75f) {
                    val shimmerAnim = rememberInfiniteTransition(label = "shimmer")
                    val shimmerOffset by shimmerAnim.animateFloat(
                        initialValue = 0f, targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
                        label = "shimmerOffset"
                    )
                    Box(modifier = Modifier.fillMaxWidth(0.88f).height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(c.divider)) {
                        Box(modifier = Modifier.fillMaxWidth(progressPct).fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(
                                colors = listOf(
                                    c.primaryDark,
                                    c.primary,
                                    c.accent,
                                    c.primary,
                                    c.primaryDark
                                ),
                                startX = shimmerOffset * 600f - 200f,
                                endX = shimmerOffset * 600f + 200f
                            )))
                    }
                } else {
                    LinearProgressIndicator(
                        progress = progressPct,
                        modifier = Modifier.fillMaxWidth(0.88f).height(4.dp).clip(RoundedCornerShape(50)),
                        color = categoryColorFromTokens(a.category, c),
                        backgroundColor = c.divider
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
        // Green tick overlay for completed achievements
        if (isUnlocked) {
            Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                .size(24.dp).clip(CircleShape).background(c.success),
                contentAlignment = Alignment.Center) {
                Text("✓", fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        }
    }
}

// ── Empty state ───────────────────────────────────────────────────────────────

@Composable
private fun EmptyState() {
    val c = JogginTheme.colors
    val S = LocalStrings.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(40.dp)) {
            Text("🏆", fontSize = 64.sp)
            Spacer(Modifier.height(16.dp))
            Text(S.trophyCaseWaiting, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, color = c.onBackground,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(S.completeFirstActivity,
                fontSize = 14.sp, color = c.textSecondary,
                textAlign = TextAlign.Center, lineHeight = 20.sp)
            Spacer(Modifier.height(24.dp))
            Box(modifier = Modifier.clip(RoundedCornerShape(50))
                .background(c.primary)
                .padding(horizontal = 28.dp, vertical = 14.dp)) {
                Text(S.startAnActivity, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}
