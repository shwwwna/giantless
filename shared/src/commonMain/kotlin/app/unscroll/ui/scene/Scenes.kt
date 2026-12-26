package app.unscroll.ui.scene

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.unscroll.domain.game.Footing
import app.unscroll.ui.components.Headline
import app.unscroll.ui.components.SystemBars
import app.unscroll.ui.theme.DayScene
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.OnGround
import app.unscroll.ui.theme.OnSky
import app.unscroll.ui.theme.SceneColors
import app.unscroll.ui.theme.Sky
import kotlin.math.pow

/*
 * Scenes are laid out on a landscape 400 units wide, which is a phone. On a wider window the mountains stretch and the
 * figures stay the size they are.
 */
private val DrawScope.unit: Float get() = minOf(size.width / 400f, 1.25f * density)

private fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/** A giant stops growing a little past the goal, or a bad day would push it into the message. */
private const val MAX_RISE = 1.05f

/** Sky, sun and mountains behind the [edge] the hero stands on. [among] is drawn between the mountains. */
private fun DrawScope.drawLandscape(
    sky: Sky,
    ground: Color,
    edge: Float,
    sun: Offset,
    sunRadius: Float,
    ledge: FloatArray = Ledge,
    rings: Int = 0,
    mountains: Float = 1f,
    mirrored: Boolean = false,
    among: DrawScope.() -> Unit = {},
) {
    drawSky(sky, edge + 20 * unit)
    drawSun(sky.sun, sun, sunRadius, rings)
    drawMountains(sky, ground, edge, unit, ledge, mountains, mirrored, among)
}

private fun DrawScope.drawMountains(
    sky: Sky,
    ground: Color,
    edge: Float,
    unit: Float,
    ledge: FloatArray,
    height: Float = 1f,
    mirrored: Boolean = false,
    among: DrawScope.() -> Unit,
) {
    drawRidge(FarRidge, sky.far, edge, unit, height, mirrored)
    among()
    drawRidge(MidRidge, sky.mid, edge, unit, height, mirrored)
    drawRidge(NearRidge, sky.near, edge, unit, height, mirrored)
    drawRidge(ledge, ground, edge, unit, mirrored = mirrored)
}

/** The giant on its way: [rise] is the share of the goal used, from a figure in the distance to one that fills the valley. */
private fun DrawScope.drawApproachingGiant(sky: Sky, face: AppFace?, rise: Float, edge: Float, unit: Float, centerX: Float = lerp(314f, 292f, rise.coerceIn(0f, MAX_RISE).pow(1.5f)) * size.width / 400f) {
    val near = rise.coerceIn(0f, MAX_RISE).pow(1.5f)
    val width = lerp(48f, 188f, near)
    drawGiant(sky, face, centerX, edge - (52f + width * 0.917f) * unit, width * unit)
}

@Composable
private fun Color.eased(): Color = animateColorAsState(this, tween(600)).value

/** Fades from one sky into the next, such as when today's screen time has just been read. */
@Composable
private fun Sky.eased() = Sky(top.eased(), low.eased(), sun.eased(), far.eased(), mid.eased(), near.eased(), giant.eased(), giantShade.eased(), giantLight.eased(), ink.eased())

/**
 * The top of the Today screen: you on the ledge, the giant across the valley and [text] in the sky.
 *
 * @param rise the share of the goal used; null while nobody knows, and then there's no giant.
 * @param face the app that took the most time today.
 */
@Composable
fun TodayScene(footing: Footing, rise: Float?, face: AppFace?, stones: Int, modifier: Modifier = Modifier, text: @Composable () -> Unit) {
    val scene = LocalScene.current
    val sky = scene.sky(footing).eased()
    val risen by animateFloatAsState(rise?.coerceIn(0f, MAX_RISE) ?: 0f, tween(1_100, easing = FastOutSlowInEasing))
    Column(
        modifier.fillMaxWidth().clipToBounds().drawBehind {
            val edge = size.height - 22 * unit
            val x = size.width / 400f
            drawLandscape(sky, scene.ground, edge, Offset(lerp(226f, 172f, risen) * x, edge - 162 * unit), 46 * unit) {
                if (rise != null) drawApproachingGiant(sky, face, risen, edge, unit)
            }
            drawCairn(scene, stones, Offset(30 * x, edge - 11 * unit), unit)
            drawHero(scene, Offset(118 * x, edge - 13 * unit), 124 * unit)
        },
    ) {
        OnSky(sky, text)
        // Room for the giant at its tallest. Below the text, so large fonts push the valley down instead of covering it.
        BoxWithConstraints { Spacer(Modifier.height((maxWidth * (268f / 400f)).coerceAtMost(335.dp))) }
    }
}

