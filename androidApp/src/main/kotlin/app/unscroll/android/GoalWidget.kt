package app.unscroll.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.style.AbsoluteSizeSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.core.text.bold
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import app.unscroll.ExternalDestination
import app.unscroll.core.formatDuration
import app.unscroll.ui.components.launch
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The home screen widget: time left today in a ring, with the goal, streak and lives when there's room. */
class GoalWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = UnscrollApplication.from(context)
        app.graph.scope.launch {
            try {
                update(app)
            } finally {
                pending.finish()
            }
        }
    }

    /** Called after a resize. From Android 12 the launcher switches layouts by itself. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        if (Build.VERSION.SDK_INT < 31) onUpdate(context, manager, intArrayOf(id))
    }

    companion object {
        /** Runs [update] in the background. */
        fun refresh(context: Context) {
            val app = UnscrollApplication.from(context)
            app.graph.launch { update(app) }
        }

        /** Puts current numbers on every placed widget. Throws if they can't be read; the widgets then keep what they show. */
        suspend fun update(app: UnscrollApplication) {
            val manager = app.getSystemService(AppWidgetManager::class.java) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, GoalWidget::class.java))
            if (ids.isEmpty()) return
            val content = load(app)
            ids.forEach { manager.updateAppWidget(it, content.toViews(app, manager.getAppWidgetOptions(it))) }
        }

        private suspend fun load(app: UnscrollApplication): WidgetContent {
            val graph = app.graph
            if (!graph.repo.settings().onboardingDone) return WidgetContent.Message("Tap to finish setting up Giantless.")
            app.bridge.refreshPermissions()
            if (!app.bridge.permissions.value.usageAccess) {
                return WidgetContent.Message("Giantless can't read your screen time. Tap to fix it.")
            }
            graph.evaluation.catchUp() // After midnight, yesterday's result can change the streak and lives.
            val today = graph.evaluation.todayUsage()
            val profile = graph.repo.profile()
            return WidgetContent.Goal(today.totalMs, today.goalMs, profile.streak, profile.lives)
        }
    }
}

internal sealed interface WidgetContent {
    data class Message(val text: String) : WidgetContent
    data class Goal(val usedMs: Long, val goalMs: Long, val streak: Int, val lives: Int) : WidgetContent
}

/**
 * The layouts, each with the smallest widget (in dp) it suits. The last one that fits is used; from Android 12 the
 * launcher takes the closest one that fits, which for these sizes is the same one. Launchers shape their cells
 * differently, so a 2x2 widget can be square or twice as tall as it is wide.
 */
private val Layouts = listOf(
    SizeF(110f, 110f) to WidgetContent.Goal::small,
    SizeF(110f, 210f) to WidgetContent.Goal::tall,
    SizeF(250f, 130f) to WidgetContent.Goal::wide,
    SizeF(250f, 260f) to WidgetContent.Goal::tall,
)

/** [options] are the widget's size options from the launcher, only needed before Android 12. */
internal fun WidgetContent.toViews(context: Context, options: Bundle): RemoteViews = when (this) {
    is WidgetContent.Message -> layout(context, R.layout.widget_message).apply { setTextViewText(R.id.message, text) }
    is WidgetContent.Goal -> if (Build.VERSION.SDK_INT >= 31) {
        RemoteViews(Layouts.associate { (size, views) -> size to views(this, context) })
    } else {
        // In portrait a widget has its smallest width and its largest height.
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val (_, views) = Layouts.lastOrNull { (size) -> size.width <= width && size.height <= height } ?: Layouts.first()
        views(this, context)
    }
}

private fun WidgetContent.Goal.small(context: Context) = layout(context, R.layout.widget_small).apply {
    setRing(context, ringLevel, difference, leftOrOver)
}

private fun WidgetContent.Goal.tall(context: Context) = layout(context, R.layout.widget_tall).apply {
    setRing(context, ringLevel, difference, leftOrOver)
    setTextViewText(R.id.goal, goalText)
    setTextViewText(R.id.streak, stacked("$streak", "day streak", RelativeSizeSpan(0.6f)))
    setTextViewText(R.id.lives, stacked("$lives", if (lives == 1) "life" else "lives", RelativeSizeSpan(0.6f)))
}

private fun WidgetContent.Goal.wide(context: Context) = layout(context, R.layout.widget_wide).apply {
    setRing(context, ringLevel, formatDuration(usedMs), "used")
    setTextViewText(R.id.time_left, "$difference $leftOrOver")
    setTextViewText(R.id.goal, goalText)
    setTextViewText(R.id.streak, if (streak == 0) "No streak yet" else "$streak-day streak")
    setTextViewText(R.id.lives, if (lives == 1) "1 life" else "$lives lives")
}

private val WidgetContent.Goal.over get() = usedMs > goalMs
private val WidgetContent.Goal.difference get() = formatDuration(abs(goalMs - usedMs))
private val WidgetContent.Goal.leftOrOver get() = if (over) "over" else "left"
private val WidgetContent.Goal.goalText get() = "${if (over) "" else "of "}today's ${formatDuration(goalMs)} goal"

/**
 * See widget_ring.xml. Starts at 1 because a new ImageView is already at 0: Android would skip setting it again, and
 * could show an older ring from its drawable cache.
 */
private val WidgetContent.Goal.ringLevel get() = if (over) 10_001 else (usedMs * 10_000 / goalMs).toInt().coerceAtLeast(1)

/** The label keeps its size when a small ring shrinks the number. */
private fun RemoteViews.setRing(context: Context, level: Int, value: String, label: String) {
    setInt(R.id.ring, "setImageLevel", level)
    val labelSize = AbsoluteSizeSpan(context.resources.getDimensionPixelSize(R.dimen.widget_ring_label))
    setTextViewText(R.id.ring_text, stacked(value, label, labelSize))
}

/** [value] in bold, with [label] under it in its own size. */
private fun stacked(value: String, label: String, labelSize: MetricAffectingSpan): CharSequence = buildSpannedString {
    bold { appendLine(value) }
    inSpans(labelSize) { append(label) }
}

/** A widget layout that opens the Today screen when tapped. */
private fun layout(context: Context, @LayoutRes id: Int): RemoteViews {
    val intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(MainActivity.EXTRA_DEST, ExternalDestination.TODAY.name)
    val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return RemoteViews(context.packageName, id).apply { setOnClickPendingIntent(android.R.id.background, open) }
}
