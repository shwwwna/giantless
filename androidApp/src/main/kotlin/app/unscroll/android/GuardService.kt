package app.unscroll.android

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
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
import app.unscroll.data.Counters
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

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

    private lateinit var gate: AppGate
    private val foreground get() = gate.foreground

    private var shortsCheckPosted = false
    private var lastShortsActionAt = 0L
    private var shortsStrikes = 0
    private var lastShortsToastAt = 0L
    private var guardCheckPosted = false

    private var overlay: View? = null
    private val activityCache = HashMap<String, Boolean>()
    private val guardPackages by lazy { GUARD_PACKAGES + findSettingsApps() }

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = gate.onScreenOff()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        gate = AppGate(this, graph, scope) { performGlobalAction(GLOBAL_ACTION_HOME) }
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        runCatching { app.bridge.refreshPermissions() }
        scope.launch { graph.capture.armed.collect { updateOverlay() } }
        gate.followRules()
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
        if (!gate.onForeground(pkg)) return
        shortsStrikes = 0
        updateOverlay()
    }

    // ------------------------------------------------------------------ content: missed rechecks, Shorts, strict guard

    private fun onContent(pkg: String) {
        gate.onActivity(pkg)
        if (pkg in graph.blocker.watchedShortsPackages()) scheduleShortsCheck(pkg)
        if (pkg in guardPackages && graph.blocker.strictGuardActive()) scheduleGuardCheck(pkg)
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

    /** Phone makers split Settings into differently named apps, so ask this phone which ones open the pages to guard. */
    private fun findSettingsApps(): Set<String> {
        val self = Uri.fromParts("package", packageName, null)
        return listOf(
            Intent(Settings.ACTION_SETTINGS),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self),
            Intent(Intent.ACTION_DELETE, self),
        ).mapNotNull { runCatching { packageManager.resolveActivity(it, 0)?.activityInfo?.packageName }.getOrNull() }
            .filter { it != "android" && it != packageName } // "android" is the "Open with" chooser.
            .toSet()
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
        gate.showBlock(BlockRequest.guard(pkg, graph.blocker.strictUntil()), again = true)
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
                setColor(getColor(R.color.brand))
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
        /** Settings and installer apps whose Giantless pages are closed in strict mode, besides the ones found on the phone. */
        val GUARD_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.miui.securitycenter",
        )
    }
}
