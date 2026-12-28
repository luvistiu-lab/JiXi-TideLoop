package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class StudyModeItem(val key: String, val label: String, val shortLabel: String) {
    CARD("card", "语境闪卡", "闪卡"),
    CLOZE("cloze", "原句完形", "完形"),
    DICTATION("dictation", "盲听听写", "听写"),
    SHADOWING("shadowing", "跟读对比", "跟读"),
    STORY("story", "短文串联", "短文")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    onMutated: (String?, Boolean) -> Unit,
    onGoCapture: () -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val scope = rememberCoroutineScope()
    val snap = remember(uiTick) { repo.snapshot }
    val activeCards = remember(uiTick) { repo.activeCards() }
    val dueCards = remember(uiTick) { repo.dueCards() }
    val currentCard = dueCards.firstOrNull()

    var studyMode by remember { mutableStateOf(StudyModeItem.CARD) }
    var showMobilePrefs by remember { mutableStateOf(false) }
    var enOnly by remember { mutableStateOf(false) }
    var accent by remember { mutableStateOf("en-US") }
    var rate by remember { mutableStateOf(1.0f) }
    var revealed by remember { mutableStateOf(false) }
    var spellInput by remember { mutableStateOf("") }
    var spellResult by remember { mutableStateOf<Boolean?>(null) }
    var newStep by remember { mutableStateOf(0) } // 0 context -> 1 mcq -> 2 rating
    var mcqPicked by remember { mutableStateOf<Int?>(null) }
    var cardOpenedAt by remember { mutableStateOf(System.currentTimeMillis()) }

    // Pomodoro 25:00
    var pomoSec by remember { mutableStateOf(25 * 60) }
    var pomoRunning by remember { mutableStateOf(false) }
    LaunchedEffect(pomoRunning) {
        while (pomoRunning && pomoSec > 0) {
            delay(1000L)
            pomoSec--
            if (pomoSec == 0) {
                pomoRunning = false
                onMutated("专注番茄钟完成！休息 5 分钟再继续涨潮", false)
                pomoSec = 25 * 60
            }
        }
    }

    // Story Weaver
    var storyText by remember { mutableStateOf("") }
    var storyBusy by remember { mutableStateOf(false) }

    // Audio ripple pulse feedback when user clicks Speak
    var speakPulseKey by remember { mutableStateOf(0) }
    val pulseProgress = remember { Animatable(1f) }
    LaunchedEffect(speakPulseKey) {
        if (speakPulseKey > 0) {
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
    }
    fun triggerSpeak(text: String) {
        speakPulseKey++
        bridge.speakText(text, accent, rate, snap.serverUrl)
    }

    LaunchedEffect(currentCard?.id, studyMode) {
        revealed = false
        spellInput = ""
        spellResult = null
        newStep = 0
        mcqPicked = null
        cardOpenedAt = System.currentTimeMillis()
        if (currentCard != null && (studyMode == StudyModeItem.DICTATION || studyMode == StudyModeItem.SHADOWING)) {
            bridge.speakText(currentCard.word, accent, rate, snap.serverUrl)
        }
    }

    val mcqOptions = remember(currentCard?.id, activeCards.size) {
        if (currentCard == null) emptyList()
        else {
            val distractors = activeCards.filter { it.id != currentCard.id && it.meaning.isNotBlank() }
                .take(3).map { it.meaning }.toMutableList()
            val fillers = listOf("暂时性的；短暂的", "客观分析的", "显著增强的")
            while (distractors.size < 3) distractors += fillers[distractors.size]
            val all = listOf(currentCard.meaning to true) + distractors.map { it to false }
            val shift = (currentCard.word.firstOrNull()?.code ?: 0) % all.size
            all.drop(shift) + all.take(shift)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)
    ) {
        // Unified Studio Toolbar (pinned at top so scrolled cards never clip controls behind header)
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyModeItem.entries.forEach { m ->
                        val selected = studyMode == m
                        val bg by animateColorAsState(if (selected) p.accentDeep else p.bgSubtle.copy(alpha = 0.72f), tween(180))
                        val fg by animateColorAsState(if (selected) Color.White else p.textPrimary, tween(180))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .tideSpringClickable(pressScale = 0.93f) { studyMode = m }
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                m.shortLabel,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    val prefsActive = showMobilePrefs || enOnly || pomoRunning
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .tideSpringClickable(pressScale = 0.90f) { showMobilePrefs = !showMobilePrefs }
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (prefsActive) p.accentSoft else p.bgSubtle.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(TideIcons.Timer, "音频与番茄钟", tint = if (prefsActive) p.accentStrong else p.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                AnimatedVisibility(
                    visible = showMobilePrefs,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SectionPillChip(label = if (enOnly) "全英 ON" else "全英沉浸", selected = enOnly, onClick = { enOnly = !enOnly })
                        SectionPillChip(label = if (accent == "en-US") "美音 US" else "英音 UK", selected = false, onClick = { accent = if (accent == "en-US") "en-GB" else "en-US" })
                        SectionPillChip(label = "语速 ${rate}x", selected = false, onClick = { rate = if (rate < 1.1f) 1.25f else 0.85f })
                        SectionPillChip(
                            label = "${(pomoSec / 60).toString().padStart(2, '0')}:${(pomoSec % 60).toString().padStart(2, '0')}",
                            selected = pomoRunning,
                            onClick = { pomoRunning = !pomoRunning }
                        )
                    }
                }
            }
        } else {
            TravertineCard(radius = 16.dp, elevation = 1.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudyModeItem.entries.forEach { m ->
                            SectionPillChip(
                                label = m.label,
                                selected = studyMode == m,
                                onClick = { studyMode = m }
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SectionPillChip(
                            label = if (enOnly) "全英 ON" else "全英沉浸",
                            selected = enOnly,
                            onClick = { enOnly = !enOnly }
                        )
                        SectionPillChip(
                            label = if (accent == "en-US") "美音 US" else "英音 UK",
                            selected = false,
                            onClick = { accent = if (accent == "en-US") "en-GB" else "en-US" }
                        )
                        SectionPillChip(
                            label = "${rate}x",
                            selected = false,
                            onClick = { rate = when { rate < 0.9f -> 1.0f; rate < 1.15f -> 1.25f; else -> 0.8f } }
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (pomoRunning) p.accentSoft else p.bgSubtle.copy(alpha = 0.65f))
                                .clickable { pomoRunning = !pomoRunning }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(TideIcons.Timer, null, tint = p.textPrimary, modifier = Modifier.size(14.dp))
                            Text(
                                "${(pomoSec / 60).toString().padStart(2, '0')}:${(pomoSec % 60).toString().padStart(2, '0')}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.textPrimary,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Scrollable middle stage
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (studyMode == StudyModeItem.STORY) {
                TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
                    Column(modifier = Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("短文串联 · 语境织锦", fontSize = if (compact) 18.sp else 20.sp, fontWeight = FontWeight.Bold, color = p.textPrimary, fontFamily = FontFamily.Serif)
                                Text("把队列前 6 个待复习词汇融合成一篇流畅的微短文，一次沉浸记忆", fontSize = 12.sp, color = p.textSecondary)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                enabled = !storyBusy && dueCards.isNotEmpty(),
                                onClick = {
                                    val batch = (if (dueCards.isNotEmpty()) dueCards else activeCards).take(6)
                                    val words = batch.map { it.word }
                                    storyBusy = true
                                    scope.launch {
                                        storyText = if (snap.byok.apiKey.isNotBlank() && snap.byok.baseUrl.isNotBlank()) {
                                            runCatching {
                                                KtorSyncClient(snap.serverUrl).aiChat(
                                                    snap.byok,
                                                    "Write a vivid, serene 90-word English paragraph naturally using these words: ${words.joinToString(", ")}. Wrap each target word with [brackets]."
                                                )
                                            }.getOrElse {
                                                buildOfflineStory(words)
                                            }
                                        } else {
                                            buildOfflineStory(words)
                                        }
                                        storyBusy = false
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(TideIcons.Sparkles, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (storyBusy) "编织中..." else "生成短文", fontSize = 12.sp, maxLines = 1)
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            (if (dueCards.isNotEmpty()) dueCards else activeCards).take(6).forEach {
                                AccentBadge("${it.word} · ${it.meaning.take(8)}")
                            }
                        }

                        if (storyText.isNotBlank()) {
                            Surface(color = p.bgWell, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, p.border)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(storyText, fontSize = 16.sp, lineHeight = 28.sp, color = p.textPrimary, fontFamily = FontFamily.Serif)
                                    TextButton(onClick = { bridge.speakText(storyText.replace("[", "").replace("]", ""), accent, rate, snap.serverUrl) }) {
                                        Icon(TideIcons.Volume, null, tint = p.accentStrong, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("朗读整篇短文", color = p.accentStrong)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (currentCard == null) {
                TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 26.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(if (compact) 28.dp else 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ArchTideGaugeCanvas(tidePercent = 100, modifier = Modifier.size(88.dp))
                        Text("今日潮汐队列已全部巩固", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.textPrimary, fontFamily = FontFamily.Serif)
                        Text("所有到期词条都已稳固写入长期记忆曲线，你可以继续采集新词或提前复习。", fontSize = 13.sp, color = p.textSecondary, textAlign = TextAlign.Center)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onGoCapture,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                            ) { Text("前往智能采集") }
                            OutlinedButton(
                                onClick = {
                                    val n = repo.pullAheadDueCards(5)
                                    onMutated(if (n > 0) "已拉取 $n 个词条提前进入复习队列" else "暂无更多可提前复习的词条", n > 0)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("提前复习 5 词") }
                        }
                    }
                }
            } else {
        if (false) return@Column

        val isNewCard = currentCard.reps == 0 || currentCard.fsrsState == "new"
        val retentionPct = (FsrsEngine.retrievability(currentCard, System.currentTimeMillis()) * 100).toInt()
        val effectiveReveal = revealed || (studyMode == StudyModeItem.CARD && isNewCard && newStep >= 2)

        // Centered Editorial Vocabulary Stage Card with smooth card-advance transitions
        AnimatedContent(
            targetState = "${currentCard.id}_${studyMode.name}",
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = {
                (slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 16 } +
                    scaleIn(initialScale = 0.98f, animationSpec = tween(260)) +
                    fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(tween(180)) { -it / 18 } + fadeOut(tween(150)))
            }
        ) { _ ->
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            TravertineCard(
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxWidth()
                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                    .let { mod ->
                        if (!effectiveReveal && studyMode == StudyModeItem.CARD && !isNewCard) {
                            mod.clickable { revealed = true }
                        } else mod
                    },
                radius = 24.dp,
                elevation = 4.dp
            ) {
                // Architectural Mist-Blue Top Accent Crest Line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(p.accent.copy(alpha = 0.25f), p.accentStrong.copy(alpha = 0.85f), p.accent.copy(alpha = 0.35f))
                            )
                        )
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 18.dp else 38.dp, vertical = if (compact) 14.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
                ) {
                    // Card Metadata Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AccentBadge(currentCard.cefrLevel, tint = p.accentSoft, fg = p.accentStrong)
                            if (currentCard.sourceLabel.isNotBlank() && !compact) {
                                AccentBadge(currentCard.sourceLabel, tint = p.bgSubtle.copy(alpha = 0.7f), fg = p.textSecondary)
                            }
                            if (isNewCard && studyMode == StudyModeItem.CARD) {
                                AccentBadge("新词 ${newStep + 1}/3", tint = p.successSoft, fg = p.success)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!compact) {
                                Text("稳定度 ${"%.1f".format(currentCard.stability)}d · 保持率 $retentionPct%", fontSize = 11.sp, color = p.textSecondary)
                            }
                            val starScale by animateFloatAsState(
                                if (currentCard.starred) 1.18f else 1f,
                                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)
                            )
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .tideSpringClickable(pressScale = 0.85f) {
                                        repo.toggleStar(currentCard.id)
                                        onMutated(if (currentCard.starred) "已取消星标" else "已加入星标收藏", true)
                                    }
                                    .clip(CircleShape)
                                    .background(if (currentCard.starred) p.warnSoft else p.bgSubtle.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    TideIcons.Star,
                                    null,
                                    tint = if (currentCard.starred) p.warn else p.textSecondary,
                                    modifier = Modifier.size(15.dp).graphicsLayer { scaleX = starScale; scaleY = starScale }
                                )
                            }
                            TextButton(
                                onClick = {
                                    repo.markKnownWord(currentCard.word)
                                    onMutated("已将「${currentCard.word}」标为掌握，后续不再推荐", true)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("标为掌握", fontSize = 11.sp, color = p.textSecondary, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    HorizontalDivider(color = p.border.copy(alpha = 0.65f))

                    // Editorial Headword Area
                    val hideWord = (studyMode == StudyModeItem.CLOZE || studyMode == StudyModeItem.DICTATION) && !effectiveReveal
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
                        modifier = Modifier.padding(vertical = if (compact) 2.dp else 6.dp)
                    ) {
                        if (hideWord) {
                            if (studyMode == StudyModeItem.DICTATION) {
                                Button(
                                    onClick = { bridge.speakText(currentCard.word, accent, rate, snap.serverUrl) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
                                ) {
                                    Icon(TideIcons.Volume, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("播放盲听发音", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Text(
                                    text = currentCard.meaning,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(0.9f)) {
                                TideOutlinedField(
                                    value = spellInput,
                                    onValueChange = { spellInput = it },
                                    label = "输入英文拼写",
                                    placeholder = "例如 ${currentCard.word.take(1)}${"_".repeat((currentCard.word.length - 1).coerceAtLeast(2))}",
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        spellResult = spellInput.trim().equals(currentCard.word, ignoreCase = true)
                                        revealed = true
                                        bridge.speakText(currentCard.word, accent, rate, snap.serverUrl)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                    modifier = Modifier.height(52.dp)
                                ) { Text("核对") }
                            }
                        } else {
                            Text(
                                text = currentCard.word,
                                fontSize = if (compact) 32.sp else 44.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                color = p.textPrimary,
                                letterSpacing = (-0.5).sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (currentCard.phonetic.isNotBlank()) {
                                    Text(currentCard.phonetic, fontSize = 14.sp, fontFamily = FontFamily.SansSerif, color = p.textSecondary)
                                }
                                if (currentCard.pos.isNotBlank()) {
                                    AccentBadge(currentCard.pos, tint = p.bgSubtle, fg = p.textSecondary)
                                }
                                Box(contentAlignment = Alignment.Center) {
                                    if (pulseProgress.value < 1f) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .graphicsLayer {
                                                    val s = 1f + pulseProgress.value * 0.95f
                                                    scaleX = s; scaleY = s
                                                    alpha = (1f - pulseProgress.value) * 0.65f
                                                }
                                                .clip(CircleShape)
                                                .border(2.dp, p.accent, CircleShape)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .tideSpringClickable(pressScale = 0.86f) { triggerSpeak(currentCard.word) }
                                            .clip(CircleShape)
                                            .background(p.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(TideIcons.Volume, null, tint = p.accentStrong, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            spellResult?.let { ok ->
                                AccentBadge(
                                    if (ok) "拼写完全正确" else "拼写有偏差（你的输入：$spellInput）",
                                    tint = if (ok) p.successSoft else p.warnSoft,
                                    fg = if (ok) p.success else p.warn
                                )
                            }
                        }
                    }

                    // Meaning Section (revealed or Step 0 context learning)
                    if (effectiveReveal || (studyMode == StudyModeItem.CARD && isNewCard && newStep == 0)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!enOnly) {
                                Text(
                                    currentCard.meaning,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (currentCard.meaningEn.isNotBlank()) {
                                Text(
                                    "EN: ${currentCard.meaningEn}",
                                    fontSize = 13.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = p.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Architectural Recessed Context Alcove
                    if (currentCard.sentence.isNotBlank()) {
                        val maskedSentence = if (hideWord) {
                            currentCard.sentence.replace(Regex(Regex.escape(currentCard.word) + "\\w*", RegexOption.IGNORE_CASE)) { m ->
                                m.value.first() + "_".repeat((m.value.length - 1).coerceAtLeast(3))
                            }
                        } else currentCard.sentence
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.bgWell)
                                .border(1.dp, p.border.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        ) {
                            Box(modifier = Modifier.width(4.dp).heightIn(min = if (compact) 60.dp else 74.dp).fillMaxHeight().background(p.accent))
                            Column(modifier = Modifier.padding(if (compact) 12.dp else 16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = buildHighlightedSentence(maskedSentence, currentCard.word, p.accentSoft, p.accentStrong),
                                    fontSize = if (compact) 14.sp else 15.sp,
                                    lineHeight = if (compact) 20.sp else 23.sp,
                                    color = p.textPrimary
                                )
                                if (!enOnly && (effectiveReveal || (isNewCard && newStep == 0)) && currentCard.sentenceZh.isNotBlank()) {
                                    Text(currentCard.sentenceZh, fontSize = 12.sp, lineHeight = 17.sp, color = p.textSecondary)
                                }
                                TextButton(
                                    onClick = { triggerSpeak(currentCard.sentence) },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Icon(TideIcons.Play, null, modifier = Modifier.size(12.dp), tint = p.accentStrong)
                                    Spacer(Modifier.width(4.dp))
                                    Text("朗读原句", fontSize = 11.sp, color = p.accentStrong)
                                }
                            }
                        }
                    }

                    // Etymology & Collocations chips
                    if (effectiveReveal && (currentCard.etymology.isNotBlank() || currentCard.collocations.isNotEmpty())) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (currentCard.etymology.isNotBlank()) {
                                AccentBadge("词根：${currentCard.etymology}", tint = p.warnSoft, fg = p.textPrimary)
                            }
                            currentCard.collocations.take(3).forEach { col ->
                                AccentBadge(col, tint = p.accentSoft, fg = p.textPrimary)
                            }
                        }
                    }

                    // In-card Step-1 MCQ quiz (stays inside scroll card); desktop also renders primary CTA & rating dock inside card
                    if (studyMode == StudyModeItem.CARD && isNewCard && newStep == 1 && !revealed) {
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("速测：请选出「${currentCard.word}」最贴切的中文释义", fontSize = 12.sp, color = p.textSecondary, fontWeight = FontWeight.Medium)
                            mcqOptions.forEachIndexed { idx, (optText, isCorrect) ->
                                val chosen = mcqPicked == idx
                                val bg = when {
                                    mcqPicked == null -> p.bgWell
                                    chosen && isCorrect -> p.successSoft
                                    chosen && !isCorrect -> p.warnSoft
                                    else -> p.bgWell
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        mcqPicked = idx
                                        if (isCorrect) newStep = 2
                                    },
                                    color = bg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (chosen) (if (isCorrect) p.success else p.warn) else p.border)
                                ) {
                                    Text(optText, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp), fontSize = 13.sp, color = p.textPrimary)
                                }
                            }
                            TextButton(onClick = { newStep = 2 }, modifier = Modifier.align(Alignment.End)) {
                                Text("跳过速测，直接记忆评分 →", fontSize = 12.sp, color = p.textSecondary)
                            }
                        }
                    } else if (!compact) {
                        if (studyMode == StudyModeItem.CARD && isNewCard && newStep == 0 && !revealed) {
                            Button(
                                onClick = { newStep = 1 },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                            ) { Text("记住了语境，进入词义速测 (2/3)", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        } else if (effectiveReveal) {
                            Spacer(Modifier.height(2.dp))
                            val ratings = listOf(
                                Triple(1, "遗忘退潮", p.warn),
                                Triple(2, "印象吃力", if (p.isDark) Color(0xFF6E6256) else Color(0xFF8A7968)),
                                Triple(3, "稳固涨潮", p.accent),
                                Triple(4, "轻盈满潮", p.accentDeep)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ratings.forEach { (grade, label, color) ->
                                    val ivl = FsrsEngine.formatInterval(FsrsEngine.previewIntervalDays(currentCard, grade))
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .tideSpringClickable(pressScale = 0.92f) {
                                                val msg = repo.rateCard(
                                                    currentCard,
                                                    grade,
                                                    mode = studyMode.key,
                                                    elapsedMs = (System.currentTimeMillis() - cardOpenedAt).coerceAtLeast(100L)
                                                )
                                                onMutated(msg ?: "已完成「${currentCard.word}」FSRS-5 调度", true)
                                            }
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(color)
                                            .padding(vertical = 12.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("$grade · $label", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                                        Text(ivl, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        } else {
                            Button(
                                onClick = { revealed = true },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                            ) {
                                Text("显示释义与 FSRS-5 潮汐评分", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
        }
            }
        }

        // Sticky Mobile Action Dock (always visible on first screen above bottom navigation, zero scrolling needed!)
        if (compact && studyMode != StudyModeItem.STORY && currentCard != null) {
            val isNewCard = currentCard.reps == 0 || currentCard.fsrsState == "new"
            val effectiveReveal = revealed || (studyMode == StudyModeItem.CARD && isNewCard && newStep >= 2)
            val showMcqInCard = studyMode == StudyModeItem.CARD && isNewCard && newStep == 1 && !revealed
            if (!showMcqInCard) {
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    if (studyMode == StudyModeItem.CARD && isNewCard && newStep == 0 && !revealed) {
                        Button(
                            onClick = { newStep = 1 },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                        ) { Text("记住了语境，进入词义速测 (2/3)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1) }
                    } else if (effectiveReveal) {
                        val ratings = listOf(
                            Triple(1, "1 退潮", p.warn),
                            Triple(2, "2 吃力", if (p.isDark) Color(0xFF6E6256) else Color(0xFF8A7968)),
                            Triple(3, "3 涨潮", p.accent),
                            Triple(4, "4 满潮", p.accentDeep)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ratings.forEach { (grade, label, color) ->
                                val ivl = FsrsEngine.formatInterval(FsrsEngine.previewIntervalDays(currentCard, grade))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .tideSpringClickable(pressScale = 0.92f) {
                                            val msg = repo.rateCard(
                                                currentCard,
                                                grade,
                                                mode = studyMode.key,
                                                elapsedMs = (System.currentTimeMillis() - cardOpenedAt).coerceAtLeast(100L)
                                            )
                                            onMutated(msg ?: "已完成「${currentCard.word}」FSRS-5 调度", true)
                                        }
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(color)
                                        .padding(vertical = 10.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                                    Text(ivl, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { revealed = true },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                        ) {
                            Text("显示释义与 FSRS-5 潮汐评分", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun buildHighlightedSentence(
    sentence: String,
    word: String,
    bg: Color,
    fg: Color
) = buildAnnotatedString {
    val regex = Regex(Regex.escape(word) + "\\w*", RegexOption.IGNORE_CASE)
    var last = 0
    for (m in regex.findAll(sentence)) {
        append(sentence.substring(last, m.range.first))
        withStyle(SpanStyle(background = bg, color = fg, fontWeight = FontWeight.SemiBold)) {
            append(" ${m.value} ")
        }
        last = m.range.last + 1
    }
    if (last < sentence.length) append(sentence.substring(last))
}

private fun buildOfflineStory(words: List<String>): String {
    if (words.isEmpty()) return ""
    val w = { idx: Int -> "[${words.getOrElse(idx) { words.first() }}]" }
    return "Early each morning by the quiet limestone coast, ${w(0)} learners begin a calm ten-minute tide ritual. " +
        "Rather than fighting ${w(1)} distractions, they rely on deliberate spacing to ${w(2)} fragile insights before dusk. " +
        "Whenever a subtle ${w(3)} appears in reading, they capture it in context to ${w(4)} cognitive friction and build a truly ${w(5)} memory habit."
}
