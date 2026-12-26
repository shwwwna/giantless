package app.unscroll.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.navigation.NavController
import app.unscroll.AppGraph
import app.unscroll.core.MINUTE_MS
import app.unscroll.core.dateOf
import app.unscroll.core.formatDateTime
import app.unscroll.core.formatMoney
import app.unscroll.core.formatShortDate
import app.unscroll.core.formatTimeOfDay
import app.unscroll.core.formatWhen
import app.unscroll.core.plural
import app.unscroll.core.plusDays
import app.unscroll.core.startMillis
import app.unscroll.core.today
import app.unscroll.core.weekStart
import app.unscroll.data.AppRuleEntity
import app.unscroll.data.Counters
import app.unscroll.data.DayRecordEntity
import app.unscroll.data.ExportBundle
import app.unscroll.data.ProfileEntity
import app.unscroll.data.SessionEntity
import app.unscroll.data.SettingsEntity
import app.unscroll.data.csvToSet
import app.unscroll.data.decodeTopApps
import app.unscroll.data.shortsTargetEnabled
import app.unscroll.data.toRule
import app.unscroll.data.withShortsTarget
import app.unscroll.domain.block.Schedules
import app.unscroll.domain.game.DayStatus
import app.unscroll.domain.game.Tier
import app.unscroll.domain.shorts.ShortsTarget
import app.unscroll.domain.usage.UsageSummary
import app.unscroll.platform.PlatformBridge
import app.unscroll.service.RestoreState
import app.unscroll.service.TodayUsage
import app.unscroll.ui.apps.AppMultiPicker
import app.unscroll.ui.apps.AppSinglePicker
import app.unscroll.ui.block.WonPage
import app.unscroll.ui.components.LoadingScreen
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.launch
import app.unscroll.ui.components.rememberNow
import app.unscroll.ui.components.rememberResumeKey
import app.unscroll.ui.focus.FocusActions
import app.unscroll.ui.focus.FocusScreen
import app.unscroll.ui.focus.FocusState
import app.unscroll.ui.focus.LimitUi
import app.unscroll.ui.focus.ScheduleUi
import app.unscroll.ui.focus.limitSummary
import app.unscroll.ui.rewards.JarUi
import app.unscroll.ui.rewards.RewardsActions
import app.unscroll.ui.rewards.RewardsScreen
import app.unscroll.ui.rewards.RewardsState
import app.unscroll.ui.scene.rememberAppFace
import app.unscroll.ui.settings.SettingsActions
import app.unscroll.ui.settings.SettingsScreen
import app.unscroll.ui.settings.SettingsState
import app.unscroll.ui.shorts.CaptureReviewScreen
import app.unscroll.ui.shorts.ShortsActions
import app.unscroll.ui.shorts.ShortsScreen
import app.unscroll.ui.shorts.ShortsState
import app.unscroll.ui.shorts.TargetUi
import app.unscroll.ui.shorts.TikTokPackages
import app.unscroll.ui.stats.CalendarCell
import app.unscroll.ui.stats.DayBar
import app.unscroll.ui.stats.DayDetail
import app.unscroll.ui.stats.StatsScreen
import app.unscroll.ui.stats.StatsState
import app.unscroll.ui.today.AppUsageRow
import app.unscroll.ui.today.SessionUi
import app.unscroll.ui.today.TodayActions
import app.unscroll.ui.today.TodayScreen
import app.unscroll.ui.today.TodayState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

private val ShortsToggles = ShortsTarget.entries.filter { it != ShortsTarget.CUSTOM }

internal fun lockedText(until: Long, now: Long, zone: TimeZone, is24h: Boolean): String =
    "This would weaken blocking, so it stays locked until ${formatWhen(until, now, zone, is24h)}. You can still add new schedules and limits."

private fun restoreText(b: ExportBundle, zone: TimeZone, is24h: Boolean): String =
    "Exported ${formatDateTime(b.exportedAt, zone, is24h)}: a ${b.profile.streak}-day streak, ${b.profile.coins} coins and ${plural(b.days.size, "day")} of history. " +
        "It replaces everything in Giantless now. You can't undo this."

