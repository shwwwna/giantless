package app.unscroll.android

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.unscroll.domain.game.GiantMood
import app.unscroll.ui.theme.GameColors
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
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

    private fun check(dark: Boolean) {
        lateinit var c: ColorScheme
        lateinit var game: GameColors
        lateinit var scene: SceneColors
        rule.setContent {
            UnscrollTheme(dark) {
                c = MaterialTheme.colorScheme
                game = LocalGameColors.current
                scene = LocalScene.current
            }
        }
        rule.waitForIdle()
        val card = c.surfaceContainerLowest
        val failures = mutableListOf<String>()
        fun pair(name: String, front: Color, back: Color, least: Double) {
            val (a, b) = listOf(front.compositeOver(back), back).map { it.luminance() + 0.05 }
            val ratio = maxOf(a, b) / minOf(a, b)
            if (ratio < least) failures += "$name is %.2f, needs $least".format(ratio)
        }
        fun text(name: String, front: Color, back: Color) = pair(name, front, back, 4.5)
        fun graphic(name: String, front: Color, back: Color) = pair(name, front, back, 3.0)

        listOf("page" to c.background, "card" to card).forEach { (where, back) ->
            text("text on $where", c.onSurface, back)
            text("quiet text on $where", c.onSurfaceVariant, back)
            text("links on $where", c.primary, back)
            text("good on $where", game.good, back)
            text("bad on $where", game.bad, back)
            graphic("giant bar on $where", scene.giant.body, back)
        }
        graphic("warning icon", game.warn, card)
        graphic("streak", game.flame, c.background)
        graphic("lives", game.heart, c.background)
        graphic("XP bar", game.xp, card)
        text("button", c.onPrimary, c.primary)
        text("quiet button", c.onSecondaryContainer, c.secondaryContainer)
        text("banner", c.onTertiaryContainer, c.tertiaryContainer)
        text("banner button", c.primary, c.tertiaryContainer)
        text("app letter", c.onPrimaryContainer, c.primaryContainer)
        GiantMood.entries.forEach { mood ->
            text("text on the $mood sky", scene.ink, scene.sky(mood).color)
            graphic("giant on the $mood sky", scene.giant.body, scene.sky(mood).color)
        }
        text("text on the giant", scene.onPanel, scene.giant.body)
        text("text on a panel", scene.onPanel.copy(alpha = 0.86f), scene.panel)
        text("sun button", scene.onSun, scene.sun)
        text("unselected minutes", scene.onPanel, scene.onPanel.copy(alpha = 0.16f).compositeOver(scene.panel))
        graphic("eyes", scene.giant.eyes, scene.giant.body)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())

        // The start window is drawn before Compose, in a colour of its own. A difference would flash.
        val window = rule.activity.getColor(if (dark) R.color.window_dark else R.color.window_light)
        assertEquals(Integer.toHexString(c.background.toArgb()), Integer.toHexString(window))
    }
}
