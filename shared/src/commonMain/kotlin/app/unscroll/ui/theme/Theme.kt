package app.unscroll.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.unscroll.domain.game.Footing
import app.unscroll.resources.Res
import app.unscroll.resources.bigshoulders_black
import app.unscroll.resources.bigshoulders_extrabold
import app.unscroll.resources.figtree_bold
import app.unscroll.resources.figtree_medium
import app.unscroll.resources.figtree_regular
import app.unscroll.resources.figtree_semibold
import org.jetbrains.compose.resources.Font

// The palette is a mountain at first light: navy for the ground you stand on, orange for you. See DESIGN.md.
private val Ink = Color(0xFF0E1F38)
private val Cloak = Color(0xFFFF6A2B)

/** Pages you visit to set things up, in light mode. */
private val Paper = lightColorScheme(
    primary = Color(0xFF1B5689),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E6F5),
    onPrimaryContainer = Ink,
    secondary = Color(0xFF4A5D78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E5F0),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF9A3B0B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE1CC),
    onTertiaryContainer = Color(0xFF3A1500),
    error = Color(0xFFB3261E),
    background = Color(0xFFF2F6FA),
    onBackground = Ink,
    surface = Color(0xFFF2F6FA),
    onSurface = Ink,
    surfaceVariant = Color(0xFFDCE5EE),
    onSurfaceVariant = Color(0xFF4A5D78),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFECF2F8),
    surfaceContainer = Color(0xFFE7EEF5),
    surfaceContainerHigh = Color(0xFFDFE8F0),
    surfaceContainerHighest = Color(0xFFD6E1EB),
    outline = Color(0xFF6A7B92),
    outlineVariant = Color(0xFFC3D0DD),
    inverseSurface = Color(0xFF12294A),
    inverseOnSurface = Color.White,
)

/** Standing on the ground: every tab, in light mode too, and all pages in dark mode. */
private fun ground(ground: Color, card: Color, raised: Color) = darkColorScheme(
    primary = Color(0xFF9CCDF2),
    onPrimary = Color(0xFF0B2138),
    primaryContainer = Color(0xFF2C5078),
    onPrimaryContainer = Color(0xFFD9ECFB),
    secondary = Color(0xFFB4C6DC),
    onSecondary = Color(0xFF16283F),
    secondaryContainer = raised,
    onSecondaryContainer = Color(0xFFE6EFF9),
    tertiary = Color(0xFFFFB38A),
    onTertiary = Color(0xFF481B00),
    tertiaryContainer = Color(0xFF5C3218),
    onTertiaryContainer = Color(0xFFFFE1CC),
    error = Color(0xFFFFB4A8),
    background = ground,
    onBackground = Color(0xFFF1F6FC),
    surface = ground,
    onSurface = Color(0xFFF1F6FC),
    surfaceVariant = raised,
    onSurfaceVariant = Color(0xFFB4C6DC),
    // Cards. Material's own value is darker than the background, which makes them look like holes.
    surfaceContainerLowest = card,
    surfaceContainerLow = card,
    surfaceContainer = card,
    surfaceContainerHigh = raised,
    surfaceContainerHighest = raised,
    outline = Color(0xFF8299B7),
    outlineVariant = Color(0xFF3D5A80),
    inverseSurface = Color.White,
    inverseOnSurface = Ink,
)

private val DayGround = ground(Color(0xFF12294A), card = Color(0xFF1D3860), raised = Color(0xFF2A4872))
private val NightGround = ground(Color(0xFF0C1A30), card = Color(0xFF162A47), raised = Color(0xFF223B5E))

/** Accent colors used for game elements, outside the Material scheme. */
@Immutable
data class GameColors(
    val flame: Color,
    val heart: Color,
    val coin: Color,
    val xp: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
)

private val PaperGame = GameColors(
    flame = Color(0xFFD9480F), heart = Color(0xFFD9304F), coin = Color(0xFFB57B00), xp = Color(0xFF5B4BD6),
    good = Color(0xFF0B6B4A), warn = Color(0xFFB86A00), bad = Color(0xFFBF3322),
)
private val GroundGame = GameColors(
    flame = Color(0xFFFF8A4C), heart = Color(0xFFFF7A8C), coin = Color(0xFFFFC94A), xp = Color(0xFFB7A9FF),
    good = Color(0xFF7FD6B0), warn = Color(0xFFFFC46B), bad = Color(0xFFFF8674),
)

