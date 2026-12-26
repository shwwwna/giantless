package app.unscroll

import app.unscroll.domain.game.Cairn
import app.unscroll.domain.game.Footing
import app.unscroll.domain.game.GameRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FootingTest {
    private val goal = 120 * MIN

    @Test fun aheadCloseAndOver() {
        assertEquals(Footing.AHEAD, Footing.of(0, goal))
        assertEquals(Footing.AHEAD, Footing.of(96 * MIN - 1, goal))
        assertEquals(Footing.CLOSE, Footing.of(96 * MIN, goal))
        // A day that ends exactly on the goal is a day under it, so it isn't over yet.
        assertEquals(Footing.CLOSE, Footing.of(goal, goal))
        assertEquals(Footing.OVER, Footing.of(goal + 1, goal))
    }

    @Test fun addsAStoneAtEachMilestone() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 6, 7, 8, 8), listOf(0, 1, 2, 3, 7, 14, 30, 60, 100, 365, 5_000).map(Cairn::stones))
        assertEquals(Cairn.MAX_STONES, GameRules.STREAK_MILESTONES.size + 1)
    }

    @Test fun saysWhenTheNextStoneComes() {
        assertEquals(1, Cairn.daysToNextStone(0))
        assertEquals(1, Cairn.daysToNextStone(6))
        assertEquals(29, Cairn.daysToNextStone(31))
        assertNull(Cairn.daysToNextStone(365))
    }
}
