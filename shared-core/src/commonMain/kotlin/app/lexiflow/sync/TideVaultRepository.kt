package app.lexiflow.sync

import app.lexiflow.core.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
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
                val loaded = json.decodeFromString<VaultSnapshot>(storageFile.readText())
                if (loaded.mediaSources.isEmpty()) {
                    return loaded.copy(mediaSources = BuiltinCatalog.offlineMediaSources)
                }
                return loaded
            }
        }
        val now = System.currentTimeMillis()
        return VaultSnapshot(
            cards = BuiltinCatalog.initialSeedCards(now, defaultDeviceId),
            mediaSources = BuiltinCatalog.offlineMediaSources,
            profile = UserProfile(updatedAtMs = now),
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

    fun snapshotAsJsonObject(): JsonObject =
        json.parseToJsonElement(json.encodeToString(snapshot)).jsonObject

    fun activeCards(): List<VocabCard> = snapshot.cards.filter { it.deletedAtMs == null }

    fun dueCards(nowMs: Long = System.currentTimeMillis()): List<VocabCard> =
        activeCards().filter { it.dueAtMs <= nowMs }.sortedBy { it.dueAtMs }

    fun updateSettings(serverUrl: String, byok: ByokSettings, autoSync: Boolean = snapshot.autoSync) {
        snapshot = snapshot.copy(serverUrl = serverUrl.trim(), byok = byok, autoSync = autoSync)
        persist()
    }

    fun updateCloudCredentials(
        gistToken: String = snapshot.gistToken,
        gistId: String = snapshot.gistId,
        webdavUrl: String = snapshot.webdavUrl,
        webdavUser: String = snapshot.webdavUser,
        webdavPass: String = snapshot.webdavPass
    ) {
        snapshot = snapshot.copy(
            gistToken = gistToken,
            gistId = gistId,
            webdavUrl = webdavUrl,
            webdavUser = webdavUser,
            webdavPass = webdavPass
        )
        persist()
    }

    fun rateCard(
        card: VocabCard,
        rating: Int,
        nowMs: Long = System.currentTimeMillis(),
        mode: String = "card",
        elapsedMs: Long = 0L
    ): String? {
        val retBefore = FsrsEngine.retrievability(card, nowMs)
        val updatedCard = FsrsEngine.schedule(card, rating, nowMs, snapshot.deviceId)
        val outcome = DisciplineEngine.applyReview(snapshot.discipline, card.word, rating, nowMs)
        val newLog = ReviewLog(
            id = "log_${snapshot.deviceId}_${nowMs}_${card.id.takeLast(4)}",
            cardId = card.id,
            rating = rating,
            mode = mode,
            elapsedMs = elapsedMs,
            stabilityBefore = card.stability,
            stabilityAfter = updatedCard.stability,
            difficultyAfter = updatedCard.difficulty,
            retrievability = retBefore,
            reviewedAtMs = nowMs,
            originDeviceId = snapshot.deviceId
        )
        val nextCards = snapshot.cards.map { if (it.id == updatedCard.id) updatedCard else it }
        val nextLogs = (snapshot.reviewLogs + newLog).takeLast(800)
        snapshot = snapshot.copy(
            cards = nextCards,
            dirtyCardIds = snapshot.dirtyCardIds + updatedCard.id,
            reviewLogs = nextLogs,
            dirtyLogIds = snapshot.dirtyLogIds + newLog.id,
            discipline = outcome.state,
            disciplineDirty = true
        )
        persist()
        return outcome.message
    }

    fun importCandidates(items: List<CaptureCandidate>, nowMs: Long = System.currentTimeMillis()): Int {
        val existingWords = activeCards().map { it.word.lowercase() }.toMutableSet()
        val knownWords = snapshot.profile.knownWords.map { it.lowercase() }.toSet()
        val added = mutableListOf<VocabCard>()
        items.forEachIndexed { idx, c ->
            val w = c.word.trim()
            val low = w.lowercase()
            if (w.isEmpty() || low in knownWords || !existingWords.add(low)) return@forEachIndexed
            added += VocabCard(
                id = "${snapshot.deviceId}_${nowMs}_$idx",
                word = w,
                lemma = c.lemma.ifBlank { low },
                phonetic = c.phonetic,
                phoneticUk = c.phoneticUk,
                pos = c.pos,
                meaning = c.meaning.ifBlank { "已提取语境词条" },
                meaningEn = c.meaningEn,
                sentence = c.sentence,
                sentenceZh = c.sentenceZh,
                etymology = c.etymology,
                collocations = c.collocations,
                synonyms = c.synonyms,
                examTags = c.examTags,
                cefrLevel = c.cefrLevel.ifBlank { "B2" },
                deckId = if (c.sourceType == SourceTypes.WORDBOOK) c.sourceLabel else "custom",
                sourceType = c.sourceType.lowercase(),
                sourceLabel = c.sourceLabel,
                sourceUrl = c.sourceUrl,
                timestampSec = c.timestampSec,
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

    fun toggleStar(cardId: String, nowMs: Long = System.currentTimeMillis()) {
        snapshot = snapshot.copy(
            cards = snapshot.cards.map {
                if (it.id == cardId) it.copy(starred = !it.starred, updatedAtMs = nowMs, version = it.version + 1)
                else it
            },
            dirtyCardIds = snapshot.dirtyCardIds + cardId
        )
        persist()
    }

    fun markKnownWord(word: String, nowMs: Long = System.currentTimeMillis()) {
        val low = word.trim().lowercase()
        if (low.isEmpty()) return
        val markedIds = snapshot.cards.filter { it.word.lowercase() == low }.map { it.id }
        val nextKnown = (snapshot.profile.knownWords + low).distinct()
        snapshot = snapshot.copy(
            cards = snapshot.cards.map {
                if (it.word.lowercase() == low) it.copy(deletedAtMs = nowMs, updatedAtMs = nowMs, version = it.version + 1, originDeviceId = snapshot.deviceId)
                else it
            },
            dirtyCardIds = snapshot.dirtyCardIds + markedIds,
            profile = snapshot.profile.copy(knownWords = nextKnown, updatedAtMs = nowMs, version = snapshot.profile.version + 1),
            profileDirty = true
        )
        persist()
    }

    fun pullAheadDueCards(count: Int = 5, nowMs: Long = System.currentTimeMillis()): Int {
        val upcoming = activeCards().filter { it.dueAtMs > nowMs }.sortedBy { it.dueAtMs }.take(count)
        if (upcoming.isEmpty()) return 0
        val ids = upcoming.map { it.id }.toSet()
        snapshot = snapshot.copy(
            cards = snapshot.cards.map {
                if (it.id in ids) it.copy(dueAtMs = nowMs - 1000L, updatedAtMs = nowMs, version = it.version + 1)
                else it
            },
            dirtyCardIds = snapshot.dirtyCardIds + ids
        )
        persist()
        return ids.size
    }

    fun recordAssessment(record: AssessmentRecord, applyToProfile: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val nextProfile = if (applyToProfile) {
            snapshot.profile.copy(
                cefrLevel = record.cefrLevel,
                abilityTheta = record.theta,
                estimatedVocab = record.estimatedVocab,
                updatedAtMs = nowMs,
                version = snapshot.profile.version + 1
            )
        } else snapshot.profile
        snapshot = snapshot.copy(
            profile = nextProfile,
            profileDirty = applyToProfile || snapshot.profileDirty,
            assessments = (snapshot.assessments + record).takeLast(30)
        )
        persist()
    }

    fun upsertMediaSource(media: MediaSource) {
        snapshot = snapshot.copy(
            mediaSources = listOf(media) + snapshot.mediaSources.filterNot { it.id == media.id }
        )
        persist()
    }

    fun updateProfile(transform: (UserProfile) -> UserProfile) {
        val now = System.currentTimeMillis()
        val next = transform(snapshot.profile).let {
            it.copy(updatedAtMs = now, version = it.version + 1)
        }
        snapshot = snapshot.copy(profile = next, profileDirty = true)
        persist()
    }

    fun updateDiscipline(transform: (DisciplineState) -> DisciplineState) {
        val now = System.currentTimeMillis()
        val next = transform(snapshot.discipline).let {
            it.copy(updatedAtMs = now, version = it.version + 1)
        }
        snapshot = snapshot.copy(discipline = next, disciplineDirty = true)
        persist()
    }

    fun buyShopItem(item: String): Pair<Boolean, String> {
        val d = snapshot.discipline
        val now = System.currentTimeMillis()
        return when (item) {
            "shield" -> {
                if (d.coins < 100) false to "贝币不足（需要 100 贝币）"
                else {
                    updateDiscipline { it.copy(coins = it.coins - 100, shields = it.shields + 1) }
                    true to "已兑换 1 张潮汐护盾！"
                }
            }
            "heal" -> {
                if (d.coins < 60) false to "贝币不足（需要 60 贝币）"
                else {
                    updateDiscipline { it.copy(coins = it.coins - 60, hp = minOf(it.maxHp, it.hp + 40), penaltyActive = false, penaltyDone = 0) }
                    true to "已补给 +40% 潮位！"
                }
            }
            else -> {
                updateDiscipline { it.copy(theme = item, unlockedThemes = (it.unlockedThemes + item).distinct(), updatedAtMs = now) }
                true to "已切换建筑主题"
            }
        }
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
            profileDirty = true,
            disciplineDirty = true
        )
        persist()
        return auth
    }

    fun logout() {
        snapshot = snapshot.copy(accessToken = "", cursor = 0L)
        persist()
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

            var mergedProfile = snapshot.profile
            var profileDirty = snapshot.profileDirty
            val rp = pullRes.profile
            if (rp != null && rp.updatedAtMs > mergedProfile.updatedAtMs) {
                mergedProfile = rp
                profileDirty = false
            }

            val logMap = snapshot.reviewLogs.associateBy { it.id }.toMutableMap()
            pullRes.reviewLogs.forEach { logMap[it.id] = it }
            val mergedLogs = logMap.values.sortedBy { it.reviewedAtMs }.takeLast(800)

            val mediaMap = snapshot.mediaSources.associateBy { it.id }.toMutableMap()
            pullRes.mediaSources.forEach { rm ->
                val lm = mediaMap[rm.id]
                if (lm == null || rm.updatedAtMs >= lm.updatedAtMs) mediaMap[rm.id] = rm
            }

            val assessMap = snapshot.assessments.associateBy { it.id }.toMutableMap()
            pullRes.assessments.forEach { assessMap[it.id] = it }

            val dirtyToPush = remainingDirty.mapNotNull { cardMap[it] }
            val logsToPush = snapshot.reviewLogs.filter { it.id in snapshot.dirtyLogIds }

            val pushRes = client.push(
                token,
                SyncPushReq(
                    deviceId = snapshot.deviceId,
                    clientCursor = snapshot.cursor,
                    dirtyCards = dirtyToPush,
                    reviewLogs = logsToPush,
                    profile = if (profileDirty) mergedProfile else null,
                    assessments = assessMap.values.sortedBy { it.createdAtMs }.takeLast(10),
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

            val finalCards = cardMap.values.filter { !(it.deletedAtMs != null && !remainingDirty.contains(it.id)) }
            val nextCursor = maxOf(pullRes.serverCursor, pushRes.serverCursor)
            snapshot = snapshot.copy(
                cards = finalCards,
                dirtyCardIds = remainingDirty,
                reviewLogs = mergedLogs,
                dirtyLogIds = emptySet(),
                profile = mergedProfile,
                profileDirty = false,
                assessments = assessMap.values.sortedBy { it.createdAtMs }.takeLast(30),
                mediaSources = mediaMap.values.filter { it.deletedAtMs == null },
                discipline = mergedDisc,
                disciplineDirty = false,
                cursor = nextCursor
            )
            persist()
            pushRes
        }
    }
}
