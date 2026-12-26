package app.unscroll.android

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.allViews
import app.unscroll.ui.theme.DayScene
import app.unscroll.ui.theme.NightScene
import app.unscroll.ui.theme.SceneColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * Shows the widget at sizes a launcher can give it, and draws contact sheets to build/screenshots. Launchers differ,
 * so this is not a substitute for running on a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class GoalWidgetTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val density = activity.resources.displayMetrics.density

    private val min = 60_000L
    private val goal = WidgetContent.Goal(usedMs = 47 * min, goalMs = 120 * min, streak = 6, lives = 2)
    private val nearGoal = goal.copy(usedMs = 107 * min)
    private val overGoal = goal.copy(usedMs = 142 * min, streak = 0, lives = 1)

    /** From Android 12 the launcher picks the layout. Before that, the widget does. Both must agree. */
    @Test @Config(sdk = [30, 35])
    fun detailsGoWhereThereIsRoom() {
        val small = listOf("13m", "left of 2h")
        val tall = listOf("Stand your ground.") + small + listOf("6-day streak", "2 lives")
        val wide = listOf("Stand your ground.", "13m", "left of today's 2h", "6-day streak", "2 lives")
        // 2x2 and 4x2 cells, on a launcher with roughly square cells, an older Pixel and the Android 16 emulator.
        assertEquals(small, widget(nearGoal, 170, 190).texts())
        assertEquals(wide, widget(nearGoal, 345, 190).texts())
        assertEquals(tall, widget(nearGoal, 130, 220).texts())
        assertEquals(wide, widget(nearGoal, 276, 220).texts())
        assertEquals(tall, widget(nearGoal, 148, 285).texts())
        assertEquals(tall, widget(nearGoal, 303, 285).texts())
    }

    @Test fun overTheGoal() {
        assertEquals(listOf("22m", "over 2h"), widget(overGoal, 170, 170).texts())
        assertEquals(listOf("Get back up.", "22m", "over today's 2h", "No streak yet", "1 life"), widget(overGoal, 330, 170).texts())
    }

    @Test fun skyFollowsTheDay() {
        assertSky(R.color.widget_sky, usedMs = 0)
        assertSky(R.color.widget_sky, usedMs = 95 * min)
        assertSky(R.color.widget_sky_close, usedMs = 96 * min)
        assertSky(R.color.widget_sky_close, usedMs = 120 * min)
        assertSky(R.color.widget_sky_over, usedMs = 120 * min + 1)
    }

    /** The launcher and Android's start window can't read the Compose theme, so the colours are written down twice. */
    @Test fun coloursMatchTheTheme() = assertColours(DayScene)

    @Test @Config(qualifiers = "+night")
    fun coloursMatchTheDarkTheme() = assertColours(NightScene)

    private fun assertColours(scene: SceneColors) {
        fun assertSame(@ColorRes resource: Int, color: Color) = assertEquals(Integer.toHexString(color.toArgb()), Integer.toHexString(activity.getColor(resource)))
        assertSame(R.color.widget_sky, scene.ahead.top)
        assertSame(R.color.widget_sky_low, scene.ahead.low)
        assertSame(R.color.widget_sky_close, scene.close.top)
        assertSame(R.color.widget_sky_close_low, scene.close.low)
        assertSame(R.color.widget_sky_over, scene.over.top)
        assertSame(R.color.widget_sky_over_low, scene.over.low)
        assertSame(R.color.widget_text, scene.ahead.ink)
        assertSame(R.color.widget_text, scene.close.ink)
        assertEquals(Color.White, scene.over.ink)
        assertSame(R.color.widget_ground, scene.ground)
    }

    /** The picture reaches from side to side and stands on the ground, without a gap, at every size. */
    @Test @Config(sdk = [30, 35])
    fun valleyFillsTheWidth() {
        listOf(110 to 110, 170 to 170, 130 to 220, 345 to 190, 250 to 130, 303 to 285, 500 to 130).forEach { (width, height) ->
            val widget = widget(overGoal, width, height)
            val scene = widget.findViewById<View>(R.id.scene)
            assertEquals("width at $width x $height", widget.width, scene.width)
            assertEquals("bottom at $width x $height", (scene.parent as View).height, scene.bottom)
            assertTrue("large enough at $width x $height", scene.height > widget.height * 0.3)
        }
    }

    /** Android refuses an update of more than 1 MB, shared with everything else the app is sending. */
    @Test @Config(qualifiers = "+xxhdpi")
    fun updateIsSmallEnoughToSend() {
        val icon = ImageBitmap(192, 192).also { picture ->
            val pixels = picture.asAndroidBitmap()
            for (x in 0 until 192) for (y in 0 until 192) pixels.setPixel(x, y, 0xFF000000.toInt() or (x * y * 2654435))
        }
        val parcel = Parcel.obtain()
        nearGoal.copy(icon = icon).toViews(activity, Bundle()).writeToParcel(parcel, 0)
        assertTrue("${parcel.dataSize() / 1024} kB", parcel.dataSize() < 600 * 1024)
        parcel.recycle()
    }

    @Test fun tapOpensToday() {
        listOf(goal, WidgetContent.Message("Tap to finish setting up Giantless.")).forEach { content ->
            widget(content, 170, 170).findViewById<View>(android.R.id.background).performClick()
            val opened = shadowOf(activity).nextStartedActivity
            assertEquals(MainActivity::class.java.name, opened?.component?.className)
            assertEquals("TODAY", opened?.getStringExtra(MainActivity.EXTRA_DEST))
        }
    }

    @Test fun light() = sheet("16-widget")

    @Test @Config(qualifiers = "+night")
    fun dark() = sheet("17-widget-dark")

    @Test fun largestFont() {
        RuntimeEnvironment.setFontScale(2f)
        sheet("18-widget-font-200")
    }

    // The widget picker's previews. When the widget's look changes, copy them to widget_preview.png in
    // res/drawable-xxhdpi and res/drawable-night-xxhdpi.

    @Test @Config(qualifiers = "+xxhdpi")
    fun preview() = saveScreenshot("widget-preview", draw(widget(goal, 170, 170)))

    @Test @Config(qualifiers = "+night-xxhdpi")
    fun previewDark() = saveScreenshot("widget-preview-dark", draw(widget(goal, 170, 170)))

    /** The widget as a launcher shows it, with its size in dp. */
    private fun widget(content: WidgetContent, width: Int, height: Int): View {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        }
        val views = content.toViews(activity, options).sent()
        val host = if (Build.VERSION.SDK_INT >= 31) AppWidgetHostView(activity) else FrameLayout(activity)
        activity.setContentView(host)
        host.layout(width, height)
        if (host is AppWidgetHostView) {
            // Robolectric replaces updateAppWidget with a simpler one that ignores the size. Call Android's.
            Shadow.directlyOn<Unit, AppWidgetHostView>(
                host, AppWidgetHostView::class.java, "updateAppWidget", ClassParameter.from(RemoteViews::class.java, views),
            )
        } else {
            host.addView(views.apply(activity, host))
        }
        host.layout(width, height)
        return host
    }

    private fun View.layout(width: Int, height: Int) {
        fun exactly(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
        measure(exactly(width), exactly(height))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    /** A copy made the way it reaches the launcher: written out by Giantless and read back in another process. */
    private fun RemoteViews.sent(): RemoteViews {
        val parcel = Parcel.obtain()
        writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        return RemoteViews.CREATOR.createFromParcel(parcel).also { parcel.recycle() }
    }

    private fun draw(view: View): Bitmap =
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    private fun View.textViews() = allViews.filterIsInstance<TextView>().filter { it.visibility == View.VISIBLE }.toList()

    private fun View.texts() = textViews().map { it.text.toString() }

    /** Checks the sky at the top edge, where nothing is in front of it. */
    private fun assertSky(@ColorRes colour: Int, usedMs: Long) {
        val widget = widget(goal.copy(usedMs = usedMs), 170, 170)
        assertEquals(Integer.toHexString(activity.getColor(colour)), Integer.toHexString(draw(widget).getPixel(widget.width / 2, 0)))
    }

    private fun assertNothingCutOff(widget: View) = widget.textViews().forEach {
        val text = it.layout
        val room = it.height - it.compoundPaddingTop - it.compoundPaddingBottom
        assertTrue("\"${it.text}\" needs more lines", text.lineCount <= it.maxLines)
        assertTrue("\"${it.text}\" is too tall", text.height <= room)
        assertTrue("\"${it.text}\" is too wide", (0 until text.lineCount).all { line -> text.getLineMax(line) <= text.width })
    }

    private class Shot(val content: WidgetContent, val width: Int, val height: Int)

    /** Every state, at sizes from the smallest to a full row, on a plain wallpaper. */
    private fun sheet(name: String) {
        val noAccess = WidgetContent.Message("Giantless can't read your screen time. Tap to fix it.")
        val noSetup = WidgetContent.Message("Tap to finish setting up Giantless.")
        val longGoal = goal.copy(usedMs = 107 * min, goalMs = 705 * min, streak = 365)
        val rows = listOf(
            listOf(Shot(goal, 170, 170), Shot(nearGoal, 170, 170), Shot(overGoal, 170, 170), Shot(goal.copy(usedMs = 0), 170, 170)),
            listOf(Shot(nearGoal, 345, 190), Shot(overGoal, 276, 220), Shot(goal, 110, 110)),
            listOf(Shot(longGoal, 380, 200), Shot(longGoal, 250, 130)),
            listOf(Shot(goal, 148, 285), Shot(overGoal, 130, 220), Shot(longGoal, 110, 210), Shot(nearGoal, 303, 285)),
            listOf(Shot(longGoal, 500, 130), Shot(goal, 245, 170)),
            listOf(Shot(noAccess, 330, 170), Shot(noAccess, 170, 170), Shot(noSetup, 110, 110)),
        )
        val gap = 16
        val width = gap + rows.maxOf { row -> row.sumOf { it.width + gap } }
        val height = gap + rows.sumOf { row -> row.maxOf { it.height } + gap }
        val bitmap = Bitmap.createBitmap((width * density).toInt(), (height * density).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF6B8CAE.toInt())
        var y = gap
        rows.forEach { row ->
            var x = gap
            row.forEach {
                val widget = widget(it.content, it.width, it.height)
                assertNothingCutOff(widget)
                canvas.drawBitmap(draw(widget), x * density, y * density, null)
                x += it.width + gap
            }
            y += row.maxOf { it.height } + gap
        }
        saveScreenshot(name, bitmap)
    }
}
