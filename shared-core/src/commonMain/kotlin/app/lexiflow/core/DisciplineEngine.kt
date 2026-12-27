package app.lexiflow.core

import kotlin.math.max
import kotlin.math.min

data class DisciplineOutcome(val state: DisciplineState, val message: String? = null)

object DisciplineEngine {
    fun tideStatusLabel(state: DisciplineState): String {
        val pct = (state.hp * 100) / max(1, state.maxHp)
        return when {
            state.penaltyActive || pct <= 0 -> "退潮搁浅 · 债务锁定"
            pct < 35 -> "退潮预警"
            pct < 75 -> "平潮稳进"
            else -> "满潮澎湃"
        }
    }

    fun applyReview(state: DisciplineState, word: String, rating: Int, nowMs: Long): DisciplineOutcome {
        if (rating == 1) {
            val tideDrop = when (state.contract) {
                ContractModes.STRICT -> 20
                ContractModes.STANDARD -> 10
                else -> 0
            }
            val coinLoss = if (state.contract == ContractModes.STRICT) 15 else 0
            val nextHp = max(0, state.hp - tideDrop)
            val lock = nextHp == 0 && state.contract != ContractModes.GENTLE
            return DisciplineOutcome(
                state.copy(
                    hp = nextHp,
                    coins = max(0, state.coins - coinLoss),
                    consecutiveGood = 0,
                    penaltyActive = state.penaltyActive || lock,
                    penaltyDone = if (lock) 0 else state.penaltyDone,
                    updatedAtMs = nowMs,
                    version = state.version + 1
                ),
                if (lock) "潮位退至礁石线！完成 3 次涨潮复习即可清偿记忆债务"
                else if (tideDrop > 0) "遗忘「$word」触发退潮：-$tideDrop% 潮位"
                else null
            )
        }

        val coinGain = when (rating) { 4 -> 10; 3 -> 6; else -> 3 }
        val combo = state.consecutiveGood + 1
        val reviewed = state.reviewedToday + 1
        var hp = if (combo % 3 == 0) min(state.maxHp, state.hp + 5) else state.hp
        var coins = state.coins + coinGain
        var penaltyActive = state.penaltyActive
        var penaltyDone = state.penaltyDone
        var msg: String? = if (combo % 3 == 0) "3 连击涨潮！+5% 潮位 · +$coinGain 潮汐贝币" else null

        if (reviewed == state.dailyGoal) {
            coins += 50
            msg = "达成今日 ${state.dailyGoal} 词满潮目标，额外奖励 +50 潮汐贝币"
        }
        if (penaltyActive) {
            penaltyDone += 1
            if (penaltyDone >= 3) {
                penaltyActive = false
                hp = max(hp, 50)
                msg = "完成 3 次涨潮复习，记忆债务已清偿，潮位回升至 50%"
            }
        }
        return DisciplineOutcome(
            state.copy(
                hp = hp,
                coins = coins,
                reviewedToday = reviewed,
                consecutiveGood = combo,
                penaltyActive = penaltyActive,
                penaltyDone = penaltyDone,
                updatedAtMs = nowMs,
                version = state.version + 1
            ),
            msg
        )
    }
}
