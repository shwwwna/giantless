package app.unscroll.android

import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.unscroll.core.HOUR_MS
import app.unscroll.platform.PermissionState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Blocks and pauses apps without the accessibility service, which many banking apps refuse to run next to.
 *
 * Reads which app is in front from Android's usage events twice a second while the screen is on. It can't see inside
 * apps, so Shorts and Reels, screen capture and the strict-mode settings guard stay with [GuardService].
 * "Display over other apps" is what lets it bring up the block screen; it never draws over anything.
 */
class AppWatchService : Service() {
    private val graph get() = UnscrollApplication.from(this).graph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> })
    private val reader by lazy { ForegroundReader(getSystemService(UsageStatsManager::class.java)) }
    private lateinit var gate: AppGate
    private var watching: Job? = null

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                watching?.cancel()
                gate.onScreenOff()
            } else {
                watch()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        showNotification()
        gate = AppGate(this, graph, scope) {
            runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        gate.followRules()
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (getSystemService(PowerManager::class.java)?.isInteractive != false) watch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android expects this after every start request, even when already running.
        showNotification()
        if (!isNeeded(UnscrollApplication.from(this).bridge.permissions.value)) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        runCatching { unregisterReceiver(screen) }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun watch() {
        watching?.cancel()
        watching = scope.launch {
            var handled: ForegroundReader.Opened? = null
            // The app in front may have been opened long ago, so look further back the first time.
            var lookBack = HOUR_MS
            while (true) {
                val opened = withContext(Dispatchers.IO) { reader.lastOpened(lookBack) }
                if (opened != null && opened != handled) {
                    handled = opened
                    gate.onForeground(opened.packageName)
                }
                gate.foreground?.let(gate::onActivity)
                lookBack = LOOK_BACK_MS
                delay(POLL_MS)
            }
        }
    }

    private fun showNotification() {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, AndroidNotifier.CH_WATCH)
            .setSmallIcon(R.drawable.ic_stat_unscroll)
            .setColor(getColor(R.color.brand))
            .setContentTitle("Blocking is on")
            .setContentText("Your limits, schedules and pauses are active.")
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (_: IllegalStateException) {
            // Android can refuse this when it restarts the service in the background. Without the catch the app would crash.
            stopSelf()
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 20
        private const val POLL_MS = 500L
        private const val LOOK_BACK_MS = 10_000L

        /** Runs only while it's needed: the accessibility service does the same job, and more, when it's on. */
        fun isNeeded(p: PermissionState): Boolean = !p.accessibility && p.usageAccess && p.overlay

        @Volatile private var running = false

        fun sync(context: Context, permissions: PermissionState) {
            val needed = isNeeded(permissions)
            if (needed == running) return
            val intent = Intent(context, AppWatchService::class.java)
            // Android can refuse a start from the background. The next time the app opens, or the worker runs, tries again.
            runCatching { if (needed) ContextCompat.startForegroundService(context, intent) else context.stopService(intent) }
        }
    }
}

/** Finds the app in front from Android's usage events. */
class ForegroundReader(private val usage: UsageStatsManager?) {
    data class Opened(val packageName: String, val at: Long)

    /** The last app screen opened within [lookBackMs], or null if none was. */
    fun lastOpened(lookBackMs: Long, now: Long = System.currentTimeMillis()): Opened? {
        val events = runCatching { usage?.queryEvents(now - lookBackMs, now + 1_000) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        var last: Opened? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = Opened(event.packageName ?: continue, event.timeStamp)
        }
        return last
    }
}

/** Starts blocking again after a restart or an app update. Creating the application does the work; see [AppWatchService.sync]. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = UnscrollApplication.from(context).bridge.refreshPermissions()
}
