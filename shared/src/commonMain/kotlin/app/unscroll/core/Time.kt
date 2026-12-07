package app.unscroll.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Source of "now". Swappable in tests. */
interface AppClock {
    fun nowMillis(): Long
    fun zone(): TimeZone
}

object SystemAppClock : AppClock {
    override fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
    override fun zone(): TimeZone = TimeZone.currentSystemDefault()
}

fun AppClock.today(): LocalDate = dateOf(nowMillis(), zone())

fun dateOf(millis: Long, zone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date

fun localDateTimeOf(millis: Long, zone: TimeZone): LocalDateTime =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)

fun minuteOfDay(millis: Long, zone: TimeZone): Int =
    localDateTimeOf(millis, zone).let { it.hour * 60 + it.minute }

fun LocalDate.startMillis(zone: TimeZone): Long = atStartOfDayIn(zone).toEpochMilliseconds()

fun LocalDate.endMillis(zone: TimeZone): Long = next().startMillis(zone)

fun LocalDate.next(): LocalDate = plus(1, DateTimeUnit.DAY)

fun LocalDate.prev(): LocalDate = minus(1, DateTimeUnit.DAY)

fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

/** Monday of this date's week. */
fun LocalDate.weekStart(): LocalDate = minus(dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

/** Epoch millis of [minuteOfDay] on [date] in [zone]. */
fun atMinute(date: LocalDate, minuteOfDay: Int, zone: TimeZone): Long {
    val m = minuteOfDay.coerceIn(0, 24 * 60 - 1)
    return LocalDateTime(date, LocalTime(m / 60, m % 60)).toInstant(zone).toEpochMilliseconds()
}

const val MINUTE_MS = 60_000L
const val HOUR_MS = 60 * MINUTE_MS
const val DAY_MS = 24 * HOUR_MS