/** The top of the other tabs: a [headline] in the sky, and you on the ledge to the right of [sub]. */
@Composable
fun SceneHeader(headline: String, sub: @Composable () -> Unit) {
    val scene = LocalScene.current
    val sky = scene.ahead
    Column(
        Modifier.fillMaxWidth().clipToBounds().drawBehind {
            val edge = size.height - 22 * unit
            val x = size.width / 400f
            drawLandscape(sky, scene.ground, edge, Offset(300 * x, edge - 88 * unit), 42 * unit, mountains = 0.62f, mirrored = true)
            drawHero(scene, Offset(322 * x, edge - 13 * unit), 124 * unit)
        }.statusBarsPadding().padding(horizontal = Gaps.screen).padding(top = Gaps.l),
    ) {
        OnSky(sky) {
            Headline(headline, max = 76.dp)
            Spacer(Modifier.height(Gaps.s))
            // Two lines at least, so the hero stands clear of the headline.
            Box(Modifier.fillMaxWidth(0.6f).heightIn(min = 52.dp)) { sub() }
        }
        Spacer(Modifier.height(100.dp))
    }
}

/** What a full-screen scene is about. */
enum class Moment {
    /** You in front of the rising sun. */
    STAND,

    /** You up close and the app far below: the one place where you are the giant. */
    BIGGER,

    /** A large sun that breathes. */
    BREATHE,

    /** The giant in pieces. */
    WON,
}

/**
 * A whole screen of scene: [top] in the sky, [bottom] on the ground. Fills the window. When a small screen or a large font
 * needs more, it scrolls behind [bottom], so the way out is always in view.
 *
 * @param breath 0 to 1, how full the sun is. Read while drawing, so it can animate cheaply.
 */
