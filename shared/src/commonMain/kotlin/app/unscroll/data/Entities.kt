package app.unscroll.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.unscroll.domain.game.GameRules
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val onboardingDone: Boolean = false,
    val dailyGoalMinutes: Int = 120,
    val hardLimitAtGoal: Boolean = false,
    val strictGuard: Boolean = true,
    val shortsEnabled: Boolean = true,
    val shortsYoutube: Boolean = true,
    val shortsInstagram: Boolean = true,
    val shortsFacebook: Boolean = true,
    val shortsSnapchat: Boolean = true,
    val stakeEnabled: Boolean = false,
    val stakeCentsPerMiss: Int = 500,
    val earlyExitFeeCents: Int = 0,
    val currencySymbol: String = "$",
    val stakeRecipient: String = "",
    val warnAtPercent: Int = 80,
    val jarReminderHour: Int = 19,
    val dailySummary: Boolean = true,
    val createdAt: Long = 0,
    /** Show a Bible verse on the pause screen instead of a breathing prompt. Added in database version 2. */
    @ColumnInfo(defaultValue = "0") val pauseVerses: Boolean = false,
)

@Serializable
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val xp: Long = 0,
    val coins: Long = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lives: Int = GameRules.START_LIVES,
    val lifeProgress: Int = 0,
    val tier: Int = 0,
    /** Last finished day that was scored (ISO date). */
    val lastEvaluatedDate: String? = null,
    /** Monday of the last week that was scored for tiers (ISO date). */
    val lastTierWeekStart: String? = null,
    val warnedDate: String? = null,
    val warnedLevel: Int = 0,
    val jarRemindedDate: String? = null,
    val resistDate: String? = null,
    val resistCoins: Int = 0,
)

@Serializable
@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val distracting: Boolean = false,
    val excludedFromGoal: Boolean = false,
    val alwaysBlocked: Boolean = false,
    val dailyLimitMinutes: Int? = null,
    val opensPerDay: Int? = null,
    val minutesPerOpen: Int? = null,
    /** Seconds to wait before the app opens; null means no pause. Added in database version 2. */
    val pauseSeconds: Int? = null,
) {
    val hasLimits: Boolean
        get() = alwaysBlocked || dailyLimitMinutes != null || opensPerDay != null || minutesPerOpen != null || pauseSeconds != null
}

@Serializable
@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val daysMask: Int,
    val startMinute: Int,
    val endMinute: Int,
    val strict: Boolean,
    val enabled: Boolean = true,
    /** Comma-separated packages; empty means "my distracting apps". */
    val packagesCsv: String = "",
)

object SessionStatus {
    const val ACTIVE = "ACTIVE"
    const val COMPLETED = "COMPLETED"
    const val ENDED_EARLY = "ENDED_EARLY"
}

@Serializable
@Entity(tableName = "sessions", indices = [Index("status")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val plannedEndAt: Long,
    val endedAt: Long? = null,
    val strict: Boolean,
    val status: String = SessionStatus.ACTIVE,
    val packagesCsv: String = "",
    val xp: Int = 0,
    val coins: Int = 0,
) {
    val plannedMinutes: Int get() = ((plannedEndAt - startedAt) / 60_000L).toInt()
}

@Serializable
@Entity(tableName = "day_records")
data class DayRecordEntity(
    @PrimaryKey val date: String,
    val screenTimeMs: Long,
    val goalMs: Long,
    val pickups: Int,
    val status: String,
    val lifeUsed: Boolean,
    val lifeEarned: Boolean,
    val xp: Int,
    val coins: Int,
    val stakeCents: Int,
    /** "pkg=ms;pkg=ms" for the top apps of the day. */
    val topApps: String = "",
)

@Serializable
@Entity(tableName = "points_log")
data class PointsEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val xp: Int,
    val coins: Int,
    val reason: String,
    val detail: String = "",
)

object JarReason {
    const val MISSED_GOAL = "MISSED_GOAL"
    const val ENDED_EARLY = "ENDED_EARLY"
}

@Serializable
@Entity(tableName = "jar_entries")
data class JarEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val date: String,
    val amountCents: Int,
    val reason: String,
    val paid: Boolean = false,
    val paidAt: Long? = null,
)

@Serializable
@Entity(tableName = "rewards")
data class RewardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val emoji: String,
    val cost: Int,
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
@Entity(tableName = "redemptions")
data class RedemptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rewardId: Long,
    val title: String,
    val emoji: String,
    val cost: Int,
    val at: Long,
)

@Serializable
@Entity(tableName = "app_opens", indices = [Index("packageName", "date")])
data class AppOpenEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val date: String,
    val openedAt: Long,
    val windowEndsAt: Long,
    val intention: String = "",
)

@Serializable
@Entity(tableName = "breaks", indices = [Index("packageName")])
data class BreakEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val startedAt: Long,
    val endsAt: Long,
    val cost: Int,
)

@Serializable
@Entity(tableName = "shorts_rules")
data class ShortsRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val target: String,
    val packageName: String,
    val kind: String,
    val pattern: String,
    val selectedOnly: Boolean = false,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val note: String = "",
)

@Serializable
@Entity(tableName = "daily_counters")
data class DailyCounterEntity(
    @PrimaryKey val key: String,
    val date: String,
    val name: String,
    val value: Int,
)

object Counters {
    const val SHORTS_BLOCKED = "shorts_blocked"
    const val BLOCKS_SHOWN = "blocks_shown"
    const val RESISTED = "resisted"
}
