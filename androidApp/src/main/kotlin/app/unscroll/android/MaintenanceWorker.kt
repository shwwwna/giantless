package app.unscroll.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Every ~15 minutes: finish due sessions, score finished days, update the widget, send reminders, tidy old data. */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = UnscrollApplication.from(applicationContext)
        val graph = app.graph
        runCatching { app.bridge.refreshPermissions() } // Also restarts the app watcher if Android stopped it.
        runCatching { graph.sessions.completeDue() }
        runCatching { graph.evaluation.catchUp() }
        runCatching { GoalWidget.update(app) }
        runCatching { graph.evaluation.checkGoalWarning() }
        runCatching { graph.evaluation.checkJarReminder() }
        runCatching { graph.repo.prune() }
        return Result.success()
    }
}
