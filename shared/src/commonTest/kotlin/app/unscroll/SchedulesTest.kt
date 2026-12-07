package app.unscroll

import app.unscroll.domain.block.ScheduleRule
import app.unscroll.domain.block.Schedules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SchedulesTest {
    private fun rule(mask: Int, start: Int, end: Int) = ScheduleRule(1, "s", mask, start, end, strict = false)

    @Test fun weekdaysOnly() {
        val work = rule(Schedules.WEEKDAYS, 9 * 60, 17 * 60)
        assertEquals(t("2026-12-07", "17:00"), Schedules.activeEnd(work, t("2026-12-07", "09:00"), UTC)) // Monday
        assertNull(Schedules.activeEnd(work, t("2026-12-12", "10:00"), UTC)) // Saturday
    }

    @Test fun overnightBelongsToStartDay() {
        // Friday only, 22:00-06:00: active Friday night and early Saturday, not early Friday.
        val fri = rule(1 shl 4, 22 * 60, 6 * 60)
        assertNull(Schedules.activeEnd(fri, t("2026-12-11", "03:00"), UTC)) // Friday 03:00
        assertEquals(t("2026-12-12", "06:00"), Schedules.activeEnd(fri, t("2026-12-11", "23:00"), UTC))
        assertEquals(t("2026-12-12", "06:00"), Schedules.activeEnd(fri, t("2026-12-12", "05:59"), UTC))
    }

    @Test fun allDay() {
        val sunday = rule(1 shl 6, 0, 0)
        assertEquals(t("2026-12-14", "00:00"), Schedules.activeEnd(sunday, t("2026-12-13", "15:00"), UTC))
    }

    @Test fun nextStartSkipsToMatchingDay() {
        val sat = rule(1 shl 5, 8 * 60, 12 * 60)
        assertEquals(t("2026-12-12", "08:00"), Schedules.nextStart(listOf(sat), t("2026-12-07", "10:00"), UTC))
    }

    @Test fun labels() {
        assertEquals("Weekdays", Schedules.daysLabel(Schedules.WEEKDAYS))
        assertEquals("Mon Wed", Schedules.daysLabel(0b101))
    }
}
