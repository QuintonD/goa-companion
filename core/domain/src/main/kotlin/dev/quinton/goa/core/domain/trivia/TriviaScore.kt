package dev.quinton.goa.core.domain.trivia

import kotlinx.serialization.Serializable

/**
 * A round's points (ADR-091): every right answer is worth [BASE] times the combo, which climbs a step
 * for every [STEP] right answers in a row and falls back to 1 on a miss, plus a little for a quick
 * answer. Points are the round's own game: the leaderboard still ranks a Challenge by right answers
 * and answer time (ADR-032), never by points.
 */
object TriviaScore {
    const val BASE = 100
    const val STEP = 3
    const val MAX_COMBO = 5
    private const val QUICK_MS = 2_500L
    private const val BRISK_MS = 5_000L
    private const val QUICK_BONUS = 50
    private const val BRISK_BONUS = 20

    /** The multiplier of the answer that makes the run [streak] long (1 = the first right answer). */
    fun combo(streak: Int): Int = (1 + streak.coerceAtLeast(0) / STEP).coerceAtMost(MAX_COMBO)

    /** Right answers in a row still needed for the next combo step, or 0 at the top. */
    fun toNextCombo(streak: Int): Int = if (combo(streak) >= MAX_COMBO) 0 else STEP - streak.coerceAtLeast(0) % STEP

    fun speedBonus(answerMillis: Long?): Int = when {
        answerMillis == null || answerMillis < 0 -> 0
        answerMillis < QUICK_MS -> QUICK_BONUS
        answerMillis < BRISK_MS -> BRISK_BONUS
        else -> 0
    }

    /** Points for the right answer that makes the run [streak] long, given in [answerMillis]. */
    fun points(streak: Int, answerMillis: Long? = null): Int = BASE * combo(streak) + speedBonus(answerMillis)
}

/**
 * This device's trivia habit and records (ADR-091), next to its mastery: right answers on [day] (a
 * local calendar day as days since the epoch), the run of days the goal was met, and the best
 * Survival run. Like mastery it is the phone's own: not synced, not in the backup file.
 */
@Serializable
data class TriviaStats(
    val day: Int = 0,
    val right: Int = 0,
    /** Days in a row the goal was met, up to and including [goalDay]. */
    val streak: Int = 0,
    /** The last day the goal was met; -1 = never. */
    val goalDay: Int = -1,
    val bestSurvivalScore: Int = 0,
    val bestSurvivalRight: Int = 0,
)

/** The day's goal as the home shows it. */
data class DailyGoal(val right: Int, val goal: Int, val streak: Int) {
    val met: Boolean get() = right >= goal
}

object TriviaDaily {
    /** Right answers a day that keep the streak going. */
    const val GOAL = 20

    /** [stats] after [right] more right answers on [today]. */
    fun add(stats: TriviaStats, today: Int, right: Int): TriviaStats {
        val base = if (stats.day == today) stats else stats.copy(day = today, right = 0)
        val total = base.right + right.coerceAtLeast(0)
        return if (total >= GOAL && base.goalDay != today) {
            base.copy(right = total, goalDay = today, streak = if (base.goalDay == today - 1) base.streak + 1 else 1)
        } else {
            base.copy(right = total)
        }
    }

    /** The goal on [today]: a streak still counts on the day after it was last met, then it is over. */
    fun view(stats: TriviaStats, today: Int): DailyGoal = DailyGoal(
        right = if (stats.day == today) stats.right else 0,
        goal = GOAL,
        streak = if (stats.goalDay >= today - 1) stats.streak else 0,
    )

    /** [stats] with a Survival run of [score] points and [right] answers counted in. */
    fun survival(stats: TriviaStats, score: Int, right: Int): TriviaStats = stats.copy(
        bestSurvivalScore = maxOf(stats.bestSurvivalScore, score),
        bestSurvivalRight = maxOf(stats.bestSurvivalRight, right),
    )
}

/** How far a hero's deck is learned, as the medal on its row (ADR-091). */
enum class HeroMedal {
    NONE,
    BRONZE,
    SILVER,
    GOLD,
    ;

    companion object {
        private const val BRONZE_SHARE = 0.25
        private const val SILVER_SHARE = 0.6

        fun of(summary: MasterySummary): HeroMedal = when {
            summary.total == 0 || summary.mastered == 0 -> NONE
            summary.mastered >= summary.total -> GOLD
            summary.mastered >= summary.total * SILVER_SHARE -> SILVER
            summary.mastered >= summary.total * BRONZE_SHARE -> BRONZE
            else -> NONE
        }
    }
}
