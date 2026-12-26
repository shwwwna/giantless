package app.unscroll.android

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.unscroll.ui.theme.GameColors
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.OnGround
import app.unscroll.ui.theme.SceneColors
import app.unscroll.ui.theme.UnscrollTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Text must stay readable in every colour pair the app uses: 4.5:1 for text and 3:1 for icons and bars (WCAG AA). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ThemeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun light() = check(dark = false)

    @Test fun dark() = check(dark = true)

    private class Shown(val c: ColorScheme, val game: GameColors)

    private fun check(dark: Boolean) {
        lateinit var page: Shown
        lateinit var ground: Shown
        lateinit var scene: SceneColors
        rule.setContent {
            UnscrollTheme(dark) {
                scene = LocalScene.current
                page = Shown(MaterialTheme.colorScheme, LocalGameColors.current)
                OnGround { ground = Shown(MaterialTheme.colorScheme, LocalGameColors.current) }
            }
        }
        rule.waitForIdle()
        val failures = mutableListOf<String>()
        fun pair(name: String, front: Color, back: Color, least: Double) {
            val (a, b) = listOf(front.compositeOver(back), back).map { it.luminance() + 0.05 }
            val ratio = maxOf(a, b) / minOf(a, b)
            if (ratio < least) failures += "$name is %.2f, needs $least".format(ratio)
        }
        fun text(name: String, front: Color, back: Color) = pair(name, front, back, 4.5)
        fun graphic(name: String, front: Color, back: Color) = pair(name, front, back, 3.0)

        listOf("page" to page, "ground" to ground).forEach { (name, shown) ->
            val c = shown.c
            val game = shown.game
            listOf(name to c.background, "$name card" to c.surfaceContainerLowest).forEach { (where, back) ->
                text("text on $where", c.onSurface, back)
                text("quiet text on $where", c.onSurfaceVariant, back)
                text("links on $where", c.primary, back)
                text("good on $where", game.good, back)
                text("bad on $where", game.bad, back)
                graphic("warning icon on $where", game.warn, back)
                graphic("streak on $where", game.flame, back)
                graphic("lives on $where", game.heart, back)
                graphic("coins on $where", game.coin, back)
                graphic("XP bar on $where", game.xp, back)
            }
            text("quiet button on $name", c.onSecondaryContainer, c.secondaryContainer)
            text("banner on $name", c.onTertiaryContainer, c.tertiaryContainer)
            text("banner button on $name", c.primary, c.tertiaryContainer)
            text("app letter on $name", c.onPrimaryContainer, c.primaryContainer)
            text("chosen minutes on $name", c.inverseOnSurface, c.inverseSurface)
            text("other minutes on $name", c.onSurface, c.surfaceContainerHigh)
        }
        text("action button", scene.onCloak, scene.cloak)
        graphic("action button on the ground", scene.cloak, scene.ground)
        text("tab names", ground.c.onSurfaceVariant, scene.bar)
        listOf("ahead" to scene.ahead, "close" to scene.close, "over" to scene.over, "won" to scene.won).forEach { (name, sky) ->
            text("message on the $name sky", sky.ink, sky.top)
            // Where the last line under a message ends on a small phone.
            text("words on the $name sky", sky.ink, lerp(sky.top, sky.low, 0.7f))
            graphic("cloak against the $name mountains", scene.cloak, scene.hero)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())

        // The start window is drawn before Compose, in a colour of its own. A difference would flash.
        val window = rule.activity.getColor(if (dark) R.color.window_dark else R.color.window_light)
        assertEquals(Integer.toHexString(page.c.background.toArgb()), Integer.toHexString(window))
    }
}
