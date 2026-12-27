package app.lexiflow.windows

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.lexiflow.core.*
import app.lexiflow.sync.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image as SkiaImage
import java.io.File
import javax.imageio.ImageIO

// Nordic Architectural Minimalist Palette (#10 Archway & Tide Steps)
private val WarmSandBg = Color(0xFFF4EFE8)
private val PlasterCard = Color(0xFFFAF7F2)
private val SandstoneSubtle = Color(0xFFE7D8C9)
private val TideMistBlue = Color(0xFF7C96A8)
private val DeepSlateText = Color(0xFF465B6B)
private val MutedSlateText = Color(0xFF6B7D8C)
private val AmberWarning = Color(0xFFC48A3A)
private val BorderSand = Color(0xFFDDD0C0)

private val TideLoopColors = lightColorScheme(
    primary = TideMistBlue,
    onPrimary = Color.White,
    primaryContainer = SandstoneSubtle,
    onPrimaryContainer = DeepSlateText,
    secondary = DeepSlateText,
    onSecondary = Color.White,
    background = WarmSandBg,
    onBackground = DeepSlateText,
    surface = PlasterCard,
    onSurface = DeepSlateText,
    surfaceVariant = SandstoneSubtle,
    onSurfaceVariant = MutedSlateText,
    outline = BorderSand,
    error = AmberWarning
)

private fun loadLogoBitmap(): ImageBitmap? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("tideloop_logo.png") ?: return null
    val bytes = stream.readBytes()
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

private fun loadLogoPainter() = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("tideloop_logo.png") ?: return null
    ImageIO.read(stream).toPainter()
}.getOrNull()

