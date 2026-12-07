package app.unscroll.core

import kotlinx.datetime.TimeZone
import kotlin.math.abs

private fun Long.pad2(): String = toString().padStart(2, '0')
private fun Int.pad2(): String = toString().padStart(2, '0')

/** "2h 15m", "45m", "0m". */
fun formatDuration(ms: Long): String {
    val totalMin = (ms / MINUTE_MS).coerceAtLeast(0)
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

fun formatMinutes(minutes: Int): String = formatDuration(minutes * MINUTE_MS)

/** "1:05:09" or "4:09". */
fun formatCountdown(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "$h:${m.pad2()}:${sec.pad2()}" else "$m:${sec.pad2()}"
}

/** "$5" for whole amounts, "$2.50" otherwise. */
fun formatMoney(cents: Int, symbol: String): String {
    val sign = if (cents < 0) "-" else ""
    val a = abs(cents)
    val whole = a / 100
    val frac = a % 100
    return if (frac == 0) "$sign$symbol$whole" else "$sign$symbol$whole.${frac.pad2()}"
}

/** "07:30" (24h) or "7:30 AM". */
fun formatTimeOfDay(minuteOfDay: Int, is24h: Boolean): String {
    val h = (minuteOfDay / 60) % 24
    val m = minuteOfDay % 60
    if (is24h) return "${h.pad2()}:${m.pad2()}"
    val suffix = if (h < 12) "AM" else "PM"
    val h12 = when (val x = h % 12) { 0 -> 12; else -> x }
    return "$h12:${m.pad2()} $suffix"
}

/** Parses "5", "5.5", "5.50" into cents. Returns null for invalid input. */
fun parseMoneyToCents(text: String): Int? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    val parts = t.split('.')
    if (parts.size > 2) return null
    val whole = parts[0].ifEmpty { "0" }.toIntOrNull() ?: return null
    val frac = if (parts.size == 2) {
        val f = parts[1].take(2).padEnd(2, '0')
        f.toIntOrNull() ?: return null
    } else 0
    if (whole < 0 || whole > 100_000) return null
    return whole * 100 + frac
}

/** "10:30 PM" today, "tomorrow 7:00 AM", or "Mon 7:00 AM" further out. */
fun formatWhen(millis: Long, now: Long, zone: TimeZone, is24h: Boolean): String {
    val d = dateOf(millis, zone)
    val today = dateOf(now, zone)
    val t = formatTimeOfDay(minuteOfDay(millis, zone), is24h)
    return when (d) {
        today -> t
        today.next() -> "tomorrow $t"
        else -> "${d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} $t"
    }
}

/** "Dec 6". */
fun formatShortDate(millis: Long, zone: TimeZone): String {
    val d = dateOf(millis, zone)
    return "${d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${d.day}"
}

/** "Dec 6, 10:30 PM". */
fun formatDateTime(millis: Long, zone: TimeZone, is24h: Boolean): String =
    "${formatShortDate(millis, zone)}, ${formatTimeOfDay(minuteOfDay(millis, zone), is24h)}"
