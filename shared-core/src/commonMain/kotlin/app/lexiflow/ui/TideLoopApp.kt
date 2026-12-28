package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.DisciplineEngine
import app.lexiflow.core.MediaSource
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class TideNavDest(val label: String, val shortLabel: String, val icon: ImageVector) {
    STUDY("沉浸学习", "学习", TideIcons.Study),
    CAPTURE("智能采集", "采集", TideIcons.Capture),
    THEATER("视听剧场", "剧场", TideIcons.Theater),
    ASSESS("水平评估", "评估", TideIcons.Assess),
    VAULT("词库与曲线", "词库", TideIcons.Vault),
    SYNC("多端与设置", "设置", TideIcons.Sync)
}

@Composable
fun TideLoopApp(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    decodeBitmap: (ByteArray) -> androidx.compose.ui.graphics.ImageBitmap?,
    onThemeChanged: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var uiTick by remember { mutableStateOf(0) }
    val snap = remember(uiTick) { repo.snapshot }
    val dueCards = remember(uiTick) { repo.dueCards() }
    val activeCards = remember(uiTick) { repo.activeCards() }

    LaunchedEffect(snap.discipline.theme) {
        onThemeChanged(snap.discipline.theme)
    }

    val skipSplashBoot = remember { System.getProperty("tideloop.skipSplash") == "true" }
    var showSplash by remember { mutableStateOf(!skipSplashBoot) }
    var splashReplayKey by remember { mutableStateOf(0) }

    var dest by remember { mutableStateOf(TideNavDest.STUDY) }
    var activeMediaId by remember { mutableStateOf<String?>(null) }
    var vaultInitialTab by remember { mutableStateOf("vault") }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(3200L)
            toastMsg = null
        }
    }

    fun triggerSync(prefix: String? = null) {
        if (repo.snapshot.accessToken.isBlank()) {
            if (!prefix.isNullOrBlank()) toastMsg = prefix
            return
        }
        scope.launch {
            repo.syncIncremental()
                .onSuccess { res ->
                    uiTick++
                    toastMsg = if (!prefix.isNullOrBlank()) "$prefix · 已同步 (#${res.serverCursor})" else "已增量同步 (#${res.serverCursor})"
                }
                .onFailure { err ->
                    toastMsg = if (!prefix.isNullOrBlank()) "$prefix · 离线暂存" else "同步等待中：${err.message}"
                }
        }
    }

    fun handleMutated(message: String?, shouldSync: Boolean) {
        uiTick++
        if (shouldSync) triggerSync(message)
        else if (!message.isNullOrBlank()) toastMsg = message
    }

    // Auto-sync on startup + 8s background delta polling when signed in
    LaunchedEffect(snap.accessToken) {
        if (snap.accessToken.isNotBlank()) {
            repo.syncIncremental().onSuccess { uiTick++ }
            while (true) {
                delay(8000L)
                repo.syncIncremental().onSuccess { uiTick++ }
            }
        }
    }

    // Jump straight to Capture when OS shares an image or link (Android Share Sheet)
    LaunchedEffect(bridge.incomingShareImage, bridge.incomingShareText) {
        if (bridge.incomingShareImage != null || !bridge.incomingShareText.isNullOrBlank()) {
            showSplash = false
            dest = TideNavDest.CAPTURE
        }
    }

    val tidePct = (snap.discipline.hp * 100) / snap.discipline.maxHp.coerceAtLeast(1)
    val tideLabel = DisciplineEngine.tideStatusLabel(snap.discipline)
    val overdueCount = activeCards.count { it.dueAtMs < System.currentTimeMillis() - 6 * 3600 * 1000L }
    val goal = snap.discipline.dailyGoal.coerceAtLeast(1)
    val done = snap.discipline.reviewedToday
    val animGoalProgress by animateFloatAsState(
        targetValue = (done.toFloat() / goal).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
    )

    ProvideTideTheme(snap.discipline.theme) {
        val p = LocalTidePalette.current
        Surface(modifier = Modifier.fillMaxSize(), color = p.bgCanvas) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 860.dp

                val mainWorkspace: @Composable (Boolean) -> Unit = { compact ->
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        // Slim Animated Ebb-Tide Alert Bar
                        AnimatedVisibility(
                            visible = overdueCount > 0,
                            enter = expandVertically(tween(240)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(160))
                        ) {
                            Surface(
                                color = p.warnSoft,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, p.warn.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 6.dp else 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "退潮预警：有 $overdueCount 个词条逾期超 6 小时，完成复习即可涨潮回稳",
                                        fontSize = if (compact) 11.sp else 12.sp,
                                        lineHeight = if (compact) 15.sp else 16.sp,
                                        maxLines = if (compact && dest == TideNavDest.STUDY) 1 else 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = p.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AnimatedVisibility(visible = dest != TideNavDest.STUDY) {
                                        Row {
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                "去复习 →",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = p.warn,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.tideSpringClickable(pressScale = 0.92f) { dest = TideNavDest.STUDY }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Direction-Aware Smooth Workspace Switcher
                        AnimatedContent(
                            targetState = dest,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            transitionSpec = {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * (it / 16) } +
                                    fadeIn(tween(240))) togetherWith
                                    (slideOutHorizontally(tween(190, easing = FastOutSlowInEasing)) { -dir * (it / 22) } +
                                        fadeOut(tween(150)))
                            }
                        ) { currentDest ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (currentDest) {
                                    TideNavDest.STUDY -> StudyWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        onMutated = ::handleMutated,
                                        onGoCapture = { dest = TideNavDest.CAPTURE },
                                        compact = compact
                                    )
                                    TideNavDest.CAPTURE -> CaptureWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        decodeBitmap = decodeBitmap,
                                        onMutated = ::handleMutated,
                                        onOpenInTheater = { media: MediaSource ->
                                            activeMediaId = media.id
                                            dest = TideNavDest.THEATER
                                        },
                                        compact = compact
                                    )
                                    TideNavDest.THEATER -> TheaterWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        activeMediaId = activeMediaId,
                                        onSelectMedia = { activeMediaId = it },
                                        onMutated = ::handleMutated,
                                        compact = compact
                                    )
                                    TideNavDest.ASSESS -> AssessmentWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        onMutated = ::handleMutated,
                                        onGoBooks = { vaultInitialTab = "books"; dest = TideNavDest.VAULT },
                                        compact = compact
                                    )
                                    TideNavDest.VAULT -> VaultAnalyticsWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        initialSubTab = vaultInitialTab,
                                        onMutated = ::handleMutated,
                                        compact = compact
                                    )
                                    TideNavDest.SYNC -> SyncSettingsWorkspace(
                                        repo = repo, bridge = bridge, uiTick = uiTick,
                                        onMutated = ::handleMutated,
                                        compact = compact
                                    )
                                }
                            }
                        }
                    }
                }

                if (isWide) {
                    // DESKTOP ARCHITECTURAL SPLIT: Left Travertine Rail (258.dp) + Right Courtyard Canvas
                    Row(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            modifier = Modifier.width(258.dp).fillMaxHeight(),
                            color = p.bgRail,
                            border = BorderStroke(0.dp, Color.Transparent)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Brand Lockup + Theme Toggle
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        bridge.logoBitmap?.let { bmp ->
                                            Image(
                                                bmp,
                                                "记汐 TideLoop",
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .tideSpringClickable(pressScale = 0.90f) { splashReplayKey++; showSplash = true }
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        }
                                        Column {
                                            Text("记汐 TideLoop", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                            Text("${snap.profile.cefrLevel} · ${snap.profile.estimatedVocab} 词", fontSize = 10.sp, color = p.textSecondary)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .tideSpringClickable(pressScale = 0.88f) {
                                                val next = if (snap.discipline.theme == "dark") "default" else "dark"
                                                repo.updateDiscipline { it.copy(theme = next) }
                                                uiTick++
                                            }
                                            .clip(CircleShape)
                                            .background(p.bgCard),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(if (p.isDark) TideIcons.Sun else TideIcons.Moon, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }

                                // Signature #10 3D Architectural Archway Tide-Level Card (click to replay splash)
                                TravertineCard(
                                    modifier = Modifier.tideSpringClickable(pressScale = 0.97f) { splashReplayKey++; showSplash = true },
                                    radius = 18.dp,
                                    fill = p.bgCard,
                                    elevation = 2.dp
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ArchTideGaugeCanvas(tidePercent = tidePct, modifier = Modifier.size(64.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(tideLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (tidePct < 35) p.warn else p.accentDeep)
                                                Text("$tidePct%", fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(TideIcons.Flame, null, tint = p.warn, modifier = Modifier.size(12.dp))
                                                        Text("${snap.discipline.streak}天", fontSize = 10.sp, color = p.textSecondary)
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(TideIcons.Coins, null, tint = p.accentStrong, modifier = Modifier.size(12.dp))
                                                        Text("${snap.discipline.coins}币", fontSize = 10.sp, color = p.textSecondary)
                                                    }
                                                }
                                            }
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("今日目标", fontSize = 10.sp, color = p.textSecondary)
                                                Text("$done / $goal", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = p.textPrimary)
                                            }
                                            LinearProgressIndicator(
                                                progress = { animGoalProgress },
                                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                                                color = p.accent,
                                                trackColor = p.bgSubtle
                                            )
                                        }
                                    }
                                }

                                // Unified 6-Module Animated Navigation List
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                    TideNavDest.entries.forEach { item ->
                                        val selected = dest == item
                                        val badge = if (item == TideNavDest.STUDY) dueCards.size else 0
                                        val navBg by animateColorAsState(if (selected) p.accentDeep else Color.Transparent, tween(210))
                                        val navFg by animateColorAsState(if (selected) Color.White else p.textPrimary, tween(210))
                                        val iconTint by animateColorAsState(if (selected) Color.White else p.textSecondary, tween(210))
                                        val iconScale by animateFloatAsState(
                                            if (selected) 1.08f else 1f,
                                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .tideSpringClickable(pressScale = 0.96f) { dest = item }
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(navBg)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    item.icon,
                                                    contentDescription = item.label,
                                                    tint = iconTint,
                                                    modifier = Modifier.size(18.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                                                )
                                                Text(
                                                    item.label,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = navFg
                                                )
                                            }
                                            if (badge > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(99.dp))
                                                        .background(if (selected) Color.White.copy(alpha = 0.22f) else p.accentSoft)
                                                        .padding(horizontal = 7.dp, vertical = 1.dp)
                                                ) {
                                                    Text("$badge", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else p.accentStrong)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Bottom Sync Status Dock
                                Surface(
                                    color = p.bgCard,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, p.border),
                                    modifier = Modifier.fillMaxWidth().tideSpringClickable(pressScale = 0.96f) {
                                        if (snap.accessToken.isNotBlank()) triggerSync("手动同步") else dest = TideNavDest.SYNC
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier.size(8.dp).clip(CircleShape).background(if (snap.accessToken.isNotBlank()) p.success else p.warn)
                                            )
                                            Column {
                                                Text(if (snap.accessToken.isNotBlank()) snap.username else "未连接云端", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                                                Text(if (snap.accessToken.isNotBlank()) "游标 #${snap.cursor}" else "点击登录同步", fontSize = 10.sp, color = p.textSecondary)
                                            }
                                        }
                                        Icon(TideIcons.Refresh, null, tint = p.accent, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }

                        // Vertical hairline architectural divider
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(p.border))

                        // Right Courtyard Content Stage
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                AnimatedContent(
                                    targetState = dest,
                                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }
                                ) { cur ->
                                    Column {
                                        Text(cur.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                        Text(bridge.platformLabel, fontSize = 11.sp, color = p.textSecondary)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AccentBadge("待复习 ${dueCards.size}", tint = p.accentSoft, fg = p.accentStrong)
                                    AccentBadge("词库 ${activeCards.size}", tint = p.bgSubtle, fg = p.textPrimary)
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                mainWorkspace(false)
                            }
                        }
                    }
                } else {
                    // MOBILE / ANDROID LAYOUT: Elevated 3D Arch Top Card + Animated Bottom Nav Bar
                    Scaffold(
                        containerColor = p.bgCanvas,
                        bottomBar = {
                            Surface(color = p.bgRail, border = BorderStroke(1.dp, p.border)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceAround
                                ) {
                                    TideNavDest.entries.forEach { item ->
                                        val selected = dest == item
                                        val badge = if (item == TideNavDest.STUDY) dueCards.size else 0
                                        val pillBg by animateColorAsState(if (selected) p.accentSoft else Color.Transparent, tween(210))
                                        val itemTint by animateColorAsState(if (selected) p.accentStrong else p.textSecondary, tween(210))
                                        val iconScale by animateFloatAsState(
                                            if (selected) 1.12f else 1f,
                                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .tideSpringClickable(pressScale = 0.90f) { dest = item }
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(pillBg)
                                                .padding(vertical = 5.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.TopEnd) {
                                                Icon(
                                                    item.icon,
                                                    item.label,
                                                    tint = itemTint,
                                                    modifier = Modifier
                                                        .padding(horizontal = 6.dp)
                                                        .size(19.dp)
                                                        .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                                                )
                                                if (badge > 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .offset(x = 2.dp, y = (-3).dp)
                                                            .clip(CircleShape)
                                                            .background(p.warn)
                                                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(if (badge > 99) "99" else "$badge", fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                    }
                                                }
                                            }
                                            Text(item.shortLabel, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = itemTint, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPad ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(innerPad).padding(horizontal = 13.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Elevated Mobile Architectural Status Card (with embedded goal bar & replay-splash trigger)
                            TravertineCard(radius = 18.dp, elevation = 2.dp) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .tideSpringClickable(pressScale = 0.96f) { splashReplayKey++; showSplash = true },
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ArchTideGaugeCanvas(tidePercent = tidePct, modifier = Modifier.size(40.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text("记汐 TideLoop", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary, maxLines = 1, softWrap = false)
                                                    AccentBadge(snap.profile.cefrLevel, tint = p.accentSoft, fg = p.accentStrong)
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text("待复习 ${dueCards.size}", fontSize = 10.sp, color = p.textSecondary, maxLines = 1)
                                                    Text("· 连汐 ${snap.discipline.streak}天", fontSize = 10.sp, color = p.textSecondary, maxLines = 1)
                                                    Text("· ${snap.discipline.coins}币", fontSize = 10.sp, color = p.textSecondary, maxLines = 1)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AccentBadge("$tidePct%", tint = if (tidePct < 35) p.warnSoft else p.accentSoft, fg = if (tidePct < 35) p.warn else p.accentStrong)
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .tideSpringClickable(pressScale = 0.88f) {
                                                        val next = if (snap.discipline.theme == "dark") "default" else "dark"
                                                        repo.updateDiscipline { it.copy(theme = next) }
                                                        uiTick++
                                                    }
                                                    .clip(CircleShape)
                                                    .background(p.bgWell),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(if (p.isDark) TideIcons.Sun else TideIcons.Moon, null, tint = p.textPrimary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                    // Slim animated tide goal progress track integrated into card bottom
                                    Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(p.bgSubtle.copy(alpha = 0.7f))) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(animGoalProgress)
                                                .background(if (tidePct < 35) p.warn else p.accent)
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                mainWorkspace(true)
                            }
                        }
                    }
                }

                // Animated Debt-Lock Modal when HP hits 0
                AnimatedVisibility(
                    visible = snap.discipline.penaltyActive,
                    enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = tween(240)),
                    exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f, animationSpec = tween(180))
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                        TravertineCard(modifier = Modifier.widthIn(max = 380.dp).padding(20.dp), radius = 22.dp) {
                            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(TideIcons.Shield, null, tint = p.warn, modifier = Modifier.size(36.dp))
                                Text("退潮搁浅 · 记忆债务锁定", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text("完成 3 次涨潮复习即可清偿债务，水位回升至 50%", fontSize = 12.sp, color = p.textSecondary)
                                AccentBadge("进度 ${snap.discipline.penaltyDone} / 3", tint = p.warnSoft, fg = p.warn)
                                Button(
                                    onClick = { dest = TideNavDest.STUDY },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                ) { Text("立即进入潮汐复习") }
                            }
                        }
                    }
                }

                // Animated Floating Status Toast
                AnimatedVisibility(
                    visible = toastMsg != null,
                    modifier = Modifier.align(if (isWide) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = if (isWide) 24.dp else 82.dp, end = if (isWide) 24.dp else 0.dp),
                    enter = slideInVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(180))
                ) {
                    Surface(
                        color = p.accentDeep,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 6.dp
                    ) {
                        Text(toastMsg.orEmpty(), modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // 3-Act Nordic Architectural Splash Overlay (fades & zooms gently into the studio)
                AnimatedVisibility(
                    visible = showSplash,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(380, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 1.045f, animationSpec = tween(380, easing = FastOutSlowInEasing))
                ) {
                    key(splashReplayKey) {
                        TideSplashOverlay(
                            tidePercent = tidePct,
                            dueCount = dueCards.size,
                            streakDays = snap.discipline.streak,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }
}
