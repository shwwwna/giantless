package app.unscroll.android

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.unscroll.data.JarEntryEntity
import app.unscroll.data.JarReason
import app.unscroll.data.RedemptionEntity
import app.unscroll.data.RewardEntity
import app.unscroll.data.SettingsEntity
import app.unscroll.data.ShortsRuleEntity
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.block.PauseVerses
import app.unscroll.domain.game.DayStatus
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Tier
import app.unscroll.domain.shorts.DefaultShortsRules
import app.unscroll.domain.shorts.ShortsTarget
import app.unscroll.platform.PermissionState
import app.unscroll.ui.block.BlockActions
import app.unscroll.ui.block.BlockScreen
import app.unscroll.ui.block.BlockUi
import app.unscroll.ui.block.WonPage
import app.unscroll.ui.components.DayChips
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.focus.FocusActions
import app.unscroll.ui.focus.FocusScreen
import app.unscroll.ui.focus.FocusState
import app.unscroll.ui.focus.LimitUi
import app.unscroll.ui.focus.ScheduleUi
import app.unscroll.ui.onboarding.BlockingStep
import app.unscroll.ui.onboarding.WelcomePage
import app.unscroll.ui.rewards.JarUi
import app.unscroll.ui.rewards.RewardsActions
import app.unscroll.ui.rewards.RewardsScreen
import app.unscroll.ui.rewards.RewardsState
import app.unscroll.ui.scene.rememberAppFace
import app.unscroll.ui.settings.SettingsActions
import app.unscroll.ui.settings.SettingsScreen
import app.unscroll.ui.settings.SettingsState
import app.unscroll.ui.shorts.ShortsActions
import app.unscroll.ui.shorts.ShortsScreen
import app.unscroll.ui.shorts.ShortsState
import app.unscroll.ui.shorts.TargetUi
import app.unscroll.ui.stats.CalendarCell
import app.unscroll.ui.stats.DayBar
import app.unscroll.ui.stats.DayDetail
import app.unscroll.ui.stats.StatsScreen
import app.unscroll.ui.stats.StatsState
import app.unscroll.ui.theme.UnscrollTheme
import app.unscroll.ui.today.AppUsageRow
import app.unscroll.ui.today.SessionUi
import app.unscroll.ui.today.TodayActions
import app.unscroll.ui.today.TodayScreen
import app.unscroll.ui.today.TodayState
import java.io.File
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders each screen with sample data to PNG files (build/screenshots). This checks that the UI composes and
 * lays out on a phone-sized screen; it is not a substitute for running on a device.
 */