val LocalGameColors = staticCompositionLocalOf { PaperGame }

/** One time of day: the sky, the mountains from far to near, and the giant standing among them. */
@Immutable
data class Sky(
    val top: Color,
    val low: Color,
    val sun: Color,
    val far: Color,
    val mid: Color,
    val near: Color,
    val giant: Color,
    val giantShade: Color,
    val giantLight: Color,
    /** Text on this sky. */
    val ink: Color,
)

/** The world the hero stands in. */
@Immutable
data class SceneColors(
    val ahead: Sky,
    val close: Sky,
    val over: Sky,
    /** After a win: the brightest morning. */
    val won: Sky,
    val ground: Color,
    val bar: Color,
    /** The rim of light on the stones. */
    val stoneRim: Color,
    /** The hero, and the hero's cloak. Orange is only ever you, or the button that is your next move. */
    val hero: Color = Ink,
    val cloak: Color = Cloak,
    val cloakFold: Color = Color(0xFFD94A12),
    val sling: Color = Color(0xFFFFF1D0),
    val onCloak: Color = Ink,
) {
    fun sky(footing: Footing): Sky = when (footing) {
        Footing.AHEAD -> ahead
        Footing.CLOSE -> close
        Footing.OVER -> over
    }
}

val DayScene = SceneColors(
    ahead = Sky(
        top = Color(0xFF8FC6EA), low = Color(0xFFFDEBCB), sun = Color(0xFFFFF8E4),
        far = Color(0xFFB4D0E2), mid = Color(0xFF83ABC9), near = Color(0xFF4C7AA3),
        giant = Color(0xFF7FA5C4), giantShade = Color(0xFF6990B2), giantLight = Color(0xFFA3C1D8), ink = Ink,
    ),
    close = Sky(
        top = Color(0xFFF5A94F), low = Color(0xFFFFE3A8), sun = Color(0xFFFFF6D8),
        far = Color(0xFFEBB072), mid = Color(0xFFC2805C), near = Color(0xFF7D5159),
        giant = Color(0xFF9A6660), giantShade = Color(0xFF7F5058), giantLight = Color(0xFFBC8468), ink = Ink,
    ),
    over = Sky(
        top = Color(0xFF1B2452), low = Color(0xFFA2527A), sun = Color(0xFFFFD2A6),
        far = Color(0xFF6A4C80), mid = Color(0xFF45396F), near = Color(0xFF2A2C5C),
        giant = Color(0xFF3D3569), giantShade = Color(0xFF2E2A59), giantLight = Color(0xFF5A4A80), ink = Color.White,
    ),
    won = Sky(
        top = Color(0xFFFFC76B), low = Color(0xFFFFF0CB), sun = Color(0xFFFFFBEB),
        far = Color(0xFFEFC58C), mid = Color(0xFFCE9368), near = Color(0xFF8C5B5C),
        giant = Color(0xFF9A6660), giantShade = Color(0xFF7F5058), giantLight = Color(0xFFB98060), ink = Ink,
    ),
    ground = DayGround.background,
    bar = Color(0xFF0E2140),
    stoneRim = Color(0xFF5E82AB),
)

/** The same mountain before the sun is up. */
val NightScene = SceneColors(
    ahead = Sky(
        top = Color(0xFF0B1D3A), low = Color(0xFF3A6C93), sun = Color(0xFFF6E9CB),
        far = Color(0xFF356084), mid = Color(0xFF264C6E), near = Color(0xFF1A3856),
        giant = Color(0xFF3A6487), giantShade = Color(0xFF2C5273), giantLight = Color(0xFF5583A6), ink = Color.White,
    ),
    close = Sky(
        top = Color(0xFF2B1838), low = Color(0xFFB4583F), sun = Color(0xFFFFE2B0),
        far = Color(0xFF8A4A48), mid = Color(0xFF693A47), near = Color(0xFF452A41),
        giant = Color(0xFF7A4450), giantShade = Color(0xFF5F3546), giantLight = Color(0xFF9A5C5A), ink = Color.White,
    ),
    over = Sky(
        top = Color(0xFF110F2C), low = Color(0xFF7C3D66), sun = Color(0xFFF5BE94),
        far = Color(0xFF523A6C), mid = Color(0xFF372D5A), near = Color(0xFF212349),
        giant = Color(0xFF3B3263), giantShade = Color(0xFF2B2650), giantLight = Color(0xFF57477A), ink = Color.White,
    ),
    won = Sky(
        top = Color(0xFF33203F), low = Color(0xFFC46A45), sun = Color(0xFFFFF0CB),
        far = Color(0xFF9A5449), mid = Color(0xFF743F48), near = Color(0xFF4C2D42),
        giant = Color(0xFF7A4450), giantShade = Color(0xFF5F3546), giantLight = Color(0xFF9A5C5A), ink = Color.White,
    ),
    ground = NightGround.background,
    bar = Color(0xFF0A1628),
    stoneRim = Color(0xFF4A6C93),
)

