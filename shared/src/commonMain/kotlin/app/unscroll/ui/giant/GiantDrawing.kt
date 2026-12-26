package app.unscroll.ui.giant

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import app.unscroll.domain.game.Giant
import app.unscroll.domain.game.GiantMood
import kotlin.math.abs
import kotlin.math.pow

/** The giant's own colours. The sky behind it changes; the giant doesn't. */
@Immutable
data class GiantColors(
    val body: Color,
    /** Closed eyelids and the whites of open eyes. */
    val eyes: Color,
    val nose: Color,
)

/*
 * One drawing, in the giant's own units: 200 wide, y = 0 at the top of the head, the body running down as far as needed.
 * The launcher icon (ic_launcher_foreground.xml) and docs/icon.svg are the same shapes.
 */
private const val WIDTH = 200f
private const val DOME_POWER = 2.35
private const val EYE_LINE = 66f

/** How far below the top of the head its outline is at [x]. A superellipse: rounder than a hill, flatter than a ball. */
internal fun outlineAt(x: Float): Float {
    val t = abs((x - 100f) / 100f).toDouble()
    return if (t >= 1) 100f else (100 * (1 - (1 - t.pow(DOME_POWER)).pow(1 / DOME_POWER))).toFloat()
}

private val head: Path by lazy {
    Path().apply {
        // Two curves that follow outlineAt to within a third of a unit.
        moveTo(0f, 100f)
        cubicTo(0f, 30.5f, 38.5f, 0f, 100f, 0f)
        cubicTo(161.5f, 0f, 200f, 30.5f, 200f, 100f)
        close()
    }
}

private val nose: Path by lazy {
    Path().apply {
        moveTo(100f, 76f)
        cubicTo(108f, 76f, 109f, 86f, 115f, 93f)
        cubicTo(122f, 101f, 118f, 110f, 108f, 110f)
        lineTo(92f, 110f)
        cubicTo(82f, 110f, 78f, 101f, 85f, 93f)
        cubicTo(91f, 86f, 92f, 76f, 100f, 76f)
        close()
    }
}

private class Tree(val x: Float, val height: Float)

/** In the order they grow. The first ones stand on the right, clear of the text at the top left of a scene. */
private val trees = listOf(
    Tree(128f, 30f), Tree(150f, 20f), Tree(74f, 20f), Tree(108f, 20f), Tree(54f, 15f), Tree(166f, 15f), Tree(90f, 24f), Tree(38f, 17f),
)

/** Room above the head that the tallest tree needs, as a share of the giant's width. */
internal const val TREE_SPACE = 0.16f

/**
 * Draws the giant [width] pixels wide with the top of its head at [top]. Its body fills everything down to the bottom of
 * the canvas.
 *
 * @param faceLift moves the face up (in the giant's units), so it stays in view while only the top of the head shows.
 */
fun DrawScope.drawGiant(
    colors: GiantColors,
    mood: GiantMood,
    treeCount: Int,
    left: Float,
    top: Float,
    width: Float,
    faceLift: Float = 0f,
) {
    inGiantUnits(left, top, width) { bottom ->
        trees.take(treeCount.coerceAtMost(Giant.MAX_TREES)).forEach { drawTree(it, colors.body) }
        drawBody(colors.body, bottom)
        withTransform({ translate(0f, -faceLift) }) { drawFace(colors, mood) }
    }
}

/** The giant on the app icon: two larger trees, so they survive at 48dp. */
internal fun DrawScope.drawIconGiant(colors: GiantColors, top: Float, width: Float) = inGiantUnits(0f, top, width) { bottom ->
    drawTree(Tree(126f, 42f), colors.body)
    drawTree(Tree(156f, 28f), colors.body)
    drawBody(colors.body, bottom)
    drawFace(colors, GiantMood.ASLEEP)
}

