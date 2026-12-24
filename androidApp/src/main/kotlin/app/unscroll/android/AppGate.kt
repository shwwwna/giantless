package app.unscroll.android

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.TelecomManager
import app.unscroll.AppGraph
import app.unscroll.core.MINUTE_MS
import app.unscroll.core.today
import app.unscroll.data.Counters
import app.unscroll.domain.block.BlockDecision
import app.unscroll.ui.components.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * What happens when an app comes to the front: allow it, block it, or pause first. It doesn't know how the app was
 * detected, so it works the same under [GuardService] and [AppWatchService]. Use it from the main thread only.
 */
class AppGate(
    private val context: Context,
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    /** Used when the block screen can't be shown. */
    private val goHome: () -> Unit,
) {
    var foreground: String? = null
        private set

    private var nextCheckAt = Long.MAX_VALUE
    private var evaluateJob: Job? = null
    private var recheckJob: Job? = null
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var lastChoresAt = 0L
    private var lastCatchUpDay: LocalDate? = null

    private val homeApps: Set<String> = runCatching { findHomeApps() }.getOrDefault(emptySet())
    private val neverBlock: Set<String> = runCatching { buildNeverBlock() }.getOrDefault(emptySet())

    /** Judges the app in front again whenever the rules change (e.g. a schedule was edited). */
    fun followRules() {
        scope.launch {
            graph.blocker.snapshot.collect {
                val pkg = foreground
                if (pkg != null && pkg != context.packageName) evaluate(pkg)
            }
        }
    }

    /** [pkg] came to the front. Returns false if it already was. */
    fun onForeground(pkg: String): Boolean {
        // Before the check below: unlocking to the home screen isn't a change of app, but time has passed.
        if (pkg in homeApps) GoalWidget.refresh(context)
        if (pkg == foreground) return false
        val now = SystemClock.elapsedRealtime()
        foreground?.let { graph.blocker.pauses.left(it, now) }
        graph.blocker.pauses.entered(pkg, now)
        foreground = pkg
        recheckJob?.cancel()
        nextCheckAt = Long.MAX_VALUE
        if (pkg != context.packageName) {
            chores()
            evaluate(pkg)
        }
        return true
    }

    /** Something happened in [pkg]. Catches a missed recheck, and the return to an app after the screen was off. */
    fun onActivity(pkg: String) {
        if (pkg != foreground) return
        if (graph.blocker.pauses.isAway(pkg)) backAfterScreenOff(pkg)
        if (graph.clock.nowMillis() >= nextCheckAt) {
            nextCheckAt = Long.MAX_VALUE
            evaluate(pkg)
        }
    }

    fun onScreenOff() {
        foreground?.let { graph.blocker.pauses.left(it, SystemClock.elapsedRealtime()) }
    }

    /** The app was in front when the screen went off, so no change of app is reported when it comes back. */
    private fun backAfterScreenOff(pkg: String) {
        if (context.getSystemService(PowerManager::class.java)?.isInteractive == false) return
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        graph.blocker.pauses.entered(pkg, SystemClock.elapsedRealtime())
        evaluate(pkg)
    }

    private fun evaluate(pkg: String) {
        if (pkg in neverBlock) return
        evaluateJob?.cancel()
        evaluateJob = scope.launch {
            val decision = runCatching { graph.blocker.decide(pkg) }.getOrNull() ?: return@launch
            if (foreground != pkg) return@launch
            when (decision) {
                is BlockDecision.Allow -> decision.recheckAt?.let { scheduleRecheck(pkg, it) }
                is BlockDecision.Block -> showBlock(BlockRequest.of(pkg, decision))
                is BlockDecision.AskIntention -> showBlock(BlockRequest.of(pkg, decision))
                is BlockDecision.Pause -> showBlock(BlockRequest.of(pkg, decision))
            }
        }
    }

    private fun scheduleRecheck(pkg: String, at: Long) {
        nextCheckAt = at
        recheckJob?.cancel()
        recheckJob = scope.launch {
            delay((at - graph.clock.nowMillis()).coerceAtLeast(0) + 500)
            if (foreground == pkg) evaluate(pkg)
        }
    }

    /** [again] shows it even if the same app was blocked a moment ago. */
    fun showBlock(request: BlockRequest, again: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val wait = lastBlockAt + REPEAT_BLOCK_MS - now
        if (!again && request.packageName == lastBlockPkg && wait > 0) {
            // Closed and opened again right away. Look again shortly, or the app would stay open unblocked.
            scheduleRecheck(request.packageName, graph.clock.nowMillis() + wait)
            return
        }
        lastBlockPkg = request.packageName
        lastBlockAt = now
        try {
            context.startActivity(request.toIntent(context))
        } catch (_: Exception) {
            goHome()
        }
        graph.launch { graph.repo.incrementCounter(Counters.BLOCKS_SHOWN) }
    }

    /** Cheap periodic work while the phone is in use: goal heads-up and scoring after midnight. */
    private fun chores() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastChoresAt < 3 * MINUTE_MS) return
        lastChoresAt = now
        val today = graph.clock.today()
        val newDay = today != lastCatchUpDay
        lastCatchUpDay = today
        graph.launch {
            if (newDay) graph.evaluation.catchUp()
            graph.evaluation.checkGoalWarning()
        }
    }

    private fun findHomeApps(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun buildNeverBlock(): Set<String> {
        val dialer = runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        return homeApps + listOfNotNull(dialer) + EMERGENCY_AND_SYSTEM + context.packageName
    }

    private companion object {
        /** The same app doesn't get a second block screen within this time. */
        const val REPEAT_BLOCK_MS = 1_500L

        /** Never blocked, whatever the rules say: system UI and emergency calling. */
        val EMERGENCY_AND_SYSTEM = setOf(
            "com.android.systemui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.dialer",
            "com.google.android.apps.safetyhub",
        )
    }
}
