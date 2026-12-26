package app.unscroll.ui.giant

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.unscroll.domain.game.GiantMood
import app.unscroll.ui.theme.LightScene
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.Sky

private const val HIDDEN = -0.6f

/** The giant stops growing a little past the goal, or a bad day would push it into the text. */
private const val MAX_RISE = 1.1f

private fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/**
 * The horizon at the foot of the canvas with the giant coming up behind it. [rise] is the share of the goal used: at 0
 * its sleeping face just shows, at 1 it stands in front of the sun. At [HIDDEN] only the top of its head shows.
 *
 * @param unit one dp at the size of the Today screen, where the giant is 372dp wide.
 */
fun DrawScope.drawRisingGiant(
    colors: GiantColors,
    sky: Sky,
    mood: GiantMood,
    trees: Int,
    rise: Float,
    centerX: Float,
    unit: Float,
) {
    val width = 372 * unit
    val left = centerX - width / 2
    val visible = lerp(108f, 202f, rise.coerceIn(HIDDEN, MAX_RISE)) * unit
    drawCircle(sky.sun, 42 * unit, Offset(left + width * 0.83f, size.height - 206 * unit))
    drawGiant(colors, mood, trees, left, size.height - visible, width, faceLift = lerp(28f, 5f, rise.coerceIn(0f, 1f)))
}

/**
 * The top of the Today screen: the giant behind the horizon, with [text] in the sky above it. Without a [rise], nobody
 * knows how far it has come, so it hides.
 */
@Composable
fun GiantHero(mood: GiantMood, rise: Float?, trees: Int, modifier: Modifier = Modifier, text: @Composable ColumnScope.() -> Unit) {
    val scene = LocalScene.current
    val target = scene.sky(mood)
    val sky = Sky(
        animateColorAsState(target.color, tween(600)).value,
        animateColorAsState(target.sun, tween(600)).value,
    )
    val risen by animateFloatAsState(rise?.coerceIn(0f, MAX_RISE) ?: HIDDEN, tween(900, easing = FastOutSlowInEasing))
    Column(
        modifier.fillMaxWidth().clipToBounds().drawBehind {
            drawRect(sky.color)
            val unit = minOf(size.width / 400f, 1.15f * density)
            drawRisingGiant(scene.giant, sky, mood, trees, risen, size.width / 2, unit)
        },
    ) {
        OnSky(text = { text() })
        // Room for the giant fully risen, with trees. Below the text, so large fonts push the horizon down instead of covering it.
        BoxWithConstraints { Spacer(Modifier.height((maxWidth * (262f / 400f)).coerceAtMost(300.dp))) }
    }
}

/**
 * A whole screen of giant: [top] in the sky, its sleeping head in the middle, and [bottom] on its body. Fills the
 * window, and scrolls when a small screen or a large font needs more.
 *
 * @param breath 0 to 1, how far the giant has breathed in. Read while drawing, so it can animate cheaply.
 */
@Composable
fun GiantPage(
    trees: Int,
    modifier: Modifier = Modifier,
    mood: GiantMood = GiantMood.ASLEEP,
    breath: () -> Float = { 0f },
    top: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
) {
    val scene = LocalScene.current
    val sky = scene.sky(mood)
    var headTop by remember { mutableIntStateOf(0) }
    var bodyTop by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier.fillMaxSize().background(sky.color)) {
        val viewport = constraints.maxHeight
        Layout(
            content = {
                Box { OnSky { top() } }
                Box { OnPanel { bottom() } }
            },
            modifier = Modifier.verticalScroll(rememberScrollState()).drawBehind {
                val room = (bodyTop - headTop).toFloat()
                val space = if (trees > 0) TREE_SPACE else 0.08f
                // As large as the room allows with the whole face in view, but always a bit wider than a phone.
                val width = (room / (space + 0.6f)).coerceIn(size.width * 1.06f, size.width * 1.3f).coerceAtMost(640.dp.toPx())
                // Room to spare goes half to the sky and half below the face.
                val spare = (room - width * (space + 0.6f)).coerceAtLeast(0f)
                val crown = headTop + width * space + spare / 2
                val lift = (120f - (bodyTop - crown) * 200f / width).coerceIn(0f, 40f)
                val left = (size.width - width) / 2
                drawCircle(sky.sun, 42.dp.toPx(), Offset(left + width * 0.77f, crown))
                drawGiant(scene.giant, mood, trees, left, crown - breath() * 16.dp.toPx(), width, lift)
                drawRect(scene.giant.body, Offset(0f, bodyTop.toFloat()), Size(size.width, size.height - bodyTop))
            },
        ) { (above, below), constraints ->
            val loose = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
            val sky = above.measure(loose)
            val body = below.measure(loose)
            val head = (viewport - sky.height - body.height).coerceAtLeast(230.dp.roundToPx())
            headTop = sky.height
            bodyTop = sky.height + head
            layout(constraints.maxWidth, bodyTop + body.height) {
                sky.place(0, 0)
                body.place(0, bodyTop)
            }
        }
    }
}

