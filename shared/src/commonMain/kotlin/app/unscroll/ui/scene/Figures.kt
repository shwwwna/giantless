package app.unscroll.ui.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import app.unscroll.domain.game.Cairn
import app.unscroll.ui.components.LocalPlatform
import app.unscroll.ui.theme.SceneColors
import app.unscroll.ui.theme.Sky
import app.unscroll.ui.theme.headingStyle

private fun shape(data: String): Lazy<Path> = lazy { PathParser().parsePathString(data).toPath() }

/*
 * The hero, seen from behind: 100 tall, feet at y = 0, the cloak blowing to the left and a sling in the right hand.
 * The launcher icon and docs/icon.svg are the same shapes.
 */
private val legs by shape("M-11 -40L-15.6 -3.4C-16.4 -1 -15.4 0 -13.6 0H-8.4C-7 0 -6.4 -1 -6.2 -2.4L-.6 -34H.6L6.2 -2.4C6.4 -1 7 0 8.4 0H13.6C15.4 0 16.4 -1 15.6 -3.4L11 -40Z")
private val head by shape("M0 -100C4.4 -100 6.9 -96.9 6.9 -92.8C6.9 -89.8 5.6 -87.4 3.7 -86L4.6 -80H-4.6L-3.7 -86C-5.6 -87.4 -6.9 -89.8 -6.9 -92.8C-6.9 -96.9 -4.4 -100 0 -100Z")
private val cloak by shape("M5 -83C10.5 -82.4 14.6 -80 15.6 -74.5C17 -62 16.4 -44 17 -26C11.5 -22.6 6 -22.4 0 -24.2C-8 -26.6 -15 -21.6 -24 -23.4C-34 -25.4 -42 -32.6 -58 -27.6C-50 -34.6 -43 -38.6 -36.6 -46.6C-28 -57.4 -20.4 -67 -15.6 -75.6C-13.6 -80.4 -10 -82.6 -5 -83C-2.4 -81 2.4 -81 5 -83Z")
private val fold by shape("M-7 -82.6C-11 -68 -17 -51 -32 -39.4C-40 -33.4 -48 -30 -58 -27.6C-42 -32.6 -34 -25.4 -24 -23.4C-15 -21.6 -8 -26.6 0 -24.2C-5 -38 -8 -58 -7 -82.6Z")
private val arm by shape("M12.6 -79C17 -77.6 19.4 -73.6 21 -67L25.4 -48.6C26 -45.4 21.6 -44 20.4 -47L13 -64Z")
private val sling by shape("M23 -47C25.4 -37 29.4 -29 28.2 -17.6M22.4 -47C21.4 -37 22.6 -28 25.4 -17.6")

/**
 * Draws the hero standing at [feet], [height] pixels tall.
 *
 * @param breeze -1 to 1, how the wind has moved the cloak.
 */
fun DrawScope.drawHero(colors: SceneColors, feet: Offset, height: Float, breeze: Float = 0f, stone: Color = colors.sling) = at(feet, height / 100f) {
    drawPath(legs, colors.hero)
    drawPath(arm, colors.hero)
    drawPath(sling, colors.hero, style = Stroke(1.3f))
    drawCircle(stone, 4.4f, Offset(26.8f, -14.6f))
    // The wind lifts the far end of the cloak and leaves the shoulder where it is.
    withTransform({
        rotate(breeze * 1.6f, Offset(10f, -80f))
        scale(1f + breeze * 0.03f, 1f, Offset(10f, -80f))
    }) {
        drawPath(cloak, colors.cloak)
        drawPath(fold, colors.cloakFold)
    }
    drawPath(head, colors.hero)
}

/*
 * The giant: a mountain of a body, 200 wide, y = 0 at the top of its head. The arms are only drawn as shade, or it looks
 * like an animal. Its head is the app.
 */
private val body by shape("M74 54L126 54L146 68L176 78L196 100L204 140L212 196L214 320L-14 320L-12 196L-4 140L4 100L24 78L54 68Z")
private val bodyLight by shape("M74 54L100 54L92 84L56 92L28 84L24 78L54 68Z")
private val bodyShade by shape("M104 54L126 54L146 68L176 78L196 100L204 140L212 196L214 320L112 320L122 214L108 150L116 96Z")
private val armLines by shape("M40 134L47 170L44 320L33 320L36 190ZM160 134L164 190L167 320L156 320L153 170Z")

