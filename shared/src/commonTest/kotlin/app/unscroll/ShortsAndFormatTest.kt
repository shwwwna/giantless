package app.unscroll

import app.unscroll.core.formatCountdown
import app.unscroll.core.formatDuration
import app.unscroll.core.formatMoney
import app.unscroll.core.formatTimeOfDay
import app.unscroll.core.parseMoneyToCents
import app.unscroll.domain.shorts.NodeInfo
import app.unscroll.domain.shorts.ShortsMatchKind
import app.unscroll.domain.shorts.ShortsMatcher
import app.unscroll.domain.shorts.ShortsRuleSpec
import app.unscroll.domain.shorts.ShortsTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortsAndFormatTest {
    private val yt = "com.google.android.youtube"

    @Test fun viewIdRuleMatchesShortAndFullForms() {
        val short = ShortsRuleSpec(1, ShortsTarget.YOUTUBE_SHORTS, yt, ShortsMatchKind.VIEW_ID, "reel_recycler")
        val full = short.copy(pattern = "$yt:id/reel_recycler")
        val node = NodeInfo(viewId = "$yt:id/reel_recycler", desc = null, text = null)
        assertEquals(short, ShortsMatcher.firstMatch(listOf(short), sequenceOf(node)))
        assertEquals(full, ShortsMatcher.firstMatch(listOf(full), sequenceOf(node)))
        assertNull(ShortsMatcher.firstMatch(listOf(short), sequenceOf(node.copy(visible = false))))
    }

    @Test fun selectedOnlyPrefixRule() {
        val r = ShortsRuleSpec(2, ShortsTarget.FACEBOOK_REELS, "fb", ShortsMatchKind.DESC_PREFIX, "Reels,", selectedOnly = true)
        assertNull(ShortsMatcher.firstMatch(listOf(r), sequenceOf(NodeInfo(null, "Reels, tab 3 of 6", null, selected = false))))
        assertEquals(r, ShortsMatcher.firstMatch(listOf(r), sequenceOf(NodeInfo(null, "Reels, tab 3 of 6", null, selected = true))))
    }

    @Test fun suggestionsRankLikelyContainersFirst() {
        val s = ShortsMatcher.suggestViewIds(listOf("$yt:id/toolbar", "$yt:id/reel_recycler", "$yt:id/player_view"))
        assertEquals("$yt:id/reel_recycler", s.first())
    }

    @Test fun formatting() {
        assertEquals("2h 15m", formatDuration(135 * MIN))
        assertEquals("45m", formatDuration(45 * MIN))
        assertEquals("1h", formatDuration(60 * MIN))
        assertEquals("4:09", formatCountdown(249_000))
        assertEquals("1:05:09", formatCountdown(3_909_000))
        assertEquals("$5", formatMoney(500, "$"))
        assertEquals("$2.50", formatMoney(250, "$"))
        assertEquals("7:05 AM", formatTimeOfDay(7 * 60 + 5, false))
        assertEquals("12:00 PM", formatTimeOfDay(12 * 60, false))
        assertEquals("22:30", formatTimeOfDay(22 * 60 + 30, true))
        assertEquals(550, parseMoneyToCents("5.5"))
        assertEquals(500, parseMoneyToCents("5"))
        assertNull(parseMoneyToCents("abc"))
    }
}