/** Runs [action] unless strict mode is on, in which case it explains the lock. */
private fun AppGraph.unlessStrict(locked: LockedNotice, is24h: Boolean, action: () -> Unit) {
    val until = blocker.strictUntil()
    if (until == null) action() else locked.message = lockedText(until, clock.nowMillis(), clock.zone(), is24h)
}

private fun Pair<String, Long>.toRow(platform: PlatformBridge, labels: Map<String, String>) =
    AppUsageRow(first, labels[first] ?: platform.appLabel(first), second)

private fun statusOf(s: String): DayStatus? = runCatching { DayStatus.valueOf(s) }.getOrNull()

/** Work the app does whenever it comes to the front: finish due sessions and score finished days. */
@Composable
internal fun ForegroundChores(graph: AppGraph) {
    val resume = rememberResumeKey()
    LaunchedEffect(resume) {
        graph.platform.refreshPermissions()
        graph.launch {
            graph.sessions.completeDue()
            graph.evaluation.catchUp()
            graph.evaluation.checkGoalWarning()
        }
    }
}

/** The latest usage read, and whether the most recent attempt failed. */
private class UsageLoad(val usage: TodayUsage?, val failed: Boolean) {
    /** Failed with nothing earlier to fall back on. */
    val error: Boolean get() = failed && usage == null
}

/** Today's usage, refreshed every minute, on resume and whenever [refreshKey] changes. */
@Composable
private fun rememberTodayUsage(graph: AppGraph, refreshKey: Any?): UsageLoad {
    val resume = rememberResumeKey()
    var load by remember { mutableStateOf(UsageLoad(null, false)) }
    LaunchedEffect(resume, refreshKey) {
        while (true) {
            val result = runCatching { graph.evaluation.todayUsage() }
            load = UsageLoad(result.getOrNull() ?: load.usage, result.isFailure)
            delay(60_000)
        }
    }
    return load
}

/** Finishes the running session the moment its time is up, if the app is open. */
@Composable
private fun SessionCompleter(graph: AppGraph, session: SessionEntity?) {
    LaunchedEffect(session?.id, session?.plannedEndAt) {
        val s = session ?: return@LaunchedEffect
        val wait = s.plannedEndAt - graph.clock.nowMillis()
        if (wait > 0) delay(wait)
        graph.launch { graph.sessions.completeDue() }
    }
}