/** Material components inside get colours that suit the sky. */
@Composable
fun OnSky(text: @Composable () -> Unit) {
    val scene = LocalScene.current
    val quiet = scene.ink.copy(alpha = 0.6f)
    val scheme = MaterialTheme.colorScheme.copy(
        primary = scene.ink,
        onPrimary = scene.calm.color,
        onBackground = scene.ink,
        onSurface = scene.ink,
        onSurfaceVariant = scene.ink,
        outline = quiet,
        outlineVariant = quiet,
        secondaryContainer = scene.ink,
        onSecondaryContainer = scene.calm.color,
    )
    MaterialTheme(colorScheme = scheme) { CompositionLocalProvider(LocalContentColor provides scene.ink, content = text) }
}

/** Material components inside get colours that suit the giant's body: the main button is the sun. */
@Composable
fun OnPanel(content: @Composable () -> Unit) {
    val scene = LocalScene.current
    val scheme = MaterialTheme.colorScheme.copy(
        primary = scene.sun,
        onPrimary = scene.onSun,
        onBackground = scene.onPanel,
        onSurface = scene.onPanel,
        onSurfaceVariant = scene.onPanel.copy(alpha = 0.86f),
        outline = scene.onPanel.copy(alpha = 0.55f),
        outlineVariant = scene.onPanel.copy(alpha = 0.45f),
        surfaceContainerHigh = scene.onPanel.copy(alpha = 0.16f),
        surfaceContainerHighest = scene.onPanel.copy(alpha = 0.16f),
        error = scene.awake.sun,
    )
    MaterialTheme(colorScheme = scheme) { CompositionLocalProvider(LocalContentColor provides scene.onPanel, content = content) }
}

/** The size in dp of [renderGiant]'s picture. */
private val PictureSize = Size(372f, 266f)

/** The giant and the sun on a see-through picture, for the home screen widget: the launcher draws the sky behind it. */
fun renderGiant(colors: GiantColors, sky: Sky, mood: GiantMood, trees: Int, rise: Float, scale: Float): ImageBitmap {
    val size = PictureSize * scale
    val picture = ImageBitmap(size.width.toInt(), size.height.toInt())
    CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(picture), size) {
        drawRisingGiant(colors, sky, mood, trees, rise, size.width / 2, scale)
    }
    return picture
}

/** The app icon as it looks on the home screen, also in dark mode. Decorative: put words next to it. */
@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).clip(RoundedCornerShape(percent = 27))) { drawAppIcon() }
}

/** The app icon in a square canvas. ic_launcher_foreground.xml and ic_launcher_background.xml hold the same shapes. */
fun DrawScope.drawAppIcon() {
    // The icon's own 72 units: its canvas is 108, of which the launcher shows the middle 72.
    val unit = size.width / 72f
    drawRect(LightScene.calm.color)
    drawCircle(LightScene.calm.sun, 12 * unit, Offset(20 * unit, 24 * unit))
    drawIconGiant(LightScene.giant, 29 * unit, size.width)
}
