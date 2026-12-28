package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlin.math.pow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultAnalyticsWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    initialSubTab: String = "vault",
    onMutated: (String?, Boolean) -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val snap = remember(uiTick) { repo.snapshot }
    val activeCards = remember(uiTick) { repo.activeCards() }
    val now = System.currentTimeMillis()

    var subTab by remember { mutableStateOf(initialSubTab) } // vault | books | analytics
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var remoteBooks by remember { mutableStateOf<List<WordbookDto>>(emptyList()) }

    LaunchedEffect(snap.serverUrl) {
        runCatching {
            val fetched = KtorSyncClient(snap.serverUrl).fetchWordbooks()
            if (fetched.isNotEmpty()) remoteBooks = fetched
        }
    }
    val books = if (remoteBooks.isNotEmpty()) remoteBooks else BuiltinCatalog.offlineWordbooks

    val dueCount = activeCards.count { it.dueAtMs <= now }
    val avgRet = if (activeCards.isEmpty()) 100 else (activeCards.map { FsrsEngine.retrievability(it, now) * 100 }.average()).toInt()
    val mastered = activeCards.count { it.stability >= 7.0 }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 4 KPI Summary: 2x2 grid on compact mobile, 1x4 row on wide desktop
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard("词库总词", "${activeCards.size}", p.textPrimary, Modifier.weight(1f))
                    KpiStatCard("当前待复习", "$dueCount", p.warn, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard("平均保持率", "$avgRet%", p.success, Modifier.weight(1f))
                    KpiStatCard("稳固掌握", "$mastered", p.accentStrong, Modifier.weight(1f))
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiStatCard("词库总词", "${activeCards.size}", p.textPrimary, Modifier.weight(1f))
                KpiStatCard("当前待复习", "$dueCount", p.warn, Modifier.weight(1f))
                KpiStatCard("平均保持率", "$avgRet%", p.success, Modifier.weight(1f))
                KpiStatCard("稳固掌握", "$mastered", p.accentStrong, Modifier.weight(1f))
            }
        }

        // Sub-tab Bar & Anki Export
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (compact) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "vault" to "生词本",
                        "books" to "词书 (${books.size})",
                        "analytics" to "记忆曲线"
                    ).forEach { (k, lbl) ->
                        val sel = subTab == k
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .tideSpringClickable(pressScale = 0.94f) { subTab = k }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f))
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                lbl,
                                color = if (sel) Color.White else p.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionPillChip("生词本管理", selected = subTab == "vault", onClick = { subTab = "vault" })
                    SectionPillChip("权威词书 (${books.size}本)", selected = subTab == "books", onClick = { subTab = "books" })
                    SectionPillChip("记忆曲线看板", selected = subTab == "analytics", onClick = { subTab = "analytics" })
                }
            }
            if (!compact) {
                OutlinedButton(
                    onClick = {
                        val tsv = activeCards.joinToString("\n") { "${it.word}\t${it.phonetic}\t${it.meaning}\t${it.sentence}" }
                        val saved = bridge.exportTextFile("tideloop_anki.tsv", tsv)
                        onMutated(if (saved != null) "已导出 Anki 词库至 $saved" else "已生成 Anki TSV 内容 (${activeCards.size} 条)", false)
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(TideIcons.Download, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("导出 Anki", fontSize = 11.sp)
                }
            }
        }

        AnimatedContent(
            targetState = subTab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 28 }) togetherWith fadeOut(tween(140))
            }
        ) { activeSubTab ->
        Column(modifier = Modifier.fillMaxSize()) {
        when (activeSubTab) {
            "vault" -> {
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TideOutlinedField(search, { search = it }, "搜索单词、释义或例句", Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf("all" to "全部", "starred" to "星标", "screenshot" to "截图", "youtube" to "视频").forEach { (k, lbl) ->
                                    SectionPillChip(lbl, selected = filter == k, onClick = { filter = k })
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = {
                                    val tsv = activeCards.joinToString("\n") { "${it.word}\t${it.phonetic}\t${it.meaning}\t${it.sentence}" }
                                    val saved = bridge.exportTextFile("tideloop_anki.tsv", tsv)
                                    onMutated(if (saved != null) "已导出至 $saved" else "已生成 Anki TSV (${activeCards.size} 条)", false)
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(TideIcons.Download, null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("导出", fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TideOutlinedField(search, { search = it }, "搜索单词、释义或例句", Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("all" to "全部", "starred" to "星标", "screenshot" to "截图", "youtube" to "视频").forEach { (k, lbl) ->
                                SectionPillChip(lbl, selected = filter == k, onClick = { filter = k })
                            }
                        }
                    }
                }
                val filtered = activeCards.filter { c ->
                    val matchSrc = when (filter) {
                        "all" -> true
                        "starred" -> c.starred
                        else -> c.sourceType == filter
                    }
                    val q = search.trim().lowercase()
                    matchSrc && (q.isEmpty() || c.word.lowercase().contains(q) || c.meaning.lowercase().contains(q))
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { c ->
                        TravertineCard(radius = 14.dp, elevation = 1.dp) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(c.word, fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = FontFamily.Serif, color = p.textPrimary, maxLines = 1)
                                        if (!compact && c.phonetic.isNotBlank()) Text(c.phonetic, fontSize = 11.sp, fontFamily = FontFamily.SansSerif, color = p.textSecondary, maxLines = 1)
                                        AccentBadge(c.cefrLevel, tint = p.accentSoft, fg = p.accentStrong)
                                        if (!compact) AccentBadge(c.sourceLabel.ifBlank { c.sourceType }.take(12), tint = p.bgWell, fg = p.textSecondary)
                                    }
                                    if (compact) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (c.phonetic.isNotBlank()) {
                                                Text(c.phonetic, fontSize = 11.sp, fontFamily = FontFamily.SansSerif, color = p.textSecondary, maxLines = 1)
                                            }
                                            AccentBadge(c.sourceLabel.ifBlank { c.sourceType }.take(10), tint = p.bgWell, fg = p.textSecondary)
                                        }
                                    }
                                    Text(c.meaning, fontSize = 12.sp, color = p.textPrimary.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (!compact) AccentBadge("S=${"%.1f".format(c.stability)}d", tint = p.bgWell, fg = p.textSecondary)
                                    IconButton(onClick = { bridge.speakText(c.word, "en-US", 1f, snap.serverUrl) }, modifier = Modifier.size(32.dp)) {
                                        Icon(TideIcons.Volume, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { repo.toggleStar(c.id); onMutated(null, true) }, modifier = Modifier.size(32.dp)) {
                                        Icon(TideIcons.Star, null, tint = if (c.starred) p.warn else p.textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { repo.deleteCard(c.id); onMutated("已删除「${c.word}」并同步墓碑记录", true) }, modifier = Modifier.size(32.dp)) {
                                        Icon(TideIcons.Trash, null, tint = p.warn, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "books" -> {
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val rows = if (compact) books.chunked(1) else books.chunked(3)
                    rows.forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowItems.forEach { book ->
                                TravertineCard(modifier = Modifier.weight(1f), radius = 18.dp) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            AccentBadge(book.cefrRange.ifBlank { book.targetExam }, tint = p.accentSoft, fg = p.accentStrong)
                                            Text("${book.words.size.coerceAtLeast(book.count)} 词", fontSize = 11.sp, color = p.textSecondary)
                                        }
                                        Text(book.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                        Text(book.subtitle, fontSize = 12.sp, color = p.textSecondary)
                                        Spacer(Modifier.height(2.dp))
                                        Button(
                                            onClick = {
                                                val cands = book.words.take(15).map { w ->
                                                    CaptureCandidate(
                                                        word = w.word, phonetic = w.phonetic, pos = w.pos,
                                                        meaning = w.meaning, sentence = w.sentence, sentenceZh = w.sentenceZh,
                                                        etymology = w.etymology, cefrLevel = w.cefrLevel,
                                                        sourceType = SourceTypes.WORDBOOK, sourceLabel = book.id
                                                    )
                                                }
                                                val added = repo.importCandidates(cands)
                                                onMutated("已从「${book.title}」导入 $added 个核心词条", added > 0)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                        ) { Text("导入本批词汇", fontSize = 12.sp) }
                                    }
                                }
                            }
                            repeat((if (compact) 1 else 3) - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            "analytics" -> {
                val chartGrow = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    chartGrow.snapTo(0.05f)
                    chartGrow.animateTo(1f, tween(durationMillis = 580, easing = FastOutSlowInEasing))
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val chartsRow: @Composable () -> Unit = {
                        // 14-day FSRS-5 workload bar chart
                        TravertineCard(modifier = if (compact) Modifier.fillMaxWidth() else Modifier.weight(1f), radius = 20.dp) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("未来 14 天 FSRS-5 复习负荷", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                val buckets = IntArray(14)
                                activeCards.forEach { c ->
                                    val d = ((c.dueAtMs - now) / FsrsEngine.DAY_MS).toInt()
                                    if (d <= 0) buckets[0]++ else if (d < 14) buckets[d]++
                                }
                                val maxVal = (buckets.maxOrNull() ?: 1).coerceAtLeast(1)
                                Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                                    val slot = size.width / 14f
                                    val barW = slot * 0.62f
                                    buckets.forEachIndexed { idx, v ->
                                        val h = (v.toFloat() / maxVal) * (size.height - 20f) * chartGrow.value
                                        drawRoundRect(
                                            color = if (idx == 0) p.warn else p.accent,
                                            topLeft = Offset(idx * slot + (slot - barW) / 2f, size.height - 12f - h.coerceAtLeast(3f)),
                                            size = Size(barW, h.coerceAtLeast(3f)),
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                    }
                                    drawLine(p.border, Offset(0f, size.height - 12f), Offset(size.width, size.height - 12f), 1.2f)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("今日", fontSize = 10.sp, color = p.warn)
                                    Text("+7天", fontSize = 10.sp, color = p.textSecondary)
                                    Text("+13天", fontSize = 10.sp, color = p.textSecondary)
                                }
                            }
                        }
                        // Forgetting curve comparison chart
                        TravertineCard(modifier = if (compact) Modifier.fillMaxWidth() else Modifier.weight(1f), radius = 20.dp) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("记忆保持率对比曲线", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("— FSRS-5", fontSize = 10.sp, color = p.accentDeep)
                                        Text("-- 自然遗忘", fontSize = 10.sp, color = p.warn)
                                    }
                                }
                                val targetPct = (snap.profile.desiredRetention * 100).toFloat()
                                val days = listOf(0, 1, 2, 4, 7, 14, 21, 30)
                                val fsrsPts = listOf(100f, targetPct + 3f, targetPct + 4f, targetPct + 1f, targetPct + 3f, targetPct + 2f, targetPct + 4f, targetPct + 2f)
                                val natPts = days.map { d -> ((1.0 + (19.0 / 81.0) * d / 1.8).pow(-0.5) * 100.0).toFloat() }
                                Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                                    val stepX = size.width / (days.size - 1).coerceAtLeast(1)
                                    fun yOf(pct: Float) = size.height - 10f - (pct.coerceIn(0f, 100f) / 100f) * (size.height - 20f)
                                    listOf(25f, 50f, 75f, 100f).forEach { g ->
                                        drawLine(p.border.copy(alpha = 0.6f), Offset(0f, yOf(g)), Offset(size.width, yOf(g)), 1f)
                                    }
                                    val natPath = Path().apply {
                                        natPts.forEachIndexed { i, v -> if (i == 0) moveTo(0f, yOf(v)) else lineTo(i * stepX, yOf(v)) }
                                    }
                                    drawPath(natPath, p.warn, style = Stroke(2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                                    val fsrsPath = Path().apply {
                                        fsrsPts.forEachIndexed { i, v -> if (i == 0) moveTo(0f, yOf(v)) else lineTo(i * stepX, yOf(v)) }
                                    }
                                    drawPath(fsrsPath, p.accentDeep, style = Stroke(3f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("初学", fontSize = 10.sp, color = p.textSecondary)
                                    Text("第14天", fontSize = 10.sp, color = p.textSecondary)
                                    Text("第30天", fontSize = 10.sp, color = p.textSecondary)
                                }
                            }
                        }
                    }
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { chartsRow() }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { chartsRow() }
                    }

                    // 84-day Tide Activity Heatmap
                    TravertineCard(radius = 20.dp) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("近 84 天潮汐学习热力图（累计 ${snap.reviewLogs.size} 次复习记录）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            val dayBuckets = IntArray(84)
                            snap.reviewLogs.forEach { lg ->
                                val diff = ((now - lg.reviewedAtMs) / FsrsEngine.DAY_MS).toInt()
                                val idx = 83 - diff
                                if (idx in 0..83) dayBuckets[idx]++
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (row in 0 until 7) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (col in 0 until 12) {
                                            val cnt = dayBuckets[col * 7 + row]
                                            val color = when {
                                                cnt >= 10 -> p.accentDeep
                                                cnt >= 5 -> p.accent
                                                cnt >= 1 -> p.accent.copy(alpha = 0.42f)
                                                else -> p.bgSubtle
                                            }
                                            Box(modifier = Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(color))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun KpiStatCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val p = LocalTidePalette.current
    TravertineCard(modifier = modifier, radius = 16.dp, elevation = 1.dp) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 11.sp, color = p.textSecondary)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = valueColor)
        }
    }
}
