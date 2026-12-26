package app.unscroll.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.unscroll.ExternalDestination
import app.unscroll.core.formatDuration
import app.unscroll.core.formatTimeOfDay
import app.unscroll.core.minuteOfDay
import app.unscroll.platform.Notifier
import kotlinx.datetime.TimeZone

class AndroidNotifier(private val context: Context) : Notifier {
    private val nm = NotificationManagerCompat.from(context)

    init {
        val system = context.getSystemService(NotificationManager::class.java)
        system?.createNotificationChannels(
            listOf(
                NotificationChannel(CH_SESSION, "Focus sessions", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Countdown while a focus session runs"
                    setShowBadge(false)
                },
                NotificationChannel(CH_PROGRESS, "Goal and streak", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Goal heads-up, daily results and tier changes"
                },
                NotificationChannel(CH_JAR, "Honor jar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reminders to pay what's in your jar"
                },
                NotificationChannel(CH_WATCH, "Blocking is on", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while Giantless blocks apps without the accessibility service"
                    setShowBadge(false)
                },
            ),
        )
    }

    private fun canPost(): Boolean =
        nm.areNotificationsEnabled() && (
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            )

    private fun openApp(dest: ExternalDestination?, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { dest?.let { putExtra(MainActivity.EXTRA_DEST, it.name) } }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun base(channel: String, title: String, text: String, dest: ExternalDestination?, requestCode: Int) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_unscroll)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(dest, requestCode))
            .setAutoCancel(true)

    @Suppress("MissingPermission")
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        if (canPost()) runCatching { nm.notify(id, builder.build()) }
    }

    override fun sessionStarted(endsAt: Long, strict: Boolean, minutes: Int) {
        val zone = TimeZone.currentSystemDefault()
        val until = formatTimeOfDay(minuteOfDay(endsAt, zone), android.text.format.DateFormat.is24HourFormat(context))
        val builder = base(
            CH_SESSION,
            if (strict) "Taking back $minutes minutes · Strict" else "Taking back $minutes minutes",
            "Distracting apps are blocked until $until.",
            ExternalDestination.FOCUS,
            ID_SESSION,
        )
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setWhen(endsAt)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setChronometerCountDown(true)
        post(ID_SESSION, builder)
    }

    override fun sessionEnded(completed: Boolean, xp: Int, coins: Int, feeText: String?, minutes: Int) {
        nm.cancel(ID_SESSION)
        when {
            completed -> post(ID_SESSION_RESULT, base(CH_PROGRESS, "You took back $minutes minutes", "+$xp XP and +$coins coins. This giant's down.", null, ID_SESSION_RESULT))
            feeText != null -> post(ID_SESSION_RESULT, base(CH_JAR, "Session ended early", "$feeText went into your jar.", ExternalDestination.REWARDS, ID_SESSION_RESULT))
        }
    }

    override fun goalWarning(usedMs: Long, goalMs: Long, reached: Boolean) {
        val title = if (reached) "Hold the line" else "Stand your ground"
        val text = if (reached) "You've reached today's goal, with ${formatDuration(usedMs)} of screen time. Anything more counts against your streak."
        else "${formatDuration(goalMs - usedMs)} left of today's ${formatDuration(goalMs)}."
        post(ID_GOAL, base(CH_PROGRESS, title, text, null, ID_GOAL))
    }

    override fun dayResult(title: String, body: String) = post(ID_DAY, base(CH_PROGRESS, title, body, null, ID_DAY))

    override fun tierResult(title: String, body: String) = post(ID_TIER, base(CH_PROGRESS, title, body, ExternalDestination.REWARDS, ID_TIER))

    override fun jarReminder(owedText: String, recipient: String) {
        val to = recipient.ifBlank { "whoever you chose" }
        post(ID_JAR, base(CH_JAR, "Your jar: $owedText", "Pay $owedText to $to, then mark it paid in Giantless.", ExternalDestination.REWARDS, ID_JAR))
    }

    override fun captureSaved(appLabel: String) =
        post(ID_CAPTURE, base(CH_PROGRESS, "Screen captured", "Captured a screen in $appLabel. Tap to pick what to block.", ExternalDestination.CAPTURE_REVIEW, ID_CAPTURE))

    companion object {
        const val CH_SESSION = "session"
        const val CH_PROGRESS = "progress"
        const val CH_JAR = "jar"
        const val CH_WATCH = "watch"
        private const val ID_SESSION = 1
        private const val ID_SESSION_RESULT = 2
        private const val ID_GOAL = 3
        private const val ID_DAY = 4
        private const val ID_TIER = 5
        private const val ID_JAR = 6
        private const val ID_CAPTURE = 7
    }
}
