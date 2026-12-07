package app.unscroll

import app.unscroll.domain.game.DayEvaluator
import app.unscroll.domain.game.DayResult
import app.unscroll.domain.game.DayStatus
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Levels
import app.unscroll.domain.game.StreakState
import app.unscroll.domain.game.Tier
import app.unscroll.domain.game.TierChange
import app.unscroll.domain.game.TierEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameTest {
    private val goal = 120 * MIN

    @Test fun metDayExtendsStreakAndPays() {
        val o = DayEvaluator.evaluate(90 * MIN, goal, true, StreakState(4, 4, 2, 4), 500)
        assertEquals(DayStatus.MET, o.status)
        assertEquals(5, o.state.streak)
        assertEquals(5, o.state.bestStreak)
        assertEquals(GameRules.GOAL_MET_XP + 30, o.xp)
        assertEquals(GameRules.GOAL_MET_COINS + 3, o.coins)
        assertEquals(0, o.stakeCents)
    }

    @Test fun seventhDayEarnsLifeUpToMax() {
        val o = DayEvaluator.evaluate(0, goal, true, StreakState(6, 6, 2, 6), 0)
        assertTrue(o.lifeEarned)
        assertEquals(3, o.state.lives)
        assertEquals(0, o.state.lifeProgress)
        assertEquals(7, o.milestone)
        val atMax = DayEvaluator.evaluate(0, goal, true, StreakState(13, 13, 3, 6), 0)
        assertEquals(false, atMax.lifeEarned)
        assertEquals(3, atMax.state.lives)
    }

    @Test fun missedDayUsesLifeButStillCostsStake() {
        val o = DayEvaluator.evaluate(200 * MIN, goal, true, StreakState(10, 10, 1, 3), 500)
        assertEquals(DayStatus.MISSED, o.status)
        assertTrue(o.lifeUsed)
        assertEquals(10, o.state.streak)
        assertEquals(0, o.state.lives)
        assertEquals(500, o.stakeCents)
    }

    @Test fun missedDayWithoutLivesResetsStreak() {
        val o = DayEvaluator.evaluate(200 * MIN, goal, true, StreakState(10, 12, 0, 3), 0)
        assertEquals(0, o.state.streak)
        assertEquals(12, o.state.bestStreak)
    }

    @Test fun noDataChangesNothing() {
        val s = StreakState(3, 5, 1, 2)
        val o = DayEvaluator.evaluate(0, goal, false, s, 500)
        assertEquals(DayStatus.NO_DATA, o.status)
        assertEquals(s, o.state)
        assertEquals(0, o.stakeCents)
    }

    @Test fun levels() {
        assertEquals(1, Levels.levelFor(0))
        assertEquals(1, Levels.levelFor(99))
        assertEquals(2, Levels.levelFor(100))
        assertEquals(3, Levels.levelFor(300))
        val p = Levels.progress(450)
        assertEquals(3, p.level)
        assertEquals(150, p.intoLevel)
        assertEquals(300, p.levelSize)
    }

    private fun week(vararg mins: Int, met: Int): List<DayResult> =
        mins.mapIndexed { i, m -> DayResult(m * MIN, if (i < met) DayStatus.MET else DayStatus.MISSED) }

    @Test fun tierPromotionByGoalDays() {
        val w = TierEngine.weekStats(week(100, 100, 100, 100, 100, 200, 200, met = 5))
        val o = TierEngine.evaluate(Tier.BRONZE, w, null)
        assertEquals(TierChange.PROMOTED, o.change)
        assertEquals(Tier.SILVER, o.tier)
    }

    @Test fun tierPromotionByImprovement() {
        val prev = TierEngine.weekStats(week(200, 200, 200, 200, 200, 200, 200, met = 0))
        val cur = TierEngine.weekStats(week(170, 170, 170, 170, 170, 170, 170, met = 0))
        assertEquals(TierChange.PROMOTED, TierEngine.evaluate(Tier.GOLD, cur, prev).change)
    }

    @Test fun tierDemotionAndFloor() {
        val prev = TierEngine.weekStats(week(150, 150, 150, 150, 150, 150, 150, met = 3))
        val cur = TierEngine.weekStats(week(200, 200, 200, 200, 200, 200, 200, met = 1))
        assertEquals(Tier.SILVER, TierEngine.evaluate(Tier.GOLD, cur, prev).tier)
        assertEquals(Tier.BRONZE, TierEngine.evaluate(Tier.BRONZE, cur, prev).tier)
    }

    @Test fun tierNeedsEnoughData() {
        val w = TierEngine.weekStats(listOf(DayResult(0, DayStatus.MET), DayResult(0, DayStatus.NO_DATA)))
        assertEquals(TierChange.NOT_ENOUGH_DATA, TierEngine.evaluate(Tier.GOLD, w, null).change)
    }
}
