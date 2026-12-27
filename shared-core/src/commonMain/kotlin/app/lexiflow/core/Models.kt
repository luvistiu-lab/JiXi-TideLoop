package app.lexiflow.core

import kotlinx.serialization.Serializable

object SourceTypes {
    const val YOUTUBE = "youtube"
    const val VIDEO = "video"
    const val WEB = "web"
    const val SCREENSHOT = "screenshot"
    const val PHOTO = "photo"
    const val WORDBOOK = "wordbook"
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
    val etymology: String = "",
    val collocations: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val examTags: List<String> = emptyList(),
    val cefrLevel: String = "B2",
    val deckId: String = "custom",
    val sourceType: String = SourceTypes.MANUAL,
    val sourceLabel: String = "",
    val sourceUrl: String = "",
    val timestampSec: Double = 0.0,
    val fsrsState: String = "new",
    val stability: Double = 1.0,
    val difficulty: Double = 5.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val elapsedDays: Double = 0.0,
    val scheduledDays: Double = 0.0,
    val dueAtMs: Long,
    val lastReviewedAtMs: Long,
    val createdAtMs: Long = lastReviewedAtMs,
    val updatedAtMs: Long = lastReviewedAtMs,
    val version: Long = 1,
    val deletedAtMs: Long? = null,
    val starred: Boolean = false,
    val notes: String = "",
    val originDeviceId: String = "local"
)

@Serializable
data class ReviewLog(
    val id: String,
    val cardId: String,
    val rating: Int,
    val mode: String = "card",
    val elapsedMs: Long = 0L,
    val stabilityBefore: Double = 1.0,
    val stabilityAfter: Double = 1.0,
    val difficultyAfter: Double = 5.0,
    val retrievability: Double = 0.9,
    val reviewedAtMs: Long,
    val originDeviceId: String = "local"
)

@Serializable
data class UserProfile(
    val cefrLevel: String = "B1",
    val abilityTheta: Double = 0.0,
    val estimatedVocab: Int = 3800,
    val targetExam: String = "IELTS",
    val dailyNewGoal: Int = 10,
    val dailyReviewGoal: Int = 30,
    val desiredRetention: Double = 0.9,
    val knownWords: List<String> = emptyList(),
    val subscribedDecks: List<String> = emptyList(),
    val updatedAtMs: Long = 0L,
    val version: Long = 1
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
    val achievements: List<String> = emptyList(),
    val totalStudyMinutes: Int = 0,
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
    val lemma: String = "",
    val phonetic: String = "",
    val phoneticUk: String = "",
    val pos: String = "",
    val meaning: String = "",
    val meaningEn: String = "",
    val sentence: String = "",
    val sentenceZh: String = "",
    val etymology: String = "",
    val collocations: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val examTags: List<String> = emptyList(),
    val cefrLevel: String = "B2",
    val worthinessScore: Int = 80,
    val zoneTag: String = "golden_i1",
    val recommendReason: String = "",
    val sourceType: String = SourceTypes.SCREENSHOT,
    val sourceLabel: String = "",
    val sourceUrl: String = "",
    val timestampSec: Double = 0.0,
    val inVault: Boolean = false
)

@Serializable
data class MediaSegment(
    val start: Double = 0.0,
    val end: Double = 5.0,
    val en: String = "",
    val zh: String = ""
)

@Serializable
data class MediaSource(
    val id: String,
    val title: String,
    val sourceType: String = SourceTypes.WEB,
    val sourceUrl: String = "",
    val thumbnailUrl: String = "",
    val fullText: String = "",
    val segments: List<MediaSegment> = emptyList(),
    val worthyWords: List<CaptureCandidate> = emptyList(),
    val cefrAvg: String = "B2",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val deletedAtMs: Long? = null,
    val originDeviceId: String = "local"
)

@Serializable
data class WordbookWordDto(
    val word: String,
    val phonetic: String = "",
    val pos: String = "",
    val meaning: String = "",
    val sentence: String = "",
    val sentenceZh: String = "",
    val cefrLevel: String = "B2",
    val etymology: String = ""
)

@Serializable
data class WordbookDto(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val targetExam: String = "",
    val cefrRange: String = "",
    val color: String = "#7C96A8",
    val count: Int = 0,
    val words: List<WordbookWordDto> = emptyList()
)

