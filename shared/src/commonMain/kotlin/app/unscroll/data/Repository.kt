package app.unscroll.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import app.unscroll.core.AppClock
import app.unscroll.core.DAY_MS
import app.unscroll.core.plusDays
import app.unscroll.core.today
import app.unscroll.core.weekStart
import app.unscroll.domain.block.ScheduleRule
import app.unscroll.domain.block.SessionRule
import app.unscroll.domain.shorts.DefaultShortsRules
import app.unscroll.domain.shorts.ShortsMatchKind
import app.unscroll.domain.shorts.ShortsRuleSpec
import app.unscroll.domain.shorts.ShortsTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Single entry point to stored data. All multi-step writes run in one transaction. */
class Repository(private val db: UnscrollDatabase, private val clock: AppClock) {
    private val settingsDao = db.settingsDao()
    private val rulesDao = db.rulesDao()
    private val activityDao = db.activityDao()
    private val rewardsDao = db.rewardsDao()

    private suspend fun <R> tx(block: suspend () -> R): R =
        db.useWriterConnection { it.immediateTransaction { block() } }

    private fun todayKey(): String = clock.today().toString()

    // ---------------------------------------------------------------- settings & profile

    val settings: Flow<SettingsEntity> = settingsDao.settingsFlow().map { it ?: SettingsEntity() }
    val profile: Flow<ProfileEntity> = settingsDao.profileFlow().map { it ?: ProfileEntity() }

    suspend fun settings(): SettingsEntity = settingsDao.settings() ?: SettingsEntity()
    suspend fun profile(): ProfileEntity = settingsDao.profile() ?: ProfileEntity()

    suspend fun updateSettings(f: (SettingsEntity) -> SettingsEntity) = tx { settingsDao.upsertSettings(f(settings())) }
    suspend fun updateProfile(f: (ProfileEntity) -> ProfileEntity) = tx { settingsDao.upsertProfile(f(profile())) }

    /** First-run setup: seeds default rewards and Shorts rules once. */
    suspend fun ensureSeeded() = tx {
        if (settingsDao.settings() == null) {
            settingsDao.upsertSettings(SettingsEntity(createdAt = clock.nowMillis()))
            // Only once: someone who deleted every rule doesn't want them back after a restart.
            rulesDao.insertShortsRules(defaultShortsRules())
        }
        if (settingsDao.profile() == null) settingsDao.upsertProfile(ProfileEntity())
        if (rewardsDao.allRewards().isEmpty()) {
            val now = clock.nowMillis()
            rewardsDao.insertRewards(
                listOf(
                    RewardEntity(title = "Fancy coffee", emoji = "☕", cost = 60, createdAt = now),
                    RewardEntity(title = "An hour of gaming", emoji = "🎮", cost = 100, createdAt = now),
                    RewardEntity(title = "Movie night", emoji = "🎬", cost = 150, createdAt = now),
                    RewardEntity(title = "Takeout dinner", emoji = "🍜", cost = 250, createdAt = now),
                ),
            )
        }
    }

    // ---------------------------------------------------------------- app rules

    val appRules: Flow<List<AppRuleEntity>> = rulesDao.appRulesFlow()

    suspend fun appRules(): List<AppRuleEntity> = rulesDao.appRules()
    suspend fun appRule(pkg: String): AppRuleEntity? = rulesDao.appRule(pkg)
    suspend fun upsertAppRule(rule: AppRuleEntity) = rulesDao.upsertAppRule(rule)

    suspend fun updateAppRule(pkg: String, label: String, f: (AppRuleEntity) -> AppRuleEntity) = tx {
        val current = rulesDao.appRule(pkg) ?: AppRuleEntity(packageName = pkg, label = label)
        rulesDao.upsertAppRule(f(current.copy(label = label.ifBlank { current.label })))
    }

    /** Marks exactly [selected] (package -> label) as distracting. */
    suspend fun setDistracting(selected: Map<String, String>) = tx {
        val existing = rulesDao.appRules().associateBy { it.packageName }
        val updates = existing.values.map { it.copy(distracting = it.packageName in selected) } +
            selected.filterKeys { it !in existing }.map { (pkg, label) -> AppRuleEntity(pkg, label, distracting = true) }
        rulesDao.upsertAppRules(updates)
    }

