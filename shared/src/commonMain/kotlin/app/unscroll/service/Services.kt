package app.unscroll.service

import app.unscroll.core.AppClock
import app.unscroll.core.MINUTE_MS
import app.unscroll.core.formatDuration
import app.unscroll.core.formatMoney
import app.unscroll.core.localDateTimeOf
import app.unscroll.core.next
import app.unscroll.core.plusDays
import app.unscroll.core.prev
import app.unscroll.core.today
import app.unscroll.core.weekStart
import app.unscroll.data.AppRuleEntity
import app.unscroll.data.DayRecordEntity
import app.unscroll.data.Repository
import app.unscroll.data.SessionEntity
import app.unscroll.data.SettingsEntity
import app.unscroll.data.ShortsRuleEntity
import app.unscroll.data.encodeTopApps
import app.unscroll.data.shortsTargetEnabled
import app.unscroll.data.toRule
import app.unscroll.data.toSpec
import app.unscroll.domain.block.AppLimits
import app.unscroll.domain.block.BlockDecision
import app.unscroll.domain.block.BlockEngine
import app.unscroll.domain.block.BlockInput
import app.unscroll.domain.block.PausePasses
import app.unscroll.domain.block.ScheduleRule
import app.unscroll.domain.block.Schedules
import app.unscroll.domain.game.DayEvaluator
import app.unscroll.domain.game.DayResult
import app.unscroll.domain.game.DayStatus
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.StreakState
import app.unscroll.domain.game.Tier
import app.unscroll.domain.game.TierChange
import app.unscroll.domain.game.TierEngine
import app.unscroll.domain.shorts.ShortsRuleSpec
import app.unscroll.domain.usage.UsageSummary
import app.unscroll.platform.Notifier
import app.unscroll.platform.UsageProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

data class TodayUsage(
    val date: LocalDate,
    val summary: UsageSummary,
    val excluded: Set<String>,
    val totalMs: Long,
    val goalMs: Long,
)

