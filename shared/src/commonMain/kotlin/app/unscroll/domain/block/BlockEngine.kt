package app.unscroll.domain.block

import app.unscroll.core.MINUTE_MS
import app.unscroll.core.atMinute
import app.unscroll.core.dateOf
import app.unscroll.core.endMillis
import app.unscroll.core.localDateTimeOf
import app.unscroll.core.next
import app.unscroll.core.plusDays
import app.unscroll.core.prev
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber

enum class BlockReason { FOCUS_SESSION, SCHEDULE, DAILY_LIMIT, OPENS_USED_UP, ALWAYS_BLOCKED, GOAL_REACHED, SHORTS, STRICT_GUARD }

data class AppLimits(
    val dailyLimitMinutes: Int? = null,
    val opensPerDay: Int? = null,
    val minutesPerOpen: Int? = null,
    val alwaysBlocked: Boolean = false,
    /** Seconds to wait before the app opens; null means no pause. */
    val pauseSeconds: Int? = null,
) {
    val usesIntention: Boolean get() = opensPerDay != null || minutesPerOpen != null
}

/** [packages] null means "my distracting apps". */
data class ScheduleRule(
    val id: Long,
    val name: String,
    val daysMask: Int,
    val startMinute: Int,
    val endMinute: Int,
    val strict: Boolean,
    val enabled: Boolean = true,
    val packages: Set<String>? = null,
)

/** [packages] null means "my distracting apps". */
data class SessionRule(
    val id: Long,
    val endsAt: Long,
    val strict: Boolean,
    val packages: Set<String>? = null,
)

data class BlockInput(
    val now: Long,
    val zone: TimeZone,
    val packageName: String,
    val distracting: Set<String>,
    val limits: AppLimits?,
    val session: SessionRule?,
    val schedules: List<ScheduleRule>,
    val usedTodayMs: Long,
    val opensToday: Int,
    val openWindowEndsAt: Long?,
    val breakEndsAt: Long?,
    val totalTodayMs: Long,
    val dailyGoalMs: Long,
    val hardLimitAtGoal: Boolean,
    /** The user already sat through the pause for this visit. */
    val pausePassed: Boolean = false,
)

sealed interface BlockDecision {
    /** Allowed now. If the app is still in front at [recheckAt], decide again. */
    data class Allow(val recheckAt: Long? = null) : BlockDecision

    data class Block(
        val reason: BlockReason,
        val until: Long?,
        val strict: Boolean,
        val breakAllowed: Boolean,
        val scheduleName: String? = null,
    ) : BlockDecision

    /** The app has open limits: ask the user to spend one open (an "intention") before continuing. */
    data class AskIntention(
        val opensLeft: Int?,
        val opensPerDay: Int?,
        val minutesPerOpen: Int,
        /** Also wait this long before the app can be opened. */
        val pauseSeconds: Int? = null,
    ) : BlockDecision

    /** Nothing blocks the app, but the user asked for a short wait before it opens. */
    data class Pause(val seconds: Int, val opensToday: Int) : BlockDecision
}

object BlockEngine {
    const val DEFAULT_MINUTES_PER_OPEN = 10

    fun covers(packages: Set<String>?, pkg: String, distracting: Set<String>): Boolean =
        if (packages == null || packages.isEmpty()) pkg in distracting else pkg in packages

