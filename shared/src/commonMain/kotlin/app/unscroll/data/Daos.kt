package app.unscroll.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1") fun settingsFlow(): Flow<SettingsEntity?>
    @Query("SELECT * FROM settings WHERE id = 1") suspend fun settings(): SettingsEntity?
    @Upsert suspend fun upsertSettings(s: SettingsEntity)

    @Query("SELECT * FROM profile WHERE id = 1") fun profileFlow(): Flow<ProfileEntity?>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun profile(): ProfileEntity?
    @Upsert suspend fun upsertProfile(p: ProfileEntity)
}

@Dao
interface RulesDao {
    @Query("SELECT * FROM app_rules ORDER BY label COLLATE NOCASE") fun appRulesFlow(): Flow<List<AppRuleEntity>>
    @Query("SELECT * FROM app_rules") suspend fun appRules(): List<AppRuleEntity>
    @Query("SELECT * FROM app_rules WHERE packageName = :pkg") suspend fun appRule(pkg: String): AppRuleEntity?
    @Upsert suspend fun upsertAppRule(rule: AppRuleEntity)
    @Upsert suspend fun upsertAppRules(rules: List<AppRuleEntity>)

    @Query("SELECT * FROM schedules ORDER BY startMinute") fun schedulesFlow(): Flow<List<ScheduleEntity>>
    @Query("SELECT * FROM schedules WHERE id = :id") suspend fun schedule(id: Long): ScheduleEntity?
    @Upsert suspend fun upsertSchedule(s: ScheduleEntity): Long
    @Query("DELETE FROM schedules WHERE id = :id") suspend fun deleteSchedule(id: Long)

    @Query("SELECT * FROM shorts_rules ORDER BY target, id") fun shortsRulesFlow(): Flow<List<ShortsRuleEntity>>
    @Query("SELECT * FROM schedules") suspend fun allSchedules(): List<ScheduleEntity>
    @Query("SELECT * FROM shorts_rules") suspend fun allShortsRules(): List<ShortsRuleEntity>
    @Upsert suspend fun upsertShortsRule(rule: ShortsRuleEntity): Long
    @Insert suspend fun insertShortsRules(rules: List<ShortsRuleEntity>)
    @Query("DELETE FROM shorts_rules WHERE id = :id") suspend fun deleteShortsRule(id: Long)
    @Query("DELETE FROM shorts_rules WHERE builtIn = 1") suspend fun deleteBuiltInShortsRules()

    // Replacing everything from a backup.
    @Query("DELETE FROM app_rules") suspend fun clearAppRules()
    @Query("DELETE FROM schedules") suspend fun clearSchedules()
    @Insert suspend fun insertSchedules(s: List<ScheduleEntity>)
    @Query("DELETE FROM shorts_rules") suspend fun clearShortsRules()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1") fun activeSessionFlow(): Flow<SessionEntity?>
    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1") suspend fun activeSession(): SessionEntity?
    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' AND startedAt >= :from") fun completedSessionsFlow(from: Long): Flow<List<SessionEntity>>
    @Insert suspend fun insertSession(s: SessionEntity): Long
    @Upsert suspend fun upsertSession(s: SessionEntity)

    @Query("SELECT * FROM day_records ORDER BY date DESC LIMIT :limit") fun recentDaysFlow(limit: Int): Flow<List<DayRecordEntity>>
    @Query("SELECT * FROM day_records WHERE date >= :from AND date <= :to ORDER BY date") suspend fun days(from: String, to: String): List<DayRecordEntity>
    @Upsert suspend fun upsertDay(d: DayRecordEntity)

    @Insert suspend fun insertPoints(e: PointsEntryEntity)
    @Query("SELECT * FROM points_log ORDER BY at DESC LIMIT :limit") fun recentPointsFlow(limit: Int): Flow<List<PointsEntryEntity>>