/** Scores finished days and weeks, and sends goal and jar reminders. Safe to call often. */
class EvaluationService(
    private val repo: Repository,
    private val usage: UsageProvider,
    private val clock: AppClock,
    private val notifier: Notifier,
) {
    private val mutex = Mutex()

    suspend fun excludedPackages(rules: List<AppRuleEntity>? = null): Set<String> =
        usage.defaultExcluded() + (rules ?: repo.appRules()).filter { it.excludedFromGoal }.map { it.packageName }

    suspend fun todayUsage(): TodayUsage {
        val today = clock.today()
        val summary = usage.usageForDay(today)
        val excluded = excludedPackages()
        return TodayUsage(today, summary, excluded, summary.totalMs(excluded), repo.settings().dailyGoalMinutes * MINUTE_MS)
    }

    suspend fun catchUp() = mutex.withLock {
        val settings = repo.settings()
        if (!settings.onboardingDone) return@withLock
        val today = clock.today()
        val last = repo.profile().lastEvaluatedDate?.let { LocalDate.parse(it) }
        if (last == null) {
            repo.updateProfile { it.copy(lastEvaluatedDate = today.prev().toString()) }
            return@withLock
        }
        var day = last.next()
        val earliest = today.plusDays(-30)
        if (day < earliest) day = earliest
        val excluded = excludedPackages()
        var latest: Pair<LocalDate, String>? = null
        while (day < today) {
            val s = repo.settings()
            val summary = usage.usageForDay(day)
            val total = summary.totalMs(excluded)
            val goalMs = s.dailyGoalMinutes * MINUTE_MS
            val stake = if (s.stakeEnabled) s.stakeCentsPerMiss else 0
            val p = repo.profile()
            val outcome = DayEvaluator.evaluate(total, goalMs, summary.hasData, StreakState(p.streak, p.bestStreak, p.lives, p.lifeProgress), stake)
            val record = DayRecordEntity(
                date = day.toString(),
                screenTimeMs = total,
                goalMs = goalMs,
                pickups = summary.pickups,
                status = outcome.status.name,
                lifeUsed = outcome.lifeUsed,
                lifeEarned = outcome.lifeEarned,
                xp = outcome.xp,
                coins = outcome.coins,
                stakeCents = outcome.stakeCents,
                topApps = encodeTopApps(summary.topApps(excluded, 5)),
            )
            val applied = repo.applyDay(
                record = record,
                newProfile = {
                    it.copy(
                        xp = it.xp + outcome.xp,
                        coins = it.coins + outcome.coins,
                        streak = outcome.state.streak,
                        bestStreak = outcome.state.bestStreak,
                        lives = outcome.state.lives,
                        lifeProgress = outcome.state.lifeProgress,
                    )
                },
                jarCents = outcome.stakeCents,
                pointsReason = "DAY",
            )
            if (applied) {
                val body = when (outcome.status) {
                    DayStatus.MET -> buildString {
                        append("${formatDuration(total)} of ${formatDuration(goalMs)}. +${outcome.xp} XP, +${outcome.coins} coins.")
                        if (outcome.lifeEarned) append(" You earned a life.")
                        outcome.milestone?.let { append(" $it-day streak!") }
                    }
                    DayStatus.MISSED -> buildString {
                        append("Yesterday went over your goal: ${formatDuration(total)} of ${formatDuration(goalMs)}.")
                        if (outcome.lifeUsed) append(" A life saved your ${outcome.state.streak}-day streak.") else append(" Streak reset.")
                        if (outcome.stakeCents > 0) append(" ${formatMoney(outcome.stakeCents, s.currencySymbol)} added to the jar.")
                    }
                    DayStatus.NO_DATA -> "No usage data for that day."
                }
                val title = when (outcome.status) {
                    DayStatus.MET -> "You held your ground yesterday"
                    DayStatus.MISSED -> "Get back up. Today is yours."
                    DayStatus.NO_DATA -> "Yesterday"
                }
                latest = day to "$title\n$body"
            }
            day = day.next()
        }
        latest?.let { (d, text) ->
            if (d == today.prev() && settings.dailySummary) notifier.dayResult(text.substringBefore('\n'), text.substringAfter('\n'))
        }
        evaluateWeeks(today)
    }

    private suspend fun evaluateWeeks(today: LocalDate) {
        val p = repo.profile()
        val lastWeek = p.lastTierWeekStart?.let { LocalDate.parse(it) }
        if (lastWeek == null) {
            repo.updateProfile { it.copy(lastTierWeekStart = today.weekStart().toString()) }
            return
        }
        var week = lastWeek.plusDays(7)
        var tier = Tier.of(p.tier)
        while (week.plusDays(7) <= today) {
            val stats = TierEngine.weekStats(dayResults(week, week.plusDays(6)))
            val prevResults = dayResults(week.plusDays(-7), week.plusDays(-1))
            val prev = if (prevResults.isEmpty()) null else TierEngine.weekStats(prevResults)
            val outcome = TierEngine.evaluate(tier, stats, prev)
            tier = outcome.tier
            val weekKey = week.toString()
            repo.updateProfile { it.copy(tier = outcome.tier.ordinal, lastTierWeekStart = weekKey) }
            outcome.bonus?.let { repo.addPoints(it.xp, it.coins, "TIER", "Reached ${outcome.tier.title}") }
            when (outcome.change) {
                TierChange.PROMOTED -> notifier.tierResult("You moved up to ${outcome.tier.title}", "Better than last week. +${outcome.bonus?.xp ?: 0} XP")
                TierChange.DEMOTED -> notifier.tierResult("You dropped to ${outcome.tier.title}", "A new week starts now. You can win it back.")
                else -> Unit
            }
            week = week.plusDays(7)
        }
    }

    private suspend fun dayResults(from: LocalDate, to: LocalDate): List<DayResult> =
        repo.days(from.toString(), to.toString()).map {
            DayResult(it.screenTimeMs, runCatching { DayStatus.valueOf(it.status) }.getOrDefault(DayStatus.NO_DATA))
        }

    suspend fun checkGoalWarning(precomputed: TodayUsage? = null) {
        val s = repo.settings()
        if (!s.onboardingDone) return
        val t = precomputed ?: todayUsage()
        if (t.goalMs <= 0) return
        val pct = t.totalMs * 100 / t.goalMs
        val today = t.date.toString()
        val p = repo.profile()
        val level = if (p.warnedDate == today) p.warnedLevel else 0
        val newLevel = when {
            pct >= 100 -> 2
            s.warnAtPercent in 1..99 && pct >= s.warnAtPercent -> 1
            else -> 0
        }
        if (newLevel > level) {
            repo.updateProfile { it.copy(warnedDate = today, warnedLevel = newLevel) }
            notifier.goalWarning(t.totalMs, t.goalMs, reached = newLevel == 2)
        }
    }

    suspend fun checkJarReminder() {
        val owed = repo.jarOwed()
        if (owed <= 0) return
        val s = repo.settings()
        val now = clock.nowMillis()
        if (localDateTimeOf(now, clock.zone()).hour < s.jarReminderHour) return
        val today = clock.today().toString()
        if (repo.profile().jarRemindedDate == today) return
        repo.updateProfile { it.copy(jarRemindedDate = today) }
        notifier.jarReminder(formatMoney(owed, s.currencySymbol), s.stakeRecipient)
    }
}

