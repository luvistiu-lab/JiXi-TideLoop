package app.lexiflow.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object FsrsEngine {
    const val DAY_MS = 86_400_000L
    private const val DECAY = -0.5
    private const val FACTOR = 19.0 / 81.0
    private val W = doubleArrayOf(
        0.40255, 1.18385, 3.173, 15.69105,
        7.1949, 0.5345, 1.4604, 0.0046,
        1.54575, 0.1192, 1.01925, 1.9395,
        0.11, 0.29605, 2.2698, 0.2315,
        2.9898, 0.51655, 0.6621
    )

    fun retrievability(card: VocabCard, nowMs: Long): Double {
        if (card.reps <= 0) return 1.0
        val elapsedDays = max(0.0, (nowMs - card.lastReviewedAtMs).toDouble() / DAY_MS)
        val s = max(0.3, card.stability)
        return (1.0 + FACTOR * elapsedDays / s).pow(DECAY)
    }

    private fun nextIntervalDays(stability: Double, desiredRetention: Double = 0.9): Double {
        val r = desiredRetention.coerceIn(0.7, 0.98)
        val ivl = (stability / FACTOR) * (r.pow(1.0 / DECAY) - 1.0)
        return max(0.007, ivl)
    }

    fun previewIntervalDays(card: VocabCard, rating: Int, nowMs: Long = System.currentTimeMillis()): Double {
        val r = rating.coerceIn(1, 4)
        if (card.reps == 0 || card.fsrsState == "new") {
            val s0 = max(0.1, W[r - 1])
            return when (r) {
                1 -> 10.0 / 1440.0
                2 -> 0.5
                3 -> nextIntervalDays(s0)
                else -> max(2.0, nextIntervalDays(s0))
            }
        }
        val ret = retrievability(card, nowMs)
        val s = max(0.3, card.stability)
        val d = card.difficulty.coerceIn(1.0, 10.0)
        return when (r) {
            1 -> 10.0 / 1440.0
            else -> {
                val hardPenalty = if (r == 2) W[15] else 1.0
                val easyBonus = if (r == 4) W[16] else 1.0
                val growth = exp(W[8]) * (11.0 - d) * s.pow(-W[9]) * (exp((1.0 - ret) * W[10]) - 1.0) * hardPenalty * easyBonus
                val nextS = max(0.15, s * (1.0 + growth))
                max(if (r == 2) 0.25 else 1.0, nextIntervalDays(nextS))
            }
        }
    }

    fun formatInterval(days: Double): String {
        if (days < 1.0 / 24.0) return "${max(1, (days * 1440).toInt())} 分钟"
        if (days < 1.0) return "${max(1, (days * 24).toInt())} 小时"
        val rounded = (days * 10).toInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()} 天" else "$rounded 天"
    }

    fun schedule(card: VocabCard, rating: Int, nowMs: Long, deviceId: String): VocabCard {
        val r = rating.coerceIn(1, 4)
        val nextDays = previewIntervalDays(card, r, nowMs)
        val dueAt = nowMs + (nextDays * DAY_MS).toLong()
        return if (r == 1) {
            val ret = retrievability(card, nowMs)
            val newS = (W[11] * card.difficulty.coerceIn(1.0, 10.0).pow(-W[12]) * ((card.stability + 1.0).pow(W[13]) - 1.0) * exp((1.0 - ret) * W[14]))
                .coerceIn(0.2, max(0.3, card.stability * 0.85))
            card.copy(
                fsrsState = "relearning",
                stability = newS,
                difficulty = min(10.0, card.difficulty + 0.85),
                reps = card.reps + 1,
                lapses = card.lapses + 1,
                lastReviewedAtMs = nowMs,
                dueAtMs = dueAt,
                updatedAtMs = nowMs,
                version = card.version + 1,
                originDeviceId = deviceId
            )
        } else {
            val delta = when (r) { 2 -> 0.25; 4 -> -0.45; else -> -0.1 }
            val newS = if (card.reps == 0) max(0.4, W[r - 1]) else max(0.8, nextDays * 0.43 + card.stability * 0.57)
            card.copy(
                fsrsState = if (r == 2 && card.reps == 0) "learning" else "review",
                stability = max(0.5, newS),
                difficulty = max(1.0, min(10.0, card.difficulty + delta)),
                reps = card.reps + 1,
                lastReviewedAtMs = nowMs,
                dueAtMs = dueAt,
                updatedAtMs = nowMs,
                version = card.version + 1,
                originDeviceId = deviceId
            )
        }
    }
}
