package app.lexiflow.core

import kotlinx.serialization.Serializable

object SourceTypes {
    const val YOUTUBE = "youtube"
    const val WEB = "web"
    const val SCREENSHOT = "screenshot"
    const val PHOTO = "photo"
    const val MANUAL = "manual"
}

object ContractModes {
    const val GENTLE = "gentle"
    const val STANDARD = "standard"
    const val STRICT = "strict"
}

@Serializable
data class VocabCard(
    val id: String,
    val word: String,
    val lemma: String = "",
    val phonetic: String = "",
    val phoneticUk: String = "",
    val pos: String = "",
    val meaning: String,
    val meaningEn: String = "",
    val sentence: String = "",
    val sentenceZh: String = "",
    val cefrLevel: String = "B2",
    val sourceType: String = SourceTypes.MANUAL,
    val sourceLabel: String = "",
    val sourceUrl: String = "",
    val fsrsState: String = "new",
    val stability: Double = 1.0,
    val difficulty: Double = 5.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val dueAtMs: Long,
    val lastReviewedAtMs: Long,
    val createdAtMs: Long = lastReviewedAtMs,
    val updatedAtMs: Long = lastReviewedAtMs,
    val version: Long = 1,
    val deletedAtMs: Long? = null,
    val originDeviceId: String = "local"
)

@Serializable
data class DisciplineState(
    val hp: Int = 100,
    val maxHp: Int = 100,
    val streak: Int = 1,
    val coins: Int = 200,
    val shields: Int = 1,
    val contract: String = ContractModes.STANDARD,
    val dailyGoal: Int = 10,
    val reviewedToday: Int = 0,
    val consecutiveGood: Int = 0,
    val penaltyActive: Boolean = false,
    val penaltyDone: Int = 0,
    val theme: String = "default",
    val unlockedThemes: List<String> = listOf("default"),
    val updatedAtMs: Long = 0L,
    val version: Long = 1
)

@Serializable
data class ByokSettings(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini"
)

@Serializable
data class CaptureCandidate(
    val word: String,
    val phonetic: String = "",
    val meaning: String = "",
    val sentence: String = "",
    val sentenceZh: String = "",
    val cefrLevel: String = "B2",
    val worthinessScore: Int = 80,
    val zoneTag: String = "golden_i1",
    val recommendReason: String = "",
    val sourceType: String = SourceTypes.SCREENSHOT,
    val sourceLabel: String = "",
    val sourceUrl: String = ""
)

@Serializable
data class OcrCaptureReq(
    val imageDataUrl: String,
    val sourceLabel: String = "截图 OCR",
    val userCefr: String = "B1",
    val targetExam: String = "IELTS",
    val existingWords: List<String> = emptyList(),
    val filterMode: String = "i1",
    val maxItems: Int = 16,
    val byok: ByokSettings? = null
)

@Serializable
data class OcrCaptureRes(
    val recognizedText: String = "",
    val candidates: List<CaptureCandidate> = emptyList(),
    val engine: String = "",
    val warning: String? = null
)

@Serializable
data class TextCaptureReq(
    val url: String = "",
    val title: String = "",
    val rawText: String = "",
    val sourceType: String = SourceTypes.WEB,
    val userCefr: String = "B1",
    val targetExam: String = "IELTS",
    val existingWords: List<String> = emptyList(),
    val filterMode: String = "i1",
    val maxItems: Int = 18,
    val byok: ByokSettings? = null
)

@Serializable
data class TextCaptureRes(
    val title: String = "",
    val sourceType: String = SourceTypes.WEB,
    val fullText: String = "",
    val candidates: List<CaptureCandidate> = emptyList(),
    val warning: String? = null
)

@Serializable
data class VaultSnapshot(
    val cards: List<VocabCard> = emptyList(),
    val dirtyCardIds: Set<String> = emptySet(),
    val discipline: DisciplineState = DisciplineState(),
    val disciplineDirty: Boolean = false,
    val serverUrl: String = "http://127.0.0.1:8787",
    val username: String = "",
    val accessToken: String = "",
    val cursor: Long = 0L,
    val deviceId: String = "local-device",
    val byok: ByokSettings = ByokSettings()
)