    /** Marks exactly [selected] (package -> label) as not counted toward the daily goal. */
    suspend fun setExcluded(selected: Map<String, String>) = tx {
        val existing = rulesDao.appRules().associateBy { it.packageName }
        val updates = existing.values.map { it.copy(excludedFromGoal = it.packageName in selected) } +
            selected.filterKeys { it !in existing }.map { (pkg, label) -> AppRuleEntity(pkg, label, excludedFromGoal = true) }
        rulesDao.upsertAppRules(updates)
    }

    suspend fun clearLimits(pkg: String) = tx {
        rulesDao.appRule(pkg)?.let {
            rulesDao.upsertAppRule(it.copy(alwaysBlocked = false, dailyLimitMinutes = null, opensPerDay = null, minutesPerOpen = null, pauseSeconds = null))
        }
    }

    // ---------------------------------------------------------------- schedules

    val schedules: Flow<List<ScheduleEntity>> = rulesDao.schedulesFlow()
    suspend fun schedule(id: Long): ScheduleEntity? = rulesDao.schedule(id)
    suspend fun saveSchedule(s: ScheduleEntity): Long = rulesDao.upsertSchedule(s)
    suspend fun deleteSchedule(id: Long) = rulesDao.deleteSchedule(id)
    suspend fun setScheduleEnabled(id: Long, enabled: Boolean) = tx {
        rulesDao.schedule(id)?.let { rulesDao.upsertSchedule(it.copy(enabled = enabled)) }
    }

    // ---------------------------------------------------------------- sessions

    val activeSession: Flow<SessionEntity?> = activityDao.activeSessionFlow()
    fun completedSessionsSince(from: Long): Flow<List<SessionEntity>> = activityDao.completedSessionsFlow(from)
    suspend fun activeSession(): SessionEntity? = activityDao.activeSession()

    suspend fun startSession(minutes: Int, strict: Boolean, packages: Set<String>?): SessionEntity? = tx {
        if (activityDao.activeSession() != null) return@tx null
        val now = clock.nowMillis()
        val s = SessionEntity(
            startedAt = now,
            plannedEndAt = now + minutes * 60_000L,
            strict = strict,
            packagesCsv = packages.orEmpty().joinToString(","),
        )
        s.copy(id = activityDao.insertSession(s))
    }

    /** Ends the active session early. Returns the jar fee in cents (0 if none), or null if not allowed. */
    suspend fun endSessionEarly(): Int? = tx {
        val s = activityDao.activeSession() ?: return@tx null
        if (s.strict && clock.nowMillis() < s.plannedEndAt) return@tx null
        val now = clock.nowMillis()
        activityDao.upsertSession(s.copy(status = SessionStatus.ENDED_EARLY, endedAt = now))
        val settings = settings()
        val fee = if (settings.stakeEnabled && settings.earlyExitFeeCents > 0) settings.earlyExitFeeCents else 0
        if (fee > 0) {
            activityDao.insertJar(JarEntryEntity(at = now, date = todayKey(), amountCents = fee, reason = JarReason.ENDED_EARLY))
        }
        fee
    }

    /** Completes the active session if its time is up, awarding XP and coins. */
    suspend fun completeDueSession(xpFor: (SessionEntity) -> Int, coinsFor: (SessionEntity) -> Int): SessionEntity? = tx {
        val s = activityDao.activeSession() ?: return@tx null
        val now = clock.nowMillis()
        if (now < s.plannedEndAt) return@tx null
        val xp = xpFor(s)
        val coins = coinsFor(s)
        val done = s.copy(status = SessionStatus.COMPLETED, endedAt = s.plannedEndAt, xp = xp, coins = coins)
        activityDao.upsertSession(done)
        addPointsInTx(xp, coins, "SESSION", "${s.plannedMinutes} min focus session${if (s.strict) " (strict)" else ""}")
        done
    }

    // ---------------------------------------------------------------- days

    val recentDays: Flow<List<DayRecordEntity>> = activityDao.recentDaysFlow(70)
    suspend fun days(from: String, to: String): List<DayRecordEntity> = activityDao.days(from, to)

