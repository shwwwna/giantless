package app.unscroll.domain.usage

enum class UsageEventType { RESUMED, PAUSED, STOPPED, SCREEN_ON, SCREEN_OFF, UNLOCK, LOCK, SHUTDOWN, STARTUP }

data class UsageEvent(
    val timeMillis: Long,
    val packageName: String,
    val type: UsageEventType,
    val className: String? = null,
)

/** Foreground time per app for one window (normally one day). */
data class UsageSummary(
    val perAppMs: Map<String, Long>,
    val unlocks: Int,
    val screenOns: Int,
    val hasData: Boolean,
) {
    /** Unlocks if the device reports them, otherwise screen-ons. */
    val pickups: Int get() = if (unlocks > 0) unlocks else screenOns

    fun totalMs(excluded: Set<String>): Long =
        perAppMs.entries.sumOf { (pkg, ms) -> if (pkg in excluded) 0L else ms }

    fun topApps(excluded: Set<String>, n: Int): List<Pair<String, Long>> =
        perAppMs.entries
            .filter { it.key !in excluded && it.value >= 1_000L }
            .sortedByDescending { it.value }
            .take(n)
            .map { it.key to it.value }

    companion object {
        val EMPTY = UsageSummary(emptyMap(), 0, 0, false)
    }
}

object UsageCalculator {
    /**
     * Foreground time per package inside [windowStart, windowEnd).
     *
     * [events] must be sorted by time and may start before [windowStart], so an app that was already
     * open when the window began is still counted from the window start. Whatever is still in front at
     * the end of the events is counted up to [windowEnd] (pass "now" for today).
     */
    fun summarize(events: List<UsageEvent>, windowStart: Long, windowEnd: Long): UsageSummary {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var currentClass: String? = null
        var currentStart = 0L
        var unlocks = 0
        var screenOns = 0
        var sawEventInWindow = false

        fun close(at: Long) {
            val pkg = current ?: return
            val s = maxOf(currentStart, windowStart)
            val e = minOf(at, windowEnd)
            if (e > s) totals[pkg] = (totals[pkg] ?: 0L) + (e - s)
            current = null
            currentClass = null
        }

        for (ev in events) {
            if (ev.timeMillis >= windowEnd) break
            if (ev.timeMillis >= windowStart) sawEventInWindow = true
            when (ev.type) {
                UsageEventType.RESUMED -> {
                    if (current != ev.packageName) {
                        close(ev.timeMillis)
                        current = ev.packageName
                        currentStart = ev.timeMillis
                    }
                    currentClass = ev.className
                }
                UsageEventType.PAUSED, UsageEventType.STOPPED -> {
                    // A pause of an older activity of the same app (activity transition) must not stop the clock.
                    val sameClass = ev.className == null || currentClass == null || ev.className == currentClass
                    if (current == ev.packageName && sameClass) close(ev.timeMillis)
                }
                UsageEventType.SCREEN_OFF, UsageEventType.LOCK, UsageEventType.SHUTDOWN, UsageEventType.STARTUP ->
                    close(ev.timeMillis)
                UsageEventType.UNLOCK -> if (ev.timeMillis >= windowStart) unlocks++
                UsageEventType.SCREEN_ON -> if (ev.timeMillis >= windowStart) screenOns++
            }
        }
        close(windowEnd)
        return UsageSummary(totals, unlocks, screenOns, sawEventInWindow || totals.isNotEmpty())
    }
}