/** Covers the app once after a focus session that ran to its end. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun WonRoute(graph: AppGraph, session: SessionEntity) {
    val rules by graph.repo.appRules.collectAsState(emptyList())
    val done: () -> Unit = { graph.sessions.won.value = null }
    // The giant that was kept out: the first of the blocked apps that is on this phone.
    val chosen = csvToSet(session.packagesCsv)
    val blocked = rules.filter { if (chosen != null) it.packageName in chosen else it.distracting }.sortedBy { it.label.lowercase() }.firstOrNull { graph.platform.isInstalled(it.packageName) }
    BackHandler(onBack = done)
    WonPage(
        minutes = session.plannedMinutes,
        xp = session.xp,
        coins = session.coins,
        face = blocked?.let { rememberAppFace(it.packageName, it.label) },
        again = {
            done()
            graph.launch { graph.sessions.start(session.plannedMinutes, session.strict, csvToSet(session.packagesCsv)) }
        },
        done = done,
    )
}

@Composable
private fun rememberTodayState(graph: AppGraph): TodayState {
    val repo = graph.repo
    val settings by repo.settings.collectAsState(SettingsEntity())
    val profile by repo.profile.collectAsState(ProfileEntity())
    val session by repo.activeSession.collectAsState(null)
    val rules by repo.appRules.collectAsState(emptyList())
    val jar by repo.jarEntries.collectAsState(emptyList())
    val perms by graph.platform.permissions.collectAsState()
    // Every second only while there's a countdown to show.
    val now by rememberNow(graph.clock::nowMillis, if (session != null) 1_000 else MINUTE_MS)
    val today = dateOf(now, graph.clock.zone())
    val shortsBlocked by remember(today) { repo.counterTodayFlow(Counters.SHORTS_BLOCKED) }.collectAsState(0)
    val usageLoad = rememberTodayUsage(graph, settings.dailyGoalMinutes to rules.filter { it.excludedFromGoal }.map { it.packageName })
    val usage = usageLoad.usage
    SessionCompleter(graph, session)
    val labels = remember(rules) { rules.associate { it.packageName to it.label } }
    val topApps = remember(usage, labels) {
        usage?.summary?.topApps(usage.excluded, 5).orEmpty().map { it.toRow(graph.platform, labels) }
    }
    val owed = jar.filter { !it.paid }.sumOf { it.amountCents }
    return TodayState(
        usedMs = usage?.totalMs ?: 0,
        goalMs = settings.dailyGoalMinutes * MINUTE_MS,
        pickups = usage?.summary?.pickups ?: 0,
        topApps = topApps,
        streak = profile.streak,
        lives = profile.lives,
        lifeProgress = profile.lifeProgress,
        xp = profile.xp,
        coins = profile.coins,
        tier = Tier.of(profile.tier),
        session = session?.let { SessionUi(it.startedAt, it.plannedEndAt, it.strict) },
        now = now,
        missingPermissions = !perms.essentialsGranted,
        shortsBlockedToday = shortsBlocked,
        jarOwedText = if (owed > 0) formatMoney(owed, settings.currencySymbol) else null,
        distractingCount = rules.count { it.distracting },
        loading = usage == null,
        usageError = usageLoad.error,
        earlyExitFeeText = if (settings.stakeEnabled && settings.earlyExitFeeCents > 0) formatMoney(settings.earlyExitFeeCents, settings.currencySymbol) else null,
        warmUp = profile.lastEvaluatedDate == today.toString(),
    )
}

private fun todayActions(graph: AppGraph, nav: NavController) = TodayActions(
    openSettings = { nav.navigate(SettingsDest) },
    fixPermissions = { nav.navigate(SettingsDest) },
    startSession = { minutes, strict -> graph.launch { graph.sessions.start(minutes, strict, null) } },
    endSession = { graph.launch { graph.sessions.endEarly() } },
    pickDistracting = { nav.navigate(DistractingDest) },
    openRewards = { nav.switchTab(RewardsDest) },
    openStats = { nav.switchTab(StatsDest) },
)

@Composable
internal fun TodayRoute(graph: AppGraph, nav: NavController) {
    val state = rememberTodayState(graph)
    val actions = remember(nav) { todayActions(graph, nav) }
    TodayScreen(state, actions)
}

@Composable
internal fun FocusRoute(graph: AppGraph, nav: NavController, locked: LockedNotice) {
    val today = rememberTodayState(graph)
    val schedules by graph.repo.schedules.collectAsState(emptyList())
    val rules by graph.repo.appRules.collectAsState(emptyList())
    val settings by graph.repo.settings.collectAsState(SettingsEntity())
    val is24h = LocalIs24h.current
    val zone = graph.clock.zone()
    val now = today.now
    val platform = graph.platform
    val perms by platform.permissions.collectAsState()
    val shortsSummary = remember(settings, perms) {
        if (!perms.accessibilityOffered) null
        else if (!settings.shortsEnabled) "Off"
        else if (!perms.accessibility) "Off. Needs the accessibility service."
        else {
            val on = ShortsToggles.filter { settings.shortsTargetEnabled(it) && platform.isInstalled(it.packageName) }
            if (on.isEmpty()) "On. None of the supported apps are installed." else "Blocking in " + on.joinToString(", ") { it.title.substringBefore(' ') }
        }
    }
    val minute = now / MINUTE_MS
    val scheduleUi = remember(schedules, is24h, minute) {
        schedules.map { s ->
            ScheduleUi(
                id = s.id,
                name = s.name,
                daysText = Schedules.daysLabel(s.daysMask),
                timeText = if (s.startMinute == s.endMinute) "All day" else "${formatTimeOfDay(s.startMinute, is24h)} to ${formatTimeOfDay(s.endMinute, is24h)}",
                appsText = csvToSet(s.packagesCsv)?.let { plural(it.size, "chosen app") } ?: "Distracting apps",
                strict = s.strict,
                enabled = s.enabled,
                activeNow = Schedules.activeEnd(s.toRule(), now, zone) != null,
            )
        }
    }
    val state = FocusState(
        session = today,
        distractingLabels = rules.filter { it.distracting }.map { it.label }.sortedBy { it.lowercase() },
        schedules = scheduleUi,
        limits = rules.filter { it.hasLimits }.sortedBy { it.label.lowercase() }.map { LimitUi(it.packageName, it.label, limitSummary(it)) },
        shortsSummary = shortsSummary,
    )
    val actions = remember(nav, is24h) {
        FocusActions(
            session = todayActions(graph, nav),
            editDistracting = { graph.unlessStrict(locked, is24h) { nav.navigate(DistractingDest) } },
            addSchedule = { nav.navigate(ScheduleDest(0)) },
            editSchedule = { id -> graph.unlessStrict(locked, is24h) { nav.navigate(ScheduleDest(id)) } },
            toggleSchedule = { id, on ->
                if (on) graph.launch { graph.repo.setScheduleEnabled(id, true) }
                else graph.unlessStrict(locked, is24h) { graph.launch { graph.repo.setScheduleEnabled(id, false) } }
            },
            addLimit = { nav.navigate(LimitPickDest) },
            editLimit = { pkg -> graph.unlessStrict(locked, is24h) { nav.navigate(LimitDest(pkg)) } },
            openShorts = { nav.navigate(ShortsDest) },
        )
    }
    FocusScreen(state, actions)
}

@Composable
internal fun StatsRoute(graph: AppGraph) {
    val repo = graph.repo
    val settings by repo.settings.collectAsState(SettingsEntity())
    val profile by repo.profile.collectAsState(ProfileEntity())
    val days by repo.recentDays.collectAsState(emptyList())
    val rules by repo.appRules.collectAsState(emptyList())
    val usageLoad = rememberTodayUsage(graph, settings.dailyGoalMinutes to rules.filter { it.excludedFromGoal }.map { it.packageName })
    val usage = usageLoad.usage
    val zone = graph.clock.zone()
    val today = usage?.date ?: graph.clock.today()
    var selected by rememberSaveable { mutableIntStateOf(6) }
    val byDate = remember(days) { days.associateBy { it.date } }
    val excluded = remember(rules) { graph.usage.defaultExcluded() + rules.filter { it.excludedFromGoal }.map { it.packageName } }
    val labels = remember(rules) { rules.associate { it.packageName to it.label } }

    // Android keeps some history, so days Giantless never scored (e.g. before it was installed) can still be shown.
    var history by remember { mutableStateOf<Map<LocalDate, UsageSummary>>(emptyMap()) }
    LaunchedEffect(today, byDate.keys) {
        val missing = (1..14).map { today.plusDays(-it) }.filter { it.toString() !in byDate && it !in history }
        if (missing.isNotEmpty()) {
            history = history + missing.associateWith { d -> runCatching { graph.usage.usageForDay(d) }.getOrDefault(UsageSummary.EMPTY) }
        }
    }

    fun recordMs(r: DayRecordEntity): Long? = if (statusOf(r.status) == DayStatus.NO_DATA) null else r.screenTimeMs
    fun msFor(d: LocalDate): Long? = when {
        d == today -> usage?.totalMs
        byDate[d.toString()] != null -> recordMs(byDate.getValue(d.toString()))
        else -> history[d]?.takeIf { it.hasData }?.totalMs(excluded)
    }
    fun avg(range: IntRange): Long? = range.mapNotNull { msFor(today.plusDays(-it)) }.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }

    val goalMs = settings.dailyGoalMinutes * MINUTE_MS
    val bars = (6 downTo 0).map { back ->
        val d = today.plusDays(-back)
        val rec = byDate[d.toString()]
        DayBar(
            key = d.toString(),
            label = if (back == 0) "Today" else d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() },
            ms = msFor(d) ?: 0,
            goalMs = rec?.goalMs ?: goalMs,
            status = rec?.status?.let(::statusOf),
            isToday = back == 0,
        )
    }
    val selDate = today.plusDays(selected - 6)
    val rec = byDate[selDate.toString()]
    val hist = history[selDate]?.takeIf { it.hasData }
    val detail = DayDetail(
        title = when (selected) {
            6 -> "Today"
            5 -> "Yesterday"
            else -> "${selDate.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}, ${formatShortDate(selDate.startMillis(zone), zone)}"
        },
        totalMs = msFor(selDate) ?: 0,
        pickups = when {
            selected == 6 -> usage?.summary?.pickups
            rec != null -> rec.pickups
            else -> hist?.pickups
        },
        statusText = when {
            selected == 6 -> if (profile.lastEvaluatedDate == today.toString()) "Warm-up day, not scored" else "In progress"
            rec == null -> if (hist != null) "Not scored" else "No data"
            else -> when (statusOf(rec.status)) {
                DayStatus.MET -> if (rec.lifeEarned) "Goal met, earned a life" else "Goal met"
                DayStatus.MISSED -> if (rec.lifeUsed) "Over goal, a life saved the streak" else "Over goal"
                else -> "No data"
            }
        },
        apps = when {
            selected == 6 -> usage?.summary?.topApps(usage.excluded, 5).orEmpty()
            rec != null -> decodeTopApps(rec.topApps)
            else -> hist?.topApps(excluded, 5).orEmpty()
        }.map { it.toRow(graph.platform, labels) },
    )
    val weekStart = today.weekStart()
    val weekStartMs = weekStart.startMillis(zone)
    val finished by remember(weekStartMs) { repo.completedSessionsSince(weekStartMs) }.collectAsState(emptyList())
    val calendarStart = weekStart.plusDays(-28)
    val calendar = (0 until 35).map { i ->
        val d = calendarStart.plusDays(i)
        val r = byDate[d.toString()]
        CalendarCell(d.toString(), d.day, r?.status?.let(::statusOf), d == today, r?.lifeUsed == true, formatShortDate(d.startMillis(zone), zone))
    }
    StatsScreen(
        StatsState(
            loading = usage == null && !usageLoad.failed,
            error = usageLoad.error,
            bars = bars,
            selected = selected,
            detail = detail,
            weekAvgMs = avg(1..7),
            weekDays = (1..7).count { msFor(today.plusDays(-it)) != null },
        prevWeekAvgMs = avg(8..14),
            streak = profile.streak,
            bestStreak = profile.bestStreak,
            sessionsThisWeek = finished.size,
            focusMinutesThisWeek = finished.sumOf { it.plannedMinutes },
            calendar = calendar,
        ),
        onSelect = { selected = it },
    )
}

@Composable
internal fun RewardsRoute(graph: AppGraph, nav: NavController) {
    val repo = graph.repo
    val settings by repo.settings.collectAsState(SettingsEntity())
    val profile by repo.profile.collectAsState(ProfileEntity())
    val rewards by repo.rewards.collectAsState(emptyList())
    val redemptions by repo.redemptions.collectAsState(emptyList())
    val jar by repo.jarEntries.collectAsState(emptyList())
    val zone = graph.clock.zone()
    val symbol = settings.currencySymbol
    val owed = jar.filter { !it.paid }.sumOf { it.amountCents }
    val format: (Int) -> String = remember(symbol) { { formatMoney(it, symbol) } }
    val state = RewardsState(
        coins = profile.coins,
        xp = profile.xp,
        tier = Tier.of(profile.tier),
        rewards = rewards,
        redemptions = redemptions,
        jar = JarUi(
            enabled = settings.stakeEnabled,
            owedText = format(owed),
            owedCents = owed,
            recipient = settings.stakeRecipient,
            perMissText = format(settings.stakeCentsPerMiss),
            entries = jar,
            format = format,
        ),
        dateText = { formatShortDate(it, zone) },
    )
    val actions = remember(nav) {
        RewardsActions(
            redeem = { r -> graph.launch { repo.redeem(r) } },
            save = { r -> graph.launch { repo.saveReward(r) } },
            archive = { id -> graph.launch { repo.archiveReward(id) } },
            markPaid = { id -> graph.launch { repo.markJarPaid(id) } },
            markAllPaid = { graph.launch { repo.markAllJarPaid() } },
            openStakeSettings = { nav.navigate(SettingsDest) },
        )
    }
    RewardsScreen(state, actions)
}

@Composable
internal fun ShortsRoute(graph: AppGraph, nav: NavController, locked: LockedNotice) {
    val repo = graph.repo
    val platform = graph.platform
    val settings by repo.settings.collectAsState(SettingsEntity())
    val rules by repo.shortsRules.collectAsState(emptyList())
    val appRules by repo.appRules.collectAsState(emptyList())
    val perms by platform.permissions.collectAsState()
    val armed by graph.capture.armed.collectAsState()
    val last by graph.capture.last.collectAsState()
    val today = graph.clock.today()
    val blocked by remember(today) { repo.counterTodayFlow(Counters.SHORTS_BLOCKED) }.collectAsState(0)
    val resume = rememberResumeKey()
    val tiktok = remember(resume) { TikTokPackages.filter { platform.isInstalled(it) } }
    val installed = remember(resume) { ShortsToggles.associateWith { platform.isInstalled(it.packageName) } }
    val state = ShortsState(
        masterOn = settings.shortsEnabled,
        accessibilityOn = perms.accessibility,
        targets = ShortsToggles.map { t -> TargetUi(t, installed[t] == true, settings.shortsTargetEnabled(t), rules.count { it.target == t.name }) },
        tiktokInstalled = tiktok.isNotEmpty(),
        tiktokBlocked = tiktok.isNotEmpty() && tiktok.all { pkg -> appRules.any { it.packageName == pkg && it.alwaysBlocked } },
        rules = rules,
        captureArmed = armed,
        lastCapture = last,
        blockedToday = blocked,
    )
    val is24h = LocalIs24h.current
    val actions = remember(nav, tiktok, is24h) {
        /** Turning blocking on is always fine; turning it off waits for strict mode to end. */
        fun change(on: Boolean, action: suspend () -> Unit) =
            if (on) graph.launch(action) else graph.unlessStrict(locked, is24h) { graph.launch(action) }
        ShortsActions(
            back = { nav.popBackStack() },
            setMaster = { on -> change(on) { repo.updateSettings { it.copy(shortsEnabled = on) } } },
            setTarget = { t, on -> change(on) { repo.updateSettings { it.withShortsTarget(t, on) } } },
            setTikTok = { on ->
                change(on) { tiktok.forEach { pkg -> repo.updateAppRule(pkg, platform.appLabel(pkg)) { it.copy(alwaysBlocked = on) } } }
            },
            toggleRule = { r, on -> change(on) { repo.saveShortsRule(r.copy(enabled = on)) } },
            editRule = { id -> graph.unlessStrict(locked, is24h) { nav.navigate(ShortsRuleDest(id)) } },
            addRule = { nav.navigate(ShortsRuleDest(0)) },
            resetRules = { graph.launch { repo.resetBuiltInShortsRules() } },
            startCapture = { graph.capture.arm() },
            stopCapture = { graph.capture.disarm() },
            reviewCapture = { nav.navigate(CaptureReviewDest) },
            fixAccessibility = platform::openAccessibilitySettings,
        )
    }
    ShortsScreen(state, actions)
}

