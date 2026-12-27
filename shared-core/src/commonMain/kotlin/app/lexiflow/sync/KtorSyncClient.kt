package app.lexiflow.sync

import app.lexiflow.core.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable data class AuthReq(val username: String, val password: String)
@Serializable data class AuthRes(val userId: String, val username: String, val accessToken: String)
@Serializable data class WordbooksRes(val wordbooks: List<WordbookDto> = emptyList())
@Serializable data class AssessmentBankRes(val items: List<AssessmentItem> = emptyList())
@Serializable data class AssessmentEvalReq(val responses: List<AssessmentAnswer> = emptyList())
@Serializable data class BuiltinMediaRes(val items: List<MediaSource> = emptyList())
@Serializable data class DictSearchRes(val results: List<DictEntryDto> = emptyList())
@Serializable data class AiChatMsg(val role: String, val content: String)
@Serializable data class AiChatReq(val byok: ByokSettings, val messages: List<AiChatMsg>, val temperature: Double = 0.3)
@Serializable data class AiChatRes(val content: String = "")
@Serializable data class GistSyncReq(val token: String, val gistId: String = "", val snapshot: JsonObject)
@Serializable data class GistSyncRes(val gistId: String = "", val message: String = "ok")
@Serializable data class WebDavSyncReq(val url: String, val username: String, val password: String, val snapshot: JsonObject)
@Serializable data class WebDavSyncRes(val message: String = "ok")

@Serializable data class SyncPullRes(
    val serverCursor: Long,
    val cards: List<VocabCard> = emptyList(),
    val reviewLogs: List<ReviewLog> = emptyList(),
    val profile: UserProfile? = null,
    val assessments: List<AssessmentRecord> = emptyList(),
    val mediaSources: List<MediaSource> = emptyList(),
    val discipline: DisciplineState? = null
)

@Serializable data class SyncPushReq(
    val deviceId: String,
    val clientCursor: Long,
    val dirtyCards: List<VocabCard> = emptyList(),
    val reviewLogs: List<ReviewLog> = emptyList(),
    val profile: UserProfile? = null,
    val assessments: List<AssessmentRecord> = emptyList(),
    val mediaSources: List<MediaSource> = emptyList(),
    val discipline: DisciplineState? = null
)

@Serializable data class SyncPushRes(
    val serverCursor: Long,
    val acceptedIds: List<String> = emptyList(),
    val conflicts: List<VocabCard> = emptyList()
)

class KtorSyncClient(private val baseUrl: String) {
    private val jsonCfg = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = HttpClient {
        install(ContentNegotiation) { json(jsonCfg) }
    }

    private fun root(): String = baseUrl.trim().trimEnd('/')

    suspend fun register(username: String, password: String): AuthRes =
        http.post("${root()}/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody(AuthReq(username, password))
        }.body()

    suspend fun login(username: String, password: String): AuthRes =
        http.post("${root()}/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(AuthReq(username, password))
        }.body()