/** The app a giant stands for: its icon, or its first letter when there is no icon. */
class AppFace(val icon: ImageBitmap?, internal val letter: TextLayoutResult? = null)

@Composable
fun rememberAppFace(packageName: String, label: String): AppFace {
    val icon = LocalPlatform.current?.appIcon(packageName)
    val measurer = rememberTextMeasurer()
    val style = headingStyle
    val density = LocalDensity.current
    return remember(icon, label, style, density) {
        // Measured in the face's own units, which are pixels of a face 100 wide.
        AppFace(icon, if (icon != null) null else measurer.measure(label.take(1).uppercase(), style.copy(fontSize = with(density) { 72f.toSp() }, lineHeight = with(density) { 72f.toSp() }), softWrap = false))
    }
}

fun DrawScope.drawGiant(sky: Sky, face: AppFace?, centerX: Float, top: Float, width: Float) = at(Offset(centerX - width / 2, top), width / 200f) {
    listOf(body to sky.giant, bodyShade to sky.giantShade).forEach { (path, color) ->
        drawPath(path, color)
        drawPath(path, color, style = Stroke(8f, join = StrokeJoin.Round))
    }
    drawPath(bodyLight, sky.giantLight)
    drawPath(armLines, sky.near.copy(alpha = 0.55f))
    drawFace(sky, face, Offset(64f, -10f), 72f)
}

private val rubble by shape("M-120 40L-104 4L-70 -14L-40 2L-26 40ZM30 40L44 -8L82 -26L118 -4L134 40Z")
private val rubbleShade by shape("M-70 -14L-40 2L-26 40H-62L-54 10ZM82 -26L118 -4L134 40H92L98 6Z")
private val rubbleFront by shape("M-60 44L-36 22L6 30L40 20L66 44Z")

/** What's left of the giant after a win: rocks, with the app lying among them. [width] is that of the standing giant. */
fun DrawScope.drawFallenGiant(sky: Sky, face: AppFace?, ground: Offset, width: Float) = at(ground, width / 200f) {
    drawPath(rubble, sky.giant)
    drawPath(rubbleShade, sky.giantShade)
    withTransform({ rotate(-19f, Offset(2f, 2f)) }) { drawFace(sky, face, Offset(-34f, -36f), 74f) }
    drawPath(rubbleFront, sky.giantShade)
}

private fun DrawScope.drawFace(sky: Sky, face: AppFace?, at: Offset, size: Float) = at(at, size / 100f) {
    val tile = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, 100f, 100f), CornerRadius(25f))) }
    val icon = face?.icon
    val letter = face?.letter
    when {
        icon != null -> clipPath(tile) { drawImage(icon, dstSize = IntSize(100, 100)) }
        letter != null -> {
            drawPath(tile, Color.White)
            drawText(letter, sky.giantShade, Offset((100f - letter.size.width) / 2, (100f - letter.size.height) / 2))
        }
        else -> drawPath(tile, sky.giantShade)
    }
}

/** A day in the stats chart: a rock as tall as its screen time, lit from the left. */
internal fun DrawScope.drawRock(color: Color, left: Float, top: Float, width: Float) {
    val ground = size.height
    val cut = minOf(width * 0.45f, ground - top)
    fun outline(from: Float) = Path().apply {
        if (from == 0f) {
            moveTo(left, ground)
            lineTo(left, top + cut)
            lineTo(left + width * 0.12f, top + cut * 0.42f)
            lineTo(left + width * 0.36f, top)
        } else {
            moveTo(left + width * 0.66f, ground)
            lineTo(left + width * 0.54f, top)
        }
        lineTo(left + width * 0.62f, top)
        lineTo(left + width * 0.88f, top + cut * 0.42f)
        lineTo(left + width, top + cut)
        lineTo(left + width, ground)
        close()
    }
    drawPath(outline(0f), color)
    drawPath(outline(1f), Color.Black.copy(alpha = 0.16f))
}

