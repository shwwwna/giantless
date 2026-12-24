package app.unscroll

import app.unscroll.domain.block.PausePasses
import app.unscroll.domain.block.PauseVerses
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PauseTest {
    private val insta = "com.instagram.android"
    private val window = PausePasses.RETURN_WINDOW_MS

    /** Pause finished at time 0, and the app has come to the front. */
    private fun opened() = PausePasses().apply { grant(insta, 0); entered(insta, 100) }

    @Test fun noPassUntilThePauseIsFinished() {
        val p = PausePasses()
        p.entered(insta, 0)
        p.left(insta, 10)
        assertFalse(p.has(insta))
        assertFalse(p.isAway(insta))
    }

    @Test fun usingTheAppForHoursIsNeverInterrupted() {
        val p = opened()
        p.entered(insta, 10 * window)
        assertTrue(p.has(insta))
    }

    @Test fun aQuickTripAwayKeepsThePass() {
        val p = opened()
        p.left(insta, 1_000)
        assertTrue(p.isAway(insta))
        p.entered(insta, 1_000 + window - 1)
        assertTrue(p.has(insta))
        assertFalse(p.isAway(insta))
    }

    @Test fun aLongTimeAwayEndsThePass() {
        val p = opened()
        p.left(insta, 1_000)
        p.entered(insta, 1_000 + window)
        assertFalse(p.has(insta))
    }

    @Test fun leavingTwiceCountsFromTheFirstTime() {
        // The screen goes off, then the launcher comes to the front after unlocking.
        val p = opened()
        p.left(insta, 1_000)
        p.left(insta, 1_000 + window / 2)
        p.entered(insta, 1_000 + window)
        assertFalse(p.has(insta))
    }

    @Test fun aPassThatIsNeverUsedRunsOut() {
        val p = PausePasses()
        p.grant(insta, 0)
        p.entered(insta, window)
        assertFalse(p.has(insta))
    }

    @Test fun passesAreSeparatePerApp() {
        assertFalse(opened().has("com.facebook.katana"))
    }

    @Test fun versesTakeTurns() {
        val n = PauseVerses.all.size
        assertEquals(n, PauseVerses.all.map { it.reference }.toSet().size)
        assertEquals(PauseVerses.all.first(), PauseVerses.at(n))
        assertEquals(PauseVerses.all.toSet(), (0 until n).map(PauseVerses::at).toSet())
    }
}
