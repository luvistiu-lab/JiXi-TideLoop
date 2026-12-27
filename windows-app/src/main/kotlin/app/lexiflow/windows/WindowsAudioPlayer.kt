package app.lexiflow.windows

import app.lexiflow.sync.KtorSyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Base64

object WindowsAudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeProcess: Process? = null

    fun speak(text: String, accent: String, rate: Float, serverUrl: String) {
        val clean = text.trim().take(360)
        if (clean.isEmpty()) return
        runCatching { activeProcess?.destroyForcibly() }
        scope.launch {
            val playedNeural = runCatching {
                val mp3Bytes = KtorSyncClient(serverUrl).fetchTtsMp3Bytes(clean, accent, rate)
                if (mp3Bytes.size > 200) {
                    val tmp = File.createTempFile("tideloop-tts-", ".mp3")
                    tmp.writeBytes(mp3Bytes)
                    val safePath = tmp.absolutePath.replace("'", "''")
                    val ps = """
                        Add-Type -AssemblyName presentationCore
                        ${'$'}p = New-Object System.Windows.Media.MediaPlayer
                        ${'$'}p.Open([uri]'$safePath')
                        ${'$'}p.Play()
                        Start-Sleep -Milliseconds 350
                        ${'$'}wait = 0
                        while (${'$'}wait -lt 80 -and (!${'$'}p.NaturalDuration.HasTimeSpan -or ${'$'}p.Position -lt ${'$'}p.NaturalDuration.TimeSpan)) {
                            Start-Sleep -Milliseconds 150
                            ${'$'}wait++
                        }
                        ${'$'}p.Close()
                        Remove-Item -LiteralPath '$safePath' -ErrorAction SilentlyContinue
                    """.trimIndent()
                    activeProcess = ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps)
                        .redirectErrorStream(true)
                        .start()
                    true
                } else false
            }.getOrDefault(false)

            if (!playedNeural) {
                speakOfflineSapi(clean)
            }
        }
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
}
