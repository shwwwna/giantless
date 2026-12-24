package app.unscroll.android

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import app.unscroll.ExternalDestination
import app.unscroll.core.MINUTE_MS
import app.unscroll.core.today
import app.unscroll.data.Counters
import app.unscroll.domain.block.BlockDecision
import app.unscroll.domain.shorts.NodeInfo
import app.unscroll.domain.shorts.ShortsMatchKind
import app.unscroll.domain.shorts.ShortsMatcher
import app.unscroll.domain.shorts.ShortsRuleSpec
import app.unscroll.platform.CaptureResult
import app.unscroll.ui.components.launch
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * The blocker. Watches which app is in front, shows the block screen when the rules say so,
 * presses Back on Shorts and Reels screens, guards Giantless's own settings pages in strict mode,
 * and hosts the floating capture button.
 */
class GuardService : AccessibilityService() {
    private val app get() = UnscrollApplication.from(this)
    private val graph get() = app.graph
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> })

    private var foreground: String? = null
    private var nextCheckAt = Long.MAX_VALUE
    private var evaluateJob: Job? = null
    private var recheckJob: Job? = null
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L

    private var shortsCheckPosted = false
    private var lastShortsActionAt = 0L
    private var shortsStrikes = 0
    private var lastShortsToastAt = 0L
    private var guardCheckPosted = false

    private var lastChoresAt = 0L
    private var lastCatchUpDay: LocalDate? = null

    private var overlay: View? = null
    private val activityCache = HashMap<String, Boolean>()
    private lateinit var homeApps: Set<String>
    private lateinit var neverBlock: Set<String>

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            foreground?.let { graph.blocker.pauses.left(it, SystemClock.elapsedRealtime()) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        homeApps = runCatching { findHomeApps() }.getOrDefault(emptySet())
        neverBlock = runCatching { buildNeverBlock() }.getOrDefault(emptySet())
        runCatching { app.bridge.refreshPermissions() }
        scope.launch { graph.capture.armed.collect { updateOverlay() } }
        // Rules changed (e.g. a schedule was edited): judge the app in front again.
        scope.launch {
            graph.blocker.snapshot.collect {
                val pkg = foreground
                if (pkg != null && pkg != packageName) evaluate(pkg)
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        removeOverlay()
        runCatching { unregisterReceiver(screenOff) }
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        runCatching { app.bridge.refreshPermissions() }
        return super.onUnbind(intent)
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            handleEvent(event)
        } catch (_: Exception) {
            // An exception here would make Android mark the service as malfunctioning.
        }
    }

    private fun handleEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (isAppWindow(pkg, event.className?.toString())) onForeground(pkg)
                onContent(pkg)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.TYPE_VIEW_SCROLLED -> onContent(pkg)
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ foreground app

    /** True if the event is a full activity coming to the front, not a dialog, keyboard or the notification shade. */
    private fun isAppWindow(pkg: String, cls: String?): Boolean {
        if (pkg == packageName) return true
        if (cls == null) return false
        val key = "$pkg/$cls"
        return activityCache.getOrPut(key) {
            try {
                packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun onForeground(pkg: String) {
        // Before the check below: unlocking to the home screen isn't a change of app, but time has passed.
        if (pkg in homeApps) GoalWidget.refresh(this)
        if (pkg == foreground) return
        val now = SystemClock.elapsedRealtime()
        foreground?.let { graph.blocker.pauses.left(it, now) }
        graph.blocker.pauses.entered(pkg, now)
        foreground = pkg
        recheckJob?.cancel()
        nextCheckAt = Long.MAX_VALUE
        shortsStrikes = 0
        updateOverlay()
        if (pkg == packageName) return
        chores()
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

    private fun showBlock(request: BlockRequest) {
        val now = SystemClock.elapsedRealtime()
        if (request.packageName == lastBlockPkg && now - lastBlockAt < 1_500) return
        lastBlockPkg = request.packageName
        lastBlockAt = now
        try {
            startActivity(request.toIntent(this))
        } catch (_: Exception) {
            performGlobalAction(GLOBAL_ACTION_HOME)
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
        return packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun buildNeverBlock(): Set<String> {
        val dialer = runCatching { getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        return homeApps + listOfNotNull(dialer) + EMERGENCY_AND_SYSTEM + packageName
    }

    // ------------------------------------------------------------------ content: missed rechecks, Shorts, strict guard

    private fun onContent(pkg: String) {
        if (pkg == foreground && graph.blocker.pauses.isAway(pkg)) backAfterScreenOff(pkg)
        if (pkg == foreground && graph.clock.nowMillis() >= nextCheckAt) {
            nextCheckAt = Long.MAX_VALUE
            evaluate(pkg)
        }
        if (pkg in graph.blocker.watchedShortsPackages()) scheduleShortsCheck(pkg)
        if (pkg in GUARD_PACKAGES && graph.blocker.strictGuardActive()) scheduleGuardCheck(pkg)
    }

    /** The app was in front when the screen went off, so no change of app is reported when it comes back. */
    private fun backAfterScreenOff(pkg: String) {
        if (getSystemService(PowerManager::class.java)?.isInteractive == false) return
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        graph.blocker.pauses.entered(pkg, SystemClock.elapsedRealtime())
        evaluate(pkg)
    }

    private fun scheduleShortsCheck(pkg: String) {
        if (shortsCheckPosted) return
        shortsCheckPosted = true
        main.postDelayed({
            shortsCheckPosted = false
            runShortsCheck(pkg)
        }, 250)
    }

    private fun runShortsCheck(pkg: String) {
        val rules = graph.blocker.shortsRules(pkg)
        if (rules.isEmpty() || !graph.blocker.snapshot.value.settings.onboardingDone) return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        findShorts(root, pkg, rules) ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShortsActionAt < 700) return
        // Keeps matching right after Back: the screen is a root tab or Back didn't leave it. Escalate to Home.
        shortsStrikes = if (now - lastShortsActionAt < 4_000) shortsStrikes + 1 else 1
        lastShortsActionAt = now
        if (shortsStrikes >= 3) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            shortsStrikes = 0
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        if (shortsStrikes == 1) {
            graph.launch { graph.repo.incrementCounter(Counters.SHORTS_BLOCKED) }
            if (now - lastShortsToastAt > 30_000) {
                lastShortsToastAt = now
                Toast.makeText(this, "Short videos are blocked by Giantless", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Uses the app's own fast lookups instead of walking the whole tree. */
    private fun findShorts(root: AccessibilityNodeInfo, pkg: String, rules: List<ShortsRuleSpec>): ShortsRuleSpec? {
        for (rule in rules) {
            val candidates = try {
                when (rule.kind) {
                    ShortsMatchKind.VIEW_ID -> root.findAccessibilityNodeInfosByViewId(ShortsMatcher.fullViewId(pkg, rule.pattern))
                    else -> root.findAccessibilityNodeInfosByText(rule.pattern)
                }
            } catch (_: Exception) {
                emptyList()
            }
            if (candidates.any { ShortsMatcher.matches(rule, it.toNodeInfo()) }) return rule
        }
        return null
    }

    private fun scheduleGuardCheck(pkg: String) {
        if (guardCheckPosted) return
        guardCheckPosted = true
        main.postDelayed({
            guardCheckPosted = false
            runGuardCheck(pkg)
        }, 300)
    }

    /** In strict mode, closes Settings and installer screens that mention Giantless (app info, accessibility, uninstall). */
    private fun runGuardCheck(pkg: String) {
        if (!graph.blocker.strictGuardActive()) return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val label = getString(R.string.app_name)
        val mentionsUs = try {
            root.findAccessibilityNodeInfosByText(label).any { it.isVisibleToUser }
        } catch (_: Exception) {
            false
        }
        if (!mentionsUs) return
        performGlobalAction(GLOBAL_ACTION_BACK)
        lastBlockPkg = null
        showBlock(BlockRequest.guard(pkg, graph.blocker.strictUntil()))
    }

    // ------------------------------------------------------------------ capture tool

    private fun updateOverlay() {
        val show = graph.capture.armed.value && foreground != null && foreground != packageName
        if (show && overlay == null) addOverlay() else if (!show && overlay != null) removeOverlay()
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun addOverlay() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
        val button = TextView(this).apply {
            text = "Capture"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 15f
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0xFF0F766E.toInt())
            }
            elevation = dp(6).toFloat()
            contentDescription = "Capture this screen for Giantless. Hold to cancel."
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = dp(12)
            y = resources.displayMetrics.heightPixels / 3
        }
        // Drag vertically to move it out of the way; tap to capture; hold to cancel.
        var downY = 0f
        var startY = 0
        var moved = false
        button.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY; startY = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (e.rawY - downY).toInt()
                    if (kotlin.math.abs(dy) > dp(6)) moved = true
                    if (moved) {
                        lp.y = (startY + dy).coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(v, lp) }
                    }
                }
            }
            moved
        }
        button.setOnClickListener { capture() }
        button.setOnLongClickListener {
            graph.capture.disarm()
            Toast.makeText(this, "Capture cancelled", Toast.LENGTH_SHORT).show()
            true
        }
        try {
            wm.addView(button, lp)
            overlay = button
            Toast.makeText(this, "Open the screen you want blocked, then tap Capture.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            overlay = null
        }
    }

    private fun removeOverlay() {
        val v = overlay ?: return
        overlay = null
        runCatching { getSystemService(WindowManager::class.java)?.removeView(v) }
    }

    private fun capture() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg == packageName) return
        val ids = LinkedHashSet<String>()
        val descriptions = LinkedHashSet<String>()
        val texts = LinkedHashSet<String>()
        val prefix = "$pkg:id/"
        walk(root, maxNodes = 5_000) { n ->
            if (!n.isVisibleToUser) return@walk
            n.viewIdResourceName?.takeIf { it.startsWith(prefix) }?.let(ids::add)
            n.contentDescription?.toString()?.trim()?.takeIf { it.length in 2..80 }?.let(descriptions::add)
            n.text?.toString()?.trim()?.takeIf { it.length in 2..60 }?.let(texts::add)
        }
        graph.capture.submit(
            CaptureResult(
                packageName = pkg,
                appLabel = app.bridge.appLabel(pkg),
                at = graph.clock.nowMillis(),
                viewIds = ids.toList(),
                descriptions = descriptions.take(80),
                texts = texts.take(80),
            ),
        )
        removeOverlay()
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_DEST, ExternalDestination.CAPTURE_REVIEW.name)
        try {
            startActivity(open)
        } catch (_: Exception) {
            graph.notifier.captureSaved(app.bridge.appLabel(pkg))
        }
    }

    private inline fun walk(root: AccessibilityNodeInfo, maxNodes: Int, visit: (AccessibilityNodeInfo) -> Unit) {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var count = 0
        while (stack.isNotEmpty() && count < maxNodes) {
            val n = stack.removeLast()
            count++
            visit(n)
            for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let(stack::addLast)
        }
    }

    private fun AccessibilityNodeInfo.toNodeInfo() = NodeInfo(
        viewId = viewIdResourceName,
        desc = contentDescription?.toString(),
        text = text?.toString(),
        visible = isVisibleToUser,
        selected = isSelected,
    )

    companion object {
        /** Settings and installer apps whose Giantless pages are closed in strict mode. */
        val GUARD_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.miui.securitycenter",
        )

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