    suspend fun pull(token: String, cursor: Long): SyncPullRes =
        http.get("${root()}/v1/sync/pull?cursor=$cursor") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }.body()

    suspend fun push(token: String, req: SyncPushReq): SyncPushRes =
        http.post("${root()}/v1/sync/push") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(req)
        }.body()

    suspend fun fetchWordbooks(): List<WordbookDto> =
        http.get("${root()}/v1/wordbooks").body<WordbooksRes>().wordbooks

    suspend fun fetchAssessmentBank(): List<AssessmentItem> =
        http.get("${root()}/v1/assessment/bank").body<AssessmentBankRes>().items

    suspend fun evaluateAssessment(responses: List<AssessmentAnswer>): AssessmentEvalRes =
        http.post("${root()}/v1/assessment/evaluate") {
            contentType(ContentType.Application.Json)
            setBody(AssessmentEvalReq(responses))
        }.body()

    suspend fun fetchBuiltinMedia(): List<MediaSource> =
        http.get("${root()}/v1/media/builtin").body<BuiltinMediaRes>().items

    suspend fun lookupWord(word: String): DictEntryDto =
        http.get("${root()}/v1/dictionary/lookup") {
            parameter("word", word)
        }.body()

    suspend fun searchDictionary(query: String, limit: Int = 12): List<DictEntryDto> =
        http.get("${root()}/v1/dictionary/search") {
            parameter("q", query)
            parameter("limit", limit)
        }.body<DictSearchRes>().results

    suspend fun fetchSystemInfo(): SystemInfoRes =
        http.get("${root()}/v1/system/info").body()

    suspend fun fetchTtsMp3Bytes(text: String, accent: String = "en-US", rate: Float = 1.0f): ByteArray =
        http.get("${root()}/v1/tts/speak") {
            parameter("text", text.take(400))
            parameter("accent", accent)
            parameter("rate", rate.coerceIn(0.6f, 1.6f))
        }.body()

    suspend fun aiChat(byok: ByokSettings, prompt: String): String =
        http.post("${root()}/v1/ai/chat") {
            contentType(ContentType.Application.Json)
            setBody(AiChatReq(byok, listOf(AiChatMsg("user", prompt))))
        }.body<AiChatRes>().content

    suspend fun syncGist(token: String, gistId: String, snapshotJson: JsonObject): GistSyncRes =
        http.post("${root()}/v1/cloud/gist") {
            contentType(ContentType.Application.Json)
            setBody(GistSyncReq(token, gistId, snapshotJson))
        }.body()

    suspend fun syncWebDav(url: String, username: String, password: String, snapshotJson: JsonObject): WebDavSyncRes =
        http.post("${root()}/v1/cloud/webdav") {
            contentType(ContentType.Application.Json)
            setBody(WebDavSyncReq(url, username, password, snapshotJson))
        }.body()

    suspend fun captureOcr(req: OcrCaptureReq): OcrCaptureRes {
        return try {
            http.post("${root()}/v1/capture/ocr") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }.body()
        } catch (err: Throwable) {
            val byok = req.byok
            if (byok != null && byok.baseUrl.isNotBlank() && byok.apiKey.isNotBlank()) {
                directByokVisionOcr(byok, req.imageDataUrl, req.sourceLabel)
            } else {
                throw err
            }
        }
    }

    suspend fun captureExtract(req: TextCaptureReq): TextCaptureRes =
        http.post("${root()}/v1/capture/extract") {
            contentType(ContentType.Application.Json)
            setBody(req)
        }.body()

    private suspend fun directByokVisionOcr(
        byok: ByokSettings,
        imageDataUrl: String,
        sourceLabel: String
    ): OcrCaptureRes {
        val payload = buildJsonObject {
            put("model", byok.model.ifBlank { "gpt-4o-mini" })
            put("temperature", 0.2)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "text")
                            put("text", "Extract 4 to 10 valuable English vocabulary words from this image for a Chinese learner. Return ONLY a JSON array with keys: word, phonetic, meaning, sentence, sentenceZh.")
                        }
                        addJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") { put("url", imageDataUrl) }
                        }
                    }
                }
            }
        }
        val rawText: String = http.post("${byok.baseUrl.trimEnd('/')}/chat/completions") {
            header(HttpHeaders.Authorization, "Bearer ${byok.apiKey}")
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.body()
        val parsed = jsonCfg.parseToJsonElement(rawText).jsonObject
        val content = parsed["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content.orEmpty()
        val start = content.indexOf('[')
        val end = content.lastIndexOf(']')
        if (start < 0 || end <= start) return OcrCaptureRes(recognizedText = content, engine = "byok-vision-direct")
        val arr = jsonCfg.decodeFromString<List<CaptureCandidate>>(content.substring(start, end + 1))
            .map { it.copy(sourceType = SourceTypes.SCREENSHOT, sourceLabel = sourceLabel) }
        return OcrCaptureRes(recognizedText = content, candidates = arr, engine = "byok-vision-direct")
    }
}