class SessionService(
    private val repo: Repository,
    private val notifier: Notifier,
) {
    /** The last session that ran to its end, until the app has celebrated it. Not kept when Android stops the app. */
    val won = MutableStateFlow<SessionEntity?>(null)

    suspend fun start(minutes: Int, strict: Boolean, packages: Set<String>?): SessionEntity? =
        repo.startSession(minutes, strict, packages)?.also { notifier.sessionStarted(it.plannedEndAt, it.strict, minutes) }

    /** False if there is no session or it is strict. */
    suspend fun endEarly(): Boolean {
        val fee = repo.endSessionEarly() ?: return false
        val feeText = if (fee > 0) formatMoney(fee, repo.settings().currencySymbol) else null
        notifier.sessionEnded(completed = false, xp = 0, coins = 0, feeText = feeText, minutes = 0)
        return true
    }

    suspend fun completeDue(): SessionEntity? =
        repo.completeDueSession(
            xpFor = { GameRules.sessionXp(it.plannedMinutes, it.strict) },
            coinsFor = { GameRules.sessionCoins(it.plannedMinutes, it.strict) },
        )?.also {
            won.value = it
            notifier.sessionEnded(completed = true, xp = it.xp, coins = it.coins, feeText = null, minutes = it.plannedMinutes)
        }
}

data class BlockSnapshot(
    val settings: SettingsEntity,
    val rules: Map<String, AppRuleEntity>,
    val distracting: Set<String>,
    val schedules: List<ScheduleRule>,
    val session: SessionEntity?,
    val shortsByPackage: Map<String, List<ShortsRuleSpec>>,
    val loaded: Boolean,
) {
    companion object {
        val EMPTY = BlockSnapshot(SettingsEntity(), emptyMap(), emptySet(), emptyList(), null, emptyMap(), loaded = false)
    }
}