val LocalScene = staticCompositionLocalOf { DayScene }

/** Big Shoulders for what the app says out loud, Figtree for everything you read. */
@Composable
private fun appTypography(): Typography {
    val loud = FontFamily(
        Font(Res.font.bigshoulders_extrabold, FontWeight.ExtraBold), // Drawn for small sizes.
        Font(Res.font.bigshoulders_black, FontWeight.Black),
    )
    val text = FontFamily(
        Font(Res.font.figtree_regular, FontWeight.Normal),
        Font(Res.font.figtree_medium, FontWeight.Medium),
        Font(Res.font.figtree_semibold, FontWeight.SemiBold),
        Font(Res.font.figtree_bold, FontWeight.Bold),
    )
    return remember(loud, text) {
        fun big(size: Int, line: Int, weight: FontWeight = FontWeight.Black) =
            TextStyle(fontFamily = loud, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)
        fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
            TextStyle(fontFamily = text, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)
        Typography(
            displayLarge = big(72, 72).copy(letterSpacing = (-0.01).em),
            displayMedium = big(56, 58),
            displaySmall = big(44, 46),
            headlineLarge = big(38, 42),
            headlineMedium = big(34, 38),
            headlineSmall = big(28, 32, FontWeight.ExtraBold),
            titleLarge = big(28, 32, FontWeight.ExtraBold),
            titleMedium = body(17, 22, FontWeight.SemiBold),
            titleSmall = body(15, 20, FontWeight.SemiBold),
            bodyLarge = body(16, 22),
            bodyMedium = body(15, 21),
            bodySmall = body(14, 19),
            labelLarge = body(15, 20, FontWeight.SemiBold),
            labelMedium = body(13, 17, FontWeight.SemiBold),
            labelSmall = body(12, 16, FontWeight.Medium),
        )
    }
}

/** The name of a section, and other small words that need the loud voice. */
val headingStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 27.sp)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun UnscrollTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScene provides if (darkTheme) NightScene else DayScene) {
        Colors(if (darkTheme) NightGround else Paper, if (darkTheme) GroundGame else PaperGame) {
            MaterialTheme(typography = appTypography(), shapes = AppShapes, content = content)
        }
    }
}

/** For what stands on the ground: dark in both modes, with the scene's sky above it. */
@Composable
fun OnGround(content: @Composable () -> Unit) =
    Colors(if (LocalScene.current.ground == NightScene.ground) NightGround else DayGround, GroundGame, content)

/** Material components inside get colours that suit [sky]. */
@Composable
fun OnSky(sky: Sky, content: @Composable () -> Unit) {
    val quiet = sky.ink.copy(alpha = 0.6f)
    val scheme = MaterialTheme.colorScheme.copy(
        primary = sky.ink,
        onPrimary = sky.top,
        onBackground = sky.ink,
        onSurface = sky.ink,
        onSurfaceVariant = sky.ink,
        outline = quiet,
        outlineVariant = quiet,
        secondaryContainer = sky.ink,
        onSecondaryContainer = sky.top,
    )
    Colors(scheme, LocalGameColors.current, content)
}

@Composable
private fun Colors(scheme: ColorScheme, game: GameColors, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        // Black otherwise, also in dark mode, for text that isn't in a Surface or a Card.
        CompositionLocalProvider(LocalGameColors provides game, LocalContentColor provides scheme.onBackground, content = content)
    }
}

object Gaps {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val screen = 20.dp
}
