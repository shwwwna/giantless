package app.unscroll.android

import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.unscroll.AppGraph
import app.unscroll.core.SystemAppClock
import app.unscroll.data.UnscrollDatabase
import app.unscroll.platform.NoopNotifier
import app.unscroll.platform.PermissionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** Blocking without the accessibility service, from Android's usage events to the block screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BankFriendlyTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private val reader = ForegroundReader(usage)
    private val db = Room.inMemoryDatabaseBuilder<UnscrollDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val graph = AppGraph(db, AndroidPlatformBridge(context), AndroidUsageProvider(context, SystemAppClock), NoopNotifier)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gate = AppGate(context, graph, scope) { throw AssertionError("The block screen could not be shown") }
    private val insta = "com.instagram.android"

    @After fun tearDown() {
        scope.cancel()
        graph.scope.cancel()
        db.close()
    }

    /** What the watcher does each time it looks. */
    private fun open(pkg: String) {
        shadowOf(usage).addEvent(pkg, System.currentTimeMillis(), UsageEvents.Event.ACTIVITY_RESUMED)
        gate.onForeground(reader.lastOpened(10_000)!!.packageName)
    }

    private fun shown(): BlockRequest? {
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(context).nextStartedActivity?.let { return BlockRequest.from(it) }
            Thread.sleep(25)
        }
        return null
    }

    private fun setUp(pauseSeconds: Int? = null, blocked: Boolean = false) {
        runBlocking {
            graph.repo.ensureSeeded()
            graph.repo.updateSettings { it.copy(onboardingDone = true) }
            graph.repo.updateAppRule(insta, "Instagram") { it.copy(pauseSeconds = pauseSeconds, alwaysBlocked = blocked) }
        }
        repeat(200) { if (graph.blocker.snapshot.value.let { it.settings.onboardingDone && insta in it.rules }) return else Thread.sleep(25) }
        throw AssertionError("Rules were not loaded")
    }

    @Test fun blocksAnAppAndLeavesOthersAlone() {
        setUp(blocked = true)
        open("com.example.bank")
        assertNull(shown())
        open(insta)
        assertEquals(insta, shown()?.packageName)
    }

    @Test fun blocksAgainWhenTheAppIsReopenedRightAway() {
        setUp(blocked = true)
        open(insta)
        assertEquals(insta, shown()?.packageName)
        open(context.packageName) // The block screen comes to the front, and the user closes it at once.
        open(insta)
        assertNull(shown())
        shadowOf(Looper.getMainLooper()).idleFor(2_100, TimeUnit.MILLISECONDS)
        assertEquals(insta, shown()?.packageName)
    }

    @Test fun pausesOnceThenLetsTheAppBeUsed() {
        setUp(pauseSeconds = 10)
        open(insta)
        assertEquals(10, shown()?.pauseSeconds)
        open(context.packageName) // The pause screen itself comes to the front.
        graph.blocker.pauses.grant(insta, SystemClock.elapsedRealtime())
        open(insta)
        assertNull(shown())
    }

    @Test fun readerReportsOnlyTheLastAppOpened() {
        val now = System.currentTimeMillis()
        assertNull(reader.lastOpened(10_000, now))
        shadowOf(usage).addEvent("a", now - 5_000, UsageEvents.Event.ACTIVITY_RESUMED)
        shadowOf(usage).addEvent("b", now - 3_000, UsageEvents.Event.ACTIVITY_RESUMED)
        shadowOf(usage).addEvent("a", now - 2_900, UsageEvents.Event.ACTIVITY_PAUSED)
        assertEquals(ForegroundReader.Opened("b", now - 3_000), reader.lastOpened(10_000, now))
        assertNull(reader.lastOpened(1_000, now))
    }

    @Test fun watcherOnlyRunsWhenAccessibilityIsOff() {
        val ready = PermissionState(usageAccess = true, overlay = true)
        assertTrue(AppWatchService.isNeeded(ready))
        assertTrue(ready.essentialsGranted)
        assertFalse(AppWatchService.isNeeded(ready.copy(accessibility = true)))
        assertFalse(AppWatchService.isNeeded(ready.copy(overlay = false)))
        assertFalse(AppWatchService.isNeeded(ready.copy(usageAccess = false)))
    }

    /** The point of the bank-friendly build: banks and Play Protect find no accessibility service in it. */
    @Test fun onlyTheFullBuildContainsAnAccessibilityService() {
        val bank = BuildConfig.FLAVOR == "bank"
        val services = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES).services.orEmpty()
        assertEquals(!bank, services.any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" })
        assertEquals(!bank, AndroidPlatformBridge(context).apply { refreshPermissions() }.permissions.value.accessibilityOffered)
        assertTrue(services.any { it.name == ComponentName(context, AppWatchService::class.java).className })
    }
}
