package app.lexiflow.ui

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
    decodeBitmap: (ByteArray) -> androidx.compose.ui.graphics.ImageBitmap?
) {
    val scope = rememberCoroutineScope()
    var uiTick by remember { mutableStateOf(0) }
    val snap = remember(uiTick) { repo.snapshot }
    val dueCards = remember(uiTick) { repo.dueCards() }
    val activeCards = remember(uiTick) { repo.activeCards() }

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
            dest = TideNavDest.CAPTURE
        }
    }

    val tidePct = (snap.discipline.hp * 100) / snap.discipline.maxHp.coerceAtLeast(1)
    val tideLabel = DisciplineEngine.tideStatusLabel(snap.discipline)
    val overdueCount = activeCards.count { it.dueAtMs < System.currentTimeMillis() - 6 * 3600 * 1000L }

    ProvideTideTheme(snap.discipline.theme) {
        val p = LocalTidePalette.current
        Surface(modifier = Modifier.fillMaxSize(), color = p.bgCanvas) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 860.dp

                val mainWorkspace: @Composable (Boolean) -> Unit = { compact ->
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Slim Ebb-Tide Alert Bar (only when overdue)
                        if (overdueCount > 0) {
                            Surface(
                                color = p.warnSoft,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, p.warn.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "退潮预警：有 $overdueCount 个词条逾期超 6 小时，完成复习即可涨潮回稳",
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = p.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (dest != TideNavDest.STUDY) {
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "去复习 →",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = p.warn,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.clickable { dest = TideNavDest.STUDY }
                                        )
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (dest) {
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
                                            Image(bmp, "记汐 TideLoop", modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                                        }
                                        Column {
                                            Text("记汐 TideLoop", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                            Text("${snap.profile.cefrLevel} · ${snap.profile.estimatedVocab} 词", fontSize = 10.sp, color = p.textSecondary)
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val next = if (snap.discipline.theme == "dark") "default" else "dark"
                                            repo.updateDiscipline { it.copy(theme = next) }
                                            uiTick++
                                        },
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(p.bgCard)
                                    ) {
                                        Icon(if (p.isDark) TideIcons.Sun else TideIcons.Moon, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }

                                // Signature #10 Architectural Archway Tide-Level Card
                                TravertineCard(radius = 18.dp, fill = p.bgCard, elevation = 1.dp) {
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
                                                        Icon(TideIcons.Coins, null, tint = p.accentDeep, modifier = Modifier.size(12.dp))
                                                        Text("${snap.discipline.coins}币", fontSize = 10.sp, color = p.textSecondary)
                                                    }
                                                }
                                            }
                                        }
                                        val goal = snap.discipline.dailyGoal.coerceAtLeast(1)
                                        val done = snap.discipline.reviewedToday
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("今日目标", fontSize = 10.sp, color = p.textSecondary)
                                                Text("$done / $goal", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = p.textPrimary)
                                            }
                                            LinearProgressIndicator(
                                                progress = { (done.toFloat() / goal).coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                                                color = p.accent,
                                                trackColor = p.bgSubtle
                                            )
                                        }
                                    }
                                }

                                // Unified 6-Module Navigation List
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                    TideNavDest.entries.forEach { item ->
                                        val selected = dest == item
                                        val badge = if (item == TideNavDest.STUDY) dueCards.size else 0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) p.accentDeep else Color.Transparent)
                                                .clickable { dest = item }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    item.icon,
                                                    contentDescription = item.label,
                                                    tint = if (selected) Color.White else p.textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    item.label,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) Color.White else p.textPrimary
                                                )
                                            }
                                            if (badge > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(99.dp))
                                                        .background(if (selected) Color.White.copy(alpha = 0.22f) else p.accentSoft)
                                                        .padding(horizontal = 7.dp, vertical = 1.dp)
                                                ) {
                                                    Text("$badge", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else p.accentDeep)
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
                                    modifier = Modifier.fillMaxWidth().clickable {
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
                                Column {
                                    Text(dest.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                    Text(bridge.platformLabel, fontSize = 11.sp, color = p.textSecondary)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AccentBadge("待复习 ${dueCards.size}", tint = p.accentSoft, fg = p.accentDeep)
                                    AccentBadge("词库 ${activeCards.size}", tint = p.bgSubtle, fg = p.textPrimary)
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                mainWorkspace(false)
                            }
                        }
                    }
                } else {
                    // MOBILE / ANDROID LAYOUT: Compact Arch Top Bar + Content + 6-Icon Vector Bottom Bar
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
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) p.accentSoft else Color.Transparent)
                                                .clickable { dest = item }
                                                .padding(vertical = 5.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.TopEnd) {
                                                Icon(item.icon, item.label, tint = if (selected) p.accentDeep else p.textSecondary, modifier = Modifier.padding(horizontal = 6.dp).size(19.dp))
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
                                            Text(item.shortLabel, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) p.accentDeep else p.textSecondary, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPad ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(innerPad).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TravertineCard(radius = 16.dp, elevation = 1.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                        ArchTideGaugeCanvas(tidePercent = tidePct, modifier = Modifier.size(36.dp))
                                        Column {
                                            Text("记汐 TideLoop", fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                            Text("${snap.profile.cefrLevel} · 待复习 ${dueCards.size} · 连汐 ${snap.discipline.streak}天", fontSize = 10.sp, color = p.textSecondary)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AccentBadge("$tidePct%", tint = if (tidePct < 35) p.warnSoft else p.accentSoft, fg = if (tidePct < 35) p.warn else p.accentDeep)
                                        IconButton(
                                            onClick = {
                                                val next = if (snap.discipline.theme == "dark") "default" else "dark"
                                                repo.updateDiscipline { it.copy(theme = next) }
                                                uiTick++
                                            },
                                            modifier = Modifier.size(30.dp).clip(CircleShape).background(p.bgWell)
                                        ) {
                                            Icon(if (p.isDark) TideIcons.Sun else TideIcons.Moon, null, tint = p.textPrimary, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                mainWorkspace(true)
                            }
                        }
                    }
                }

                // Debt-Lock Modal when HP hits 0
                if (snap.discipline.penaltyActive) {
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

                // Floating Status Toast
                toastMsg?.let { msg ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(bottom = if (isWide) 24.dp else 78.dp, end = 24.dp),
                        contentAlignment = if (isWide) Alignment.BottomEnd else Alignment.BottomCenter
                    ) {
                        Surface(
                            color = p.accentDeep,
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 6.dp
                        ) {
                            Text(msg, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