/** Fast blocking decisions for the accessibility service, backed by a live snapshot of the rules. */
class Blocker(
    private val repo: Repository,
    private val usage: UsageProvider,
    private val clock: AppClock,
    scope: CoroutineScope,
) {
    val snapshot: StateFlow<BlockSnapshot> = combine(
        repo.settings, repo.appRules, repo.schedules, repo.activeSession, repo.shortsRules,
    ) { s, rules, schedules, session, shorts ->
        BlockSnapshot(
            settings = s,
            rules = rules.associateBy { it.packageName },
            distracting = rules.filter { it.distracting }.map { it.packageName }.toSet(),
            schedules = schedules.map { it.toRule() },
            session = session,
            shortsByPackage = shortsSpecs(s, shorts),
            loaded = true,
        )
    }.stateIn(scope, SharingStarted.Eagerly, BlockSnapshot.EMPTY)

    private fun shortsSpecs(s: SettingsEntity, shorts: List<ShortsRuleEntity>): Map<String, List<ShortsRuleSpec>> {
        if (!s.shortsEnabled) return emptyMap()
        return shorts.filter { it.enabled }.mapNotNull { it.toSpec() }.filter { s.shortsTargetEnabled(it.target) }.groupBy { it.packageName }
    }

    /** Apps let through the pause screen. The accessibility service reports when they come and go. */
    val pauses = PausePasses()

    private val usageMutex = Mutex()
    private class CachedUsage(val at: Long, val date: LocalDate, val summary: UsageSummary)
    private var cached: CachedUsage? = null

    suspend fun todaySummary(maxAgeMs: Long = 5_000): UsageSummary = usageMutex.withLock {
        val now = clock.nowMillis()
        val today = clock.today()
        // The date matters: just after midnight, yesterday's usage would keep an app blocked for the whole new day.
        cached?.let { if (it.date == today && now - it.at in 0 until maxAgeMs) return@withLock it.summary }
        val fresh = usage.usageForDay(today)
        cached = CachedUsage(now, today, fresh)
        fresh
    }

    suspend fun decide(pkg: String): BlockDecision {
        val snap = snapshot.value
        val s = snap.settings
        if (!snap.loaded || !s.onboardingDone) return BlockDecision.Allow()
        val rule = snap.rules[pkg]
        val needsUsage = rule?.dailyLimitMinutes != null || (s.hardLimitAtGoal && pkg in snap.distracting)
        val summary = if (needsUsage) todaySummary() else null
        val excluded = if (needsUsage) usage.defaultExcluded() + snap.rules.values.filter { it.excludedFromGoal }.map { it.packageName } else emptySet()
        val intention = rule != null && (rule.opensPerDay != null || rule.minutesPerOpen != null)
        val input = BlockInput(
            now = clock.nowMillis(),
            zone = clock.zone(),
            packageName = pkg,
            distracting = snap.distracting,
            limits = rule?.let { AppLimits(it.dailyLimitMinutes, it.opensPerDay, it.minutesPerOpen, it.alwaysBlocked, it.pauseSeconds) },
            session = snap.session?.toRule(),
            schedules = snap.schedules,
            usedTodayMs = summary?.perAppMs?.get(pkg) ?: 0L,
            opensToday = if (intention || rule?.pauseSeconds != null) repo.opensToday(pkg) else 0,
            openWindowEndsAt = if (intention) repo.openWindowEnd(pkg) else null,
            breakEndsAt = repo.breakEnd(pkg),
            totalTodayMs = summary?.totalMs(excluded) ?: 0L,
            dailyGoalMs = s.dailyGoalMinutes * MINUTE_MS,
            hardLimitAtGoal = s.hardLimitAtGoal,
            pausePassed = pauses.has(pkg),
        )
        return BlockEngine.decide(input)
    }

    /** When every running strict session and strict schedule has ended, or null if none is running. */
    fun strictUntil(snap: BlockSnapshot = snapshot.value, now: Long = clock.nowMillis()): Long? {
        val ends = buildList {
            snap.session?.let { if (it.strict && now < it.plannedEndAt) add(it.plannedEndAt) }
            // All-day schedules never lock (they would never end); the editor doesn't allow them to be strict either.
            snap.schedules.filter { it.enabled && it.strict && it.startMinute != it.endMinute }
                .forEach { s -> Schedules.activeEnd(s, now, clock.zone())?.let { add(it) } }
        }
        return ends.maxOrNull()
    }

    /** True while a strict session or strict schedule is running. */
    fun strictActive(): Boolean = strictUntil() != null

    fun strictGuardActive(): Boolean = snapshot.value.settings.strictGuard && strictActive()

    fun shortsRules(pkg: String): List<ShortsRuleSpec> = snapshot.value.shortsByPackage[pkg].orEmpty()

    fun watchedShortsPackages(): Set<String> = snapshot.value.shortsByPackage.keys
}
