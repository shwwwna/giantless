package app.unscroll

import app.unscroll.domain.block.AppLimits
import app.unscroll.domain.block.BlockDecision
import app.unscroll.domain.block.BlockEngine
import app.unscroll.domain.block.BlockInput
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.block.ScheduleRule
import app.unscroll.domain.block.Schedules
import app.unscroll.domain.block.SessionRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockEngineTest {
    private val now = t("2026-12-07", "10:00") // Monday
    private val insta = "com.instagram.android"

    private fun input(
        pkg: String = insta,
        limits: AppLimits? = null,
        session: SessionRule? = null,
        schedules: List<ScheduleRule> = emptyList(),
        used: Long = 0,
        opens: Int = 0,
        window: Long? = null,
        brk: Long? = null,
        total: Long = 0,
        goal: Long = 120 * MIN,
        hard: Boolean = false,
        at: Long = now,
        passed: Boolean = false,
    ) = BlockInput(at, UTC, pkg, setOf(insta), limits, session, schedules, used, opens, window, brk, total, goal, hard, passed)

    @Test fun pauseComesBeforeAnAppThatIsFreeToOpen() {
        assertEquals(BlockDecision.Pause(10, opensToday = 2), BlockEngine.decide(input(limits = AppLimits(pauseSeconds = 10), opens = 2)))
    }

    @Test fun noSecondPauseDuringTheSameVisit() {
        val d = BlockEngine.decide(input(limits = AppLimits(pauseSeconds = 10), passed = true))
        assertIs<BlockDecision.Allow>(d)
        assertEquals(t("2026-12-08", "00:00"), d.recheckAt)
    }

    @Test fun pauseNeverReplacesABlock() {
        val limits = AppLimits(dailyLimitMinutes = 30, pauseSeconds = 10)
        val session = SessionRule(1, now + 30 * MIN, strict = false)
        // A pass from an earlier pause doesn't open a blocked app either.
        for (passed in listOf(false, true)) {
            assertIs<BlockDecision.Block>(BlockEngine.decide(input(limits = limits, session = session, passed = passed)))
            assertIs<BlockDecision.Block>(BlockEngine.decide(input(limits = limits, used = 30 * MIN, passed = passed)))
        }
        assertIs<BlockDecision.Pause>(BlockEngine.decide(input(limits = limits, used = 29 * MIN)))
    }

    @Test fun pauseIsSkippedDuringAnEarnedBreak() {
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(limits = AppLimits(pauseSeconds = 10), brk = now + 5 * MIN)))
    }

    @Test fun openLimitsAndPauseShareOneScreen() {
        val limits = AppLimits(opensPerDay = 3, minutesPerOpen = 10, pauseSeconds = 15)
        val ask = assertIs<BlockDecision.AskIntention>(BlockEngine.decide(input(limits = limits)))
        assertEquals(15, ask.pauseSeconds)
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(limits = limits, window = now + 5 * MIN)))
    }

    @Test fun unrestrictedAppIsAllowed() {
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(pkg = "com.maps")))
    }

    @Test fun strictSessionBlocksEvenWithBreak() {
        val d = BlockEngine.decide(input(session = SessionRule(1, now + 30 * MIN, strict = true), brk = now + 5 * MIN))
        assertIs<BlockDecision.Block>(d)
        assertEquals(BlockReason.FOCUS_SESSION, d.reason)
        assertTrue(d.strict)
        assertEquals(false, d.breakAllowed)
        assertEquals(now + 30 * MIN, d.until)
    }

    @Test fun earnedBreakBeatsRegularSession() {
        val d = BlockEngine.decide(input(session = SessionRule(1, now + 30 * MIN, strict = false), brk = now + 5 * MIN))
        assertIs<BlockDecision.Allow>(d)
        assertEquals(now + 5 * MIN, d.recheckAt)
    }

    @Test fun breakEndsWhenAStrictScheduleStarts() {
        val at = t("2026-12-07", "21:50")
        val bedtime = ScheduleRule(1, "Bedtime", Schedules.EVERY_DAY, 22 * 60, 7 * 60, strict = true)
        val d = BlockEngine.decide(input(schedules = listOf(bedtime), brk = at + 15 * MIN, at = at))
        assertEquals(BlockDecision.Allow(recheckAt = t("2026-12-07", "22:00")), d)
        // A regular schedule can be skipped with a break, so the break runs its full length.
        val regular = BlockEngine.decide(input(schedules = listOf(bedtime.copy(strict = false)), brk = at + 15 * MIN, at = at))
        assertEquals(BlockDecision.Allow(recheckAt = at + 15 * MIN), regular)
    }

    @Test fun sessionOnlyCoversItsApps() {
        val s = SessionRule(1, now + 30 * MIN, strict = false, packages = setOf("com.reddit"))
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(session = s)))
        assertIs<BlockDecision.Block>(BlockEngine.decide(input(pkg = "com.reddit", session = s)))
    }

    @Test fun expiredSessionDoesNotBlock() {
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(session = SessionRule(1, now - 1, strict = true))))
    }

    @Test fun overnightScheduleBlocksAfterMidnight() {
        val bedtime = ScheduleRule(1, "Bedtime", Schedules.EVERY_DAY, 22 * 60, 7 * 60, strict = false)
        val d = BlockEngine.decide(input(schedules = listOf(bedtime), at = t("2026-12-07", "06:30")))
        assertIs<BlockDecision.Block>(d)
        assertEquals(BlockReason.SCHEDULE, d.reason)
        assertEquals("Bedtime", d.scheduleName)
        assertEquals(t("2026-12-07", "07:00"), d.until)
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(schedules = listOf(bedtime), at = t("2026-12-07", "07:00"))))
    }

    @Test fun dailyLimitReached() {
        val d = BlockEngine.decide(input(limits = AppLimits(dailyLimitMinutes = 30), used = 30 * MIN))
        assertIs<BlockDecision.Block>(d)
        assertEquals(BlockReason.DAILY_LIMIT, d.reason)
        assertEquals(t("2026-12-08", "00:00"), d.until)
    }

    @Test fun dailyLimitNotReachedSchedulesRecheck() {
        val d = BlockEngine.decide(input(limits = AppLimits(dailyLimitMinutes = 30), used = 20 * MIN))
        assertIs<BlockDecision.Allow>(d)
        assertEquals(now + 10 * MIN, d.recheckAt)
    }

    @Test fun opensFlow() {
        val limits = AppLimits(opensPerDay = 3, minutesPerOpen = 10)
        val ask = BlockEngine.decide(input(limits = limits, opens = 1))
        assertIs<BlockDecision.AskIntention>(ask)
        assertEquals(2, ask.opensLeft)
        assertEquals(10, ask.minutesPerOpen)

        val inWindow = BlockEngine.decide(input(limits = limits, opens = 2, window = now + 4 * MIN))
        assertIs<BlockDecision.Allow>(inWindow)
        assertEquals(now + 4 * MIN, inWindow.recheckAt)

        val used = BlockEngine.decide(input(limits = limits, opens = 3))
        assertIs<BlockDecision.Block>(used)
        assertEquals(BlockReason.OPENS_USED_UP, used.reason)
    }

    @Test fun hardLimitAtGoalOnlyForDistractingApps() {
        val d = BlockEngine.decide(input(total = 121 * MIN, hard = true))
        assertIs<BlockDecision.Block>(d)
        assertEquals(BlockReason.GOAL_REACHED, d.reason)
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(pkg = "com.maps", total = 121 * MIN, hard = true)))
        assertIs<BlockDecision.Allow>(BlockEngine.decide(input(total = 121 * MIN, hard = false)))
    }

    @Test fun alwaysBlockedAllowsBreaks() {
        val d = BlockEngine.decide(input(pkg = "tiktok", limits = AppLimits(alwaysBlocked = true)))
        assertIs<BlockDecision.Block>(d)
        assertEquals(BlockReason.ALWAYS_BLOCKED, d.reason)
        assertTrue(d.breakAllowed)
        assertNull(d.until)
    }

    @Test fun recheckAtNextScheduleStart() {
        val evening = ScheduleRule(1, "Evening", Schedules.EVERY_DAY, 18 * 60, 20 * 60, strict = false)
        val d = BlockEngine.decide(input(schedules = listOf(evening)))
        assertIs<BlockDecision.Allow>(d)
        assertEquals(t("2026-12-07", "18:00"), d.recheckAt)
    }
}
