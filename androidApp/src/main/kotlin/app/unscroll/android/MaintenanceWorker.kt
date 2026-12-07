package app.unscroll.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Every ~15 minutes: finish due sessions, score finished days, send reminders, tidy old data. */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = UnscrollApplication.from(applicationContext).graph
        runCatching { graph.sessions.completeDue() }
        runCatching { graph.evaluation.catchUp() }
        runCatching { graph.evaluation.checkGoalWarning() }
        runCatching { graph.evaluation.checkJarReminder() }
        runCatching { graph.repo.prune() }
        return Result.success()
    }
}
