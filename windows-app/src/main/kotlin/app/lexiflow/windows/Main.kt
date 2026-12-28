package app.lexiflow.windows

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.lexiflow.sync.TideVaultRepository
import app.lexiflow.ui.CapturedInputPayload
import app.lexiflow.ui.TideLoopApp
import app.lexiflow.ui.TidePlatformBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import javax.imageio.ImageIO

private fun loadLogoBitmap(): ImageBitmap? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("tideloop_logo.png") ?: return null
    SkiaImage.makeFromEncoded(stream.readBytes()).toComposeImageBitmap()
}.getOrNull()

private fun loadLogoPainter() = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("tideloop_logo.png") ?: return null
    ImageIO.read(stream).toPainter()
}.getOrNull()

private fun decodeBytesToBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

fun main(args: Array<String>) = application {
    val mobilePreview = args.any { it == "--mobile-preview" }
    val windowState = rememberWindowState(
        width = if (mobilePreview) 360.dp else 1180.dp,
        height = if (mobilePreview) 800.dp else 740.dp,
        position = WindowPosition(Alignment.Center)
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = if (mobilePreview) "记汐 TideLoop — Android 移动端预览" else "记汐 TideLoop — Windows 原生工作台",
        icon = loadLogoPainter()
    ) {
        val vaultFile = remember { File(System.getProperty("user.home"), ".tideloop/windows_vault.json") }
        val repo = remember { TideVaultRepository(vaultFile, "windows-desktop") }
        val logoBitmap = remember { loadLogoBitmap() }

        var pickedImage by remember { mutableStateOf<CapturedInputPayload.ImageData?>(null) }

        val bridge = remember(logoBitmap, pickedImage, mobilePreview) {
            object : TidePlatformBridge {
                override val platformLabel = if (mobilePreview) "Android 原生客户端 · Jetpack Compose" else "Windows 原生客户端 · Skia GPU 渲染"
                override val shortPlatformTag = if (mobilePreview) "Android" else "Win"
                override val logoBitmap = logoBitmap
                override val canCaptureScreen = !mobilePreview
                override val supportsClipboardImage = true
                override val canTakeCameraPhoto = mobilePreview
                override val incomingShareImage = pickedImage
                override val incomingShareText: String? = null

                override fun consumeIncomingShare() {
                    pickedImage = null
                }

                override suspend fun readClipboard(): CapturedInputPayload = withContext(Dispatchers.IO) {
                    when (val p = WindowsClipboardCapture.readCurrent()) {
                        is ClipboardPayload.ImageBase64 -> CapturedInputPayload.ImageData(p.dataUrl, p.pngBytes, p.width, p.height, "Windows 剪贴板截图")
                        is ClipboardPayload.Text -> CapturedInputPayload.Text(p.text)
                        ClipboardPayload.Empty -> CapturedInputPayload.Empty
                    }
                }

                override suspend fun captureScreen(): CapturedInputPayload = withContext(Dispatchers.IO) {
                    when (val p = WindowsClipboardCapture.captureScreen()) {
                        is ClipboardPayload.ImageBase64 -> CapturedInputPayload.ImageData(p.dataUrl, p.pngBytes, p.width, p.height, "Windows 屏幕截取")
                        else -> CapturedInputPayload.Empty
                    }
                }

                override fun pickImage() {
                    val p = WindowsClipboardCapture.pickImageFile() as? ClipboardPayload.ImageBase64 ?: return
                    pickedImage = CapturedInputPayload.ImageData(p.dataUrl, p.pngBytes, p.width, p.height, "本地图片 OCR")
                }

                override fun cropImageDataUrl(bytes: ByteArray, normLeft: Float, normTop: Float, normRight: Float, normBottom: Float): String? =
                    WindowsClipboardCapture.cropPngDataUrl(bytes, normLeft, normTop, normRight, normBottom)

                override fun generateSampleOcrImage(): CapturedInputPayload.ImageData {
                    val p = WindowsClipboardCapture.generateSampleKeynotePng()
                    return CapturedInputPayload.ImageData(p.dataUrl, p.pngBytes, p.width, p.height, "演讲字幕样本")
                }

                override fun speakText(text: String, accent: String, rate: Float, serverUrl: String) {
                    WindowsAudioPlayer.speak(text, accent, rate, serverUrl)
                }

                override fun openExternalUrl(url: String) {
                    runCatching {
                        if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(url))
                    }
                }

                override fun exportTextFile(filename: String, content: String): String? = runCatching {
                    val dlg = FileDialog(null as Frame?, "保存导出的词库文件", FileDialog.SAVE).apply {
                        file = filename
                        isVisible = true
                    }
                    val dir = dlg.directory ?: return null
                    val fName = dlg.file ?: return null
                    val target = File(dir, fName)
                    target.writeText(content, Charsets.UTF_8)
                    target.absolutePath
                }.getOrNull()
            }
        }

        TideLoopApp(
            repo = repo,
            bridge = bridge,
            decodeBitmap = ::decodeBytesToBitmap
        )
    }
}
