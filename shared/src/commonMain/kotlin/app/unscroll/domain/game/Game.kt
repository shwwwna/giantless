package app.unscroll.domain.game

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Bonus(val xp: Int, val coins: Int)

data class BreakOption(val minutes: Int, val cost: Int)

/** All tunable numbers in one place. */
object GameRules {
    const val GOAL_MET_XP = 50
    const val MAX_UNDER_GOAL_XP = 100 // +1 XP per minute under goal, capped
    const val GOAL_MET_COINS = 10
    const val MAX_UNDER_GOAL_COINS = 10 // +1 coin per 10 minutes under goal, capped

    const val START_LIVES = 2
    const val MAX_LIVES = 3
    const val DAYS_PER_LIFE = 7

    val STREAK_MILESTONES: Map<Int, Bonus> = mapOf(
        3 to Bonus(30, 5),
        7 to Bonus(100, 25),
        14 to Bonus(150, 30),
        30 to Bonus(300, 60),
        60 to Bonus(500, 100),
        100 to Bonus(1000, 200),
        365 to Bonus(3000, 500),
    )

    val TIER_PROMOTION = Bonus(150, 30)

    const val RESIST_COINS = 1
    const val MAX_RESIST_COINS_PER_DAY = 5

    val BREAK_OPTIONS = listOf(BreakOption(5, 10), BreakOption(15, 25))

    fun sessionXp(minutes: Int, strict: Boolean): Int =
        (max(5, minutes / 2) * (if (strict) 1.5 else 1.0)).roundToInt()

    fun sessionCoins(minutes: Int, strict: Boolean): Int =
        max(1, minutes / 10) + (if (strict) 1 else 0)
}

data class LevelProgress(val level: Int, val intoLevel: Long, val levelSize: Long) {
    val fraction: Float get() = if (levelSize <= 0) 0f else (intoLevel.toFloat() / levelSize).coerceIn(0f, 1f)
}

object Levels {
    /** Total XP needed to reach [level]: L1 = 0, L2 = 100, L3 = 300, L4 = 600, L5 = 1000 ... */
    fun xpForLevel(level: Int): Long = 50L * level * (level - 1)

    fun levelFor(xp: Long): Int {
        var l = 1
        while (xpForLevel(l + 1) <= xp) l++
        return l
    }

    fun progress(xp: Long): LevelProgress {
        val l = levelFor(xp)
        val base = xpForLevel(l)
        return LevelProgress(l, xp - base, xpForLevel(l + 1) - base)
    }
}

enum class Tier(val title: String) {
    BRONZE("Bronze"), SILVER("Silver"), GOLD("Gold"), PLATINUM("Platinum"), DIAMOND("Diamond");

    companion object {
        fun of(index: Int): Tier = entries[index.coerceIn(0, entries.size - 1)]
    }
}

enum class DayStatus { MET, MISSED, NO_DATA }

data class StreakState(val streak: Int, val bestStreak: Int, val lives: Int, val lifeProgress: Int)

data class DayOutcome(
    val status: DayStatus,
    val state: StreakState,
    val lifeUsed: Boolean,
    val lifeEarned: Boolean,
    val xp: Int,
    val coins: Int,
    val stakeCents: Int,
    /** Streak length if this day hit a milestone. */
    val milestone: Int?,
)

object DayEvaluator {
    /**
     * Judges one finished day. Lives protect the streak, not the wallet: a missed day costs the stake
     * even when a life saves the streak.
     */
    fun evaluate(screenTimeMs: Long, goalMs: Long, hasData: Boolean, state: StreakState, stakeCents: Int): DayOutcome {
        if (!hasData) return DayOutcome(DayStatus.NO_DATA, state, false, false, 0, 0, 0, null)
        if (screenTimeMs <= goalMs) {
            val minutesUnder = ((goalMs - screenTimeMs) / 60_000L).toInt()
            val streak = state.streak + 1
            var lives = state.lives
            var progress = state.lifeProgress + 1
            var lifeEarned = false
            if (progress >= GameRules.DAYS_PER_LIFE) {
                progress = 0
                if (lives < GameRules.MAX_LIVES) {
                    lives++
                    lifeEarned = true
                }
            }
            val milestone = GameRules.STREAK_MILESTONES[streak]
            val xp = GameRules.GOAL_MET_XP + min(GameRules.MAX_UNDER_GOAL_XP, minutesUnder) + (milestone?.xp ?: 0)
            val coins = GameRules.GOAL_MET_COINS + min(GameRules.MAX_UNDER_GOAL_COINS, minutesUnder / 10) + (milestone?.coins ?: 0)
            return DayOutcome(
                status = DayStatus.MET,
                state = StreakState(streak, max(state.bestStreak, streak), lives, progress),
                lifeUsed = false,
                lifeEarned = lifeEarned,
                xp = xp,
                coins = coins,
                stakeCents = 0,
                milestone = if (milestone != null) streak else null,
            )
        }
        return if (state.lives > 0) {
            DayOutcome(DayStatus.MISSED, state.copy(lives = state.lives - 1, lifeProgress = 0), true, false, 0, 0, stakeCents, null)
        } else {
            DayOutcome(DayStatus.MISSED, state.copy(streak = 0, lifeProgress = 0), false, false, 0, 0, stakeCents, null)
        }
    }
}