    @Query("SELECT * FROM jar_entries ORDER BY at DESC") fun jarFlow(): Flow<List<JarEntryEntity>>
    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM jar_entries WHERE paid = 0") suspend fun jarOwed(): Int
    @Insert suspend fun insertJar(e: JarEntryEntity)
    @Query("UPDATE jar_entries SET paid = 1, paidAt = :at WHERE id = :id") suspend fun markJarPaid(id: Long, at: Long)
    @Query("UPDATE jar_entries SET paid = 1, paidAt = :at WHERE paid = 0") suspend fun markAllJarPaid(at: Long)
    @Query("DELETE FROM jar_entries WHERE id = :id") suspend fun deleteJar(id: Long)

    @Query("SELECT COUNT(*) FROM app_opens WHERE packageName = :pkg AND date = :date") suspend fun opensOn(pkg: String, date: String): Int
    @Query("SELECT MAX(windowEndsAt) FROM app_opens WHERE packageName = :pkg AND windowEndsAt > :now") suspend fun openWindowEnd(pkg: String, now: Long): Long?
    @Insert suspend fun insertOpen(e: AppOpenEntity)
    @Query("SELECT * FROM app_opens WHERE date = :date ORDER BY openedAt DESC") fun opensOnFlow(date: String): Flow<List<AppOpenEntity>>

    @Query("SELECT MAX(endsAt) FROM breaks WHERE packageName = :pkg AND endsAt > :now") suspend fun breakEnd(pkg: String, now: Long): Long?
    @Insert suspend fun insertBreak(e: BreakEntity)

    @Query("SELECT * FROM daily_counters WHERE `key` = :key") suspend fun counter(key: String): DailyCounterEntity?
    @Query("SELECT COALESCE(MAX(value), 0) FROM daily_counters WHERE `key` = :key") fun counterFlow(key: String): Flow<Int>
    @Upsert suspend fun upsertCounter(c: DailyCounterEntity)

    @Query("DELETE FROM app_opens WHERE date < :before") suspend fun pruneOpens(before: String)
    @Query("DELETE FROM breaks WHERE endsAt < :before") suspend fun pruneBreaks(before: Long)

    // Bulk reads for export / reset.
    @Query("SELECT * FROM sessions") suspend fun allSessions(): List<SessionEntity>
    @Query("SELECT * FROM day_records") suspend fun allDays(): List<DayRecordEntity>
    @Query("SELECT * FROM points_log") suspend fun allPoints(): List<PointsEntryEntity>
    @Query("SELECT * FROM jar_entries") suspend fun allJar(): List<JarEntryEntity>
    @Query("DELETE FROM day_records") suspend fun clearDays()
    @Query("DELETE FROM points_log") suspend fun clearPoints()
    @Query("DELETE FROM sessions WHERE status != 'ACTIVE'") suspend fun clearFinishedSessions()
    @Query("DELETE FROM jar_entries") suspend fun clearJar()
    @Insert suspend fun insertSessions(s: List<SessionEntity>)
    @Insert suspend fun insertDays(d: List<DayRecordEntity>)
    @Insert suspend fun insertAllPoints(p: List<PointsEntryEntity>)
    @Insert suspend fun insertAllJar(j: List<JarEntryEntity>)
}

@Dao
interface RewardsDao {
    @Query("SELECT * FROM rewards WHERE archived = 0 ORDER BY cost") fun rewardsFlow(): Flow<List<RewardEntity>>
    @Query("SELECT * FROM rewards") suspend fun allRewards(): List<RewardEntity>
    @Upsert suspend fun upsertReward(r: RewardEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRewards(r: List<RewardEntity>)
    @Query("UPDATE rewards SET archived = 1 WHERE id = :id") suspend fun archiveReward(id: Long)
    @Query("SELECT * FROM redemptions ORDER BY at DESC LIMIT :limit") fun redemptionsFlow(limit: Int): Flow<List<RedemptionEntity>>
    @Query("SELECT * FROM redemptions") suspend fun allRedemptions(): List<RedemptionEntity>
    @Insert suspend fun insertRedemption(r: RedemptionEntity)
    @Query("DELETE FROM rewards") suspend fun clearRewards()
    @Query("DELETE FROM redemptions") suspend fun clearRedemptions()
    @Insert suspend fun insertRedemptions(r: List<RedemptionEntity>)
}
