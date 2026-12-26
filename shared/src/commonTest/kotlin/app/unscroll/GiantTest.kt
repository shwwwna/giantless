package app.unscroll

import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Giant
import app.unscroll.domain.game.GiantMood
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GiantTest {
    private val goal = 120 * MIN

    @Test fun sleepsStirsAndWakes() {
        assertEquals(GiantMood.ASLEEP, Giant.mood(0, goal))
        assertEquals(GiantMood.ASLEEP, Giant.mood(96 * MIN - 1, goal))
        assertEquals(GiantMood.STIRRING, Giant.mood(96 * MIN, goal))
        // A day that ends exactly on the goal is a day under it, so the giant isn't awake yet.
        assertEquals(GiantMood.STIRRING, Giant.mood(goal, goal))
        assertEquals(GiantMood.AWAKE, Giant.mood(goal + 1, goal))
    }

    @Test fun growsATreeAtEachMilestone() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 6, 7, 8, 8), listOf(0, 1, 2, 3, 7, 14, 30, 60, 100, 365, 5_000).map(Giant::trees))
        assertEquals(Giant.MAX_TREES, GameRules.STREAK_MILESTONES.size + 1)
    }

    @Test fun saysWhenTheNextTreeGrows() {
        assertEquals(1, Giant.daysToNextTree(0))
        assertEquals(1, Giant.daysToNextTree(6))
        assertEquals(29, Giant.daysToNextTree(31))
        assertNull(Giant.daysToNextTree(365))
    }
}
