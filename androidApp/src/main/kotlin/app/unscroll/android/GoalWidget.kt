package app.unscroll.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import app.unscroll.ExternalDestination
import app.unscroll.core.formatDuration
import app.unscroll.domain.game.Cairn
import app.unscroll.domain.game.Footing
import app.unscroll.ui.components.launch
import app.unscroll.ui.scene.renderValley
import app.unscroll.ui.theme.DayScene
import app.unscroll.ui.theme.NightScene
import app.unscroll.ui.theme.SceneColors
import app.unscroll.ui.today.todayMessage
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The home screen widget: the valley of the Today screen, its message, the time left, and the streak and lives when there's room. */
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
            val biggest = today.summary.topApps(today.excluded, 1).firstOrNull()?.first
            return WidgetContent.Goal(today.totalMs, today.goalMs, profile.streak, profile.lives, biggest?.let(app.bridge::appIcon))
        }
    }
}

internal sealed interface WidgetContent {
    data class Message(val text: String) : WidgetContent
    data class Goal(
        val usedMs: Long,
        val goalMs: Long,
        val streak: Int,
        val lives: Int,
        /** The app that took the most time today: the giant's face. */
        val icon: ImageBitmap? = null,
    ) : WidgetContent
}

/**
 * The layouts, each with the smallest widget (in dp) it suits. The last one that fits is used; from Android 12 the
 * launcher takes the closest one that fits, which for these sizes is the same one. Launchers shape their cells
 * differently, so a 2x2 widget can be square or twice as tall as it is wide.
 */
private val Layouts = listOf(
    Form(SizeF(110f, 110f), Size(190f, 84f), WidgetContent.Goal::small),
    Form(SizeF(150f, 150f), Size(190f, 114f), WidgetContent.Goal::small),
    Form(SizeF(210f, 110f), Size(340f, 136f), WidgetContent.Goal::small, aside = true),
    Form(SizeF(110f, 210f), Size(190f, 114f), WidgetContent.Goal::tall),
    Form(SizeF(250f, 130f), Size(340f, 136f), WidgetContent.Goal::wide, aside = true),
    Form(SizeF(420f, 110f), Size(500f, 105f), WidgetContent.Goal::wide, aside = true),
    Form(SizeF(250f, 260f), Size(300f, 180f), WidgetContent.Goal::tall),
)

/**
 * One way to lay out the widget, for a widget of at least [size].
 *
 * @param picture size of the valley in dp. It fills the width of the widget, so what counts is its shape: low enough to stay
 * below the words.
 * @param aside leaves the left half of the valley free, for words beside the hero.
 */
private class Form(val size: SizeF, val picture: Size, val views: WidgetContent.Goal.(Context, Valley) -> RemoteViews, val aside: Boolean = false)

/** [options] are the widget's size options from the launcher, only needed before Android 12. */
internal fun WidgetContent.toViews(context: Context, options: Bundle): RemoteViews = when (this) {
    is WidgetContent.Message -> layout(context, R.layout.widget_message).apply { setTextViewText(R.id.message, text) }
    is WidgetContent.Goal -> {
        fun views(form: Form) = form.views(this, context, Valley(context, this, form))
        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews(Layouts.associate { it.size to views(it) })
        } else {
            // In portrait a widget has its smallest width and its largest height.
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            views(Layouts.lastOrNull { it.size.width <= width && it.size.height <= height } ?: Layouts.first())
        }
    }
}

private fun WidgetContent.Goal.small(context: Context, valley: Valley) = scene(context, R.layout.widget_tall, valley).apply {
    listOf(R.id.headline, R.id.streak, R.id.lives).forEach { setViewVisibility(it, View.GONE) }
}

private fun WidgetContent.Goal.tall(context: Context, valley: Valley) = scene(context, R.layout.widget_tall, valley)

private fun WidgetContent.Goal.wide(context: Context, valley: Valley) = scene(context, R.layout.widget_wide, valley).apply {
    setTextViewText(R.id.goal, "$leftOrOver today's ${formatDuration(goalMs)}")
}

private fun WidgetContent.Goal.scene(context: Context, @LayoutRes id: Int, valley: Valley) = layout(context, id).apply {
    val sky = when (footing) {
        Footing.AHEAD -> R.drawable.widget_sky
        Footing.CLOSE -> R.drawable.widget_sky_close
        Footing.OVER -> R.drawable.widget_sky_over
    }
    setInt(android.R.id.background, "setBackgroundResource", sky)
    valley.showIn(this)
    setTextViewText(R.id.headline, todayMessage(footing).replace('\n', ' '))
    setTextViewText(R.id.time, formatDuration(abs(goalMs - usedMs)))
    setTextViewText(R.id.goal, "$leftOrOver ${formatDuration(goalMs)}")
    setTextViewText(R.id.streak, if (streak > 0) "$streak-day streak" else "No streak yet")
    setTextViewText(R.id.lives, if (lives == 1) "1 life" else "$lives lives")
    // This sky is dark in light mode too. On the others, the layout's own colour follows the mode.
    if (footing == Footing.OVER) listOf(R.id.headline, R.id.time, R.id.goal).forEach { setTextColor(it, Color.WHITE) }
}

private val WidgetContent.Goal.leftOrOver get() = if (footing == Footing.OVER) "over" else "left of"
private val WidgetContent.Goal.footing get() = Footing.of(usedMs, goalMs)

/** Today's valley for one update of the widget, in the colours of light and dark mode. Kept as PNG, which is small for flat colours. */
private class Valley(context: Context, private val goal: WidgetContent.Goal, private val form: Form) {
    // Sharp on the home screen, yet small enough for the launcher to load at once.
    private val scale = context.resources.displayMetrics.density.coerceIn(1.5f, 2.25f)
    private val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val day by lazy { draw(DayScene) }
    private val dark by lazy { draw(NightScene) }

    fun showIn(views: RemoteViews) {
        // Before Android 12 the launcher can't choose, so the picture follows the mode at the next update.
        if (Build.VERSION.SDK_INT >= 31) views.setIcon(R.id.scene, "setImageIcon", day, dark)
        else views.setImageViewIcon(R.id.scene, if (night) dark else day)
    }

    private fun draw(scene: SceneColors): Icon {
        val rise = if (goal.goalMs > 0) goal.usedMs.toFloat() / goal.goalMs else 0f
        val picture = renderValley(scene, goal.footing, rise, goal.icon, Cairn.stones(goal.streak), form.picture, scale, form.aside)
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
