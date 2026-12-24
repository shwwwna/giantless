package app.unscroll

import app.unscroll.data.BackupException
import app.unscroll.data.DayRecordEntity
import app.unscroll.data.ExportBundle
import app.unscroll.data.ProfileEntity
import app.unscroll.data.RewardEntity
import app.unscroll.data.ScheduleEntity
import app.unscroll.data.SessionEntity
import app.unscroll.data.SessionStatus
import app.unscroll.data.SettingsEntity
import app.unscroll.data.parseBackup
import app.unscroll.data.toJson
import app.unscroll.domain.block.Schedules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupTest {
    private val bundle = ExportBundle(
        version = ExportBundle.VERSION,
        exportedAt = 1,
        settings = SettingsEntity(onboardingDone = true, dailyGoalMinutes = 90, currencySymbol = "₱"),
        profile = ProfileEntity(streak = 42, bestStreak = 50, coins = 850, lastEvaluatedDate = "2026-12-06"),
        appRules = emptyList(),
        sessions = emptyList(),
        days = listOf(DayRecordEntity("2026-12-06", 1, 2, 3, "MET", false, false, 50, 10, 0)),
        points = emptyList(),
        jar = emptyList(),
        rewards = emptyList(),
        redemptions = emptyList(),
        schedules = emptyList(),
        shortsRules = emptyList(),
    )

    @Test fun readsItsOwnExport() = assertEquals(bundle, parseBackup(bundle.toJson()))

    @Test fun readsAnExportFromBeforeVersionsAndIgnoresUnknownFields() {
        val old = """{"exportedAt":1,"settings":{"dailyGoalMinutes":45,"gone":true},"profile":{"streak":3},"appRules":[],"sessions":[],"days":[],"points":[],"jar":[],"rewards":[],"redemptions":[]}"""
        val b = parseBackup(old)
        assertEquals(45, b.settings.dailyGoalMinutes)
        assertEquals(3, b.profile.streak)
        assertNull(b.schedules)
        assertNull(b.shortsRules)
    }

    @Test fun refusesFilesItCannotRestore() {
        for (text in listOf("", "hello", "{}", "[1, 2]", bundle.toJson().dropLast(20))) assertFailsWith<BackupException> { parseBackup(text) }
        assertFailsWith<BackupException> { parseBackup(bundle.copy(version = ExportBundle.VERSION + 1).toJson()) }
        // Scoring reads these dates every day, so a broken one would stop it for good.
        assertFailsWith<BackupException> { parseBackup(bundle.copy(profile = ProfileEntity(lastEvaluatedDate = "yesterday")).toJson()) }
        assertFailsWith<BackupException> { parseBackup(bundle.copy(days = bundle.days.map { it.copy(date = "2026-13-40") }).toJson()) }
    }

    @Test fun repairsValuesTheAppWouldNeverAllow() {
        val b = parseBackup(
            bundle.copy(
                settings = SettingsEntity(id = 7, onboardingDone = false, dailyGoalMinutes = 0),
                profile = ProfileEntity(id = 7, coins = -5, lives = 99, tier = 42),
                sessions = listOf(
                    SessionEntity(id = 1, startedAt = 0, plannedEndAt = Long.MAX_VALUE, strict = true, status = SessionStatus.ACTIVE),
                    SessionEntity(id = 2, startedAt = 0, plannedEndAt = 1, strict = false, status = SessionStatus.COMPLETED),
                ),
                rewards = listOf(RewardEntity(id = 1, title = "Free", emoji = "", cost = 0)),
                schedules = listOf(ScheduleEntity(id = 1, name = "Forever", daysMask = Schedules.EVERY_DAY, startMinute = 0, endMinute = 0, strict = true)),
            ).toJson(),
        )
        assertEquals(1, b.settings.id)
        assertTrue(b.settings.onboardingDone)
        assertEquals(15, b.settings.dailyGoalMinutes)
        assertEquals(ProfileEntity(coins = 0, lives = 3, tier = 4), b.profile)
        assertEquals(listOf(SessionStatus.COMPLETED), b.sessions.map { it.status })
        assertEquals(1, b.rewards.single().cost)
        assertFalse(b.schedules!!.single().strict) // It would lock Giantless's settings for good.
    }
}
