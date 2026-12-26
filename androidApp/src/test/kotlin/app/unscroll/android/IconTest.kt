package app.unscroll.android

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.unscroll.ui.scene.drawAppIcon
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the launcher, themed and notification icons the way Android shows them, to build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "xhdpi")
class IconTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val icon get() = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable

    @Test fun sheet() {
        val bitmap = Bitmap.createBitmap(1480, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFE9ECEF.toInt())
        var x = 40f
        listOf(50f, 27f, 12f).forEach { corner -> // Percent of the width: circle, squircle, rounded square.
            canvas.drawBitmap(masked(400, corner) { drawLayers(it, 400) }, x, 40f, null)
            x += 440f
        }
        x = 40f
        listOf(192, 144, 96, 72, 48).forEach { size ->
            canvas.drawBitmap(masked(size, 50f) { drawLayers(it, size) }, x, 480f, null)
            x += size + 40f
        }
        listOf(0xFFCFE5F5.toInt() to 0xFF1B4965.toInt(), 0xFF2B2B40.toInt() to 0xFFD9D2FF.toInt()).forEach { (back, front) ->
            canvas.drawBitmap(
                masked(192, 50f) {
                    it.drawColor(back)
                    icon.monochrome!!.apply { setTint(front) }.drawLayer(it, 192)
                },
                x, 480f, null,
            )
            x += 232f
        }
        // The status bar and the notification shade.
        canvas.drawRect(0f, 700f, 1480f, 900f, Paint().apply { color = 0xFF20302C.toInt() })
        x = 40f
        listOf(48, 72, 160).forEach { size ->
            context.getDrawable(R.drawable.ic_stat_unscroll)!!.apply { setBounds(0, 0, size, size) }.let {
                canvas.save(); canvas.translate(x, 720f); it.draw(canvas); canvas.restore()
            }
            x += size + 40f
        }
        saveScreenshot("29-icon", bitmap)
    }

    /** The app draws its icon itself, in onboarding. It must match what's on the home screen. */
    @Test fun logoInTheAppMatchesTheLauncher() {
        val size = 288
        val launcher = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { drawLayers(Canvas(it), size) }
        val image = ImageBitmap(size, size)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(size.toFloat(), size.toFloat())) { drawAppIcon() }
        val app = image.asAndroidBitmap()
        var different = 0
        for (x in 0 until size) for (y in 0 until size) if (far(launcher.getPixel(x, y), app.getPixel(x, y))) different++
        // Edges are smoothed differently, so a few pixels may differ.
        assertTrue("$different of ${size * size} pixels differ", different < size * size / 200)
    }

    /** Android tints this one white, so anything drawn must be see-through or solid. */
    @Test fun notificationIconIsSolidOnClear() {
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        context.getDrawable(R.drawable.ic_stat_unscroll)!!.apply { setBounds(0, 0, 240, 240) }.draw(Canvas(bitmap))
        assertEquals("cloak", 255, Color.alpha(bitmap.getPixel(165, 120)))
        assertEquals("between the legs", 0, Color.alpha(bitmap.getPixel(151, 215)))
        assertEquals("sky", 0, Color.alpha(bitmap.getPixel(40, 60)))
    }

    private fun far(a: Int, b: Int) = abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)) > 90

    private fun drawLayers(canvas: Canvas, size: Int) {
        icon.background.drawLayer(canvas, size)
        icon.foreground.drawLayer(canvas, size)
    }

    /** Layers are 108 wide, of which the launcher shows the middle 72. */
    private fun Drawable.drawLayer(canvas: Canvas, size: Int) {
        val edge = size / 4
        setBounds(-edge, -edge, size + edge, size + edge)
        draw(canvas)
    }

    private fun masked(size: Int, corner: Float, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            val radius = size * corner / 100
            canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, Path.Direction.CW) })
            draw(canvas)
        }
}