@Serializable
data class DictEntryDto(
    val word: String,
    val lemma: String = "",
    val phonetic: String = "",
    val phoneticUk: String = "",
    val pos: String = "",
    val meaning: String = "",
    val meaningEn: String = "",
    val sentence: String = "",
    val sentenceZh: String = "",
    val etymology: String = "",
    val collocations: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val examTags: List<String> = emptyList(),
    val cefrLevel: String = "B2"
)

@Serializable
data class AssessmentItem(
    val id: String,
    val cefr: String = "B1",
    val theta_b: Double = 0.0,
    val a: Double = 1.3,
    val type: String = "vocab",
    val dimension: String = "breadth",
    val word: String,
    val prompt: String,
    val sentence: String = "",
    val options: List<String> = emptyList(),
    val answer: Int = 0
)

@Serializable
data class AssessmentAnswer(
    val questionId: String,
    val isCorrect: Boolean
)

@Serializable
data class AssessmentEvalRes(
    val theta: Double = 0.0,
    val se: Double = 0.35,
    val cefrLevel: String = "B1",
    val estimatedVocab: Int = 3800,
    val recommendedDeck: String = "cet4",
    val dimensions: Map<String, Int> = emptyMap(),
    val examReadiness: Map<String, String> = emptyMap(),
    val totalQuestions: Int = 0,
    val correctCount: Int = 0
)

@Serializable
data class AssessmentRecord(
    val id: String,
    val theta: Double = 0.0,
    val se: Double = 0.35,
    val cefrLevel: String = "B1",
    val estimatedVocab: Int = 3800,
    val recommendedDeck: String = "cet4",
    val dimensions: Map<String, Int> = emptyMap(),
    val examReadiness: Map<String, String> = emptyMap(),
    val totalQuestions: Int = 0,
    val correctCount: Int = 0,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val originDeviceId: String = "local"
)

@Serializable
data class SystemInfoRes(
    val version: String = "2.0.0",
    val lanIps: List<String> = emptyList(),
    val lanUrls: List<String> = emptyList(),
    val rapidocrReady: Boolean = false,
    val ttsReady: Boolean = true
)

@Serializable
data class OcrCaptureReq(
    val imageDataUrl: String,
    val sourceLabel: String = "截图 OCR",
    val userCefr: String = "B1",
    val targetExam: String = "IELTS",
    val knownWords: List<String> = emptyList(),
    val existingWords: List<String> = emptyList(),
    val filterMode: String = "i1",
    val maxItems: Int = 18,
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
    val subtitleText: String = "",
    val sourceType: String = SourceTypes.WEB,
    val userCefr: String = "B1",
    val targetExam: String = "IELTS",
    val knownWords: List<String> = emptyList(),
    val existingWords: List<String> = emptyList(),
    val filterMode: String = "i1",
    val maxItems: Int = 20,
    val byok: ByokSettings? = null
)

@Serializable
data class TextCaptureRes(
    val title: String = "",
    val sourceType: String = SourceTypes.WEB,
    val sourceUrl: String = "",
    val thumbnailUrl: String = "",
    val fullText: String = "",
    val segments: List<MediaSegment> = emptyList(),
    val candidates: List<CaptureCandidate> = emptyList(),
    val engine: String = "",
    val warning: String? = null
)

@Serializable
data class VaultSnapshot(
    val cards: List<VocabCard> = emptyList(),
    val dirtyCardIds: Set<String> = emptySet(),
    val reviewLogs: List<ReviewLog> = emptyList(),
    val dirtyLogIds: Set<String> = emptySet(),
    val profile: UserProfile = UserProfile(),
    val profileDirty: Boolean = false,
    val assessments: List<AssessmentRecord> = emptyList(),
    val mediaSources: List<MediaSource> = emptyList(),
    val discipline: DisciplineState = DisciplineState(),
    val disciplineDirty: Boolean = false,
    val serverUrl: String = "http://127.0.0.1:8787",
    val username: String = "",
    val accessToken: String = "",
    val cursor: Long = 0L,
    val autoSync: Boolean = true,
    val deviceId: String = "local-device",
    val byok: ByokSettings = ByokSettings(),
    val gistToken: String = "",
    val gistId: String = "",
    val webdavUrl: String = "",
    val webdavUser: String = "",
    val webdavPass: String = ""
)
