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
import app.unscroll.domain.game.GiantMood
import app.unscroll.resources.Res
import app.unscroll.resources.figtree_bold
import app.unscroll.resources.figtree_medium
import app.unscroll.resources.figtree_regular
import app.unscroll.resources.figtree_semibold
import app.unscroll.resources.unbounded_extrabold
import app.unscroll.ui.giant.GiantColors
import org.jetbrains.compose.resources.Font

// The palette is a landscape: pine for the giant, mint for a calm sky, one yellow for the sun. See DESIGN.md.
private val Pine = Color(0xFF0F4A40)
private val Ink = Color(0xFF0B332C)
private val Mint = Color(0xFFD9F7EB)
private val Sun = Color(0xFFFFD768)

private val Light = lightColorScheme(
    primary = Color(0xFF0F5A4C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9EFE1),
    onPrimaryContainer = Ink,
    secondary = Color(0xFF4A625B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E9DE),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF8A4F00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3B3),
    onTertiaryContainer = Color(0xFF2C1600),
    error = Color(0xFFB3301C),
    background = Color(0xFFF1F7F0),
    onBackground = Ink,
    surface = Color(0xFFF1F7F0),
    onSurface = Ink,
    surfaceVariant = Color(0xFFDCE9E1),
    onSurfaceVariant = Color(0xFF4A625B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEAF3EB),
    surfaceContainer = Color(0xFFE6F0E8),
    surfaceContainerHigh = Color(0xFFDCE9E1),
    surfaceContainerHighest = Color(0xFFD3E2DA),
    outline = Color(0xFF6B7F78),
    outlineVariant = Color(0xFFC4D5CC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FDCC0),
    onPrimary = Color(0xFF06201B),
    primaryContainer = Color(0xFF17473E),
    onPrimaryContainer = Color(0xFFC9F2E3),
    secondary = Color(0xFFA9C7BC),
    onSecondary = Color(0xFF14302A),
    secondaryContainer = Color(0xFF23443B),
    onSecondaryContainer = Color(0xFFD3E9DE),
    tertiary = Color(0xFFFFC46B),
    onTertiary = Color(0xFF402600),
    tertiaryContainer = Color(0xFF573A0C),
    onTertiaryContainer = Color(0xFFFFE3B3),
    error = Color(0xFFFFB4A3),
    background = Color(0xFF0A1816),
    onBackground = Color(0xFFE2F1EA),
    surface = Color(0xFF0A1816),
    onSurface = Color(0xFFE2F1EA),
    surfaceVariant = Color(0xFF23403A),
    onSurfaceVariant = Color(0xFFA3BBB3),
    // Cards. Material's own value is darker than the background, which makes them look like holes.
    surfaceContainerLowest = Color(0xFF132623),
    surfaceContainerLow = Color(0xFF10201D),
    surfaceContainer = Color(0xFF10211E),
    surfaceContainerHigh = Color(0xFF23403A),
    surfaceContainerHighest = Color(0xFF2B4A43),
    outline = Color(0xFF7F9890),
    outlineVariant = Color(0xFF2A433C),
)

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

private val LightGame = GameColors(
    flame = Color(0xFFE65F12), heart = Color(0xFFE5395B), coin = Color(0xFFD99A00), xp = Color(0xFF6A5AE0),
    good = Color(0xFF0F6B52), warn = Color(0xFFC77700), bad = Color(0xFFC4412A),
)
private val DarkGame = GameColors(
    flame = Color(0xFFFF8A4C), heart = Color(0xFFFF6B86), coin = Color(0xFFFFC94A), xp = Color(0xFFA99BFF),
    good = Color(0xFF5CCBAA), warn = Color(0xFFFFC46B), bad = Color(0xFFFF8F73),
)

val LocalGameColors = staticCompositionLocalOf { LightGame }

@Immutable
data class Sky(val color: Color, val sun: Color)

