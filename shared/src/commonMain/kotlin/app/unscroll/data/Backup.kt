package app.unscroll.data

import app.unscroll.domain.block.Schedules
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Tier
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything worth keeping, as exported from Settings. */
@Serializable
data class ExportBundle(
    /** Exports from before restoring existed have no version. */
    val version: Int = 1,
    val exportedAt: Long,
    val settings: SettingsEntity,
    val profile: ProfileEntity,
    val appRules: List<AppRuleEntity>,
    val sessions: List<SessionEntity>,
    val days: List<DayRecordEntity>,
    val points: List<PointsEntryEntity>,
    val jar: List<JarEntryEntity>,
    val rewards: List<RewardEntity>,
    val redemptions: List<RedemptionEntity>,
    /** Null in version 1 exports, which left them out. Restoring one keeps the current schedules and rules. */
    val schedules: List<ScheduleEntity>? = null,
    val shortsRules: List<ShortsRuleEntity>? = null,
) {
    companion object {
        const val VERSION = 2
    }
}

/** The file can't be restored. [message] is shown to the user. */
class BackupException(override val message: String) : Exception(message)

private val backupJson = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

fun ExportBundle.toJson(): String = backupJson.encodeToString(ExportBundle.serializer(), this)

/** Reads an exported file, or throws [BackupException]. The result is safe to pass to [Repository.restore]. */
fun parseBackup(text: String): ExportBundle {
    val bundle = try {
        backupJson.decodeFromString(ExportBundle.serializer(), text.removePrefix("\uFEFF"))
    } catch (_: SerializationException) {
        throw BackupException("This isn't a Giantless export, or the file is damaged.")
    }
    if (bundle.version > ExportBundle.VERSION) throw BackupException("This export is from a newer version of Giantless. Update the app first.")
    val dates = bundle.days.map { it.date } + listOfNotNull(bundle.profile.lastEvaluatedDate, bundle.profile.lastTierWeekStart)
    if (dates.any { runCatching { LocalDate.parse(it) }.isFailure }) throw BackupException("The file has a date in it that Giantless can't read.")
    return bundle.cleaned()
}

/** Keeps an edited or damaged file from putting the app in a state its own screens would never allow. */
private fun ExportBundle.cleaned() = copy(
    settings = settings.copy(
        id = 1,
        onboardingDone = true,
        dailyGoalMinutes = settings.dailyGoalMinutes.coerceIn(15, 720),
        warnAtPercent = settings.warnAtPercent.coerceIn(0, 95),
        jarReminderHour = settings.jarReminderHour.coerceIn(0, 23),
        stakeCentsPerMiss = settings.stakeCentsPerMiss.coerceAtLeast(0),
        earlyExitFeeCents = settings.earlyExitFeeCents.coerceAtLeast(0),
    ),
    profile = profile.copy(
        id = 1,
        xp = profile.xp.coerceAtLeast(0),
        coins = profile.coins.coerceAtLeast(0),
        streak = profile.streak.coerceAtLeast(0),
        bestStreak = maxOf(profile.bestStreak, profile.streak, 0),
        lives = profile.lives.coerceIn(0, GameRules.MAX_LIVES),
        lifeProgress = profile.lifeProgress.coerceIn(0, GameRules.DAYS_PER_LIFE - 1),
        tier = Tier.of(profile.tier).ordinal,
    ),
    appRules = appRules.map { it.copy(pauseSeconds = it.pauseSeconds?.coerceIn(5, 30)) },
    // New IDs, so they can't collide with a session that is running now.
    sessions = sessions.filter { it.status != SessionStatus.ACTIVE }.map { it.copy(id = 0) },
    rewards = rewards.map { it.copy(cost = it.cost.coerceAtLeast(1)) },
    schedules = schedules?.map {
        val start = it.startMinute.coerceIn(0, LAST_MINUTE)
        val end = it.endMinute.coerceIn(0, LAST_MINUTE)
        // An all-day strict schedule would never end; see the schedule editor.
        it.copy(startMinute = start, endMinute = end, strict = it.strict && start != end, daysMask = it.daysMask and Schedules.EVERY_DAY)
    },
)

private const val LAST_MINUTE = 24 * 60 - 1
