package app.lexiflow.windows

import app.lexiflow.sync.KtorSyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

object WindowsAudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheDir = File(System.getProperty("user.home"), ".tideloop/tts_cache").apply { mkdirs() }

    @Volatile
    private var activeProcess: Process? = null

    fun speak(text: String, accent: String, rate: Float, serverUrl: String) {
        val clean = text.trim().take(360)
        if (clean.isEmpty()) return
        runCatching { activeProcess?.destroyForcibly() }
        scope.launch {
            val cached = File(cacheDir, "${sha256Short("$accent|$rate|$clean")}.mp3")
            if (cached.exists() && cached.length() > 300L) {
                playLocalMp3(cached)
                return@launch
            }

            val bytes = withTimeoutOrNull(1500L) {
                runCatching {
                    KtorSyncClient(serverUrl).fetchTtsMp3Bytes(clean, accent, rate)
                }.getOrNull()?.takeIf { it.size > 256 }
                    ?: if (clean.split(Regex("\\s+")).size <= 4) {
                        val enc = URLEncoder.encode(clean, "UTF-8")
                        val ydType = if (accent == "en-GB") 1 else 2
                        downloadFast("https://dict.youdao.com/dictvoice?audio=$enc&type=$ydType")
                    } else null
            }

            if (bytes != null && bytes.size > 256) {
                runCatching { cached.writeBytes(bytes) }
                if (cached.exists()) {
                    playLocalMp3(cached)
                    return@launch
                }
            }
            speakOfflineSapi(clean)
        }
    }

    private fun downloadFast(urlStr: String): ByteArray? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 700
            readTimeout = 1000
        }
        try {
            if (conn.responseCode == 200) conn.inputStream.use { it.readBytes() } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun playLocalMp3(file: File) {
        val safePath = file.absolutePath.replace("'", "''")
        val ps = """
            Add-Type -AssemblyName presentationCore
            ${'$'}p = New-Object System.Windows.Media.MediaPlayer
            ${'$'}p.Open([uri]'$safePath')
            ${'$'}p.Play()
            Start-Sleep -Milliseconds 300
            ${'$'}wait = 0
            while (${'$'}wait -lt 80 -and (!${'$'}p.NaturalDuration.HasTimeSpan -or ${'$'}p.Position -lt ${'$'}p.NaturalDuration.TimeSpan)) {
                Start-Sleep -Milliseconds 120
                ${'$'}wait++
            }
            ${'$'}p.Close()
        """.trimIndent()
        activeProcess = ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps)
            .redirectErrorStream(true)
            .start()
    }

    private fun speakOfflineSapi(text: String) {
        runCatching {
            val b64Text = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
            val ps = """
                Add-Type -AssemblyName System.Speech
                ${'$'}t = [System.Text.Encoding]::UTF8.GetString([System.Convert]::FromBase64String('$b64Text'))
                ${'$'}s = New-Object System.Speech.Synthesis.SpeechSynthesizer
                ${'$'}s.Speak(${'$'}t)
            """.trimIndent()
            activeProcess = ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps)
                .redirectErrorStream(true)
                .start()
        }
    }

    private fun sha256Short(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(24)
}
