package app.lexiflow.core

import app.lexiflow.sync.TideVaultRepository
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoreTests {
    @Test
    fun fsrs5AndTideDisciplineWorkEndToEnd() {
        val tmp = File.createTempFile("tideloop-test-", ".json").apply { delete() }
        val repo = TideVaultRepository(tmp, "test-win")
        val initial = repo.dueCards().first()
        val msg = repo.rateCard(initial, 3, System.currentTimeMillis())
        val updated = repo.activeCards().first { it.id == initial.id }
        assertEquals(1, updated.reps)
        assertTrue(updated.stability >= 1.0)
        assertTrue(repo.snapshot.dirtyCardIds.contains(initial.id))
        assertEquals(206, repo.snapshot.discipline.coins)
        assertEquals("平潮稳进", DisciplineEngine.tideStatusLabel(repo.snapshot.discipline.copy(hp = 50)))
        assertEquals(null, msg)
        tmp.delete()
    }

    @Test
    fun tombstoneDeletionMarksCardDirtyWithDeletedTimestamp() {
        val tmp = File.createTempFile("tideloop-del-", ".json").apply { delete() }
        val repo = TideVaultRepository(tmp, "test-win")
        val id = repo.activeCards().first().id
        repo.deleteCard(id, 123456789L)
        assertTrue(repo.activeCards().none { it.id == id })
        val tomb = repo.snapshot.cards.first { it.id == id }
        assertEquals(123456789L, tomb.deletedAtMs)
        assertTrue(repo.snapshot.dirtyCardIds.contains(id))
        tmp.delete()
    }
}
