package app.lexiflow.android

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import app.lexiflow.sync.TideVaultRepository
import app.lexiflow.ui.CapturedInputPayload
import app.lexiflow.ui.TideLoopApp
import app.lexiflow.ui.TidePlatformBridge
import app.lexiflow.ui.tidePaletteFor
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private val ttsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeTtsJob: Job? = null
    private var incomingTextState = mutableStateOf<String?>(null)
    private var incomingImageUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        )
        tts = TextToSpeech(this, this)
        handleIncomingIntent(intent)

        setContent {
            val context = LocalContext.current
            val repo = remember {
                TideVaultRepository(File(context.filesDir, "tideloop_android_vault.json"), "android-native")
            }
            val logoBmp = remember {
                runCatching { BitmapFactory.decodeResource(resources, R.drawable.tideloop_logo)?.asImageBitmap() }.getOrNull()
            }
            var pendingImage by remember { mutableStateOf<CapturedInputPayload.ImageData?>(null) }

            val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    decodeUriToPayload(context, uri, "Android 相册截图")?.let { pendingImage = it }
                }
            }

            val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
                if (bmp != null) {
                    pendingImage = encodeBitmapToPayload(bmp, "Android 相机拍词")
                }
            }

            LaunchedEffect(incomingImageUriState.value) {
                incomingImageUriState.value?.let { uri ->
                    decodeUriToPayload(context, uri, "Android 分享截图")?.let { pendingImage = it }
                    incomingImageUriState.value = null
                }
            }

            val bridge = remember(logoBmp, pendingImage, incomingTextState.value) {
                object : TidePlatformBridge {
                    override val platformLabel = "Android 原生客户端 · Jetpack Compose"
                    override val shortPlatformTag = "Android"
                    override val logoBitmap: ImageBitmap? = logoBmp
                    override val canCaptureScreen = false
                    override val supportsClipboardImage = true
                    override val canTakeCameraPhoto = true
                    override val incomingShareImage = pendingImage
                    override val incomingShareText = incomingTextState.value

                    override fun consumeIncomingShare() {
                        pendingImage = null
                        incomingTextState.value = null
                    }

                    override suspend fun readClipboard(): CapturedInputPayload = runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            ?: return@runCatching CapturedInputPayload.Empty
                        val clip = cm.primaryClip ?: return@runCatching CapturedInputPayload.Empty
                        if (clip.itemCount <= 0) return@runCatching CapturedInputPayload.Empty
                        val item = clip.getItemAt(0)
                        val uri = item.uri
                        if (uri != null) {
                            decodeUriToPayload(context, uri, "Android 剪贴板图片")?.let { return@runCatching it }
                        }
                        val text = item.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (text.isNotEmpty()) CapturedInputPayload.Text(text) else CapturedInputPayload.Empty
                    }.getOrDefault(CapturedInputPayload.Empty)

                    override suspend fun captureScreen(): CapturedInputPayload = CapturedInputPayload.Empty

                    override fun pickImage() {
                        imagePicker.launch("image/*")
                    }

                    override fun takeCameraPhoto() {
                        runCatching { cameraLauncher.launch(null) }
                    }

                    override fun cropImageDataUrl(bytes: ByteArray, normLeft: Float, normTop: Float, normRight: Float, normBottom: Float): String? =
                        runCatching {
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                            val x = (normLeft * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                            val y = (normTop * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                            val w = ((normRight - normLeft) * bmp.width).toInt().coerceIn(1, bmp.width - x)
                            val h = ((normBottom - normTop) * bmp.height).toInt().coerceIn(1, bmp.height - y)
                            val cropped = Bitmap.createBitmap(bmp, x, y, w, h)
                            val out = ByteArrayOutputStream()
                            cropped.compress(Bitmap.CompressFormat.JPEG, 90, out)
                            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }.getOrNull()

                    override fun generateSampleOcrImage(): CapturedInputPayload.ImageData =
                        generateAndroidSampleOcrPayload()

                    override fun speakText(text: String, accent: String, rate: Float, serverUrl: String) {
                        speakFast(text, accent, rate, serverUrl)
                    }

                    override fun openExternalUrl(url: String) {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }

                    override fun exportTextFile(filename: String, content: String): String? = runCatching {
                        val f = File(context.getExternalFilesDir(null) ?: context.filesDir, filename)
                        f.writeText(content, Charsets.UTF_8)
                        f.absolutePath
                    }.getOrNull()
                }
            }

            var activeTheme by remember { mutableStateOf(repo.snapshot.discipline.theme) }
            val barPal = tidePaletteFor(activeTheme)
            SideEffect {
                val statusArgb = barPal.bgCanvas.toArgb()
                val navArgb = barPal.bgRail.toArgb()
                val statusStyle = if (barPal.isDark) {
                    SystemBarStyle.dark(statusArgb)
                } else {
                    SystemBarStyle.light(statusArgb, statusArgb)
                }
                val navStyle = if (barPal.isDark) {
                    SystemBarStyle.dark(navArgb)
                } else {
                    SystemBarStyle.light(navArgb, navArgb)
                }
                enableEdgeToEdge(statusBarStyle = statusStyle, navigationBarStyle = navStyle)
                @Suppress("DEPRECATION")
                window.statusBarColor = statusArgb
                @Suppress("DEPRECATION")
                window.navigationBarColor = navArgb
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !barPal.isDark
                controller.isAppearanceLightNavigationBars = !barPal.isDark
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(barPal.bgCanvas)
                    .statusBarsPadding()
                    .background(barPal.bgRail)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                TideLoopApp(
                    repo = repo,
                    bridge = bridge,
                    decodeBitmap = { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() },
                    onThemeChanged = { activeTheme = it }
                )
            }
        }
    }

    /**
     * Sub-second TTS pipeline (eliminates Android MediaPlayer's ~63s TCP retry stall):
     * 1) Local disk MP3 cache (<30ms, zero network)
     * 2) Strict timeout HttpURLConnection (<=950ms total): LAN/Cloud /v1/tts/speak OR Youdao CDN for words/phrases
     * 3) Immediate pre-warmed native Android TextToSpeech fallback
     */
    private fun speakFast(text: String, accent: String, rate: Float, serverUrl: String) {
        val clean = text.trim().take(360)
        if (clean.isEmpty()) return
        activeTtsJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        }
        runCatching { tts?.stop() }

        activeTtsJob = ttsScope.launch {
            val cacheDir = File(cacheDir, "tts_cache").apply { mkdirs() }
            val key = sha256Short("$accent|$clean")
            val cachedFile = File(cacheDir, "$key.mp3")

            if (cachedFile.exists() && cachedFile.length() > 300L) {
                if (isActive) playLocalMp3(cachedFile, rate)
                return@launch
            }

            val wordCount = clean.split(Regex("\\s+")).count { it.isNotBlank() }
            val bytes = withTimeoutOrNull(1050L) {
                val srvClean = serverUrl.trim().trimEnd('/')
                val canTryServer = srvClean.isNotBlank() &&
                    !srvClean.contains("127.0.0.1") &&
                    !srvClean.contains("localhost")

                if (canTryServer) {
                    val enc = URLEncoder.encode(clean, "UTF-8")
                    val srvUrl = "$srvClean/v1/tts/speak?text=$enc&accent=$accent&rate=1.0"
                    downloadBytesFast(srvUrl, connectMs = 500, readMs = 850)?.let { return@withTimeoutOrNull it }
                }

                // Fast domestic Youdao human-voice CDN for words and short phrases (works great on LTE/5G)
                if (wordCount <= 4) {
                    val enc = URLEncoder.encode(clean, "UTF-8")
                    val ydType = if (accent == "en-GB") 1 else 2
                    val ydUrl = "https://dict.youdao.com/dictvoice?audio=$enc&type=$ydType"
                    downloadBytesFast(ydUrl, connectMs = 650, readMs = 850)?.let { return@withTimeoutOrNull it }
                }
                null
            }

            if (!isActive) return@launch

            if (bytes != null && bytes.size > 300) {
                runCatching { cachedFile.writeBytes(bytes) }
                if (cachedFile.exists() && cachedFile.length() > 300L) {
                    if (playLocalMp3(cachedFile, rate)) return@launch
                }
            }

            // Instant local Android TextToSpeech fallback (never blocks user for 60s)
            runOnUiThread {
                if (!isActive) return@runOnUiThread
                tts?.language = if (accent == "en-GB") Locale.UK else Locale.US
                tts?.setSpeechRate(rate.coerceIn(0.6f, 1.5f))
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "tideloop_tts")
            }
        }
    }

    private fun downloadBytesFast(urlStr: String, connectMs: Int, readMs: Int): ByteArray? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectMs
            readTimeout = readMs
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "JiXi-TideLoop/1.0.1")
        }
        try {
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.use { input -> input.readBytes() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun playLocalMp3(file: File, rate: Float): Boolean = runCatching {
        val mp = MediaPlayer()
        FileInputStream(file).use { fis ->
            mp.setDataSource(fis.fd)
        }
        mp.prepare()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                mp.playbackParams = PlaybackParams().setSpeed(rate.coerceIn(0.65f, 1.5f))
            }
        }
        mp.setOnCompletionListener { it.release(); if (mediaPlayer === it) mediaPlayer = null }
        mp.start()
        mediaPlayer = mp
        true
    }.getOrDefault(false)

    private fun sha256Short(raw: String): String {
        val md = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return md.joinToString("") { "%02x".format(it) }.take(24)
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
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
        }
    }

    override fun onDestroy() {
        activeTtsJob?.cancel()
        ttsScope.cancel()
        runCatching { mediaPlayer?.release() }
        tts?.shutdown()
        super.onDestroy()
    }
}