data class DayResult(val screenTimeMs: Long, val status: DayStatus)

data class WeekStats(val daysWithData: Int, val goalDaysMet: Int, val avgMs: Long?)

enum class TierChange { PROMOTED, DEMOTED, STAYED, NOT_ENOUGH_DATA }

data class TierOutcome(val tier: Tier, val change: TierChange, val bonus: Bonus?)

/** Weekly tiers measured against your own previous week. */
object TierEngine {
    const val MIN_DAYS_WITH_DATA = 4

    fun weekStats(days: List<DayResult>): WeekStats {
        val withData = days.filter { it.status != DayStatus.NO_DATA }
        val avg = if (withData.isEmpty()) null else withData.sumOf { it.screenTimeMs } / withData.size
        return WeekStats(withData.size, withData.count { it.status == DayStatus.MET }, avg)
    }

    fun evaluate(current: Tier, week: WeekStats, previous: WeekStats?): TierOutcome {
        val avg = week.avgMs
        if (week.daysWithData < MIN_DAYS_WITH_DATA || avg == null) return TierOutcome(current, TierChange.NOT_ENOUGH_DATA, null)
        val prevAvg = previous?.takeIf { it.daysWithData >= MIN_DAYS_WITH_DATA }?.avgMs
        val improvedTenPercent = prevAvg != null && avg * 10 <= prevAvg * 9
        val gotWorse = prevAvg != null && avg > prevAvg
        val promote = week.goalDaysMet >= 5 || improvedTenPercent
        val demote = week.goalDaysMet <= 2 && (prevAvg == null || gotWorse)
        return when {
            promote && current != Tier.DIAMOND -> TierOutcome(Tier.of(current.ordinal + 1), TierChange.PROMOTED, GameRules.TIER_PROMOTION)
            promote -> TierOutcome(current, TierChange.STAYED, null)
            demote && current != Tier.BRONZE -> TierOutcome(Tier.of(current.ordinal - 1), TierChange.DEMOTED, null)
            else -> TierOutcome(current, TierChange.STAYED, null)
        }
    }

    fun rulesText(): String =
        "Move up a tier by meeting your goal on 5+ days of a week, or by cutting your daily average by 10% versus the week before. " +
            "Drop a tier if you meet it on 2 or fewer days and your average got worse."
}

/** Plain-language scoring rules shown in Settings. */
fun scoringText(): String = buildString {
    appendLine("Each day is scored after it ends.")
    appendLine()
    appendLine("• Under your goal: +${GameRules.GOAL_MET_XP} XP and +${GameRules.GOAL_MET_COINS} coins, plus 1 XP per minute under (up to ${GameRules.MAX_UNDER_GOAL_XP}) and 1 coin per 10 minutes under (up to ${GameRules.MAX_UNDER_GOAL_COINS}).")
    appendLine("• Every day under your goal adds one to your streak.")
    appendLine("• Over your goal: a life is used to save the streak. With no lives left, the streak resets.")
    appendLine("• You start with ${GameRules.START_LIVES} lives and earn one every ${GameRules.DAYS_PER_LIFE} goal days, up to ${GameRules.MAX_LIVES}.")
    appendLine("• Streaks of ${GameRules.STREAK_MILESTONES.keys.sorted().joinToString(", ")} days pay bonus XP and coins.")
    appendLine("• Finished focus sessions pay XP and coins. Strict sessions pay more.")
    appendLine("• Closing a blocked app earns ${GameRules.RESIST_COINS} coin, up to ${GameRules.MAX_RESIST_COINS_PER_DAY} a day.")
    appendLine("• Breaks cost coins: ${GameRules.BREAK_OPTIONS.joinToString { "${it.minutes} min for ${it.cost}" }}. Strict blocks can't be broken.")
    appendLine()
    appendLine("Tiers: ${TierEngine.rulesText()}")
    appendLine()
    append("Honor jar: when it's on, every missed day adds your stake to the jar, even if a life saves the streak. Giantless never moves money. You pay it out yourself.")
}
