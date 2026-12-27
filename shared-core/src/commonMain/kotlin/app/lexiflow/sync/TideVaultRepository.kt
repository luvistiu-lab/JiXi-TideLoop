package app.lexiflow.sync

import app.lexiflow.core.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class TideVaultRepository(
    private val storageFile: File,
    defaultDeviceId: String
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val syncMutex = Mutex()
    var snapshot: VaultSnapshot = loadSnapshot(defaultDeviceId)
        private set

    private fun loadSnapshot(defaultDeviceId: String): VaultSnapshot {
        if (storageFile.exists()) {
            runCatching {
                return json.decodeFromString<VaultSnapshot>(storageFile.readText())
            }
        }
        val now = System.currentTimeMillis()
        val seed = listOf(
            VocabCard(
                id = "seed-tideloop-1",
                word = "resilient",
                phonetic = "/rɪˈzɪliənt/",
                meaning = "有韧性的；能迅速恢复的",
                sentence = "Resilient learners treat lapses as memory curve signals, not failure.",
                sentenceZh = "有韧性的学习者把遗忘当作记忆曲线信号，而非失败。",
                cefrLevel = "C1",
                sourceType = SourceTypes.MANUAL,
                sourceLabel = "记汐 TideLoop 核心",
                dueAtMs = now - 1000L,
                lastReviewedAtMs = now,
                createdAtMs = now,
                updatedAtMs = now,
                originDeviceId = defaultDeviceId
            )
        )
        return VaultSnapshot(
            cards = seed,
            discipline = DisciplineState(updatedAtMs = now),
            deviceId = defaultDeviceId
        )
    }

    private fun persist() {
        runCatching {
            storageFile.parentFile?.mkdirs()
            storageFile.writeText(json.encodeToString(snapshot))
        }
    }

    fun activeCards(): List<VocabCard> = snapshot.cards.filter { it.deletedAtMs == null }

    fun dueCards(nowMs: Long = System.currentTimeMillis()): List<VocabCard> =
        activeCards().filter { it.dueAtMs <= nowMs }.sortedBy { it.dueAtMs }

    fun updateSettings(serverUrl: String, byok: ByokSettings) {
        snapshot = snapshot.copy(serverUrl = serverUrl.trim(), byok = byok)
        persist()
    }

    fun rateCard(card: VocabCard, rating: Int, nowMs: Long = System.currentTimeMillis()): String? {
        val updatedCard = FsrsEngine.schedule(card, rating, nowMs, snapshot.deviceId)
        val outcome = DisciplineEngine.applyReview(snapshot.discipline, card.word, rating, nowMs)
        val nextCards = snapshot.cards.map { if (it.id == updatedCard.id) updatedCard else it }
        snapshot = snapshot.copy(
            cards = nextCards,
            dirtyCardIds = snapshot.dirtyCardIds + updatedCard.id,
            discipline = outcome.state,
            disciplineDirty = true
        )
        persist()
        return outcome.message
    }

    fun importCandidates(items: List<CaptureCandidate>, nowMs: Long = System.currentTimeMillis()): Int {
        val existingWords = activeCards().map { it.word.lowercase() }.toMutableSet()
        val added = mutableListOf<VocabCard>()
        items.forEachIndexed { idx, c ->
            val w = c.word.trim()
            if (w.isEmpty() || !existingWords.add(w.lowercase())) return@forEachIndexed
            added += VocabCard(
                id = "${snapshot.deviceId}_${nowMs}_$idx",
                word = w,
                phonetic = c.phonetic,
                meaning = c.meaning.ifBlank { "已提取语境词条" },
                sentence = c.sentence,
                sentenceZh = c.sentenceZh,
                cefrLevel = c.cefrLevel.ifBlank { "B2" },
                sourceType = c.sourceType.lowercase(),
                sourceLabel = c.sourceLabel,
                sourceUrl = c.sourceUrl,
                dueAtMs = nowMs - 1000L,
                lastReviewedAtMs = nowMs,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                version = 1L,
                originDeviceId = snapshot.deviceId
            )
        }
        if (added.isNotEmpty()) {
            snapshot = snapshot.copy(
                cards = added + snapshot.cards,
                dirtyCardIds = snapshot.dirtyCardIds + added.map { it.id },
                discipline = snapshot.discipline.copy(
                    coins = snapshot.discipline.coins + added.size * 2,
                    updatedAtMs = nowMs,
                    version = snapshot.discipline.version + 1
                ),
                disciplineDirty = true
            )
            persist()
        }
        return added.size
    }

    fun deleteCard(cardId: String, nowMs: Long = System.currentTimeMillis()) {
        val target = snapshot.cards.firstOrNull { it.id == cardId } ?: return
        val tombstone = target.copy(
            deletedAtMs = nowMs,
            updatedAtMs = nowMs,
            version = target.version + 1,
            originDeviceId = snapshot.deviceId
        )
        snapshot = snapshot.copy(
            cards = snapshot.cards.map { if (it.id == cardId) tombstone else it },
            dirtyCardIds = snapshot.dirtyCardIds + cardId
        )
        persist()
    }

    suspend fun authenticate(isRegister: Boolean, serverUrl: String, username: String, password: String): AuthRes {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        val client = KtorSyncClient(cleanUrl)
        val auth = if (isRegister) client.register(username.trim(), password) else client.login(username.trim(), password)
        snapshot = snapshot.copy(
            serverUrl = cleanUrl,
            username = auth.username,
            accessToken = auth.accessToken,
            cursor = 0L,
            dirtyCardIds = snapshot.cards.map { it.id }.toSet(),
            disciplineDirty = true
        )
        persist()
        return auth
    }

    suspend fun syncIncremental(): Result<SyncPushRes> = syncMutex.withLock {
        val token = snapshot.accessToken
        if (token.isBlank()) return Result.failure(IllegalStateException("尚未登录云同步账号"))
        return runCatching {
            val client = KtorSyncClient(snapshot.serverUrl)
            val pullRes = client.pull(token, snapshot.cursor)

            // LWW + Version + Tombstone Merge
            val cardMap = snapshot.cards.associateBy { it.id }.toMutableMap()
            val remainingDirty = snapshot.dirtyCardIds.toMutableSet()
            for (rc in pullRes.cards) {
                val lc = cardMap[rc.id]
                val remoteWins = lc == null ||
                    rc.updatedAtMs > lc.updatedAtMs ||
                    (rc.updatedAtMs == lc.updatedAtMs && rc.version >= lc.version)
                if (remoteWins) {
                    cardMap[rc.id] = rc
                    remainingDirty.remove(rc.id)
                }
            }

            var mergedDisc = snapshot.discipline
            var discDirty = snapshot.disciplineDirty
            val rd = pullRes.discipline
            if (rd != null && rd.updatedAtMs > mergedDisc.updatedAtMs) {
                mergedDisc = rd
                discDirty = false
            }

            val dirtyToPush = remainingDirty.mapNotNull { cardMap[it] }
            val pushRes = client.push(
                token,
                SyncPushReq(
                    deviceId = snapshot.deviceId,
                    clientCursor = snapshot.cursor,
                    dirtyCards = dirtyToPush,
                    discipline = if (discDirty) mergedDisc else null
                )
            )

            for (acc in pushRes.acceptedIds) {
                remainingDirty.remove(acc)
            }
            for (sc in pushRes.conflicts) {
                cardMap[sc.id] = sc
                remainingDirty.remove(sc.id)
            }

            // Purge locally accepted tombstones from active list
            val finalCards = cardMap.values.filter { !(it.deletedAtMs != null && !remainingDirty.contains(it.id)) }
            val nextCursor = maxOf(pullRes.serverCursor, pushRes.serverCursor)
            snapshot = snapshot.copy(
                cards = finalCards,
                dirtyCardIds = remainingDirty,
                discipline = mergedDisc,
                disciplineDirty = false,
                cursor = nextCursor
            )
            persist()
            pushRes
        }
    }
}