/** The giant's world: what a scene, a pine panel and the buttons on them are painted with. */
@Immutable
data class SceneColors(
    val calm: Sky,
    val stirring: Sky,
    val awake: Sky,
    /** Text on any of the skies. */
    val ink: Color,
    val giant: GiantColors,
    /** A panel in the giant's colour, and what's on it. */
    val panel: Color,
    val onPanel: Color,
    /** The one bright action on a panel or on the giant. */
    val sun: Color,
    val onSun: Color,
) {
    fun sky(mood: GiantMood): Sky = when (mood) {
        GiantMood.ASLEEP -> calm
        GiantMood.STIRRING -> stirring
        GiantMood.AWAKE -> awake
    }
}

val LightScene = SceneColors(
    calm = Sky(Color(0xFF8EDCC3), Sun),
    stirring = Sky(Color(0xFFFFC672), Color(0xFFFFF0B8)),
    awake = Sky(Color(0xFFFF8F73), Color(0xFFFFD9A8)),
    ink = Ink,
    giant = GiantColors(body = Pine, eyes = Mint, nose = Color(0xFF2C8372)),
    panel = Pine,
    onPanel = Color(0xFFE3F8EE),
    sun = Sun,
    onSun = Ink,
)
val DarkScene = SceneColors(
    calm = Sky(Color(0xFF0A2731), Sun),
    stirring = Sky(Color(0xFF2F1F3D), Color(0xFFFFC46B)),
    awake = Sky(Color(0xFF421918), Color(0xFFFF9A7A)),
    ink = Color(0xFFE2F1EA),
    giant = GiantColors(body = Color(0xFF247C6B), eyes = Mint, nose = Color(0xFF5CBBA5)),
    panel = Color(0xFF17473E),
    onPanel = Color(0xFFE3F8EE),
    sun = Sun,
    onSun = Ink,
)

val LocalScene = staticCompositionLocalOf { LightScene }

/** Unbounded for the few big words and numbers on a screen, Figtree for everything you read. */
@Composable
private fun appTypography(): Typography {
    val display = FontFamily(Font(Res.font.unbounded_extrabold, FontWeight.ExtraBold))
    val text = FontFamily(
        Font(Res.font.figtree_regular, FontWeight.Normal),
        Font(Res.font.figtree_medium, FontWeight.Medium),
        Font(Res.font.figtree_semibold, FontWeight.SemiBold),
        Font(Res.font.figtree_bold, FontWeight.Bold),
    )
    return remember(display, text) {
        fun big(size: Int, line: Int, tracking: Float) =
            TextStyle(fontFamily = display, fontWeight = FontWeight.ExtraBold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em)
        fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
            TextStyle(fontFamily = text, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)
        Typography(
            displayLarge = big(60, 64, -0.045f),
            displayMedium = big(44, 50, -0.045f),
            displaySmall = big(36, 42, -0.04f),
            headlineLarge = big(30, 36, -0.035f),
            headlineMedium = big(26, 32, -0.03f),
            headlineSmall = big(22, 28, -0.03f),
            titleLarge = big(20, 26, -0.025f),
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

/** The name of a section, and other small words that need the big voice. */
val headingStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.015).em)

/** Shaped like the giant's head: wide and round on top, nearly square where it meets the ground. */
fun domeShape(top: Int, bottom: Int) = RoundedCornerShape(top.dp, top.dp, bottom.dp, bottom.dp)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = domeShape(22, 12),
    large = domeShape(32, 16),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun UnscrollTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (darkTheme) Dark else Light
    CompositionLocalProvider(
        LocalGameColors provides if (darkTheme) DarkGame else LightGame,
        LocalScene provides if (darkTheme) DarkScene else LightScene,
        // Black otherwise, also in dark mode, for text that isn't in a Surface or a Card.
        LocalContentColor provides scheme.onBackground,
    ) {
        MaterialTheme(colorScheme = scheme, typography = appTypography(), shapes = AppShapes, content = content)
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