@Composable
fun ScenePage(
    moment: Moment,
    modifier: Modifier = Modifier,
    face: AppFace? = null,
    sky: Sky = LocalScene.current.let { if (moment == Moment.BREATHE) it.close else if (moment == Moment.WON) it.won else it.ahead },
    breath: () -> Float = { 0f },
    top: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
) {
    val scene = LocalScene.current
    val breeze by rememberInfiniteTransition().animateFloat(-1f, 1f, infiniteRepeatable(tween(2_600, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    var skyBottom by remember { mutableIntStateOf(0) }
    var groundTop by remember { mutableIntStateOf(0) }
    SystemBars(lightStatus = sky.ink == Color.White, lightNavigation = true)
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewport = constraints.maxHeight
        Layout(
            content = {
                Box { OnSky(sky, top) }
                Box(Modifier.background(scene.ground)) { OnGround(bottom) }
            },
            modifier = Modifier.verticalScroll(scroll).drawBehind {
                val edge = groundTop - 24 * unit
                val room = edge - skyBottom
                val x = size.width / 400f
                fun hero(at: Float, height: Float, most: Float) =
                    drawHero(scene, Offset(at * x, edge - 13 * unit), minOf(height * unit, room * most), breeze)
                when (moment) {
                    Moment.STAND -> {
                        val sun = minOf(138 * unit, room * 0.46f)
                        drawLandscape(sky, scene.ground, edge, Offset(204 * x, edge - room * 0.52f), sun, FlatLedge, rings = 1)
                        hero(196f, 256f, 0.86f)
                    }
                    Moment.BIGGER -> {
                        drawLandscape(sky, scene.ground, edge, Offset(292 * x, edge - 128 * unit), 60 * unit, WideLedge) {
                            drawGiant(sky, face, 320 * x, edge - 142 * unit, 90 * unit)
                        }
                        hero(158f, 236f, 0.9f)
                    }
                    Moment.BREATHE -> {
                        val height = minOf(124 * unit, room * 0.4f)
                        val open = room - height
                        val radius = minOf(74 * unit, open * 0.27f) * (1f + 0.36f * breath())
                        drawLandscape(sky, scene.ground, edge, Offset(200 * x, skyBottom + open * 0.54f), radius, FlatLedge, rings = 3, mountains = 0.8f)
                        hero(200f, 124f, 0.4f)
                    }
                    Moment.WON -> {
                        drawLandscape(sky, scene.ground, edge, Offset(272 * x, edge - minOf(186 * unit, room * 0.6f)), 88 * unit, WideLedge, rings = 2) {
                            drawFallenGiant(sky, face, Offset(300 * x, edge - 58 * unit), 128 * unit)
                        }
                        hero(146f, 226f, 0.9f)
                    }
                }
            },
        ) { (above, below), constraints ->
            val loose = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
            val words = above.measure(loose)
            val choices = below.measure(loose)
            skyBottom = words.height
            groundTop = words.height + (viewport - words.height - choices.height).coerceAtLeast(210.dp.roundToPx())
            layout(constraints.maxWidth, groundTop + choices.height) {
                words.place(0, 0)
                // Unless the choices themselves take most of the screen.
                val inView = scroll.value + viewport - choices.height
                choices.place(0, if (choices.height < viewport * 0.6f) minOf(groundTop, inView) else groundTop)
            }
        }
    }
}

/**
 * Today's valley on a see-through picture, for the home screen widget: the launcher draws the sky behind it.
 *
 * @param size of the picture in dp.
 * @param aside leaves the left half free for words.
 */
fun renderValley(scene: SceneColors, footing: Footing, rise: Float, icon: ImageBitmap?, stones: Int, size: Size, scale: Float, aside: Boolean): ImageBitmap {
    val sky = scene.sky(footing)
    val pixels = size * scale
    val picture = ImageBitmap(pixels.width.toInt(), pixels.height.toInt())
    CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(picture), pixels) {
        val unit = this.size.height / 272f
        val x = this.size.width / 400f
        val edge = this.size.height - 24 * unit
        val app = AppFace(icon)
        if (aside) {
            val hero = 0.6f * this.size.width
            drawSun(sky.sun, Offset(hero + 48 * unit, edge - 140 * unit), 40 * unit)
            drawMountains(sky, scene.ground, edge, unit, FlatLedge) { drawApproachingGiant(sky, app, rise, edge, unit, 0.84f * this.size.width) }
            drawCairn(scene, stones, Offset(hero + 66 * unit, edge - 10 * unit), unit)
            drawHero(scene, Offset(hero, edge - 13 * unit), 140 * unit)
        } else {
            // Everything next to the hero keeps its distance on a narrow widget and a wide one.
            val hero = maxOf(118 * x, 92 * unit)
            drawSun(sky.sun, Offset(lerp(226f, 190f, rise.coerceIn(0f, 1f)) * x, edge - 150 * unit), 40 * unit)
            drawMountains(sky, scene.ground, edge, unit, Ledge) { drawApproachingGiant(sky, app, rise, edge, unit) }
            if (hero - 96 * unit > 4) drawCairn(scene, stones, Offset(hero - 96 * unit, edge - 11 * unit), unit)
            drawHero(scene, Offset(hero, edge - 13 * unit), 140 * unit)
        }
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
    drawRect(Brush.verticalGradient(listOf(IconSkyTop, IconSkyLow), startY = 0f, endY = size.height))
    drawCircle(DayScene.ahead.sun, 25 * unit, Offset(36 * unit, 32 * unit))
    drawRidge(IconLedge, DayScene.ground, 64 * unit, unit)
    drawHero(DayScene, Offset(39.5f * unit, 61.5f * unit), 52 * unit, stone = IconStone)
}

private val IconSkyTop = Color(0xFF6FB2DF)
private val IconSkyLow = Color(0xFFFDE3B8)

/** Darker than in a scene, where the stone hangs in front of the mountains instead of the sun. */
private val IconStone = Color(0xFFFFB45C)
private val IconLedge = floatArrayOf(0f, -2f, 89f, 2f, 200f, 4f, 311f, 2f, 400f, -1f)
