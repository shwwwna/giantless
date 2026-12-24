package app.unscroll.android

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.unscroll.AppGraph
import app.unscroll.core.SystemAppClock
import app.unscroll.data.SessionEntity
import app.unscroll.data.createDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

open class UnscrollApplication : Application() {
    lateinit var bridge: AndroidPlatformBridge
        private set
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        bridge = AndroidPlatformBridge(this)
        val clock = SystemAppClock
        graph = AppGraph(
            db = createDatabase(this),
            platform = bridge,
            usage = AndroidUsageProvider(this, clock),
            notifier = AndroidNotifier(this),
            clock = clock,
        )
        graph.scope.launch { graph.repo.ensureSeeded() }
        bridge.refreshPermissions()
        scheduleMaintenance()
        watchSessions()
    }

    private fun scheduleMaintenance() {
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("maintenance", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Completes a session when its time is up: precisely while the process runs, and via an alarm otherwise. */
    private fun watchSessions() {
        var timer: Job? = null
        var first = true
        graph.scope.launch {
            graph.repo.activeSession.distinctUntilChanged { a, b -> a?.id == b?.id && a?.plannedEndAt == b?.plannedEndAt }.collect { session ->
                timer?.cancel()
                setSessionAlarm(session)
                // A restart of the phone clears the countdown notification of a session that is still running.
                if (first && session != null && session.plannedEndAt > graph.clock.nowMillis()) {
                    graph.notifier.sessionStarted(session.plannedEndAt, session.strict, session.plannedMinutes)
                }
                first = false
                if (session != null) {
                    timer = graph.scope.launch {
                        delay((session.plannedEndAt - graph.clock.nowMillis()).coerceAtLeast(0))
                        graph.sessions.completeDue()
                    }
                }
            }
        }
    }

    private fun setSessionAlarm(session: SessionEntity?) {
        val alarms = getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            this, 0, Intent(this, SessionAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (session == null) alarms.cancel(intent)
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, session.plannedEndAt, 60_000L, intent)
    }

    companion object {
        fun from(context: Context): UnscrollApplication = context.applicationContext as UnscrollApplication
    }
}