private const val NARROW = "w360dp-h2000dp-xhdpi"
private const val NARROW_LONG = "w360dp-h2600dp-xhdpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val min = 60_000L
    private val now = 1_765_000_000_000L // a fixed instant, so countdowns render the same every run

    private val apps = listOf(
        AppUsageRow("com.instagram.android", "Instagram", 42 * min),
        AppUsageRow("com.google.android.youtube", "YouTube", 31 * min),
        AppUsageRow("com.android.chrome", "Chrome", 18 * min),
        AppUsageRow("com.whatsapp", "WhatsApp", 12 * min),
        AppUsageRow("com.google.android.apps.maps", "Maps", 4 * min),
    )

    private val today = TodayState(
        usedMs = 107 * min,
        goalMs = 120 * min,
        pickups = 38,
        topApps = apps,
        streak = 6,
        lives = 2,
        lifeProgress = 6,
        xp = 1_240,
        coins = 85,
        tier = Tier.SILVER,
        now = now,
        shortsBlockedToday = 4,
        distractingCount = 5,
    )

    private fun shot(name: String, afterMs: Long = 1_000, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { UnscrollTheme(darkTheme = name.endsWith("dark")) { content() } }
        rule.mainClock.advanceTimeBy(afterMs)
        saveScreenshot(name, draw(rule.activity.window.decorView))
    }

    /**
     * Draws [view] straight into a bitmap. captureToImage() times out under Robolectric here: it waits for a
     * redraw callback that never arrives.
     */
    private fun draw(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        return bitmap
    }

    @Test fun today() = shot("01-today") { TodayScreen(today, TodayActions()) }

    @Test fun todayDark() = shot("02-today-dark") { TodayScreen(today, TodayActions()) }

    @Test fun todayAhead() = shot("30-today-ahead") { TodayScreen(today.copy(usedMs = 38 * min, streak = 31, lives = 3), TodayActions()) }

    @Test fun todayOver() = shot("31-today-over") { TodayScreen(today.copy(usedMs = 154 * min, streak = 0, lives = 0), TodayActions()) }

    @Test fun todayOverDark() = shot("32-today-over-dark") { TodayScreen(today.copy(usedMs = 154 * min, missingPermissions = true), TodayActions()) }

    @Test fun todayUnknown() = shot("33-today-unknown") { TodayScreen(TodayState(usageError = true, loading = false), TodayActions()) }

    @Test @Config(qualifiers = "w320dp-h1400dp-xhdpi")
    fun todayLargeFont() {
        RuntimeEnvironment.setFontScale(2f)
        shot("34-today-font-200") { TodayScreen(today.copy(usedMs = 154 * min), TodayActions()) }
    }

    @Test fun todayTablet() = tablet("35-today-tablet") { TodayScreen(today, TodayActions()) }

    @Test fun todayAheadDark() = shot("49-today-ahead-dark") { TodayScreen(today.copy(usedMs = 38 * min, streak = 31, lives = 3), TodayActions()) }

    @Test fun won() = shot("50-won") { WonPage(25, 12, 5, rememberAppFace("com.instagram.android", "Instagram"), {}, {}) }

    @Test fun wonDark() = shot("51-won-dark") { WonPage(90, 45, 18, rememberAppFace("com.instagram.android", "Instagram"), {}, {}) }

    /** A name that is far longer than the line, on the smallest phone. */
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun blockLongNameSmallPhone() {
        RuntimeEnvironment.setFontScale(1.5f)
        shot("52-block-long-small-font-150") {
            BlockScreen(blocked.copy(appLabel = "Samsung Internet Browser", reason = BlockReason.DAILY_LIMIT, dailyLimitMinutes = 30), TimeZone.UTC, { now }, BlockActions())
        }
    }

    @Test fun blockTablet() = tablet("53-block-tablet") { BlockScreen(blocked, TimeZone.UTC, { now }, BlockActions()) }

    @Test fun blockEnded() = shot("54-block-ended-dark") { BlockScreen(blocked.copy(until = now - 1), TimeZone.UTC, { now }, BlockActions()) }

    @Test fun welcome() = shot("36-welcome") { WelcomePage {} }

    @Test fun welcomeDark() = shot("37-welcome-dark") { WelcomePage {} }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun welcomeSmallPhoneLargeFont() {
        RuntimeEnvironment.setFontScale(1.5f)
        shot("38-welcome-small-font-150") { WelcomePage {} }
    }

    private fun tablet(name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("w840dp-h1200dp-mdpi")
        rule.activityRule.scenario.recreate()
        shot(name, content = content)
    }

    @Test fun focus() = shot("03-focus") {
        FocusScreen(
            FocusState(
                session = today.copy(session = SessionUi(now - 20 * min, now + 25 * min, strict = true)),
                distractingLabels = listOf("Instagram", "TikTok", "YouTube", "Reddit", "X"),
                schedules = listOf(
                    ScheduleUi(1, "Bedtime", "Every day", "10:00 PM to 7:00 AM", "Distracting apps", strict = true, enabled = true, activeNow = false),
                    ScheduleUi(2, "Work", "Weekdays", "9:00 AM to 5:00 PM", "3 chosen apps", strict = false, enabled = true, activeNow = true),
                ),
                limits = listOf(LimitUi("com.instagram.android", "Instagram", "30m a day · 3 opens a day, 10m each")),
                shortsSummary = "Blocking in YouTube, Instagram",
            ),
            FocusActions(),
        )
    }

    @Test fun focusDark() = shot("39-focus-dark") { FocusScreen(FocusState(session = today), FocusActions()) }

    @Test fun stats() = shot("04-stats") { StatsScreen(statsState(), onSelect = {}) }

    private fun statsState(): StatsState {
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Today")
        val ms = listOf(95, 140, 88, 110, 76, 132, 107)
        val bars = labels.indices.map { i ->
            DayBar(
                key = "d$i",
                label = labels[i],
                ms = ms[i] * min,
                goalMs = 120 * min,
                status = if (i == 6) null else if (ms[i] <= 120) DayStatus.MET else DayStatus.MISSED,
                isToday = i == 6,
            )
        }
        val statuses = listOf(DayStatus.MET, DayStatus.MET, DayStatus.MISSED, DayStatus.MET, null)
        val calendar = (0 until 35).map { i ->
            CalendarCell("c$i", (i + 3) % 31 + 1, if (i < 33) statuses[i % statuses.size] else null, isToday = i == 33, lifeUsed = i % 10 == 2)
        }
        return StatsState(
            bars = bars,
            selected = 5,
            detail = DayDetail("Yesterday", 132 * min, 41, "Over goal, a life saved the streak", apps),
            weekAvgMs = 106 * min,
            prevWeekAvgMs = 131 * min,
            streak = 6,
            bestStreak = 11,
            sessionsThisWeek = 4,
            focusMinutesThisWeek = 190,
            calendar = calendar,
        )
    }

    // Narrow phone (360dp wide): the width the antislop audit's overflow and tap-target estimates were made for.
    // Tall, so the whole page is drawn rather than the first screenful.

    @Test @Config(qualifiers = NARROW)
    fun today360() = shot("11-today-360") { TodayScreen(today, TodayActions()) }

    @Test @Config(qualifiers = NARROW)
    fun stats360() = shot("12-stats-360") { StatsScreen(statsState(), onSelect = {}) }

    @Test @Config(qualifiers = NARROW)
    fun stats360Dark() = shot("13-stats-360-dark") { StatsScreen(statsState(), onSelect = {}) }

    @Test @Config(qualifiers = NARROW)
    fun statsEmpty360() = shot("14-stats-empty-360") {
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Today")
        StatsScreen(
            StatsState(
                bars = labels.mapIndexed { i, l -> DayBar("d$i", l, 0, 120 * min, null, isToday = i == 6) },
                calendar = (0 until 35).map { i -> CalendarCell("c$i", i % 28 + 1, null, isToday = i == 33, lifeUsed = false) },
            ),
            onSelect = {},
        )
    }

    @Test @Config(qualifiers = NARROW)
    fun rewards360() = shot("15-rewards-360") { RewardsScreen(rewardsState(), RewardsActions()) }

    /** Screen-reader labels for the stats chart, the calendar and the day chips. Tall window so the calendar is composed. */
    @Test @Config(qualifiers = NARROW)
    fun accessibilityLabels() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            UnscrollTheme {
                Column {
                    DayChips(0) {}
                    StatsScreen(statsState(), onSelect = {})
                }
            }
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithContentDescription("Tue, ", substring = true).assertHasClickAction()
        rule.onNodeWithContentDescription("Tue, ", substring = true).assertContentDescriptionContains("over goal", substring = true)
        rule.onAllNodesWithContentDescription("saved by a life", substring = true).onFirst().assertExists()
        rule.onNodeWithContentDescription("Wednesday").assertExists()
    }

    // No test for the reward dialog: once a Compose dialog opens, Robolectric never reaches idle here
    // (AppNotIdleException), with either the old Row or the new FlowRow. Check that dialog on a device.

    /** Screen readers hear one switch per row, with its state, and hear which apps are chosen. */
    @Test fun switchRowIsOneControl() {
        var on = false
        rule.setContent { UnscrollTheme { SwitchRow("Strict", "Can't be skipped", on) { on = it } } }
        rule.onNodeWithText("Strict").assertIsOff().performClick()
        assertEquals(true, on)
    }

    /** With "Block at goal" on, a higher goal would unblock apps, so strict mode allows only a lower one. */
    @Test fun strictModeLocksRaisingTheGoal() {
        var goal = 120
        var locked = 0
        val settings = SettingsEntity(onboardingDone = true, dailyGoalMinutes = goal, hardLimitAtGoal = true)
        rule.setContent {
            UnscrollTheme {
                SettingsScreen(
                    SettingsState(settings, strictUntilText = "7:00 AM"),
                    SettingsActions(update = { goal = it(settings).dailyGoalMinutes }, showLocked = { locked++ }),
                )
            }
        }
        rule.onAllNodesWithContentDescription("More").onFirst().performScrollTo().performClick()
        assertEquals(120 to 1, goal to locked)
        rule.onAllNodesWithContentDescription("Less").onFirst().performClick()
        assertEquals(105 to 1, goal to locked)
    }

    @Test fun rewards() = shot("05-rewards") { RewardsScreen(rewardsState(), RewardsActions()) }

    private fun rewardsState(): RewardsState {
        val rewards = listOf(
            RewardEntity(1, "Fancy coffee", "☕", 60),
            RewardEntity(2, "An hour of gaming", "🎮", 100),
            RewardEntity(3, "Movie night", "🎬", 150),
            RewardEntity(4, "Takeout dinner", "🍜", 250),
        )
        val jar = listOf(
            JarEntryEntity(1, now - 86_400_000L, "2026-12-05", 500, JarReason.MISSED_GOAL),
            JarEntryEntity(2, now - 3 * 86_400_000L, "2026-12-03", 500, JarReason.MISSED_GOAL, paid = true, paidAt = now - 2 * 86_400_000L),
        )
        return RewardsState(
            coins = 85,
            xp = 1_240,
            tier = Tier.SILVER,
            rewards = rewards,
            redemptions = listOf(RedemptionEntity(1, 1, "Fancy coffee", "☕", 60, now - 2 * 86_400_000L)),
            jar = JarUi(true, "$5", 500, "Sam", "$5", jar) { "$" + it / 100 },
            dateText = { "Dec 4" },
        )
    }

    @Test fun shorts() = shot("06-shorts") {
        val rules = DefaultShortsRules.seeds.mapIndexed { i, s ->
            ShortsRuleEntity(i + 1L, s.target.name, s.target.packageName, s.kind.name, s.pattern, s.selectedOnly, true, true, s.note)
        }
        ShortsScreen(
            ShortsState(
                masterOn = true,
                accessibilityOn = true,
                targets = ShortsTarget.entries.filter { it != ShortsTarget.CUSTOM }.map { t ->
                    TargetUi(t, installed = t != ShortsTarget.SNAPCHAT_SPOTLIGHT, enabled = true, ruleCount = rules.count { it.target == t.name })
                },
                tiktokInstalled = true,
                tiktokBlocked = true,
                rules = rules,
                blockedToday = 4,
            ),
            ShortsActions(),
        )
    }

    @Test fun settings() = shot("07-settings") {
        SettingsScreen(
            SettingsState(
                settings = SettingsEntity(onboardingDone = true, stakeEnabled = true, stakeRecipient = "Sam"),
                permissions = PermissionState(usageAccess = true, accessibility = true, notifications = true, batteryUnrestricted = false, deviceAdmin = false),
                distractingCount = 5,
                excludedCount = 2,
                versionName = "0.1.0",
            ),
            SettingsActions(),
        )
    }

    @Test @Config(qualifiers = NARROW_LONG)
    fun settings360() = shot("28-settings-360") {
        SettingsScreen(
            SettingsState(
                settings = SettingsEntity(onboardingDone = true, stakeEnabled = true, stakeRecipient = "Sam"),
                permissions = PermissionState(usageAccess = true, accessibility = true, notifications = true),
                distractingCount = 5,
                excludedCount = 2,
                versionName = "0.1.4",
            ),
            SettingsActions(),
        )
    }

    @Test fun block() = shot("08-block") { BlockScreen(blocked, TimeZone.UTC, { now }, BlockActions()) }

    private val blocked = BlockUi.Blocked(
        packageName = "com.instagram.android",
        appLabel = "Instagram",
        reason = BlockReason.FOCUS_SESSION,
        until = now + 25 * min + 9_000,
        strict = false,
        scheduleName = null,
        breakOptions = GameRules.BREAK_OPTIONS,
        coins = 85,
        resistCoins = 1,
        dailyLimitMinutes = null,
        opensPerDay = null,
    )

    @Test fun intention() = shot("09-intention") {
        BlockScreen(
            BlockUi.Intention("com.google.android.youtube", "YouTube", opensLeft = 2, opensPerDay = 3, minutesPerOpen = 10, resistCoins = 1),
            TimeZone.UTC,
            { now },
            BlockActions(),
        )
    }

    @Test fun settingsBankFriendly() = shot("24-settings-bank") {
        SettingsScreen(
            SettingsState(
                settings = SettingsEntity(onboardingDone = true),
                permissions = PermissionState(usageAccess = true, overlay = true, accessibilityOffered = false),
                versionName = "0.1.4-bank",
            ),
            SettingsActions(),
        )
    }

    @Test fun settingsWithoutAccessibility() = shot("25-settings-overlay") {
        SettingsScreen(SettingsState(SettingsEntity(onboardingDone = true), PermissionState(usageAccess = true, overlay = true)), SettingsActions())
    }

    @Test fun setupBlocking() = shot("26-setup-blocking") { SetupStep(PermissionState(usageAccess = true)) }

    @Test fun setupBlockingBankFriendly() = shot("27-setup-blocking-bank") { SetupStep(PermissionState(usageAccess = true, accessibilityOffered = false)) }

    @Composable
    private fun SetupStep(permissions: PermissionState) = Surface(Modifier.fillMaxSize()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { BlockingStep(permissions, 36, {}, {}) }
    }

    /** Follows the test's clock, so the countdown really counts down. */
    private val ticking = { now + rule.mainClock.currentTime }
    private val pause = BlockUi.Pause("com.instagram.android", "Instagram", seconds = 10, opensToday = 2, resistCoins = 1)

    @Test fun pause() = shot("20-pause", afterMs = 3_500) { BlockScreen(pause, TimeZone.UTC, ticking, BlockActions()) }

    @Test fun pauseVerseDark() = shot("21-pause-verse-dark", afterMs = 3_500) {
        BlockScreen(pause.copy(opensToday = 0, resistCoins = 0, verse = PauseVerses.all.maxBy { it.text.length }), TimeZone.UTC, ticking, BlockActions())
    }

    @Test fun pauseOver() = shot("22-pause-over", afterMs = 10_500) { BlockScreen(pause, TimeZone.UTC, ticking, BlockActions()) }

    @Test fun pauseWithReason() = shot("23-pause-reason") {
        BlockScreen(
            BlockUi.Intention("com.google.android.youtube", "YouTube", opensLeft = 2, opensPerDay = 3, minutesPerOpen = 10, resistCoins = 1, pauseSeconds = 10),
            TimeZone.UTC,
            ticking,
            BlockActions(),
        )
    }

    @Test fun openWaitsForTheWholePauseButCloseDoesNot() {
        var opened = 0
        var closed = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { UnscrollTheme { BlockScreen(pause, TimeZone.UTC, ticking, BlockActions(close = { closed++ }, openAfterPause = { opened++ })) } }
        rule.mainClock.advanceTimeBy(9_000)
        rule.onNodeWithText("Open Instagram in", substring = true).assertIsNotEnabled()
        rule.onNodeWithText("Walk away", substring = true).assertIsEnabled().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithText("Open Instagram").assertIsEnabled().performClick()
        rule.mainClock.advanceTimeBy(100)
        assertEquals(1, closed)
        assertEquals(1, opened)
    }

    @Test fun strictBlockDark() = shot("10-block-strict-dark") {
        BlockScreen(
            BlockUi.Blocked(
                packageName = "com.zhiliaoapp.musically",
                appLabel = "TikTok",
                reason = BlockReason.SCHEDULE,
                until = now + 7 * 60 * min,
                strict = true,
                scheduleName = "Bedtime",
                breakOptions = emptyList(),
                coins = 85,
                resistCoins = 1,
                dailyLimitMinutes = null,
                opensPerDay = null,
            ),
            TimeZone.UTC,
            { now },
            BlockActions(),
        )
    }
}

internal fun saveScreenshot(name: String, bitmap: Bitmap) {
    val dir = File(System.getProperty("screenshotDir") ?: "build/screenshots").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
