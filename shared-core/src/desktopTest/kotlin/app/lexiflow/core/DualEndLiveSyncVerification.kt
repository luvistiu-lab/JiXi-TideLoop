package app.lexiflow.core

import app.lexiflow.sync.*
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DualEndLiveSyncVerification {
    @Test
    fun verifyWindowsAndAndroidAndExtensionClosedLoop() = runBlocking {
        if (System.getenv("TIDELOOP_LIVE_SYNC_TEST") != "1") return@runBlocking

        val baseUrl = "http://127.0.0.1:8787"
        val user = "tideloop_dual_${System.currentTimeMillis()}"
        val pass = "tideloop123"

        val winFile = File.createTempFile("win-vault-", ".json").apply { delete() }
        val andFile = File.createTempFile("and-vault-", ".json").apply { delete() }

        val winRepo = TideVaultRepository(winFile, "windows-desktop")
        val andRepo = TideVaultRepository(andFile, "android-native")

        // 1. Register on Windows & login on Android
        winRepo.authenticate(true, baseUrl, user, pass)
        andRepo.authenticate(false, baseUrl, user, pass)
        println("[1/5] Auth OK for user=$user")

        // 2. Windows Screenshot PNG -> /v1/capture/ocr -> Import -> Auto Push
        val img = BufferedImage(920, 200, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, 920, 200)
        g.color = Color(20, 30, 40)
        g.font = Font("SansSerif", Font.BOLD, 30)
        g.drawString("Pragmatic engineers eliminate subtle", 30, 75)
        g.drawString("bottlenecks in cognitive retention.", 30, 130)
        g.dispose()
        val baos = ByteArrayOutputStream()
        ImageIO.write(img, "png", baos)
        val dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(baos.toByteArray())

        val ocrRes = KtorSyncClient(baseUrl).captureOcr(OcrCaptureReq(imageDataUrl = dataUrl, sourceLabel = "Windows 截屏 OCR", filterMode = "all"))
        assertTrue(ocrRes.candidates.isNotEmpty(), "OCR candidates should not be empty")
        val winAdded = winRepo.importCandidates(ocrRes.candidates.take(3))
        assertTrue(winAdded > 0)
        val winPush = winRepo.syncIncremental().getOrThrow()
        println("[2/5] Windows OCR (${ocrRes.engine}) extracted ${ocrRes.candidates.map { it.word }} -> pushed $winAdded cards, cursor=#${winPush.serverCursor}")

        // 3. Android pulls Windows OCR words, then captures YouTube text -> pushes
        andRepo.syncIncremental().getOrThrow()
        val ocrWordsSet = ocrRes.candidates.take(3).map { it.word.lowercase() }.toSet()
        assertTrue(andRepo.activeCards().any { it.word.lowercase() in ocrWordsSet }, "Android should see Windows OCR words after pull")

        val ytRes = KtorSyncClient(baseUrl).captureExtract(
            TextCaptureReq(
                url = "https://www.youtube.com/watch?v=demo123",
                title = "YouTube · Design Talk",
                rawText = "Resilient architecture mitigates cognitive latency during rapid iteration.",
                sourceType = SourceTypes.YOUTUBE,
                filterMode = "all"
            )
        )
        assertTrue(ytRes.candidates.isNotEmpty())
        val andAdded = andRepo.importCandidates(ytRes.candidates.take(2))
        val andPush = andRepo.syncIncremental().getOrThrow()
        println("[3/5] Android pulled Windows OCR words, captured YouTube ${ytRes.candidates.take(2).map { it.word }} -> pushed $andAdded cards, cursor=#${andPush.serverCursor}")

        // 4. Windows pulls Android YouTube words, performs FSRS-5 rating -> pushes -> Android pulls & verifies exact state
        winRepo.syncIncremental().getOrThrow()
        val ytWord = ytRes.candidates.first().word.lowercase()
        val targetOnWin = winRepo.activeCards().first { it.word.lowercase() == ytWord }
        winRepo.rateCard(targetOnWin, 3) // Good
        val winRated = winRepo.activeCards().first { it.id == targetOnWin.id }
        winRepo.syncIncremental().getOrThrow()

        andRepo.syncIncremental().getOrThrow()
        val onAndroidAfter = andRepo.activeCards().first { it.id == targetOnWin.id }
        assertEquals(winRated.version, onAndroidAfter.version)
        assertEquals(winRated.stability, onAndroidAfter.stability)
        assertEquals(winRated.dueAtMs, onAndroidAfter.dueAtMs)
        println("[4/5] Cross-device FSRS-5 rating synced: word=${onAndroidAfter.word}, version=${onAndroidAfter.version}, stability=${onAndroidAfter.stability}, tideCoins=${andRepo.snapshot.discipline.coins}")

        // 5. Tombstone deletion sync: Android deletes a card -> Windows sees deletion after incremental pull
        andRepo.deleteCard(targetOnWin.id)
        andRepo.syncIncremental().getOrThrow()
        winRepo.syncIncremental().getOrThrow()
        assertTrue(winRepo.activeCards().none { it.id == targetOnWin.id }, "Tombstone deletion should propagate to Windows")
        println("[5/5] Tombstone deletion propagated cleanly across Android -> Server -> Windows!")

        winFile.delete()
        andFile.delete()
    }
}