@Composable
internal fun CaptureReviewRoute(graph: AppGraph, nav: NavController) {
    val last by graph.capture.last.collectAsState()
    val zone = graph.clock.zone()
    val is24h = LocalIs24h.current
    CaptureReviewScreen(
        capture = last,
        dateText = { formatDateTime(it, zone, is24h) },
        onBack = { nav.popBackStack() },
        onUse = { pkg, kind, pattern -> nav.navigate(ShortsRuleDest(0, pkg, kind.name, pattern)) },
    )
}

@Composable
internal fun LimitPickRoute(graph: AppGraph, nav: NavController) {
    val rules: List<AppRuleEntity>? by graph.repo.appRules.collectAsState(initial = null)
    val current = rules ?: return LoadingScreen("Choose an app") { nav.popBackStack() }
    val exclude = remember { current.filter { it.hasLimits }.map { it.packageName }.toSet() + graph.platform.ownPackageName }
    AppSinglePicker(graph, "Choose an app", exclude, onBack = { nav.popBackStack() }) { app ->
        nav.navigate(LimitDest(app.packageName)) { popUpTo<LimitPickDest> { inclusive = true } }
    }
}

@Composable
internal fun DistractingRoute(graph: AppGraph, nav: NavController) {
    val rules: List<AppRuleEntity>? by graph.repo.appRules.collectAsState(initial = null)
    val current = rules ?: return LoadingScreen("Distracting apps") { nav.popBackStack() }
    val initial = remember { current.filter { it.distracting }.map { it.packageName }.toSet() }
    AppMultiPicker(graph, "Distracting apps", initial, onBack = { nav.popBackStack() }) { selected ->
        // During strict mode apps can be added but not removed.
        val keep = if (graph.blocker.strictActive()) current.filter { it.distracting }.associate { it.packageName to it.label } else emptyMap()
        graph.launch { graph.repo.setDistracting(keep + selected) }
        nav.popBackStack()
    }
}