    /**
     * Saves a scored day and the profile changes it causes, unless that day was already scored.
     * Returns false if skipped.
     */
    suspend fun applyDay(
        record: DayRecordEntity,
        newProfile: (ProfileEntity) -> ProfileEntity,
        jarCents: Int,
        pointsReason: String,
    ): Boolean = tx {
        val p = profile()
        if (p.lastEvaluatedDate != null && p.lastEvaluatedDate >= record.date) return@tx false
        activityDao.upsertDay(record)
        settingsDao.upsertProfile(newProfile(p).copy(lastEvaluatedDate = record.date))
        if (record.xp != 0 || record.coins != 0) {
            activityDao.insertPoints(PointsEntryEntity(at = clock.nowMillis(), xp = record.xp, coins = record.coins, reason = pointsReason, detail = record.date))
        }
        if (jarCents > 0) {
            activityDao.insertJar(JarEntryEntity(at = clock.nowMillis(), date = record.date, amountCents = jarCents, reason = JarReason.MISSED_GOAL))
        }
        true
    }

    // ---------------------------------------------------------------- points & coins

    val recentPoints: Flow<List<PointsEntryEntity>> = activityDao.recentPointsFlow(50)

    private suspend fun addPointsInTx(xp: Int, coins: Int, reason: String, detail: String) {
        val p = profile()
        settingsDao.upsertProfile(p.copy(xp = p.xp + xp, coins = (p.coins + coins).coerceAtLeast(0)))
        activityDao.insertPoints(PointsEntryEntity(at = clock.nowMillis(), xp = xp, coins = coins, reason = reason, detail = detail))
    }

    suspend fun addPoints(xp: Int, coins: Int, reason: String, detail: String = "") = tx { addPointsInTx(xp, coins, reason, detail) }

    /** Spends coins if the balance allows it. */
    suspend fun trySpend(cost: Int, reason: String, detail: String): Boolean = tx { trySpendInTx(cost, reason, detail) }

    private suspend fun trySpendInTx(cost: Int, reason: String, detail: String): Boolean {
        val p = profile()
        if (p.coins < cost) return false
        settingsDao.upsertProfile(p.copy(coins = p.coins - cost))
        activityDao.insertPoints(PointsEntryEntity(at = clock.nowMillis(), xp = 0, coins = -cost, reason = reason, detail = detail))
        return true
    }

    /** +coins for closing a blocked app instead of opening it, capped per day. Returns coins given. */
    suspend fun rewardResist(perResist: Int, maxPerDay: Int): Int = tx {
        val today = todayKey()
        val p = profile()
        val count = if (p.resistDate == today) p.resistCoins else 0
        incrementCounterInTx(today, Counters.RESISTED)
        if (count + perResist > maxPerDay) {
            settingsDao.upsertProfile(p.copy(resistDate = today, resistCoins = count))
            return@tx 0
        }
        settingsDao.upsertProfile(p.copy(resistDate = today, resistCoins = count + perResist, coins = p.coins + perResist))
        activityDao.insertPoints(PointsEntryEntity(at = clock.nowMillis(), xp = 0, coins = perResist, reason = "RESIST", detail = "Chose not to open"))
        perResist
    }

    // ---------------------------------------------------------------- jar (honor system)

    val jarEntries: Flow<List<JarEntryEntity>> = activityDao.jarFlow()
    suspend fun jarOwed(): Int = activityDao.jarOwed()
    suspend fun markJarPaid(id: Long) = activityDao.markJarPaid(id, clock.nowMillis())
    suspend fun markAllJarPaid() = activityDao.markAllJarPaid(clock.nowMillis())
    suspend fun deleteJarEntry(id: Long) = activityDao.deleteJar(id)

    // ---------------------------------------------------------------- rewards

    val rewards: Flow<List<RewardEntity>> = rewardsDao.rewardsFlow()
    val redemptions: Flow<List<RedemptionEntity>> = rewardsDao.redemptionsFlow(30)
    suspend fun saveReward(r: RewardEntity) = rewardsDao.upsertReward(if (r.createdAt == 0L) r.copy(createdAt = clock.nowMillis()) else r)
    suspend fun archiveReward(id: Long) = rewardsDao.archiveReward(id)

