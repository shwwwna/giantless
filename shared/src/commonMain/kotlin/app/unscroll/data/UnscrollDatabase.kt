package app.unscroll.data

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [
        SettingsEntity::class, ProfileEntity::class, AppRuleEntity::class, ScheduleEntity::class,
        SessionEntity::class, DayRecordEntity::class, PointsEntryEntity::class, JarEntryEntity::class,
        RewardEntity::class, RedemptionEntity::class, AppOpenEntity::class, BreakEntity::class,
        ShortsRuleEntity::class, DailyCounterEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(UnscrollDatabaseConstructor::class)
abstract class UnscrollDatabase : RoomDatabase() {
    abstract fun settingsDao(): SettingsDao
    abstract fun rulesDao(): RulesDao
    abstract fun activityDao(): ActivityDao
    abstract fun rewardsDao(): RewardsDao
}

@Suppress("KotlinNoActualForExpect")
expect object UnscrollDatabaseConstructor : RoomDatabaseConstructor<UnscrollDatabase> {
    override fun initialize(): UnscrollDatabase
}
