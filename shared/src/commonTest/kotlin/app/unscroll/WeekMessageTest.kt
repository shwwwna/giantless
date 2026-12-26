package app.unscroll

import app.unscroll.ui.stats.weekMessage
import kotlin.test.Test
import kotlin.test.assertEquals

class WeekMessageTest {
    private val min = 60_000L

    @Test fun aBetterWeekAddsUpWhatWasTakenBack() {
        val (message, numbers) = weekMessage(106 * min, 131 * min)
        assertEquals("2h 55m\ntaken back.", message)
        assertEquals("1h 46m a day over the last week, 25m less than the week before.", numbers)
    }

    @Test fun onlyDaysWithScreenTimeCount() = assertEquals("1h 15m\ntaken back.", weekMessage(106 * min, 131 * min, days = 3).first)

    @Test fun aWorseWeekClaimsNothing() {
        val (message, numbers) = weekMessage(131 * min, 106 * min)
        assertEquals("Take it\nback.", message)
        assertEquals("2h 11m a day over the last week, 25m more than the week before.", numbers)
    }

    @Test fun lessThanAMinuteIsNoChange() = assertEquals("Holding\nsteady.", weekMessage(106 * min, 106 * min + 59_000).first)

    @Test fun theFirstWeekHasNothingToCompareWith() = assertEquals("1h 46m\na day.", weekMessage(106 * min, null).first)

    @Test fun noScreenTimeYet() = assertEquals("Know your\ngiants.", weekMessage(null, null).first)
}
