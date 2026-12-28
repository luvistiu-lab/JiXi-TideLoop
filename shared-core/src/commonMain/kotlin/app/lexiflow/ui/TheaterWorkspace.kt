package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TheaterWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    activeMediaId: String?,
    onSelectMedia: (String) -> Unit,
    onMutated: (String?, Boolean) -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val scope = rememberCoroutineScope()
    val snap = remember(uiTick) { repo.snapshot }

    var remoteBuiltin by remember { mutableStateOf<List<MediaSource>>(emptyList()) }
    LaunchedEffect(snap.serverUrl) {
        runCatching { remoteBuiltin = KtorSyncClient(snap.serverUrl).fetchBuiltinMedia() }
    }

    val allMedia = remember(snap.mediaSources, remoteBuiltin) {
        val map = linkedMapOf<String, MediaSource>()
        snap.mediaSources.filter { it.deletedAtMs == null }.forEach { map[it.id] = it }
        remoteBuiltin.forEach { if (it.id !in map) map[it.id] = it }
        BuiltinCatalog.offlineMediaSources.forEach { if (it.id !in map) map[it.id] = it }
        map.values.toList()
    }

    val current = allMedia.firstOrNull { it.id == activeMediaId } ?: allMedia.firstOrNull()
    var displayMode by remember { mutableStateOf("bilingual") } // en | bilingual | mask
    var revealedSegs by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lookupWord by remember { mutableStateOf<String?>(null) }
    var lookupSentence by remember { mutableStateOf("") }
    var lookupInfo by remember { mutableStateOf<DictEntryDto?>(null) }
    var lookupBusy by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }
    var extracted by remember { mutableStateOf<List<CaptureCandidate>>(emptyList()) }

    val vaultWords = remember(uiTick) { repo.activeCards().map { it.word.lowercase() }.toSet() }

    LaunchedEffect(current?.id) {
        revealedSegs = emptySet()
        lookupWord = null
        lookupInfo = null
        extracted = current?.worthyWords.orEmpty()
    }

    fun inspectWord(raw: String, sentence: String) {
        val clean = raw.trim { !it.isLetter() && it != '\'' && it != '-' }.lowercase()
        if (clean.length < 2) return
        bridge.speakText(clean, "en-US", 1f, snap.serverUrl)
        lookupWord = clean
        lookupSentence = sentence
        lookupBusy = true
        scope.launch {
            lookupInfo = runCatching { KtorSyncClient(snap.serverUrl).lookupWord(clean) }
                .getOrElse {
                    DictEntryDto(word = clean, meaning = "离线点词，可直接带原句收录", sentence = sentence, cefrLevel = "B2")
                }
            lookupBusy = false
        }
    }

    val libraryPane: @Composable () -> Unit = {
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allMedia.forEach { m ->
                    SectionPillChip(m.title, selected = m.id == current?.id, onClick = { onSelectMedia(m.id) }, modifier = Modifier.widthIn(max = 220.dp))
                }
            }
        } else {
            TravertineCard(modifier = Modifier.width(248.dp).fillMaxHeight(), radius = 20.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("视听精读素材库 (${allMedia.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    HorizontalDivider(color = p.border.copy(alpha = 0.7f))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(allMedia) { _, m ->
                            val selected = m.id == current?.id
                            Surface(
                                color = if (selected) p.accentSoft else p.bgWell,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) p.accent else p.border.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth().clickable { onSelectMedia(m.id) }
                            ) {
                                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        AccentBadge(m.sourceType.uppercase(), tint = p.bgCard, fg = p.accentStrong)
                                        Text(m.cefrAvg, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = p.textSecondary)
                                    }
                                    Text(m.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val mainStage: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (current != null) {
                TravertineCard(radius = 20.dp) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(current.title, fontSize = if (compact) 16.sp else 19.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                Text("点击任意英文单词即刻查词发音，并携带原句加入 FSRS-5 记忆队列", fontSize = 11.sp, color = p.textSecondary)
                            }
                            if (!current.sourceUrl.isBlank() && !compact) {
                                OutlinedButton(onClick = { bridge.openExternalUrl(current.sourceUrl) }, shape = RoundedCornerShape(10.dp)) {
                                    Icon(TideIcons.Link, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("打开原视频", fontSize = 11.sp)
                                }
                            }
                        }
                        val triggerExtract = {
                            extracting = true
                            scope.launch {
                                runCatching {
                                    val res = KtorSyncClient(snap.serverUrl).captureExtract(
                                        TextCaptureReq(
                                            title = current.title,
                                            rawText = current.segments.joinToString(" ") { it.en },
                                            sourceType = current.sourceType,
                                            userCefr = snap.profile.cefrLevel,
                                            targetExam = snap.profile.targetExam,
                                            knownWords = snap.profile.knownWords,
                                            existingWords = vaultWords.toList(),
                                            filterMode = "i1"
                                        )
                                    )
                                    extracted = res.candidates
                                    onMutated("已筛选出 ${res.candidates.size} 个适合 ${snap.profile.cefrLevel} 的重点词", false)
                                }.onFailure { onMutated("提词失败：${it.message}", false) }
                                extracting = false
                            }
                        }
                        if (compact) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("en" to "纯英沉浸", "bilingual" to "双语对照", "mask" to "译文遮罩").forEach { (k, lbl) ->
                                        val sel = displayMode == k
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .tideSpringClickable(pressScale = 0.94f) { displayMode = k }
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (sel) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f))
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(lbl, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, color = if (sel) Color.White else p.textPrimary, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(
                                        onClick = {
                                            bridge.speakText(current.segments.joinToString(" ") { it.en }.take(400), "en-US", 1f, snap.serverUrl)
                                        },
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(TideIcons.Play, null, tint = p.accentStrong, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("全文朗读", fontSize = 12.sp, color = p.textPrimary, maxLines = 1)
                                    }
                                    Button(
                                        enabled = !extracting,
                                        onClick = { triggerExtract() },
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(TideIcons.Sparkles, null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (extracting) "分析中..." else "智能提词", fontSize = 12.sp, maxLines = 1)
                                    }
                                    if (!current.sourceUrl.isBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .tideSpringClickable(pressScale = 0.90f) { bridge.openExternalUrl(current.sourceUrl) }
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(p.bgWell),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(TideIcons.Link, "打开原视频", tint = p.accentStrong, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("en" to "纯英沉浸", "bilingual" to "双语对照", "mask" to "译文遮罩").forEach { (k, lbl) ->
                                    SectionPillChip(lbl, selected = displayMode == k, onClick = { displayMode = k })
                                }
                                SectionPillChip(
                                    label = "全文朗读",
                                    selected = false,
                                    onClick = {
                                        bridge.speakText(current.segments.joinToString(" ") { it.en }.take(400), "en-US", 1f, snap.serverUrl)
                                    }
                                )
                                Button(
                                    enabled = !extracting,
                                    onClick = { triggerExtract() },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(TideIcons.Sparkles, null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (extracting) "分析中..." else "智能提词", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                // Interactive Dictionary Lookup Popover with smooth expand animation
                AnimatedVisibility(
                    visible = lookupWord != null,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    val w = lookupWord.orEmpty()
                    Surface(
                        color = p.bgCard,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, p.accent)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(w, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                    lookupInfo?.phonetic?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = p.textSecondary)
                                    }
                                    lookupInfo?.cefrLevel?.let { AccentBadge(it) }
                                }
                                Text(
                                    if (lookupBusy) "正在查询词典..." else lookupInfo?.meaning.orEmpty(),
                                    fontSize = 13.sp,
                                    color = p.textPrimary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        val info = lookupInfo
                                        repo.importCandidates(
                                            listOf(
                                                CaptureCandidate(
                                                    word = w,
                                                    phonetic = info?.phonetic.orEmpty(),
                                                    meaning = info?.meaning.orEmpty().ifBlank { "剧场精读生词" },
                                                    sentence = lookupSentence,
                                                    cefrLevel = info?.cefrLevel ?: "B2",
                                                    sourceType = current.sourceType,
                                                    sourceLabel = current.title
                                                )
                                            )
                                        )
                                        onMutated("已将「$w」及原句收录进词库", true)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                ) { Text("+ 加入词库", fontSize = 11.sp) }
                                TextButton(onClick = { lookupWord = null }) { Text("收起", fontSize = 11.sp) }
                            }
                        }
                    }
                }

                // Extracted worthy words strip
                if (extracted.isNotEmpty()) {
                    TravertineCard(radius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                extracted.take(8).forEach { c ->
                                    AccentBadge("${c.word} · ${c.cefrLevel}", tint = p.warnSoft, fg = p.textPrimary)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                val added = repo.importCandidates(extracted)
                                onMutated("已导入 $added 个剧场重点词汇", added > 0)
                            }) { Text("全部导入 (${extracted.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.accentDeep) }
                        }
                    }
                }

                // Bilingual Clickable Transcript
                TravertineCard(modifier = Modifier.weight(1f).fillMaxWidth(), radius = 20.dp) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(current.segments) { idx, seg ->
                            val isMaskRevealed = idx in revealedSegs
                            Surface(
                                color = p.bgWell,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, p.border.copy(alpha = 0.65f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                        FlowRow(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            seg.en.split(Regex("\\s+")).forEach { token ->
                                                val clean = token.trim { !it.isLetter() && it != '\'' && it != '-' }.lowercase()
                                                val inVault = clean in vaultWords
                                                Text(
                                                    text = token,
                                                    fontSize = 15.sp,
                                                    lineHeight = 22.sp,
                                                    color = if (inVault) p.accentDeep else p.textPrimary,
                                                    fontWeight = if (inVault) FontWeight.SemiBold else FontWeight.Normal,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (inVault) p.accentSoft else Color.Transparent)
                                                        .clickable { inspectWord(token, seg.en) }
                                                        .padding(horizontal = if (inVault) 3.dp else 1.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { bridge.speakText(seg.en, "en-US", 1f, snap.serverUrl) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(TideIcons.Volume, null, tint = p.accent, modifier = Modifier.size(15.dp))
                                        }
                                    }

                                    if (seg.zh.isNotBlank() && displayMode != "en") {
                                        if (displayMode == "mask" && !isMaskRevealed) {
                                            Text(
                                                "点击显示中文译文",
                                                fontSize = 11.sp,
                                                color = p.accentDeep,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(p.accentSoft.copy(alpha = 0.6f))
                                                    .clickable { revealedSegs = revealedSegs + idx }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        } else {
                                            Text(seg.zh, fontSize = 12.sp, color = p.textSecondary)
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

    if (compact) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            libraryPane()
            Box(modifier = Modifier.weight(1f)) { mainStage() }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            libraryPane()
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { mainStage() }
        }
    }
}
