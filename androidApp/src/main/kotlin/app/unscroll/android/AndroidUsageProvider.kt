package app.unscroll.android

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import app.unscroll.core.AppClock
import app.unscroll.core.HOUR_MS
import app.unscroll.core.endMillis
import app.unscroll.core.startMillis
import app.unscroll.domain.usage.UsageCalculator
import app.unscroll.domain.usage.UsageEvent
import app.unscroll.domain.usage.UsageEventType
import app.unscroll.domain.usage.UsageSummary
import app.unscroll.platform.UsageProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Screen time from Android's usage events (the same source Digital Wellbeing uses). */
class AndroidUsageProvider(private val context: Context, private val clock: AppClock) : UsageProvider {
    private val usm = context.getSystemService(UsageStatsManager::class.java)

    override suspend fun usageForDay(date: LocalDate): UsageSummary = withContext(Dispatchers.IO) {
        val zone = clock.zone()
        val start = date.startMillis(zone)
        val end = minOf(date.endMillis(zone), clock.nowMillis())
        if (end <= start || usm == null) return@withContext UsageSummary.EMPTY
        val events = ArrayList<UsageEvent>(2048)
        // Start a little early so an app already open at midnight is counted from midnight.
        val query = try {
            usm.queryEvents(start - LOOK_BACK_MS, end)
        } catch (_: SecurityException) {
            return@withContext UsageSummary.EMPTY
        } ?: return@withContext UsageSummary.EMPTY
        val e = UsageEvents.Event()
        while (query.hasNextEvent()) {
            query.getNextEvent(e)
            val type = mapType(e.eventType) ?: continue
            events += UsageEvent(e.timeStamp, e.packageName ?: "", type, e.className)
        }
        UsageCalculator.summarize(events, start, end)
    }

    private fun mapType(t: Int): UsageEventType? = when (t) {
        UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventType.RESUMED
        UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventType.PAUSED
        23 /* ACTIVITY_STOPPED, API 29 */ -> if (Build.VERSION.SDK_INT >= 29) UsageEventType.STOPPED else null
        UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_ON
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_OFF
        UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventType.UNLOCK
        UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventType.LOCK
        26 /* DEVICE_SHUTDOWN, API 29 */ -> UsageEventType.SHUTDOWN
        27 /* DEVICE_STARTUP, API 29 */ -> UsageEventType.STARTUP
        else -> null
    }

    private val excluded: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = context.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }
        (launchers + context.packageName + "com.android.systemui").toSet()
    }

    override fun defaultExcluded(): Set<String> = excluded

    private companion object {
        /** Long enough for a film or a game that was opened in the evening and is still on after midnight. */
        const val LOOK_BACK_MS = 6 * HOUR_MS
    }
}