    suspend fun redeem(reward: RewardEntity): Boolean = tx {
        if (!trySpendInTx(reward.cost, "REWARD", reward.title)) return@tx false
        rewardsDao.insertRedemption(RedemptionEntity(rewardId = reward.id, title = reward.title, emoji = reward.emoji, cost = reward.cost, at = clock.nowMillis()))
        true
    }

    // ---------------------------------------------------------------- opens & earned breaks

    suspend fun opensToday(pkg: String): Int = activityDao.opensOn(pkg, todayKey())
    suspend fun openWindowEnd(pkg: String): Long? = activityDao.openWindowEnd(pkg, clock.nowMillis())
    fun opensTodayFlow(): Flow<List<AppOpenEntity>> = activityDao.opensOnFlow(todayKey())

    suspend fun recordOpen(pkg: String, minutes: Int, intention: String) {
        val now = clock.nowMillis()
        activityDao.insertOpen(AppOpenEntity(packageName = pkg, date = todayKey(), openedAt = now, windowEndsAt = now + minutes * 60_000L, intention = intention))
    }

    /** An open after a pause: counted for today, with no time window attached. */
    suspend fun recordPausedOpen(pkg: String) = recordOpen(pkg, minutes = 0, intention = "")

    suspend fun breakEnd(pkg: String): Long? = activityDao.breakEnd(pkg, clock.nowMillis())

    suspend fun buyBreak(pkg: String, label: String, minutes: Int, cost: Int): Boolean = tx {
        if (!trySpendInTx(cost, "BREAK", "$minutes min of $label")) return@tx false
        val now = clock.nowMillis()
        activityDao.insertBreak(BreakEntity(packageName = pkg, startedAt = now, endsAt = now + minutes * 60_000L, cost = cost))
        true
    }

    // ---------------------------------------------------------------- Shorts & Reels rules

    val shortsRules: Flow<List<ShortsRuleEntity>> = rulesDao.shortsRulesFlow()
    suspend fun saveShortsRule(r: ShortsRuleEntity) = rulesDao.upsertShortsRule(r)
    suspend fun deleteShortsRule(id: Long) = rulesDao.deleteShortsRule(id)
    suspend fun resetBuiltInShortsRules() = tx {
        rulesDao.deleteBuiltInShortsRules()
        rulesDao.insertShortsRules(defaultShortsRules())
    }

    private fun defaultShortsRules() = DefaultShortsRules.seeds.map {
        ShortsRuleEntity(
            target = it.target.name,
            packageName = it.target.packageName,
            kind = it.kind.name,
            pattern = it.pattern,
            selectedOnly = it.selectedOnly,
            builtIn = true,
            note = it.note,
        )
    }

    // ---------------------------------------------------------------- counters

    private suspend fun incrementCounterInTx(date: String, name: String): Int {
        val key = "$date|$name"
        val next = (activityDao.counter(key)?.value ?: 0) + 1
        activityDao.upsertCounter(DailyCounterEntity(key, date, name, next))
        return next
    }

    suspend fun incrementCounter(name: String): Int = tx { incrementCounterInTx(todayKey(), name) }
    fun counterTodayFlow(name: String): Flow<Int> = activityDao.counterFlow("${todayKey()}|$name")

    // ---------------------------------------------------------------- maintenance

    suspend fun prune() {
        val cutoff = clock.today().plusDays(-14).toString()
        activityDao.pruneOpens(cutoff)
        activityDao.pruneBreaks(clock.nowMillis() - DAY_MS)
    }

    suspend fun exportJson(): String {
        val bundle = ExportBundle(
            version = ExportBundle.VERSION,
            exportedAt = clock.nowMillis(),
            settings = settings(),
            profile = profile(),
            appRules = rulesDao.appRules(),
            sessions = activityDao.allSessions(),
            days = activityDao.allDays(),
            points = activityDao.allPoints(),
            jar = activityDao.allJar(),
            rewards = rewardsDao.allRewards(),
            redemptions = rewardsDao.allRedemptions(),
            schedules = rulesDao.allSchedules(),
            shortsRules = rulesDao.allShortsRules(),
        )
        return bundle.toJson()
    }