@Composable
internal fun ExcludedRoute(graph: AppGraph, nav: NavController) {
    val rules: List<AppRuleEntity>? by graph.repo.appRules.collectAsState(initial = null)
    val current = rules ?: return LoadingScreen("Not counted toward goal") { nav.popBackStack() }
    val initial = remember { current.filter { it.excludedFromGoal }.map { it.packageName }.toSet() }
    AppMultiPicker(graph, "Not counted toward goal", initial, onBack = { nav.popBackStack() }) { selected ->
        graph.launch { graph.repo.setExcluded(selected) }
        nav.popBackStack()
    }
}

@Composable
internal fun SettingsRoute(graph: AppGraph, nav: NavController, locked: LockedNotice) {
    val settings: SettingsEntity? by graph.repo.settings.collectAsState(initial = null)
    val rules by graph.repo.appRules.collectAsState(emptyList())
    val platform = graph.platform
    val perms by platform.permissions.collectAsState()
    val snapshot by graph.blocker.snapshot.collectAsState()
    val now by rememberNow(graph.clock::nowMillis, 30_000)
    val resume = rememberResumeKey()
    LaunchedEffect(resume) { platform.refreshPermissions() }
    val is24h = LocalIs24h.current
    val zone = graph.clock.zone()
    val scope = rememberCoroutineScope()
    var exportFailed by remember { mutableStateOf(false) }
    val restore by graph.backup.state.collectAsState()
    val s = settings ?: return LoadingScreen("Settings") { nav.popBackStack() }
    val until = graph.blocker.strictUntil(snapshot, now)
    val actions = remember(nav, is24h) {
        SettingsActions(
            back = { nav.popBackStack() },
            update = { f -> graph.launch { graph.repo.updateSettings(f) } },
            openUsageAccess = platform::openUsageAccessSettings,
            openAccessibility = platform::openAccessibilitySettings,
            openOverlay = platform::openOverlaySettings,
            openAppInfo = platform::openAppInfo,
            requestNotifications = platform::requestNotificationPermission,
            requestBattery = platform::requestIgnoreBatteryOptimizations,
            requestAdmin = platform::requestDeviceAdmin,
            removeAdmin = platform::removeDeviceAdmin,
            editDistracting = { nav.navigate(DistractingDest) },
            editExcluded = { nav.navigate(ExcludedDest) },
            openShorts = { nav.navigate(ShortsDest) },
            export = {
                scope.launch {
                    runCatching {
                        val json = graph.repo.exportJson()
                        platform.shareFile("giantless-export-${graph.clock.today()}.json", "application/json", json)
                    }.onFailure { exportFailed = true }
                }
            },
            dismissExportError = { exportFailed = false },
            restore = { graph.unlessStrict(locked, is24h) { graph.launch { graph.backup.choose() } } },
            confirmRestore = { graph.launch { graph.backup.confirm() } },
            dismissRestore = {
                val done = graph.backup.state.value == RestoreState.Done
                graph.backup.dismiss()
                if (done) nav.popBackStack(TodayDest, inclusive = false)
            },
            resetProgress = { graph.launch { graph.repo.resetProgress() } },
            showLocked = { graph.unlessStrict(locked, is24h) {} },
        )
    }
    SettingsScreen(
        SettingsState(
            settings = s,
            permissions = perms,
            distractingCount = rules.count { it.distracting },
            excludedCount = rules.count { it.excludedFromGoal },
            strictUntilText = until?.let { formatWhen(it, now, zone, is24h) },
            sdkInt = platform.sdkInt,
            versionName = platform.appVersion,
            exportFailed = exportFailed,
            restore = restore,
            restoreText = (restore as? RestoreState.Ready)?.backup?.let { restoreText(it, zone, is24h) }.orEmpty(),
        ),
        actions,
    )
}
