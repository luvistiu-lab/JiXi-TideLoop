package app.lexiflow.windows

import java.awt.Color
import java.awt.FileDialog
import java.awt.Font
import java.awt.Frame
import java.awt.Image
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO

sealed class ClipboardPayload {
    data class Text(val text: String) : ClipboardPayload()
    data class ImageBase64(val dataUrl: String, val pngBytes: ByteArray, val width: Int, val height: Int) : ClipboardPayload()
    data object Empty : ClipboardPayload()
}

object WindowsClipboardCapture {
    private fun bufferedToPayload(buf: BufferedImage): ClipboardPayload.ImageBase64 {
        val out = ByteArrayOutputStream()
        ImageIO.write(buf, "png", out)
        val bytes = out.toByteArray()
        val b64 = Base64.getEncoder().encodeToString(bytes)
        return ClipboardPayload.ImageBase64("data:image/png;base64,$b64", bytes, buf.width, buf.height)
    }

    fun readCurrent(): ClipboardPayload = runCatching {
        val cb = Toolkit.getDefaultToolkit().systemClipboard
        when {
            cb.isDataFlavorAvailable(DataFlavor.imageFlavor) -> {
                val img = cb.getData(DataFlavor.imageFlavor) as Image
                val w = img.getWidth(null).coerceAtLeast(1)
                val h = img.getHeight(null).coerceAtLeast(1)
                val buf = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                val g = buf.createGraphics()
                g.drawImage(img, 0, 0, null)
                g.dispose()
                bufferedToPayload(buf)
            }
            cb.isDataFlavorAvailable(DataFlavor.javaFileListFlavor) -> {
                @Suppress("UNCHECKED_CAST")
                val files = cb.getData(DataFlavor.javaFileListFlavor) as? List<File>
                val imgFile = files?.firstOrNull {
                    it.extension.lowercase() in setOf("png", "jpg", "jpeg", "bmp", "webp")
                }
                if (imgFile != null && imgFile.exists()) {
                    val buf = ImageIO.read(imgFile)
                    if (buf != null) return@runCatching bufferedToPayload(buf)
                }
                ClipboardPayload.Empty
            }
            cb.isDataFlavorAvailable(DataFlavor.stringFlavor) -> {
                val str = (cb.getData(DataFlavor.stringFlavor) as? String).orEmpty().trim()
                if (str.isNotEmpty()) ClipboardPayload.Text(str) else ClipboardPayload.Empty
            }
            else -> ClipboardPayload.Empty
        }
    }.getOrDefault(ClipboardPayload.Empty)

    fun captureScreen(): ClipboardPayload? = runCatching {
        val screenSize = Toolkit.getDefaultToolkit().screenSize
        val robot = Robot()
        val buf = robot.createScreenCapture(Rectangle(screenSize))
        bufferedToPayload(buf)
    }.getOrNull()

    fun pickImageFile(): ClipboardPayload? = runCatching {
        val dlg = FileDialog(null as Frame?, "选择要识别的英文截图/图片", FileDialog.LOAD)
        dlg.isVisible = true
        val dir = dlg.directory ?: return@runCatching null
        val file = dlg.file ?: return@runCatching null
        val buf = ImageIO.read(File(dir, file)) ?: return@runCatching null
        bufferedToPayload(buf)
    }.getOrNull()

    fun cropPngDataUrl(
        bytes: ByteArray,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float
    ): String? = runCatching {
        val src = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        val x = (normLeft * src.width).toInt().coerceIn(0, src.width - 1)
        val y = (normTop * src.height).toInt().coerceIn(0, src.height - 1)
        val w = ((normRight - normLeft) * src.width).toInt().coerceIn(1, src.width - x)
        val h = ((normBottom - normTop) * src.height).toInt().coerceIn(1, src.height - y)
        val sub = src.getSubimage(x, y, w, h)
        bufferedToPayload(sub).dataUrl
    }.getOrNull()

    fun generateSampleKeynotePng(): ClipboardPayload.ImageBase64 {
        val buf = BufferedImage(960, 300, BufferedImage.TYPE_INT_RGB)
        val g = buf.createGraphics()
        g.color = Color(0x1E, 0x2C, 0x38)
        g.fillRect(0, 0, 960, 300)
        g.color = Color(0xD9, 0x9B, 0x43)
        g.font = Font("SansSerif", Font.BOLD, 18)
        g.drawString("NORDIC DESIGN ENGINEERING KEYNOTE  [08:14]", 40, 56)
        g.color = Color(0xF4, 0xEF, 0xE8)
        g.font = Font("Serif", Font.BOLD, 30)
        g.drawString("Deliberate iteration eliminates subtle bottlenecks", 40, 126)
        g.drawString("and mitigates cognitive latency in daily workflows.", 40, 174)
        g.color = Color(0xA7, 0xB8, 0xC6)
        g.font = Font("SansSerif", Font.PLAIN, 21)
        g.drawString("Pragmatic teams build resilient architecture with serene clarity.", 40, 238)
        g.dispose()
        return bufferedToPayload(buf)
    }
}