/** A day in the stats chart: too small for the full face, so just the eyes, drawn bolder. */
internal fun DrawScope.drawSmallGiant(body: Color, eyes: Color?, awake: Boolean, left: Float, top: Float, width: Float) =
    inGiantUnits(left, top, width) { bottom ->
        drawBody(body, bottom)
        if (eyes != null) listOf(60f, 140f).forEach { x ->
            if (awake) {
                drawCircle(eyes, 20f, Offset(x, 90f))
            } else {
                val lid = Path().apply {
                    moveTo(x - 25f, 82f)
                    quadraticTo(x, 116f, x + 25f, 82f)
                }
                drawPath(lid, eyes, style = Stroke(16f, cap = StrokeCap.Round))
            }
        }
    }

/** [draw] gets how far down the canvas goes, in the giant's units. */
private inline fun DrawScope.inGiantUnits(left: Float, top: Float, width: Float, draw: DrawScope.(bottom: Float) -> Unit) {
    val scale = width / WIDTH
    val bottom = (size.height - top) / scale
    withTransform({
        translate(left, top)
        scale(scale, scale, Offset.Zero)
    }) { draw(bottom) }
}

private fun DrawScope.drawBody(color: Color, bottom: Float) {
    clipRect(-1f, -1f, WIDTH + 1f, bottom.coerceAtLeast(0f)) { drawPath(head, color) }
    // Overlaps the head a little, so no seam shows between the two.
    if (bottom > 99f) drawRect(color, Offset(0f, 99f), Size(WIDTH, bottom - 99f))
}

private fun DrawScope.drawTree(tree: Tree, color: Color) {
    val h = tree.height
    val foot = outlineAt(tree.x) + 1f
    val half = h * 0.31f
    drawRect(color, Offset(tree.x - h * 0.05f, foot - h * 0.25f), Size(h * 0.1f, h * 0.25f + 4f))
    val crown = Path().apply {
        moveTo(tree.x, foot - h)
        lineTo(tree.x + half, foot - h * 0.2f)
        lineTo(tree.x - half, foot - h * 0.2f)
        close()
    }
    drawPath(crown, color, style = Fill)
    drawPath(crown, color, style = Stroke(h * 0.1f, join = StrokeJoin.Round))
}

private fun DrawScope.drawFace(colors: GiantColors, mood: GiantMood) {
    drawPath(nose, colors.nose)
    if (mood == GiantMood.AWAKE) drawOpenEye(60f, 19f, colors) else drawClosedEye(60f, colors)
    when (mood) {
        GiantMood.ASLEEP -> drawClosedEye(140f, colors)
        GiantMood.STIRRING -> drawOpenEye(140f, 13f, colors)
        GiantMood.AWAKE -> drawOpenEye(140f, 19f, colors)
    }
}

private fun DrawScope.drawClosedEye(x: Float, colors: GiantColors) {
    val lid = Path().apply {
        moveTo(x - 17f, EYE_LINE)
        quadraticTo(x, EYE_LINE + 16f, x + 17f, EYE_LINE)
    }
    drawPath(lid, colors.eyes, style = Stroke(7.5f, cap = StrokeCap.Round))
}

/** A flat, heavy lid over a half-moon: awake and unimpressed, not alarming. */
private fun DrawScope.drawOpenEye(x: Float, depth: Float, colors: GiantColors) {
    val y = EYE_LINE
    val white = Path().apply {
        moveTo(x - 17f, y - 2f)
        lineTo(x + 17f, y - 2f)
        lineTo(x + 17f, y + 2f)
        cubicTo(x + 17f, y + 2f + depth * 1.33f, x - 17f, y + 2f + depth * 1.33f, x - 17f, y + 2f)
        close()
    }
    drawPath(white, colors.eyes)
    drawLine(colors.eyes, Offset(x - 18.5f, y - 2f), Offset(x + 18.5f, y - 2f), 7.5f, StrokeCap.Round)
    drawCircle(colors.body, depth * 0.42f, Offset(x, y + depth * 0.42f))
}