    /** Replaces everything with [backup], from [parseBackup]. A session that is running now keeps running. */
    suspend fun restore(backup: ExportBundle) = tx {
        val today = clock.today()
        settingsDao.upsertSettings(backup.settings)
        settingsDao.upsertProfile(
            backup.profile.copy(
                // A date in the future (a wrong clock on the old phone) would stop scoring until then.
                lastEvaluatedDate = backup.profile.lastEvaluatedDate?.let { minOf(it, today.toString()) },
                lastTierWeekStart = backup.profile.lastTierWeekStart?.let { minOf(it, today.weekStart().toString()) },
            ),
        )
        rulesDao.clearAppRules()
        rulesDao.upsertAppRules(backup.appRules)
        backup.schedules?.let {
            rulesDao.clearSchedules()
            rulesDao.insertSchedules(it)
        }
        backup.shortsRules?.let {
            rulesDao.clearShortsRules()
            rulesDao.insertShortsRules(it)
        }
        activityDao.clearFinishedSessions()
        activityDao.insertSessions(backup.sessions)
        activityDao.clearDays()
        activityDao.insertDays(backup.days)
        activityDao.clearPoints()
        activityDao.insertAllPoints(backup.points)
        activityDao.clearJar()
        activityDao.insertAllJar(backup.jar)
        rewardsDao.clearRewards()
        rewardsDao.insertRewards(backup.rewards)
        rewardsDao.clearRedemptions()
        rewardsDao.insertRedemptions(backup.redemptions)
    }

    /** Clears XP, coins, streaks and history. Keeps rules, schedules, rewards and settings. */
    suspend fun resetProgress() = tx {
        activityDao.clearDays()
        activityDao.clearPoints()
        activityDao.clearFinishedSessions()
        settingsDao.upsertProfile(ProfileEntity(lastEvaluatedDate = clock.today().plusDays(-1).toString(), lastTierWeekStart = profile().lastTierWeekStart))
    }
}

// ---------------------------------------------------------------- mapping to domain types

fun csvToSet(csv: String): Set<String>? = csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet().ifEmpty { null }

fun ScheduleEntity.toRule() = ScheduleRule(id, name, daysMask, startMinute, endMinute, strict, enabled, csvToSet(packagesCsv))

fun SessionEntity.toRule() = SessionRule(id, plannedEndAt, strict, csvToSet(packagesCsv))

fun ShortsRuleEntity.toSpec(): ShortsRuleSpec? {
    val t = runCatching { ShortsTarget.valueOf(target) }.getOrNull() ?: return null
    val k = runCatching { ShortsMatchKind.valueOf(kind) }.getOrNull() ?: return null
    return ShortsRuleSpec(id, t, packageName, k, pattern, selectedOnly)
}

fun SettingsEntity.withShortsTarget(t: ShortsTarget, on: Boolean): SettingsEntity = when (t) {
    ShortsTarget.YOUTUBE_SHORTS -> copy(shortsYoutube = on)
    ShortsTarget.INSTAGRAM_REELS -> copy(shortsInstagram = on)
    ShortsTarget.FACEBOOK_REELS -> copy(shortsFacebook = on)
    ShortsTarget.SNAPCHAT_SPOTLIGHT -> copy(shortsSnapchat = on)
    ShortsTarget.CUSTOM -> this
}

fun SettingsEntity.shortsTargetEnabled(t: ShortsTarget): Boolean = when (t) {
    ShortsTarget.YOUTUBE_SHORTS -> shortsYoutube
    ShortsTarget.INSTAGRAM_REELS -> shortsInstagram
    ShortsTarget.FACEBOOK_REELS -> shortsFacebook
    ShortsTarget.SNAPCHAT_SPOTLIGHT -> shortsSnapchat
    ShortsTarget.CUSTOM -> true
}

fun encodeTopApps(apps: List<Pair<String, Long>>): String = apps.joinToString(";") { "${it.first}=${it.second}" }

fun decodeTopApps(s: String): List<Pair<String, Long>> =
    s.split(';').mapNotNull { part ->
        val i = part.lastIndexOf('=')
        if (i <= 0) null else part.substring(0, i) to (part.substring(i + 1).toLongOrNull() ?: return@mapNotNull null)
    }
