package app.unscroll

import app.unscroll.core.AppClock
import app.unscroll.core.SystemAppClock
import app.unscroll.data.Repository
import app.unscroll.data.UnscrollDatabase
import app.unscroll.platform.CaptureController
import app.unscroll.platform.Notifier
import app.unscroll.platform.PlatformBridge
import app.unscroll.platform.UsageProvider
import app.unscroll.service.BackupService
import app.unscroll.service.Blocker
import app.unscroll.service.EvaluationService
import app.unscroll.service.SessionService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Where the app should navigate when opened from outside (e.g. a notification). */
enum class ExternalDestination { CAPTURE_REVIEW, FOCUS, REWARDS, TODAY }

/** Application-wide object graph, created once per process. */
class AppGraph(
    db: UnscrollDatabase,
    val platform: PlatformBridge,
    val usage: UsageProvider,
    val notifier: Notifier,
    val clock: AppClock = SystemAppClock,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> /* never crash the process (and the accessibility service) on a background failure */ })
    val repo = Repository(db, clock)
    val evaluation = EvaluationService(repo, usage, clock, notifier)
    val sessions = SessionService(repo, notifier)
    val blocker = Blocker(repo, usage, clock, scope)
    val backup = BackupService(repo, platform, blocker, evaluation)
    val capture = CaptureController()
    /** A screen to open next time the main UI is showing; the UI resets it to null once handled. */
    val externalNav = MutableStateFlow<ExternalDestination?>(null)
}
