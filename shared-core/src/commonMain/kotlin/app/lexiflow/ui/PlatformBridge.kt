package app.lexiflow.ui

import androidx.compose.ui.graphics.ImageBitmap

sealed class CapturedInputPayload {
    data class Text(val text: String) : CapturedInputPayload()
    data class ImageData(
        val dataUrl: String,
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val label: String = "截图 OCR"
    ) : CapturedInputPayload()
    data object Empty : CapturedInputPayload()
}

interface TidePlatformBridge {
    val platformLabel: String
    val shortPlatformTag: String
    val logoBitmap: ImageBitmap?
    val canCaptureScreen: Boolean
    val supportsClipboardImage: Boolean
    val canTakeCameraPhoto: Boolean get() = false
    val incomingShareImage: CapturedInputPayload.ImageData?
    val incomingShareText: String?
    fun consumeIncomingShare()
    suspend fun readClipboard(): CapturedInputPayload
    suspend fun captureScreen(): CapturedInputPayload
    fun pickImage()
    fun takeCameraPhoto() {}
    fun cropImageDataUrl(
        bytes: ByteArray,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float
    ): String?
    fun generateSampleOcrImage(): CapturedInputPayload.ImageData?
    fun speakText(text: String, accent: String, rate: Float, serverUrl: String)
    fun openExternalUrl(url: String)
    fun exportTextFile(filename: String, content: String): String?
}