fun main() = application {
    val windowState = rememberWindowState(width = 1160.dp, height = 800.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "记汐 TideLoop — Windows 原生桌面端",
        icon = loadLogoPainter()
    ) {
        val scope = rememberCoroutineScope()
        val vaultFile = remember {
            File(System.getProperty("user.home"), ".tideloop/windows_vault.json")
        }
        val repo = remember { TideVaultRepository(vaultFile, "windows-desktop") }
        var uiTick by remember { mutableStateOf(0) }
        val snap = remember(uiTick) { repo.snapshot }
        val activeCards = remember(uiTick) { repo.activeCards() }
        val dueCards = remember(uiTick) { repo.dueCards() }

        var tab by remember { mutableStateOf(0) }
        var revealed by remember { mutableStateOf(false) }
        var clozeMode by remember { mutableStateOf(false) }
        var spellInput by remember { mutableStateOf("") }
        var statusMsg by remember { mutableStateOf("就绪 · 原生 Skia GPU 渲染 · 支持剪贴板/截屏 OCR 与增量云同步") }

        // Capture states
        var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var ocrImageDataUrl by remember { mutableStateOf("") }
        var ocrText by remember { mutableStateOf("") }
        var urlOrText by remember { mutableStateOf("") }
        var capturedCandidates by remember { mutableStateOf<List<CaptureCandidate>>(emptyList()) }
        var selectedWords by remember { mutableStateOf<Set<String>>(emptySet()) }
        var isBusy by remember { mutableStateOf(false) }

        // Sync & BYOK settings states
        var serverUrl by remember { mutableStateOf(snap.serverUrl) }
        var username by remember { mutableStateOf(snap.username) }
        var password by remember { mutableStateOf("") }
        var byokBaseUrl by remember { mutableStateOf(snap.byok.baseUrl) }
        var byokApiKey by remember { mutableStateOf(snap.byok.apiKey) }
        var byokModel by remember { mutableStateOf(snap.byok.model) }
        var searchQuery by remember { mutableStateOf("") }

        val logoBitmap = remember { loadLogoBitmap() }

        fun triggerAutoSync(prefix: String = "") {
            if (repo.snapshot.accessToken.isBlank()) return
            scope.launch {
                repo.syncIncremental()
                    .onSuccess { res ->
                        uiTick++
                        statusMsg = "${if (prefix.isNotBlank()) "$prefix · " else ""}已增量同步 (游标 #${res.serverCursor})"
                    }
                    .onFailure { err ->
                        statusMsg = "${if (prefix.isNotBlank()) "$prefix · " else ""}同步等待中：${err.message}"
                    }
            }
        }

        // Startup sync + 8s live delta polling while logged in
        LaunchedEffect(snap.accessToken) {
            if (snap.accessToken.isNotBlank()) {
                repo.syncIncremental().onSuccess { uiTick++ }
                while (true) {
                    delay(8000L)
                    repo.syncIncremental().onSuccess { uiTick++ }
                }
            }
        }

        MaterialTheme(colorScheme = TideLoopColors) {
            Surface(modifier = Modifier.fillMaxSize(), color = WarmSandBg) {
                Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Header with #10 Logo & 4-Step Tide Water Gauge
                    Surface(
                        color = PlasterCard,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, BorderSand)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                logoBitmap?.let {
                                    Image(it, contentDescription = "记汐 TideLoop", modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                                }
                                Column {
                                    Text("记汐 TideLoop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DeepSlateText)
                                    Text("Windows 原生客户端 (Skia GPU) · 待复习 ${dueCards.size} 词", style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                val tidePct = (snap.discipline.hp * 100) / snap.discipline.maxHp.coerceAtLeast(1)
                                val tideColor = if (tidePct < 35) AmberWarning else TideMistBlue
                                Surface(color = if (tidePct < 35) Color(0xFFF5E9D6) else SandstoneSubtle, shape = RoundedCornerShape(12.dp)) {
                                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                                            listOf(25, 50, 75, 95).forEachIndexed { idx, th ->
                                                Box(
                                                    modifier = Modifier
                                                        .width(4.dp)
                                                        .height((6 + idx * 3).dp)
                                                        .background(if (tidePct >= th) tideColor else BorderSand, RoundedCornerShape(2.dp))
                                                )
                                            }
                                        }
                                        Text("${DisciplineEngine.tideStatusLabel(snap.discipline)} $tidePct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = DeepSlateText)
                                    }
                                }
                                Text("连汐 ${snap.discipline.streak}天 · ${snap.discipline.coins} 贝币", style = MaterialTheme.typography.labelLarge, color = DeepSlateText)
                            }
                        }
                    }

                    // Overdue Ebb-Tide Banner
                    val overdueCount = activeCards.count { it.dueAtMs < System.currentTimeMillis() - 6 * 3600 * 1000L }
                    if (overdueCount > 0) {
                        Surface(
                            color = Color(0xFFF5E9D6),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberWarning)
                        ) {
                            Text(
                                "退潮预警：有 $overdueCount 个词条已逾期超过 6 小时，完成复习即可涨潮回稳。",
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                color = DeepSlateText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    TabRow(selectedTabIndex = tab, containerColor = PlasterCard, contentColor = DeepSlateText) {
                        listOf("潮汐学习", "截屏/剪贴板提词", "潮汐词库 (${activeCards.size})", "多端云同步").forEachIndexed { idx, label ->
                            Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, fontWeight = FontWeight.SemiBold) })
                        }
                    }

                    Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = MutedSlateText)

                    when (tab) {
                        0 -> {
                            val active = dueCards.firstOrNull()
                            if (active == null) {
                                Surface(color = PlasterCard, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, BorderSand)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("当前潮汐队列已全部巩固完成！", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("你可以切换到「截屏/剪贴板提词」截取屏幕或导入 YouTube 链接。", style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                        Button(onClick = { tab = 1 }) { Text("去采集新词") }
                                    }
                                }
                            } else {
                                Surface(color = PlasterCard, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, BorderSand)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Surface(color = SandstoneSubtle, shape = RoundedCornerShape(8.dp)) {
                                                Text("${active.cefrLevel} · ${active.sourceLabel.ifBlank { active.sourceType }}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(onClick = { clozeMode = !clozeMode; revealed = false; spellInput = "" }) {
                                                    Text(if (clozeMode) "切换为语境闪卡" else "切换为拼写填空")
                                                }
                                                Text("保持率 ${(FsrsEngine.retrievability(active, System.currentTimeMillis()) * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MutedSlateText)
                                            }
                                        }
                                        if (clozeMode && !revealed) {
                                            Text(active.meaning, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(
                                                value = spellInput,
                                                onValueChange = { spellInput = it },
                                                label = { Text("输入对应英文单词拼写") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            Text(active.word, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = DeepSlateText)
                                            if (active.phonetic.isNotBlank()) Text(active.phonetic, style = MaterialTheme.typography.bodyMedium, color = MutedSlateText)
                                        }
                                        if (active.sentence.isNotBlank()) {
                                            Text(active.sentence, style = MaterialTheme.typography.bodyLarge)
                                        }
                                        if (revealed) {
                                            HorizontalDivider(color = BorderSand)
                                            Text(active.meaning, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DeepSlateText)
                                            if (active.sentenceZh.isNotBlank()) Text(active.sentenceZh, style = MaterialTheme.typography.bodyMedium, color = MutedSlateText)
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                listOf(1 to "1 忘记", 2 to "2 困难", 3 to "3 良好", 4 to "4 轻松").forEach { (r, lbl) ->
                                                    val ivl = FsrsEngine.formatInterval(FsrsEngine.previewIntervalDays(active, r))
                                                    Button(
                                                        onClick = {
                                                            val msg = repo.rateCard(active, r)
                                                            uiTick++
                                                            revealed = false
                                                            spellInput = ""
                                                            triggerAutoSync(msg ?: "已完成「${active.word}」复习")
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(containerColor = if (r == 1) AmberWarning else TideMistBlue)
                                                    ) { Text("$lbl · $ivl") }
                                                }
                                            }
                                        } else {
                                            Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text("显示释义与 FSRS-5 记忆评分") }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                // Left: Native Capture Controls
                                Surface(modifier = Modifier.weight(1f).fillMaxHeight(), color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("原生 OCR 截屏 & 剪贴板 & 视频链接", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = {
                                                when (val p = WindowsClipboardCapture.readCurrent()) {
                                                    is ClipboardPayload.ImageBase64 -> {
                                                        ocrImageDataUrl = p.dataUrl
                                                        previewBitmap = SkiaImage.makeFromEncoded(p.pngBytes).toComposeImageBitmap()
                                                        statusMsg = "已从 Windows 剪贴板读取截图 (${p.width}x${p.height})，点击下方按钮执行 OCR"
                                                    }
                                                    is ClipboardPayload.Text -> {
                                                        urlOrText = p.text
                                                        statusMsg = "已从剪贴板读取文本/链接"
                                                    }
                                                    ClipboardPayload.Empty -> statusMsg = "剪贴板为空，请先 Win+Shift+S 截屏或复制链接"
                                                }
                                            }) { Text("读取剪贴板") }
                                            OutlinedButton(onClick = {
                                                val p = WindowsClipboardCapture.captureScreen() as? ClipboardPayload.ImageBase64
                                                if (p != null) {
                                                    ocrImageDataUrl = p.dataUrl
                                                    previewBitmap = SkiaImage.makeFromEncoded(p.pngBytes).toComposeImageBitmap()
                                                    statusMsg = "已截取当前屏幕 (${p.width}x${p.height})"
                                                }
                                            }) { Text("一键全屏截屏") }
                                            OutlinedButton(onClick = {
                                                val p = WindowsClipboardCapture.pickImageFile() as? ClipboardPayload.ImageBase64
                                                if (p != null) {
                                                    ocrImageDataUrl = p.dataUrl
                                                    previewBitmap = SkiaImage.makeFromEncoded(p.pngBytes).toComposeImageBitmap()
                                                    statusMsg = "已载入图片 (${p.width}x${p.height})"
                                                }
                                            }) { Text("选图") }
                                        }

                                        previewBitmap?.let { bmp ->
                                            Image(bmp, contentDescription = "OCR Preview", modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)))
                                            Button(
                                                enabled = !isBusy,
                                                onClick = {
                                                    isBusy = true
                                                    statusMsg = "正在调用 /v1/capture/ocr 识别图片文字..."
                                                    scope.launch {
                                                        runCatching {
                                                            val cli = KtorSyncClient(serverUrl)
                                                            val existing = repo.activeCards().map { it.word.lowercase() }
                                                            val res = cli.captureOcr(OcrCaptureReq(imageDataUrl = ocrImageDataUrl, sourceLabel = "Windows 截屏 OCR", existingWords = existing, byok = if (byokApiKey.isNotBlank()) ByokSettings(byokBaseUrl, byokApiKey, byokModel) else null))
                                                            ocrText = res.recognizedText
                                                            capturedCandidates = res.candidates
                                                            selectedWords = res.candidates.map { it.word }.toSet()
                                                            statusMsg = res.warning ?: "OCR (${res.engine}) 识别成功，筛选出 ${res.candidates.size} 个值得学习的词"
                                                        }.onFailure { statusMsg = "OCR 失败：${it.message}" }
                                                        isBusy = false
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text(if (isBusy) "识别中..." else "识别截图并筛选 i+1 生词") }
                                        }

                                        if (ocrText.isNotBlank()) {
                                            Text("识别原文：${ocrText.take(180)}", style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                        }

                                        HorizontalDivider(color = BorderSand)
                                        OutlinedTextField(
                                            value = urlOrText,
                                            onValueChange = { urlOrText = it },
                                            label = { Text("或输入 YouTube / 网页链接 / 英文段落") },
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 3
                                        )
                                        Button(
                                            enabled = !isBusy && urlOrText.isNotBlank(),
                                            onClick = {
                                                isBusy = true
                                                statusMsg = "正在提取视频字幕/网页正文..."
                                                scope.launch {
                                                    runCatching {
                                                        val cli = KtorSyncClient(serverUrl)
                                                        val isUrl = urlOrText.trim().startsWith("http")
                                                        val existing = repo.activeCards().map { it.word.lowercase() }
                                                        val res = cli.captureExtract(
                                                            TextCaptureReq(
                                                                url = if (isUrl) urlOrText.trim() else "",
                                                                rawText = if (isUrl) "" else urlOrText.trim(),
                                                                sourceType = if (urlOrText.contains("youtu")) SourceTypes.YOUTUBE else SourceTypes.WEB,
                                                                existingWords = existing
                                                            )
                                                        )
                                                        capturedCandidates = res.candidates
                                                        selectedWords = res.candidates.map { it.word }.toSet()
                                                        statusMsg = res.warning ?: "已提取 ${res.candidates.size} 个值得学习的词"
                                                    }.onFailure { statusMsg = "提取失败：${it.message}" }
                                                    isBusy = false
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("解析文本 / 视频字幕并提词") }
                                    }
                                }

                                // Right: Candidate List & Import
                                Surface(modifier = Modifier.weight(1f).fillMaxHeight(), color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("智能筛选候选词 (${capturedCandidates.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(capturedCandidates) { c ->
                                                val checked = selectedWords.contains(c.word)
                                                Surface(color = SandstoneSubtle, shape = RoundedCornerShape(10.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Checkbox(checked = checked, onCheckedChange = { on ->
                                                            selectedWords = if (on) selectedWords + c.word else selectedWords - c.word
                                                        })
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text("${c.word} ${c.phonetic} · ${c.cefrLevel} (推荐度 ${c.worthinessScore})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                            Text(c.meaning, style = MaterialTheme.typography.bodySmall)
                                                            if (c.sentence.isNotBlank()) Text(c.sentence, style = MaterialTheme.typography.labelSmall, color = MutedSlateText, maxLines = 2)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (capturedCandidates.isNotEmpty()) {
                                            Button(
                                                onClick = {
                                                    val toImport = capturedCandidates.filter { selectedWords.contains(it.word) }
                                                    val added = repo.importCandidates(toImport)
                                                    uiTick++
                                                    triggerAutoSync("已导入 $added 个词条")
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("导入已选 ${selectedWords.size} 词并自动同步云端") }
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("搜索单词或释义...") }, modifier = Modifier.fillMaxWidth())
                                val filtered = activeCards.filter {
                                    val q = searchQuery.trim().lowercase()
                                    q.isEmpty() || it.word.lowercase().contains(q) || it.meaning.lowercase().contains(q)
                                }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(filtered, key = { it.id }) { c ->
                                        Surface(color = PlasterCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderSand)) {
                                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${c.word} ${c.phonetic} · ${c.cefrLevel}", fontWeight = FontWeight.Bold)
                                                    Text("${c.meaning} · 来源：${c.sourceLabel.ifBlank { c.sourceType }}", style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text("稳定度 ${"%.1f".format(c.stability)}d", style = MaterialTheme.typography.labelMedium)
                                                    TextButton(onClick = {
                                                        repo.deleteCard(c.id)
                                                        uiTick++
                                                        triggerAutoSync("已删除「${c.word}」")
                                                    }) { Text("删除", color = AmberWarning) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            Surface(color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("FastAPI 多端增量同步 & BYOK 视觉模型配置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("当前账号：${snap.username.ifBlank { "未登录" }} · 服务器游标 #${snap.cursor} · 待同步变更 ${snap.dirtyCardIds.size} 条", style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                    OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("同步服务器地址 (如 http://127.0.0.1:8787)") }, modifier = Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, modifier = Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                runCatching {
                                                    repo.authenticate(true, serverUrl, username, password)
                                                    uiTick++
                                                    triggerAutoSync("注册成功")
                                                }.onFailure { statusMsg = "注册失败：${it.message}" }
                                            }
                                        }) { Text("注册并登录") }
                                        Button(onClick = {
                                            scope.launch {
                                                runCatching {
                                                    repo.authenticate(false, serverUrl, username, password)
                                                    uiTick++
                                                    triggerAutoSync("登录成功")
                                                }.onFailure { statusMsg = "登录失败：${it.message}" }
                                            }
                                        }) { Text("登录并开启自动同步") }
                                        Button(onClick = { triggerAutoSync("手动同步") }) { Text("立即增量同步") }
                                    }

                                    HorizontalDivider(color = BorderSand)
                                    Text("BYOK 视觉大模型配置（可选：本地 RapidOCR 默认已启用，配置后可直连多模态视觉识别）", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(value = byokBaseUrl, onValueChange = { byokBaseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = byokApiKey, onValueChange = { byokApiKey = it }, label = { Text("API Key") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = byokModel, onValueChange = { byokModel = it }, label = { Text("Model") }, modifier = Modifier.weight(0.7f))
                                    }
                                    OutlinedButton(onClick = {
                                        repo.updateSettings(serverUrl, ByokSettings(byokBaseUrl, byokApiKey, byokModel))
                                        uiTick++
                                        statusMsg = "服务器与 BYOK 配置已保存"
                                    }) { Text("保存本地配置") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
