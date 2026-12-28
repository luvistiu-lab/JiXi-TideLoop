package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private enum class CapSubTab(val label: String) { OCR("截图框选 OCR"), MEDIA("视频 / 网页 / 字幕"), DICT("词典查询与批导") }

@Composable
fun CaptureWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    decodeBitmap: (ByteArray) -> ImageBitmap?,
    onMutated: (String?, Boolean) -> Unit,
    onOpenInTheater: (MediaSource) -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val scope = rememberCoroutineScope()
    val snap = remember(uiTick) { repo.snapshot }

    var capTab by remember { mutableStateOf(CapSubTab.OCR) }
    var filterMode by remember { mutableStateOf("i1") }
    var isBusy by remember { mutableStateOf(false) }

    // OCR state + interactive crop rect (normalized 0..1)
    var currentImage by remember { mutableStateOf<CapturedInputPayload.ImageData?>(null) }
    var previewBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    var cropStart by remember { mutableStateOf<Offset?>(null) }
    var cropEnd by remember { mutableStateOf<Offset?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var ocrText by remember { mutableStateOf("") }
    var ocrEngine by remember { mutableStateOf("") }

    // Media / URL / SRT state
    var mediaUrl by remember { mutableStateOf("") }
    var mediaTitle by remember { mutableStateOf("") }
    var mediaRaw by remember { mutableStateOf("") }
    var lastMediaSource by remember { mutableStateOf<MediaSource?>(null) }

    // Dict & batch state
    var dictQuery by remember { mutableStateOf("") }
    var dictResults by remember { mutableStateOf<List<DictEntryDto>>(emptyList()) }
    var batchText by remember { mutableStateOf("") }

    var candidates by remember { mutableStateOf<List<CaptureCandidate>>(emptyList()) }
    var selectedWords by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun loadImagePayload(img: CapturedInputPayload.ImageData) {
        currentImage = img
        previewBmp = decodeBitmap(img.bytes)
        cropStart = null
        cropEnd = null
        capTab = CapSubTab.OCR
    }

    fun runOcr() {
        val img = currentImage ?: return
        isBusy = true
        val cs = cropStart
        val ce = cropEnd
        val targetDataUrl = if (cs != null && ce != null && canvasSize.width > 10 && canvasSize.height > 10) {
            val l = (min(cs.x, ce.x) / canvasSize.width).coerceIn(0f, 1f)
            val t = (min(cs.y, ce.y) / canvasSize.height).coerceIn(0f, 1f)
            val r = (max(cs.x, ce.x) / canvasSize.width).coerceIn(0f, 1f)
            val b = (max(cs.y, ce.y) / canvasSize.height).coerceIn(0f, 1f)
            if (r - l > 0.05f && b - t > 0.05f) {
                bridge.cropImageDataUrl(img.bytes, l, t, r, b) ?: img.dataUrl
            } else img.dataUrl
        } else img.dataUrl

        scope.launch {
            runCatching {
                val res = KtorSyncClient(snap.serverUrl).captureOcr(
                    OcrCaptureReq(
                        imageDataUrl = targetDataUrl,
                        sourceLabel = img.label,
                        userCefr = snap.profile.cefrLevel,
                        targetExam = snap.profile.targetExam,
                        knownWords = snap.profile.knownWords,
                        existingWords = repo.activeCards().map { it.word.lowercase() },
                        filterMode = filterMode,
                        byok = if (snap.byok.apiKey.isNotBlank()) snap.byok else null
                    )
                )
                ocrText = res.recognizedText
                ocrEngine = res.engine
                candidates = res.candidates
                selectedWords = res.candidates.filterNot { it.inVault }.map { it.word }.toSet()
                onMutated(res.warning ?: "OCR (${res.engine}) 识别成功，筛选出 ${res.candidates.size} 个值得学习的词", false)
            }.onFailure { onMutated("OCR 识别失败：${it.message}", false) }
            isBusy = false
        }
    }

    fun runExtract(overrideUrl: String? = null, overrideRaw: String? = null) {
        val u = (overrideUrl ?: mediaUrl).trim()
        val raw = (overrideRaw ?: mediaRaw).trim()
        if (u.isBlank() && raw.isBlank()) {
            onMutated("请输入 YouTube/网页链接，或粘贴英文段落/SRT 字幕", false)
            return
        }
        isBusy = true
        scope.launch {
            runCatching {
                val res = KtorSyncClient(snap.serverUrl).captureExtract(
                    TextCaptureReq(
                        url = u,
                        title = mediaTitle.trim(),
                        rawText = raw,
                        sourceType = if (u.contains("youtu", true)) SourceTypes.YOUTUBE else SourceTypes.WEB,
                        userCefr = snap.profile.cefrLevel,
                        targetExam = snap.profile.targetExam,
                        knownWords = snap.profile.knownWords,
                        existingWords = repo.activeCards().map { it.word.lowercase() },
                        filterMode = filterMode,
                        byok = if (snap.byok.apiKey.isNotBlank()) snap.byok else null
                    )
                )
                candidates = res.candidates
                selectedWords = res.candidates.filterNot { it.inVault }.map { it.word }.toSet()
                val titleOut = res.title.ifBlank { mediaTitle.ifBlank { "智能采集文稿" } }
                if (res.segments.isNotEmpty()) {
                    lastMediaSource = MediaSource(
                        id = "cap_${System.currentTimeMillis()}",
                        title = titleOut,
                        sourceType = res.sourceType,
                        sourceUrl = res.sourceUrl.ifBlank { u },
                        thumbnailUrl = res.thumbnailUrl,
                        fullText = res.fullText.ifBlank { raw },
                        segments = res.segments,
                        worthyWords = res.candidates,
                        cefrAvg = snap.profile.cefrLevel,
                        createdAtMs = System.currentTimeMillis(),
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
                onMutated(res.warning ?: "智能提取完成，发现 ${res.candidates.size} 个推荐生词", false)
            }.onFailure { onMutated("提取失败：${it.message}", false) }
            isBusy = false
        }
    }

    // Consume OS Share Sheet payloads (Android) automatically
    LaunchedEffect(bridge.incomingShareImage, bridge.incomingShareText) {
        bridge.incomingShareImage?.let { sharedImg ->
            loadImagePayload(sharedImg)
            bridge.consumeIncomingShare()
            runOcr()
        }
        bridge.incomingShareText?.let { sharedTxt ->
            capTab = CapSubTab.MEDIA
            val urlMatch = Regex("https?://\\S+").find(sharedTxt)?.value
            if (urlMatch != null) mediaUrl = urlMatch else mediaRaw = sharedTxt
            bridge.consumeIncomingShare()
            runExtract(urlMatch ?: "", if (urlMatch == null) sharedTxt else "")
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sub-tab switcher & i+1 Filter
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (compact) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CapSubTab.OCR to "截图 OCR",
                        CapSubTab.MEDIA to "视频/字幕",
                        CapSubTab.DICT to "词典/批导"
                    ).forEach { (t, shortLabel) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (capTab == t) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f))
                                .clickable { capTab = t }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                shortLabel,
                                color = if (capTab == t) Color.White else p.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (capTab == t) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("i1" to "i+1 黄金区", "exam" to "考纲核心", "all" to "全部生词").forEach { (k, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (filterMode == k) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f))
                                .clickable { filterMode = k }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                lbl,
                                color = if (filterMode == k) Color.White else p.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (filterMode == k) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CapSubTab.entries.forEach { t ->
                            SectionPillChip(t.label, selected = capTab == t, onClick = { capTab = t })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("i1" to "i+1 黄金区", "exam" to "考纲核心", "all" to "全部生词").forEach { (k, lbl) ->
                            SectionPillChip(lbl, selected = filterMode == k, onClick = { filterMode = k })
                        }
                    }
                }
            }
        }

        val leftContent: @Composable () -> Unit = {
            TravertineCard(modifier = Modifier.fillMaxWidth().animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)), radius = 20.dp) {
                AnimatedContent(
                    targetState = capTab,
                    transitionSpec = {
                        (fadeIn(tween(210)) + slideInVertically(tween(220)) { it / 24 }) togetherWith fadeOut(tween(130))
                    }
                ) { activeCapTab ->
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (activeCapTab) {
                        CapSubTab.OCR -> {
                            val triggerClipboardRead = {
                                scope.launch {
                                    when (val res = bridge.readClipboard()) {
                                        is CapturedInputPayload.ImageData -> {
                                            loadImagePayload(res)
                                            onMutated("已读取剪贴板截图 (${res.width}x${res.height})", false)
                                        }
                                        is CapturedInputPayload.Text -> {
                                            capTab = CapSubTab.MEDIA
                                            if (res.text.startsWith("http")) mediaUrl = res.text else mediaRaw = res.text
                                            onMutated("已从剪贴板读取文本/链接", false)
                                        }
                                        CapturedInputPayload.Empty -> onMutated("剪贴板为空，可先截图或复制链接/文本", false)
                                    }
                                }
                            }
                            if (compact) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (bridge.canTakeCameraPhoto) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .tideSpringClickable(pressScale = 0.93f) { bridge.takeCameraPhoto() }
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(p.accentDeep),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(TideIcons.Camera, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("拍照", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    if (bridge.supportsClipboardImage) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .tideSpringClickable(pressScale = 0.93f) { triggerClipboardRead() }
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(p.accent),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(TideIcons.Capture, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("剪贴板", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .tideSpringClickable(pressScale = 0.93f) { bridge.pickImage() }
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(p.bgWell),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(TideIcons.Eye, null, tint = p.textPrimary, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("相册", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = p.textPrimary, maxLines = 1, softWrap = false)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .tideSpringClickable(pressScale = 0.93f) {
                                                bridge.generateSampleOcrImage()?.let {
                                                    loadImagePayload(it)
                                                    onMutated("已载入演讲字幕样本图，点击识别体验真实 OCR", false)
                                                }
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(p.warnSoft),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(TideIcons.Sparkles, null, tint = p.warn, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("样本图", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = p.textPrimary, maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (bridge.canTakeCameraPhoto) {
                                        Button(
                                            onClick = { bridge.takeCameraPhoto() },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                        ) { Text("相机拍词", fontSize = 12.sp, maxLines = 1) }
                                    }
                                    if (bridge.supportsClipboardImage) {
                                        Button(
                                            onClick = { triggerClipboardRead() },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (bridge.canTakeCameraPhoto) p.accent else p.accentDeep,
                                                contentColor = Color.White
                                            )
                                        ) { Text("剪贴板读取", fontSize = 12.sp, maxLines = 1) }
                                    }
                                    if (bridge.canCaptureScreen) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val shot = bridge.captureScreen() as? CapturedInputPayload.ImageData
                                                    if (shot != null) {
                                                        loadImagePayload(shot)
                                                        onMutated("已截取当前屏幕，可拖拽框选文字区域提高精度", false)
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) { Text("全屏截屏", fontSize = 12.sp, maxLines = 1) }
                                    }
                                    OutlinedButton(onClick = { bridge.pickImage() }, shape = RoundedCornerShape(10.dp)) {
                                        Text(if (bridge.canCaptureScreen) "选择图片" else "相册选图", fontSize = 12.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            bridge.generateSampleOcrImage()?.let {
                                                loadImagePayload(it)
                                                onMutated("已载入演讲字幕样本图，点击识别体验真实 OCR", false)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("样本图", fontSize = 12.sp, maxLines = 1) }
                                }
                            }

                            if (previewBmp != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("可在图片上拖拽框选文字区域（不框选则识别整图）", fontSize = 11.sp, color = p.textSecondary)
                                        if (cropStart != null) {
                                            Text("清除选区", fontSize = 11.sp, color = p.accentStrong, modifier = Modifier.clickable { cropStart = null; cropEnd = null })
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(210.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(p.bgWell)
                                            .onSizeChanged { canvasSize = it }
                                            .pointerInput(currentImage?.bytes) {
                                                detectDragGestures(
                                                    onDragStart = { start -> cropStart = start; cropEnd = start },
                                                    onDrag = { change, _ -> change.consume(); cropEnd = change.position }
                                                )
                                            }
                                    ) {
                                        Image(previewBmp!!, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                                        val s = cropStart
                                        val e = cropEnd
                                        if (s != null && e != null) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val l = min(s.x, e.x); val t = min(s.y, e.y)
                                                val w = max(1f, max(s.x, e.x) - l); val h = max(1f, max(s.y, e.y) - t)
                                                drawRect(Color(0x337C96A8), Offset(l, t), Size(w, h))
                                                drawRect(Color(0xFFFAF7F2), Offset(l, t), Size(w, h), style = Stroke(2.2f))
                                            }
                                        }
                                    }
                                }
                                Button(
                                    enabled = !isBusy,
                                    onClick = { runOcr() },
                                    modifier = Modifier.fillMaxWidth().height(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                ) {
                                    Text(if (isBusy) "正在识别图片文字..." else if (cropStart != null) "识别框选区域并筛选生词" else "识别全图并筛选 i+1 生词", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            } else {
                                // Architectural Dashed Viewfinder Dropzone (expands cleanly with font_scale)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 168.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(p.bgWell, p.bgWell.copy(alpha = 0.65f))
                                            )
                                        )
                                        .tideSpringClickable(pressScale = 0.98f) {
                                            if (bridge.canTakeCameraPhoto) bridge.takeCameraPhoto() else bridge.pickImage()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.matchParentSize().padding(4.dp)) {
                                        drawRoundRect(
                                            color = p.accent.copy(alpha = 0.45f),
                                            style = Stroke(
                                                width = 1.6f,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                            ),
                                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                        )
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(p.accentSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(TideIcons.Camera, null, tint = p.accentStrong, modifier = Modifier.size(22.dp))
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text("轻点拍照，或从剪贴板 / 相册导入英文图", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary, textAlign = TextAlign.Center)
                                        Spacer(Modifier.height(4.dp))
                                        Text("支持本地 RapidOCR 与 BYOK 视觉模型双引擎 · 可拖拽框选裁切", fontSize = 11.sp, lineHeight = 16.sp, color = p.textSecondary, textAlign = TextAlign.Center)
                                    }
                                }
                            }

                            if (ocrText.isNotBlank()) {
                                Surface(color = p.bgWell, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, p.border)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("识别原文 ($ocrEngine)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.accentStrong)
                                        Text(ocrText.take(360), fontSize = 12.sp, lineHeight = 18.sp, color = p.textPrimary)
                                    }
                                }
                            }
                        }

                        CapSubTab.MEDIA -> {
                            TideOutlinedField(mediaUrl, { mediaUrl = it }, "YouTube / B站 / 外刊网页链接", Modifier.fillMaxWidth(), placeholder = "https://www.youtube.com/watch?v=...")
                            TideOutlinedField(mediaTitle, { mediaTitle = it }, "素材标题（可选）", Modifier.fillMaxWidth())
                            TideOutlinedField(
                                mediaRaw, { mediaRaw = it },
                                "或直接粘贴英文文章 / .SRT / .VTT 字幕",
                                Modifier.fillMaxWidth().height(130.dp),
                                singleLine = false, maxLines = 8
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !isBusy,
                                    onClick = { runExtract() },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                ) { Text(if (isBusy) "提取分析中..." else "解析字幕 / 正文并提词", fontSize = 13.sp) }
                                lastMediaSource?.let { src ->
                                    OutlinedButton(
                                        onClick = {
                                            repo.upsertMediaSource(src)
                                            onOpenInTheater(src)
                                        },
                                        modifier = Modifier.height(44.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("送入视听剧场", fontSize = 12.sp) }
                                }
                            }
                        }

                        CapSubTab.DICT -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TideOutlinedField(dictQuery, { dictQuery = it }, "输入英文或中文查词", Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        if (dictQuery.isBlank()) return@Button
                                        scope.launch {
                                            runCatching {
                                                dictResults = KtorSyncClient(snap.serverUrl).searchDictionary(dictQuery.trim())
                                            }.onFailure { onMutated("词典查询失败：${it.message}", false) }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White),
                                    modifier = Modifier.height(52.dp)
                                ) { Text("查询") }
                            }
                            dictResults.take(4).forEach { entry ->
                                Surface(color = p.bgWell, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, p.border)) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${entry.word} ${entry.phonetic}", fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                            Text(entry.meaning, fontSize = 12.sp, color = p.textSecondary)
                                        }
                                        TextButton(onClick = {
                                            repo.importCandidates(listOf(CaptureCandidate(entry.word, entry.lemma, entry.phonetic, entry.phoneticUk, entry.pos, entry.meaning, entry.meaningEn, entry.sentence, entry.sentenceZh, entry.etymology, entry.collocations, entry.synonyms, entry.examTags, entry.cefrLevel, sourceType = SourceTypes.MANUAL, sourceLabel = "词典速查")))
                                            onMutated("已将「${entry.word}」收录并同步云端", true)
                                        }) { Text("+ 收录", fontSize = 12.sp, color = p.accentStrong) }
                                    }
                                }
                            }
                            HorizontalDivider(color = p.border)
                            TideOutlinedField(
                                batchText, { batchText = it },
                                "批量导入（每行一个单词，或 Word[Tab]释义）",
                                Modifier.fillMaxWidth().height(100.dp),
                                singleLine = false, maxLines = 6
                            )
                            OutlinedButton(
                                onClick = {
                                    val items = batchText.lines().mapNotNull { line ->
                                        val parts = line.trim().split('\t', ',').map { it.trim() }
                                        val w = parts.firstOrNull().orEmpty()
                                        if (w.isBlank()) null
                                        else CaptureCandidate(word = w, meaning = parts.getOrElse(1) { "批量导入词条" }, sentence = parts.getOrElse(2) { "" }, sourceType = SourceTypes.MANUAL, sourceLabel = "批量导入")
                                    }
                                    val added = repo.importCandidates(items)
                                    batchText = ""
                                    onMutated("已批量导入 $added 个词条", added > 0)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("批量加入生词本") }
                        }
                    }
                }
                }
            }
        }

        val rightContent: @Composable () -> Unit = {
            val fillHeight = !compact || candidates.isNotEmpty()
            TravertineCard(
                modifier = if (fillHeight) Modifier.fillMaxWidth().fillMaxHeight() else Modifier.fillMaxWidth(),
                radius = 20.dp
            ) {
                Column(
                    modifier = if (fillHeight) Modifier.padding(18.dp).fillMaxSize() else Modifier.padding(18.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("智能筛选候选词 (${candidates.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        if (candidates.isNotEmpty()) {
                            Text(
                                if (selectedWords.size == candidates.size) "取消全选" else "全选",
                                fontSize = 12.sp,
                                color = p.accentStrong,
                                modifier = Modifier.clickable {
                                    selectedWords = if (selectedWords.size == candidates.size) emptySet() else candidates.map { it.word }.toSet()
                                }
                            )
                        }
                    }
                    if (candidates.isEmpty()) {
                        // Refined Quick-Try & Cross-App Share Guide Card (natural height so nothing clips on mobile)
                        Column(
                            modifier = if (fillHeight) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("快捷体验与跨应用收词", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
                            Surface(
                                color = p.bgWell,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, p.border),
                                modifier = Modifier.fillMaxWidth().tideSpringClickable(pressScale = 0.97f) {
                                    bridge.generateSampleOcrImage()?.let {
                                        loadImagePayload(it)
                                        onMutated("已载入字幕样本图，点击「识别全图」即可体验 OCR", false)
                                    }
                                }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.warnSoft), contentAlignment = Alignment.Center) {
                                        Icon(TideIcons.Sparkles, null, tint = p.warn, modifier = Modifier.size(17.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("载入高清字幕样本图体验 OCR", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                                        Text("模拟视频截屏自动识别并按 i+1 推荐生词", fontSize = 10.sp, color = p.textSecondary)
                                    }
                                }
                            }
                            Surface(
                                color = p.bgWell,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, p.border),
                                modifier = Modifier.fillMaxWidth().tideSpringClickable(pressScale = 0.97f) {
                                    capTab = CapSubTab.MEDIA
                                    mediaTitle = "TED-Ed · 记忆科学"
                                    mediaRaw = "Cognitive science reveals that passive rereading creates an illusion of competence. To consolidate memory, your brain needs deliberate retrieval right before forgetting becomes imminent."
                                    runExtract(overrideRaw = mediaRaw)
                                }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                                        Icon(TideIcons.Play, null, tint = p.accentStrong, modifier = Modifier.size(17.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("一键提取 TED 演讲精选热词", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                                        Text("自动标注 CEFR 等级、音标释义与原句语境", fontSize = 10.sp, color = p.textSecondary)
                                    }
                                }
                            }
                            Text(
                                "小贴士：在 YouTube、浏览器或相册点击「分享 → 记汐 TideLoop」即可直接收词",
                                fontSize = 10.sp,
                                lineHeight = 15.sp,
                                color = p.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(candidates, key = { it.word }) { c ->
                                val checked = c.word in selectedWords
                                Surface(
                                    color = if (checked) p.accentSoft.copy(alpha = 0.65f) else p.bgWell,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (checked) p.accent else p.border)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            selectedWords = if (checked) selectedWords - c.word else selectedWords + c.word
                                        }.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { on -> selectedWords = if (on) selectedWords + c.word else selectedWords - c.word }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(c.word, fontWeight = FontWeight.Bold, fontSize = 15.sp, fontFamily = FontFamily.Serif, color = p.textPrimary)
                                                AccentBadge(c.cefrLevel, tint = p.bgCard)
                                                AccentBadge("匹配 ${c.worthinessScore}", tint = p.warnSoft, fg = p.warn)
                                            }
                                            Text(c.meaning, fontSize = 12.sp, color = p.textPrimary)
                                            if (c.sentence.isNotBlank()) Text(c.sentence, fontSize = 11.sp, color = p.textSecondary, maxLines = 2)
                                        }
                                        IconButton(onClick = { bridge.speakText(c.word, "en-US", 1f, snap.serverUrl) }) {
                                            Icon(TideIcons.Volume, null, tint = p.accentStrong, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Button(
                            enabled = selectedWords.isNotEmpty(),
                            onClick = {
                                val toAdd = candidates.filter { it.word in selectedWords }
                                val added = repo.importCandidates(toAdd)
                                onMutated("已导入 $added 个词条并触发自动云同步", added > 0)
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                        ) { Text("导入已选 ${selectedWords.size} 词并同步云端", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }

        if (compact) {
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                leftContent()
                if (candidates.isEmpty()) {
                    rightContent()
                } else {
                    Box(modifier = Modifier.height(360.dp)) { rightContent() }
                }
            }
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(modifier = Modifier.weight(1.08f).verticalScroll(rememberScrollState())) { leftContent() }
                Box(modifier = Modifier.weight(0.92f).fillMaxHeight()) { rightContent() }
            }
        }
    }
}
