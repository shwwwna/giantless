package app.unscroll

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

val UTC = TimeZone.UTC

/** Epoch millis for "2026-12-07" + "08:30" in [zone]. 2026-12-07 is a Monday. */
fun t(date: String, hhmm: String, zone: TimeZone = UTC): Long =
    LocalDateTime.parse("${date}T$hhmm").toInstant(zone).toEpochMilliseconds()

const val MIN = 60_000L