/** Half the width and half the height of each stone, from the ground up. */
private val stones = listOf(17f to 7.5f, 14.5f to 6.5f, 12.5f to 6.5f, 10.5f to 6f, 9f to 5f, 7.5f to 4.6f, 6f to 4f, 4.6f to 3.4f)
private val lean = listOf(0f, 1.5f, -1f, 1.2f, -0.8f, 0.6f, -0.4f, 0f)

/** The streak: [count] stones stacked at [foot]. [scale] is the size of one unit in pixels. */
fun DrawScope.drawCairn(colors: SceneColors, count: Int, foot: Offset, scale: Float) = at(foot, scale) {
    var y = 0f
    stones.take(count.coerceAtMost(Cairn.MAX_STONES)).forEachIndexed { i, (a, b) ->
        y -= b
        val x = lean[i]
        drawOval(colors.ground, Offset(x - a, y - b - 0.6f), Size(2 * a, 2 * b + 1.2f))
        val rim = Path().apply {
            moveTo(x - a * 0.55f, y - b * 0.35f)
            quadraticTo(x, y - b * 0.95f, x + a * 0.6f, y - b * 0.3f)
        }
        drawPath(rim, colors.stoneRim, style = Stroke(1.3f, cap = StrokeCap.Round))
        y -= b * 0.86f
    }
}

// The mountains: points across a landscape 400 wide, each with its height above the edge the hero stands on.
internal val FarRidge = floatArrayOf(0f, 96f, 34f, 112f, 70f, 92f, 112f, 128f, 150f, 104f, 188f, 120f, 232f, 150f, 268f, 118f, 306f, 134f, 344f, 108f, 400f, 126f)
internal val MidRidge = floatArrayOf(0f, 70f, 44f, 54f, 92f, 78f, 136f, 50f, 184f, 62f, 226f, 44f, 270f, 58f, 318f, 40f, 360f, 56f, 400f, 44f)
internal val NearRidge = floatArrayOf(0f, 30f, 60f, 42f, 118f, 20f, 180f, 30f, 240f, 14f, 300f, 26f, 352f, 16f, 400f, 30f)

/** The edge you stand on, falling away to the right so there is room for the giant. */
internal val Ledge = floatArrayOf(0f, 8f, 40f, 14f, 86f, 16f, 150f, 15f, 186f, 4f, 214f, -8f, 262f, -14f, 330f, -20f, 400f, -16f)
internal val WideLedge = floatArrayOf(0f, 14f, 50f, 19f, 120f, 18f, 196f, 10f, 240f, -2f, 292f, -11f, 400f, -17f)
internal val FlatLedge = floatArrayOf(0f, 8f, 60f, 13f, 150f, 16f, 250f, 15f, 330f, 8f, 400f, 10f)

/** Fills everything from a ridge down to the bottom of the canvas. [edge] is the hero's ground; [unit] a landscape unit in pixels. */
internal fun DrawScope.drawRidge(points: FloatArray, color: Color, edge: Float, unit: Float, height: Float = 1f, mirrored: Boolean = false) {
    val stretch = size.width / 400f
    val path = Path().apply {
        moveTo(if (mirrored) size.width else 0f, size.height)
        for (i in points.indices step 2) {
            val x = if (mirrored) 400f - points[i] else points[i]
            lineTo(x * stretch, edge - points[i + 1] * height * unit)
        }
        lineTo(if (mirrored) 0f else size.width, size.height)
        close()
    }
    drawPath(path, color)
}

internal fun DrawScope.drawSky(sky: Sky, bottom: Float) =
    drawRect(Brush.verticalGradient(0.2f to sky.top, 1f to sky.low, endY = bottom), size = Size(size.width, bottom))

/** The sun, with [rings] soft rings of light around it. */
internal fun DrawScope.drawSun(color: Color, center: Offset, radius: Float, rings: Int = 0) {
    for (i in rings downTo 1) drawCircle(color, radius * (1f + 0.34f * i), center, alpha = 0.34f - 0.08f * i)
    drawCircle(color, radius, center)
}

private inline fun DrawScope.at(origin: Offset, scale: Float, draw: DrawScope.() -> Unit) = withTransform({
    translate(origin.x, origin.y)
    scale(scale, scale, Offset.Zero)
}) { draw() }
