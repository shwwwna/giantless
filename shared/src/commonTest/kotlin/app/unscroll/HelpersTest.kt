package app.unscroll

import app.unscroll.core.formatDateTime
import app.unscroll.core.formatShortDate
import app.unscroll.core.formatWhen
import app.unscroll.data.SettingsEntity
import app.unscroll.data.shortsTargetEnabled
import app.unscroll.data.withShortsTarget
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.scoringText
import app.unscroll.domain.shorts.ShortsTarget
import app.unscroll.ui.onboarding.suggestedGoalMinutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HelpersTest {
    private val day = "2026-12-07" // a Monday

    @Test fun formatWhenSaysTodayTomorrowOrWeekday() {
        val now = t(day, "21:30")
        assertEquals("10:30 PM", formatWhen(t(day, "22:30"), now, UTC, is24h = false))
        assertEquals("tomorrow 7:00 AM", formatWhen(t("2026-12-08", "07:00"), now, UTC, is24h = false))
        assertEquals("Wed 07:00", formatWhen(t("2026-12-09", "07:00"), now, UTC, is24h = true))
    }

    @Test fun shortDates() {
        assertEquals("Dec 7", formatShortDate(t(day, "09:00"), UTC))
        assertEquals("Dec 7, 9:05 AM", formatDateTime(t(day, "09:05"), UTC, is24h = false))
    }

    @Test fun suggestedGoalIsAQuarterBelowAverageInQuarterHours() {
        assertEquals(120, suggestedGoalMinutes(null))
        assertEquals(180, suggestedGoalMinutes(240 * MIN)) // 4h -> 3h
        assertEquals(135, suggestedGoalMinutes(190 * MIN)) // 142.5m -> 135m
        assertEquals(30, suggestedGoalMinutes(20 * MIN)) // floor
        assertEquals(480, suggestedGoalMinutes(900 * MIN)) // ceiling
    }

    @Test fun shortsTargetToggleRoundTrips() {
        val off = SettingsEntity().withShortsTarget(ShortsTarget.INSTAGRAM_REELS, false)
        assertFalse(off.shortsTargetEnabled(ShortsTarget.INSTAGRAM_REELS))
        assertTrue(off.shortsTargetEnabled(ShortsTarget.YOUTUBE_SHORTS))
        assertEquals(off, off.withShortsTarget(ShortsTarget.CUSTOM, false))
    }

    @Test fun scoringTextUsesTheRealNumbers() {
        val text = scoringText()
        assertTrue("+${GameRules.GOAL_MET_XP} XP" in text)
        assertTrue("every ${GameRules.DAYS_PER_LIFE} goal days" in text)
        assertTrue("never moves money" in text)
    }
}
