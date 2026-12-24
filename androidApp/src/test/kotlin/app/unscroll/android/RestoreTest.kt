package app.unscroll.android

import android.app.Application
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.unscroll.core.AppClock
import app.unscroll.data.AppRuleEntity
import app.unscroll.data.DayRecordEntity
import app.unscroll.data.Repository
import app.unscroll.data.ScheduleEntity
import app.unscroll.data.UnscrollDatabase
import app.unscroll.data.parseBackup
import app.unscroll.domain.usage.UsageSummary
import app.unscroll.platform.UsageProvider
import app.unscroll.service.Blocker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Exports from one phone and restores on another, and checks the repository around midnight. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RestoreTest {
    private val clock = object : AppClock {
        var now = 1_796_687_999_000L // 2026-12-07 23:59:59 UTC
        override fun nowMillis() = now
        override fun zone() = TimeZone.UTC
    }
    private val databases = mutableListOf<UnscrollDatabase>()

    private fun phone(): Repository {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder<UnscrollDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
        databases += db
        return Repository(db, clock).also { runBlocking { it.ensureSeeded() } }
    }

    @After fun tearDown() = databases.forEach { it.close() }

    @Test fun everythingComesBackOnANewPhone() = runBlocking {
        val old = phone()
        old.updateSettings { it.copy(onboardingDone = true, dailyGoalMinutes = 75, stakeEnabled = true, earlyExitFeeCents = 200) }
        old.updateProfile { it.copy(streak = 42, bestStreak = 42, lastEvaluatedDate = "2026-12-06") }
        old.addPoints(500, 300, "TEST")
        old.upsertAppRule(AppRuleEntity("com.instagram.android", "Instagram", distracting = true, pauseSeconds = 10))
        old.saveSchedule(ScheduleEntity(name = "Bedtime", daysMask = 127, startMinute = 1320, endMinute = 420, strict = true))
        old.deleteShortsRule(old.shortsRules.first().first().id)
        old.applyDay(DayRecordEntity("2026-12-07", 1, 2, 3, "MET", false, false, 50, 10, 0), { it.copy(streak = 43) }, jarCents = 0, pointsReason = "DAY")
        old.startSession(25, strict = false, packages = null)
        old.endSessionEarly()
        old.redeem(old.rewards.first().first())
        val exported = old.exportJson()

        val new = phone()
        new.saveSchedule(ScheduleEntity(name = "Goes away", daysMask = 1, startMinute = 0, endMinute = 60, strict = false))
        new.addPoints(1, 1, "TEST")
        val running = new.startSession(45, strict = false, packages = null)
        assertNotNull(running)
        new.restore(parseBackup(exported))

        assertEquals(43, new.profile().streak)
        assertEquals("A session that was running keeps running", running, new.activeSession())
        assertEquals(parseBackup(exported), parseBackup(new.exportJson()))
        assertTrue(new.shortsRules.first().isNotEmpty())
    }

    @Test fun aWrongClockOnTheOldPhoneDoesNotStopScoring() = runBlocking {
        val repo = phone()
        repo.updateProfile { it.copy(lastEvaluatedDate = "2031-01-01", lastTierWeekStart = "2031-01-06") }
        repo.restore(parseBackup(repo.exportJson()))
        assertEquals("2026-12-07", repo.profile().lastEvaluatedDate)
        assertEquals("2026-12-07", repo.profile().lastTierWeekStart)
    }

    @Test fun deletedShortsRulesStayDeletedAfterARestart() = runBlocking {
        val repo = phone()
        repo.shortsRules.first().forEach { repo.deleteShortsRule(it.id) }
        repo.ensureSeeded()
        assertTrue(repo.shortsRules.first().isEmpty())
    }

    @Test fun yesterdaysUsageIsNotReusedAfterMidnight() = runBlocking {
        val usage = object : UsageProvider {
            override suspend fun usageForDay(date: LocalDate) = UsageSummary(mapOf("app" to date.day * 1_000L), 0, 0, true)
            override fun defaultExcluded() = emptySet<String>()
        }
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val blocker = Blocker(phone(), usage, clock, scope)
            assertEquals(7_000L, blocker.todaySummary().perAppMs["app"])
            clock.now += 2_000
            assertEquals(8_000L, blocker.todaySummary().perAppMs["app"])
        } finally {
            scope.cancel()
        }
    }
}