private fun encodeBitmapToPayload(raw: Bitmap, label: String): CapturedInputPayload.ImageData {
    val maxSide = 1400
    val scale = minOf(1.0f, maxSide.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
    val scaled = if (scale < 1.0f) {
        Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
    } else raw
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
    val bytes = out.toByteArray()
    return CapturedInputPayload.ImageData(
        dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP),
        bytes = bytes,
        width = scaled.width,
        height = scaled.height,
        label = label
    )
}

private fun decodeUriToPayload(
    context: Context,
    uri: Uri,
    label: String
): CapturedInputPayload.ImageData? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val raw = BitmapFactory.decodeStream(stream) ?: return null
        encodeBitmapToPayload(raw, label)
    }
}.getOrNull()

private fun generateAndroidSampleOcrPayload(): CapturedInputPayload.ImageData {
    val bmp = Bitmap.createBitmap(960, 300, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(AColor.rgb(0x1E, 0x2C, 0x38))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AColor.rgb(0xD9, 0x9B, 0x43)
        textSize = 20f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    canvas.drawText("NORDIC DESIGN ENGINEERING KEYNOTE  [08:14]", 40f, 58f, paint)
    paint.apply {
        color = AColor.rgb(0xF4, 0xEF, 0xE8)
        textSize = 31f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    canvas.drawText("Deliberate iteration eliminates subtle bottlenecks", 40f, 128f, paint)
    canvas.drawText("and mitigates cognitive latency in daily workflows.", 40f, 178f, paint)
    paint.apply {
        color = AColor.rgb(0xA7, 0xB8, 0xC6)
        textSize = 22f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    canvas.drawText("Pragmatic teams build resilient architecture with serene clarity.", 40f, 240f, paint)
    return encodeBitmapToPayload(bmp, "演讲字幕样本")
}
