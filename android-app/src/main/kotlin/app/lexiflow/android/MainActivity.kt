package app.lexiflow.android

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lexiflow.core.*
import app.lexiflow.sync.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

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

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var incomingTextState = mutableStateOf<String?>(null)
    private var incomingImageUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        handleIncomingIntent(intent)

        setContent {
            MaterialTheme(colorScheme = TideLoopColors) {
                AndroidTideLoopApp(
                    sharedText = incomingTextState.value,
                    sharedImageUri = incomingImageUriState.value,
                    onConsumeShare = {
                        incomingTextState.value = null
                        incomingImageUriState.value = null
                    },
                    onSpeak = { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tideloop_tts") }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type == "text/plain") {
            incomingTextState.value = intent.getStringExtra(Intent.EXTRA_TEXT)
        } else if (intent.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION")
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            incomingImageUriState.value = uri
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale.US
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}

private fun encodeUriToDataUrl(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val raw = BitmapFactory.decodeStream(stream) ?: return null
        val maxSide = 1400
        val scale = minOf(1.0f, maxSide.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
        val scaled = if (scale < 1.0f) {
            Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
        } else raw
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}.getOrNull()

@Composable
fun AndroidTideLoopApp(
    sharedText: String?,
    sharedImageUri: Uri?,
    onConsumeShare: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember {
        TideVaultRepository(File(context.filesDir, "tideloop_android_vault.json"), "android-native")
    }
    var uiTick by remember { mutableStateOf(0) }
    val snap = remember(uiTick) { repo.snapshot }
    val activeCards = remember(uiTick) { repo.activeCards() }
    val dueCards = remember(uiTick) { repo.dueCards() }

    var tab by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("就绪 · 原生 Jetpack Compose · 支持系统分享收词") }
    var captureInput by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<CaptureCandidate>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }

    var serverUrl by remember { mutableStateOf(snap.serverUrl.ifBlank { "http://10.0.2.2:8787" }) }
    var username by remember { mutableStateOf(snap.username) }
    var password by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    fun triggerAutoSync(prefix: String = "") {
        if (repo.snapshot.accessToken.isBlank()) return
        scope.launch {
            repo.syncIncremental()
                .onSuccess { res ->
                    uiTick++
                    statusMsg = "${if (prefix.isNotBlank()) "$prefix · " else ""}已增量同步 (#${res.serverCursor})"
                }
                .onFailure { statusMsg = "${if (prefix.isNotBlank()) "$prefix · " else ""}同步待重试：${it.message}" }
        }
    }

    fun runOcrFromUri(uri: Uri, label: String) {
        val dataUrl = encodeUriToDataUrl(context, uri)
        if (dataUrl == null) {
            statusMsg = "读取图片失败"
            return
        }
        tab = 1
        isBusy = true
        statusMsg = "正在上传图片至 OCR 提词引擎..."
        scope.launch {
            runCatching {
                val res = KtorSyncClient(serverUrl).captureOcr(
                    OcrCaptureReq(imageDataUrl = dataUrl, sourceLabel = label, existingWords = repo.activeCards().map { it.word.lowercase() })
                )
                candidates = res.candidates
                statusMsg = res.warning ?: "OCR 识别到 ${res.candidates.size} 个值得学习的词汇"
            }.onFailure { statusMsg = "OCR 失败：${it.message}" }
            isBusy = false
        }
    }

    fun runTextOrUrlExtract(raw: String) {
        tab = 1
        captureInput = raw
        isBusy = true
        statusMsg = "正在提取 YouTube / 网页词汇..."
        scope.launch {
            runCatching {
                val urlMatch = Regex("https?://\\S+").find(raw)?.value
                val res = KtorSyncClient(serverUrl).captureExtract(
                    TextCaptureReq(
                        url = urlMatch ?: "",
                        rawText = if (urlMatch == null) raw else "",
                        sourceType = if ((urlMatch ?: "").contains("youtu")) SourceTypes.YOUTUBE else SourceTypes.WEB,
                        existingWords = repo.activeCards().map { it.word.lowercase() }
                    )
                )
                candidates = res.candidates
                statusMsg = res.warning ?: "已提取 ${res.candidates.size} 个推荐生词"
            }.onFailure { statusMsg = "提取失败：${it.message}" }
            isBusy = false
        }
    }

    LaunchedEffect(sharedText, sharedImageUri) {
        if (sharedImageUri != null) {
            runOcrFromUri(sharedImageUri, "Android 分享截图")
            onConsumeShare()
        } else if (!sharedText.isNullOrBlank()) {
            runTextOrUrlExtract(sharedText)
            onConsumeShare()
        }
    }

    LaunchedEffect(snap.accessToken) {
        if (snap.accessToken.isNotBlank()) {
            repo.syncIncremental().onSuccess { uiTick++ }
            while (true) {
                delay(8000L)
                repo.syncIncremental().onSuccess { uiTick++ }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runOcrFromUri(uri, "Android 相册截图")
    }

    Scaffold(
        containerColor = WarmSandBg,
        bottomBar = {
            NavigationBar(containerColor = PlasterCard) {
                listOf("学习", "采词", "词库", "同步").forEachIndexed { idx, label ->
                    NavigationBarItem(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        icon = { Text(listOf("🌊", "📷", "📚", "☁️")[idx]) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { innerPad ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header
            Surface(color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painter = painterResource(id = R.drawable.tideloop_logo), contentDescription = "记汐 TideLoop", modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                        Column {
                            Text("记汐 TideLoop", fontWeight = FontWeight.Bold, color = DeepSlateText)
                            Text("待复习 ${dueCards.size} 词 · 连汐 ${snap.discipline.streak}天", style = MaterialTheme.typography.labelSmall, color = MutedSlateText)
                        }
                    }
                    val tidePct = (snap.discipline.hp * 100) / snap.discipline.maxHp.coerceAtLeast(1)
                    Surface(color = if (tidePct < 35) Color(0xFFF5E9D6) else SandstoneSubtle, shape = RoundedCornerShape(10.dp)) {
                        Text("潮位 $tidePct% · ${snap.discipline.coins}币", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = MutedSlateText)

            when (tab) {
                0 -> {
                    val active = dueCards.firstOrNull()
                    if (active == null) {
                        Surface(color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("当前到期词条已全部复习完成！", fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { tab = 1 }) { Text("去截图 / YouTube 采词") }
                            }
                        }
                    } else {
                        Surface(color = PlasterCard, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, BorderSand)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("${active.cefrLevel} · ${active.sourceLabel.ifBlank { active.sourceType }}", style = MaterialTheme.typography.labelMedium, color = MutedSlateText)
                                Text(active.word, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = DeepSlateText)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (active.phonetic.isNotBlank()) Text(active.phonetic, style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                    TextButton(onClick = { onSpeak(active.word) }) { Text("朗读发音") }
                                }
                                if (active.sentence.isNotBlank()) Text(active.sentence, style = MaterialTheme.typography.bodyLarge)
                                if (revealed) {
                                    HorizontalDivider(color = BorderSand)
                                    Text(active.meaning, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (active.sentenceZh.isNotBlank()) Text(active.sentenceZh, style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(1 to "忘记", 2 to "困难", 3 to "良好", 4 to "轻松").forEach { (r, label) ->
                                            Button(
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = if (r == 1) AmberWarning else TideMistBlue),
                                                onClick = {
                                                    val msg = repo.rateCard(active, r)
                                                    uiTick++
                                                    revealed = false
                                                    triggerAutoSync(msg ?: "已同步评分")
                                                }
                                            ) { Text(label, maxLines = 1) }
                                        }
                                    }
                                } else {
                                    Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text("显示释义与评分") }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("相册截图 OCR") }
                        OutlinedButton(
                            enabled = !isBusy && captureInput.isNotBlank(),
                            onClick = { runTextOrUrlExtract(captureInput) },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isBusy) "提取中..." else "提取链接/文本") }
                    }
                    OutlinedTextField(
                        value = captureInput,
                        onValueChange = { captureInput = it },
                        label = { Text("YouTube / 网页链接或英文文本（也支持系统分享直接传入）") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    if (candidates.isNotEmpty()) {
                        Button(
                            onClick = {
                                val added = repo.importCandidates(candidates)
                                uiTick++
                                triggerAutoSync("导入 $added 词")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("一键导入全部 ${candidates.size} 词并同步云端") }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(candidates) { c ->
                            Surface(color = PlasterCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderSand)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text("${c.word} ${c.phonetic} · ${c.cefrLevel}", fontWeight = FontWeight.Bold)
                                    Text(c.meaning, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("搜索词库...") }, modifier = Modifier.fillMaxWidth())
                    val filtered = activeCards.filter {
                        val q = searchQuery.trim().lowercase()
                        q.isEmpty() || it.word.lowercase().contains(q) || it.meaning.lowercase().contains(q)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { c ->
                            Surface(color = PlasterCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderSand)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${c.word} · ${c.cefrLevel}", fontWeight = FontWeight.Bold)
                                        Text(c.meaning, style = MaterialTheme.typography.bodySmall, color = MutedSlateText)
                                    }
                                    TextButton(onClick = {
                                        repo.deleteCard(c.id)
                                        uiTick++
                                        triggerAutoSync("已删除")
                                    }) { Text("删除", color = AmberWarning) }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    Surface(color = PlasterCard, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderSand)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("云端增量同步 (${snap.username.ifBlank { "未登录" }} · 游标 #${snap.cursor})", fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("服务器地址 (真机填电脑局域网IP:8787)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        runCatching {
                                            repo.authenticate(true, serverUrl, username, password)
                                            uiTick++
                                            triggerAutoSync("注册成功")
                                        }.onFailure { statusMsg = "注册失败：${it.message}" }
                                    }
                                }, modifier = Modifier.weight(1f)) { Text("注册") }
                                Button(onClick = {
                                    scope.launch {
                                        runCatching {
                                            repo.authenticate(false, serverUrl, username, password)
                                            uiTick++
                                            triggerAutoSync("登录成功")
                                        }.onFailure { statusMsg = "登录失败：${it.message}" }
                                    }
                                }, modifier = Modifier.weight(1f)) { Text("登录同步") }
                            }
                            Button(onClick = { triggerAutoSync("手动同步") }, modifier = Modifier.fillMaxWidth()) { Text("立即增量同步") }
                        }
                    }
                }
            }
        }
    }
}
