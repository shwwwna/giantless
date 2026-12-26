package app.unscroll.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.compose.ui.graphics.asAndroidBitmap
import app.unscroll.ExternalDestination
import app.unscroll.core.formatDuration
import app.unscroll.domain.game.Giant
import app.unscroll.domain.game.GiantMood
import app.unscroll.ui.components.launch
import app.unscroll.ui.giant.GiantColors
import app.unscroll.ui.giant.renderGiant
import app.unscroll.ui.theme.DarkScene
import app.unscroll.ui.theme.LightScene
import app.unscroll.ui.theme.SceneColors
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The home screen widget: the giant as it is on the Today screen, the time left, and the streak and lives when there's room. */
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
    is WidgetContent.Goal -> {
        val giant = GiantPicture(context, this)
        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews(Layouts.associate { (size, views) -> size to views(this, context, giant) })
        } else {
            // In portrait a widget has its smallest width and its largest height.
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val (_, views) = Layouts.lastOrNull { (size) -> size.width <= width && size.height <= height } ?: Layouts.first()
            views(this, context, giant)
        }
    }
}

private fun WidgetContent.Goal.small(context: Context, giant: GiantPicture) = scene(context, R.layout.widget_tall, giant).apply {
    setViewVisibility(R.id.streak, View.GONE)
    setViewVisibility(R.id.lives, View.GONE)
}

private fun WidgetContent.Goal.tall(context: Context, giant: GiantPicture) = scene(context, R.layout.widget_tall, giant)

private fun WidgetContent.Goal.wide(context: Context, giant: GiantPicture) = scene(context, R.layout.widget_wide, giant).apply {
    setTextViewText(R.id.goal, "$leftOrOver today's ${formatDuration(goalMs)}")
}

private fun WidgetContent.Goal.scene(context: Context, @LayoutRes id: Int, giant: GiantPicture) = layout(context, id).apply {
    val sky = when (mood) {
        GiantMood.ASLEEP -> R.drawable.widget_sky
        GiantMood.STIRRING -> R.drawable.widget_sky_stirring
        GiantMood.AWAKE -> R.drawable.widget_sky_awake
    }
    setInt(android.R.id.background, "setBackgroundResource", sky)
    giant.showIn(this)
    setTextViewText(R.id.time, formatDuration(abs(goalMs - usedMs)))
    setTextViewText(R.id.goal, "$leftOrOver ${formatDuration(goalMs)}")
    setTextViewText(R.id.streak, if (streak == 0) "No streak yet" else "$streak-day streak")
    setTextViewText(R.id.lives, if (lives == 1) "1 life" else "$lives lives")
}

private val WidgetContent.Goal.leftOrOver get() = if (mood == GiantMood.AWAKE) "over" else "left of"
private val WidgetContent.Goal.mood get() = Giant.mood(usedMs, goalMs)

/** The giant for one update of the widget, in the colours of light and dark mode. Kept as PNG: a few kB for each layout. */
private class GiantPicture(context: Context, private val goal: WidgetContent.Goal) {
    // Sharp on the home screen, yet small enough for the launcher to load at once.
    private val scale = context.resources.displayMetrics.density.coerceIn(1.5f, 3f)
    private val light = if (Build.VERSION.SDK_INT >= 31) draw(LightScene.giant, LightScene) else null
    private val dark = if (Build.VERSION.SDK_INT >= 31) draw(DarkScene.giant, DarkScene) else null

    fun showIn(views: RemoteViews) {
        if (Build.VERSION.SDK_INT >= 31) {
            views.setIcon(R.id.giant, "setImageIcon", light, dark)
        } else {
            // The launcher can switch to dark mode before the next update, so use colours that suit both skies.
            views.setImageViewIcon(R.id.giant, draw(DarkScene.giant, LightScene))
        }
    }

    private fun draw(giant: GiantColors, scene: SceneColors): Icon {
        val rise = if (goal.goalMs > 0) goal.usedMs.toFloat() / goal.goalMs else 0f
        val picture = renderGiant(giant, scene.sky(goal.mood), goal.mood, Giant.trees(goal.streak), rise, scale)
        val png = ByteArrayOutputStream().also { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        return Icon.createWithData(png, 0, png.size)
    }
}

/** A widget layout that opens the Today screen when tapped. */
private fun layout(context: Context, @LayoutRes id: Int): RemoteViews {
    val intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(MainActivity.EXTRA_DEST, ExternalDestination.TODAY.name)
    val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return RemoteViews(context.packageName, id).apply { setOnClickPendingIntent(android.R.id.background, open) }
}
