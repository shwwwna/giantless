package app.unscroll.android

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.unscroll.AppGraph
import app.unscroll.data.ScheduleEntity
import app.unscroll.data.SessionEntity
import app.unscroll.data.UnscrollDatabase
import app.unscroll.domain.usage.UsageSummary
import app.unscroll.platform.NoopNotifier
import app.unscroll.platform.UsageProvider
import app.unscroll.ui.UnscrollApp
import app.unscroll.ui.focus.LimitEditorRoute
import app.unscroll.ui.focus.ScheduleEditorRoute
import app.unscroll.ui.shorts.ShortsRuleEditorRoute
import app.unscroll.ui.theme.UnscrollTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app on a real, empty database: finding your way around, and editing without losing anything. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder<UnscrollDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val usage = object : UsageProvider {
        override suspend fun usageForDay(date: LocalDate) =
            UsageSummary(mapOf("com.instagram.android" to 42 * 60_000L), unlocks = 12, screenOns = 20, hasData = true)
        override fun defaultExcluded() = emptySet<String>()
    }
    private val graph = AppGraph(db, AndroidPlatformBridge(context), usage, NoopNotifier)

    @Before fun setUp() {
        rule.mainClock.autoAdvance = false
        runBlocking { graph.repo.ensureSeeded() }
    }

    @After fun tearDown() {
        graph.scope.cancel()
        db.close()
    }

    /** Lets the database and the UI work until [ready] holds. */
    private fun await(what: String, ready: () -> Boolean) {
        repeat(200) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
            if (ready()) return
            Thread.sleep(10)
        }
        shot("99-stuck")
        throw AssertionError("Never happened: $what")
    }

    private fun await(node: SemanticsMatcher) = await(node.description) { rule.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction()
        await(button)
        rule.onNode(button).performClick()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.mainClock.advanceTimeBy(500)
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(1_500)
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        saveScreenshot(name, bitmap)
    }

    private fun showApp() {
        runBlocking { graph.repo.updateSettings { it.copy(onboardingDone = true) } }
        rule.setContent { UnscrollApp(graph) }
        await(hasText("Your time\nis yours."))
    }

    @Test fun tabsLeadToEveryPage() {
        showApp()
        await(hasText("1h 18m left of today's 2h"))
        shot("40-app-today")
        tap("Focus")
        await(hasText("Schedules"))
        rule.onNode(hasText("Focus") and hasClickAction()).assertIsSelected()
        shot("41-app-focus")
        tap("Stats")
        await(hasText("Dotted line: your daily goal"))
        tap("Rewards")
        await(hasText("Reward shop"))
        back()
        await(hasText("Your time\nis yours."))
        rule.onNodeWithContentDescription("Settings").performClick()
        await(hasText("Permissions"))
    }

    @Test fun tappingTheValleyOpensStats() {
        showApp()
        rule.onNode(hasText("Your time\nis yours.")).performClick()
        await(hasText("Dotted line: your daily goal"))
    }

    @Test fun backInOnboardingGoesOneStepBack() {
        rule.setContent { UnscrollApp(graph) }
        tap("Take back my time")
        await(hasText("See what\nthey take."))
        shot("42-setup-usage")
        back()
        await(hasText("Stand up\nto your\ngiants."))
        assertFalse(rule.activity.isFinishing)
    }

    @Test @Config(qualifiers = "+night")
    fun setupIsReadableInTheDark() {
        rule.setContent { UnscrollApp(graph) }
        tap("Take back my time")
        await(hasText("See what\nthey take."))
        shot("45-setup-usage-dark")
        tap("Continue")
        shot("46-setup-goal-dark")
    }

    /** Text outside a card takes this colour. Compose's own default is black, whatever the theme. */
    @Test @Config(qualifiers = "+night")
    fun textOnThePageIsLightInTheDark() {
        var color = Color.Black
        rule.setContent { UnscrollTheme { color = LocalContentColor.current } }
        assertTrue(color.luminance() > 0.5f)
    }

    @Test fun winningASessionIsCelebratedOnce() {
        showApp()
        val session = SessionEntity(id = 7, startedAt = 0, plannedEndAt = 25 * 60_000L, strict = false, xp = 12, coins = 5)
        graph.sessions.won.value = session
        await(hasText("You took\nback 25\nminutes."))
        shot("47-won")
        back()
        await("gone") { graph.sessions.won.value == null }
        await(hasText("Your time\nis yours."))
        graph.sessions.won.value = session
        tap("Take back 25 more")
        await("started") { runBlocking { graph.repo.activeSession()?.plannedMinutes == 25 } }
        await(hasText("You're taking it back"))
        shot("48-session")
    }

    private fun edit(content: @Composable () -> Unit) = StateRestorationTester(rule).also { it.setContent { UnscrollTheme { content() } } }

    @Test fun editingASwitchedOffScheduleLeavesItOff() {
        val id = runBlocking {
            graph.repo.saveSchedule(ScheduleEntity(name = "Work", daysMask = 31, startMinute = 540, endMinute = 1020, strict = false, enabled = false))
            graph.repo.schedules.first().single().id
        }
        var done = false
        val state = edit { ScheduleEditorRoute(graph, id) { done = true } }
        await(hasText("Work") and hasSetTextAction())
        rule.onNode(hasText("Work") and hasSetTextAction()).performTextReplacement("Deep work")
        shot("43-schedule-editor")
        // Turning the phone keeps what was typed.
        state.emulateSavedInstanceStateRestore()
        await(hasText("Deep work"))
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNode(hasText("Save schedule")).performScrollTo().performClick()
        await("saved") { runBlocking { graph.repo.schedule(id)?.name == "Deep work" } }
        assertEquals(false, runBlocking { graph.repo.schedule(id)?.enabled })
        assertEquals(true, done)
    }

    @Test fun backInTheAppPickerReturnsToTheSchedule() {
        var done = false
        edit { ScheduleEditorRoute(graph, 0) { done = true } }
        await(hasText("Block my distracting apps"))
        rule.onNode(hasText("Block my distracting apps")).performScrollTo().performClick()
        await(hasText("Choose apps"))
        rule.onNode(hasText("Choose apps")).performScrollTo().performClick()
        await(hasText("Apps to block"))
        back()
        await(hasText("New schedule"))
        assertEquals(false, done)
    }

    @Test fun shortsRuleKeepsWhatWasTyped() {
        val rule0 = runBlocking { graph.repo.shortsRules.first().first() }
        val state = edit { ShortsRuleEditorRoute(graph, rule0.id, "", "", "") {} }
        await(hasText(rule0.pattern) and hasSetTextAction())
        rule.onNode(hasText(rule0.pattern) and hasSetTextAction()).performTextReplacement("typed_by_me")
        // Another change to the rules, such as a reset or a switch, must not load the rule again.
        runBlocking { graph.repo.saveShortsRule(rule0.copy(note = "changed elsewhere")) }
        await("settled") { rule.mainClock.currentTime > 5_000 }
        rule.onNode(hasText("typed_by_me") and hasSetTextAction()).assertExists()
        state.emulateSavedInstanceStateRestore()
        await(hasText("typed_by_me"))
    }

    @Test fun limitEditor() {
        edit { LimitEditorRoute(graph, "com.instagram.android") {} }
        await(hasText("Limit opens"))
        listOf("Limit opens", "Daily time limit", "Pause before opening").forEach {
            rule.onNode(hasText(it)).performScrollTo().performClick()
            rule.mainClock.advanceTimeBy(500)
        }
        await(hasText("Opens a day"))
        shot("44-limit-editor")
    }
}
