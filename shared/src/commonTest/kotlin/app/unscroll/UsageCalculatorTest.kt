package app.unscroll

import app.unscroll.domain.usage.UsageCalculator
import app.unscroll.domain.usage.UsageEvent
import app.unscroll.domain.usage.UsageEventType.LOCK
import app.unscroll.domain.usage.UsageEventType.PAUSED
import app.unscroll.domain.usage.UsageEventType.RESUMED
import app.unscroll.domain.usage.UsageEventType.SCREEN_OFF
import app.unscroll.domain.usage.UsageEventType.SCREEN_ON
import app.unscroll.domain.usage.UsageEventType.UNLOCK
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class UsageCalculatorTest {
    private val start = t("2026-12-07", "00:00")
    private val end = t("2026-12-08", "00:00")

    @Test fun simpleSessions() {
        val ev = listOf(
            UsageEvent(t("2026-12-07", "08:00"), "insta", RESUMED, "A"),
            UsageEvent(t("2026-12-07", "08:10"), "insta", PAUSED, "A"),
            UsageEvent(t("2026-12-07", "09:00"), "yt", RESUMED, "B"),
            UsageEvent(t("2026-12-07", "09:30"), "yt", PAUSED, "B"),
        )
        val s = UsageCalculator.summarize(ev, start, end)
        assertEquals(10 * MIN, s.perAppMs["insta"])
        assertEquals(30 * MIN, s.perAppMs["yt"])
        assertEquals(40 * MIN, s.totalMs(emptySet()))
        assertEquals(30 * MIN, s.totalMs(setOf("insta")))
    }

    @Test fun switchingAppsClosesPrevious() {
        val ev = listOf(
            UsageEvent(t("2026-12-07", "08:00"), "a", RESUMED),
            UsageEvent(t("2026-12-07", "08:05"), "b", RESUMED),
            UsageEvent(t("2026-12-07", "08:06"), "a", PAUSED), // late pause of a, ignored
            UsageEvent(t("2026-12-07", "08:20"), "b", PAUSED),
        )
        val s = UsageCalculator.summarize(ev, start, end)
        assertEquals(5 * MIN, s.perAppMs["a"])
        assertEquals(15 * MIN, s.perAppMs["b"])
    }

    @Test fun activityTransitionInsideSameAppKeepsCounting() {
        val ev = listOf(
            UsageEvent(t("2026-12-07", "10:00"), "a", RESUMED, "Main"),
            UsageEvent(t("2026-12-07", "10:05"), "a", RESUMED, "Detail"),
            UsageEvent(t("2026-12-07", "10:05"), "a", PAUSED, "Main"),
            UsageEvent(t("2026-12-07", "10:15"), "a", PAUSED, "Detail"),
        )
        assertEquals(15 * MIN, UsageCalculator.summarize(ev, start, end).perAppMs["a"])
    }

    @Test fun appOpenAcrossMidnightCountsFromWindowStart() {
        val ev = listOf(
            UsageEvent(t("2026-12-06", "23:50"), "a", RESUMED),
            UsageEvent(t("2026-12-07", "00:20"), "a", PAUSED),
        )
        assertEquals(20 * MIN, UsageCalculator.summarize(ev, start, end).perAppMs["a"])
    }

    @Test fun stillOpenAtNowCountsUntilNow() {
        val now = t("2026-12-07", "12:00")
        val ev = listOf(UsageEvent(t("2026-12-07", "11:45"), "a", RESUMED))
        assertEquals(15 * MIN, UsageCalculator.summarize(ev, start, now).perAppMs["a"])
    }

    @Test fun screenOffStopsTheClockAndPickupsAreCounted() {
        val ev = listOf(
            UsageEvent(t("2026-12-07", "07:00"), "", SCREEN_ON),
            UsageEvent(t("2026-12-07", "07:00"), "", UNLOCK),
            UsageEvent(t("2026-12-07", "07:01"), "a", RESUMED),
            UsageEvent(t("2026-12-07", "07:11"), "", SCREEN_OFF),
            UsageEvent(t("2026-12-07", "07:12"), "", LOCK),
            UsageEvent(t("2026-12-07", "08:00"), "", SCREEN_ON),
            UsageEvent(t("2026-12-07", "08:00"), "", UNLOCK),
        )
        val s = UsageCalculator.summarize(ev, start, end)
        assertEquals(10 * MIN, s.perAppMs["a"])
        assertEquals(2, s.pickups)
    }

    @Test fun noEventsMeansNoData() {
        assertFalse(UsageCalculator.summarize(emptyList(), start, end).hasData)
    }
}