    fun decide(i: BlockInput): BlockDecision {
        val pkg = i.packageName
        val now = i.now
        val session = i.session?.takeIf { now < it.endsAt && covers(it.packages, pkg, i.distracting) }
        val relevantSchedules = i.schedules.filter { it.enabled && covers(it.packages, pkg, i.distracting) }
        val active = relevantSchedules.mapNotNull { s -> Schedules.activeEnd(s, now, i.zone)?.let { s to it } }

        // 1-2. Strict blocks cannot be bypassed, not even with an earned break.
        if (session != null && session.strict) {
            return BlockDecision.Block(BlockReason.FOCUS_SESSION, session.endsAt, strict = true, breakAllowed = false)
        }
        active.filter { it.first.strict }.maxByOrNull { it.second }?.let { (s, end) ->
            return BlockDecision.Block(BlockReason.SCHEDULE, end, strict = true, breakAllowed = false, scheduleName = s.name)
        }

        // 3. An earned break unlocks the app for a few minutes, or until a strict schedule starts.
        if (i.breakEndsAt != null && i.breakEndsAt > now) {
            val strictStart = Schedules.nextStart(relevantSchedules.filter { it.strict }, now, i.zone)
            return BlockDecision.Allow(recheckAt = listOfNotNull(i.breakEndsAt, strictStart).min())
        }

        // 4-5. Regular session and schedules.
        if (session != null) {
            return BlockDecision.Block(BlockReason.FOCUS_SESSION, session.endsAt, strict = false, breakAllowed = true)
        }
        active.maxByOrNull { it.second }?.let { (s, end) ->
            return BlockDecision.Block(BlockReason.SCHEDULE, end, strict = false, breakAllowed = true, scheduleName = s.name)
        }

        val limits = i.limits
        val midnight = dateOf(now, i.zone).endMillis(i.zone)

        // 6. Blocked completely.
        if (limits?.alwaysBlocked == true) {
            return BlockDecision.Block(BlockReason.ALWAYS_BLOCKED, null, strict = false, breakAllowed = true)
        }

        // 7. Daily time limit for this app.
        val limitMs = limits?.dailyLimitMinutes?.let { it * MINUTE_MS }
        if (limitMs != null && i.usedTodayMs >= limitMs) {
            return BlockDecision.Block(BlockReason.DAILY_LIMIT, midnight, strict = false, breakAllowed = true)
        }

        // 8. Optional hard stop for distracting apps once the daily goal is used up.
        val goalApplies = i.hardLimitAtGoal && pkg in i.distracting && i.dailyGoalMs > 0
        if (goalApplies && i.totalTodayMs >= i.dailyGoalMs) {
            return BlockDecision.Block(BlockReason.GOAL_REACHED, midnight, strict = false, breakAllowed = true)
        }

        val rechecks = mutableListOf(midnight)
        if (limitMs != null) rechecks += now + (limitMs - i.usedTodayMs)
        if (goalApplies) rechecks += now + (i.dailyGoalMs - i.totalTodayMs)
        Schedules.nextStart(relevantSchedules, now, i.zone)?.let { rechecks += it }
        i.session?.let { if (it.endsAt > now && covers(it.packages, pkg, i.distracting)) rechecks += it.endsAt }

        // 9. Open limits ("intentions").
        if (limits != null && limits.usesIntention) {
            val windowEnd = i.openWindowEndsAt
            if (windowEnd != null && windowEnd > now) {
                rechecks += windowEnd
                return BlockDecision.Allow(rechecks.min())
            }
            val perDay = limits.opensPerDay
            if (perDay != null && i.opensToday >= perDay) {
                return BlockDecision.Block(BlockReason.OPENS_USED_UP, midnight, strict = false, breakAllowed = true)
            }
            return BlockDecision.AskIntention(
                opensLeft = perDay?.let { it - i.opensToday },
                opensPerDay = perDay,
                minutesPerOpen = limits.minutesPerOpen ?: DEFAULT_MINUTES_PER_OPEN,
                pauseSeconds = limits.pauseSeconds,
            )
        }

        // 10. A pause never blocks. It only comes before an app that is otherwise free to open.
        val pause = limits?.pauseSeconds
        if (pause != null && !i.pausePassed) return BlockDecision.Pause(pause, i.opensToday)

        return BlockDecision.Allow(rechecks.min())
    }
}

object Schedules {
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    fun dayBit(day: DayOfWeek): Int = 1 shl (day.isoDayNumber - 1)

    fun isDayOn(mask: Int, day: DayOfWeek): Boolean = mask and dayBit(day) != 0

    const val EVERY_DAY = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    /** If [s] is active at [now], the epoch millis at which it ends; otherwise null. start == end means all day. */
    fun activeEnd(s: ScheduleRule, now: Long, zone: TimeZone): Long? {
        val ldt = localDateTimeOf(now, zone)
        val date = ldt.date
        val minute = ldt.hour * 60 + ldt.minute
        val start = s.startMinute
        val end = s.endMinute
        return when {
            start == end -> if (isDayOn(s.daysMask, date.dayOfWeek)) date.endMillis(zone) else null
            start < end ->
                if (isDayOn(s.daysMask, date.dayOfWeek) && minute >= start && minute < end) atMinute(date, end, zone) else null
            // Overnight, e.g. 22:00-07:00: belongs to the day it starts on.
            isDayOn(s.daysMask, date.dayOfWeek) && minute >= start -> atMinute(date.next(), end, zone)
            isDayOn(s.daysMask, date.prev().dayOfWeek) && minute < end -> atMinute(date, end, zone)
            else -> null
        }
    }

    /** Earliest start time after [now] among [schedules], looking a week ahead. */
    fun nextStart(schedules: List<ScheduleRule>, now: Long, zone: TimeZone): Long? {
        val today = dateOf(now, zone)
        var best: Long? = null
        for (s in schedules) {
            if (!s.enabled || s.daysMask == 0) continue
            for (d in 0..7) {
                val date = today.plusDays(d)
                if (!isDayOn(s.daysMask, date.dayOfWeek)) continue
                val t = atMinute(date, s.startMinute, zone)
                if (t > now) {
                    if (best == null || t < best) best = t
                    break
                }
            }
        }
        return best
    }

    fun daysLabel(mask: Int): String = when (mask) {
        EVERY_DAY -> "Every day"
        WEEKDAYS -> "Weekdays"
        WEEKEND -> "Weekends"
        0 -> "Never"
        else -> DayOfWeek.entries.filter { isDayOn(mask, it) }.joinToString(" ") { it.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }
    }
}
