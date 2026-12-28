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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.lexiflow.sync.TideVaultRepository
import app.lexiflow.ui.CapturedInputPayload
import app.lexiflow.ui.TideLoopApp
import app.lexiflow.ui.TidePlatformBridge
import app.lexiflow.ui.tidePaletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var incomingTextState = mutableStateOf<String?>(null)
    private var incomingImageUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                        speakNeuralOrLocal(text, accent, rate, serverUrl)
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

            val barPal = tidePaletteFor(repo.snapshot.discipline.theme)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(barPal.bgRail)
                    .systemBarsPadding()
                    .imePadding()
            ) {
                TideLoopApp(
                    repo = repo,
                    bridge = bridge,
                    decodeBitmap = { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
                )
            }
        }
    }

    private fun speakNeuralOrLocal(text: String, accent: String, rate: Float, serverUrl: String) {
        val clean = text.trim().take(360)
        if (clean.isEmpty()) return
        CoroutineScope(Dispatchers.IO).launch {
            val played = runCatching {
                val enc = URLEncoder.encode(clean, "UTF-8")
                val url = "${serverUrl.trimEnd('/')}/v1/tts/speak?text=$enc&accent=$accent&rate=$rate"
                mediaPlayer?.release()
                val mp = MediaPlayer().apply {
                    setDataSource(url)
                    prepare()
                    start()
                }
                mediaPlayer = mp
                true
            }.getOrDefault(false)

            if (!played) {
                runOnUiThread {
                    tts?.language = if (accent == "en-GB") Locale.UK else Locale.US
                    tts?.setSpeechRate(rate.coerceIn(0.6f, 1.5f))
                    tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "tideloop_tts")
                }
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
        mediaPlayer?.release()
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
