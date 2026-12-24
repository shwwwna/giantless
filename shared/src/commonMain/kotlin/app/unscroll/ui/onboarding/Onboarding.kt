package app.unscroll.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.AppGraph
import app.unscroll.core.DAY_MS
import app.unscroll.core.MINUTE_MS
import app.unscroll.core.formatDuration
import app.unscroll.core.formatMinutes
import app.unscroll.core.formatMoney
import app.unscroll.core.plusDays
import app.unscroll.core.today
import app.unscroll.core.weekStart
import app.unscroll.domain.shorts.ShortsTarget
import app.unscroll.platform.PermissionState
import app.unscroll.ui.apps.KnownDistractingApps
import app.unscroll.ui.apps.PickerApp
import app.unscroll.ui.apps.loadPickerApps
import app.unscroll.ui.components.ALLOW_RESTRICTED_SETTINGS_STEPS
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.Stepper
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.launch
import app.unscroll.ui.components.rememberResumeKey
import app.unscroll.ui.shorts.TikTokPackages
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors

private enum class Step { WELCOME, USAGE, GOAL, APPS, SHORTS, BLOCKING, RELIABILITY, JAR, DONE }

private val ShortsToggles = ShortsTarget.entries.filter { it != ShortsTarget.CUSTOM }

/** A goal 25% under the recent average, in 15-minute steps. */
internal fun suggestedGoalMinutes(avgMs: Long?): Int {
    if (avgMs == null || avgMs <= 0) return 120
    val minutes = (avgMs * 3 / 4 / MINUTE_MS).toInt()
    return ((minutes / 15) * 15).coerceIn(30, 480)
}

@Composable
fun OnboardingRoute(graph: AppGraph) {
    val platform = graph.platform
    val perms by platform.permissions.collectAsState()
    val resume = rememberResumeKey()
    LaunchedEffect(resume) { platform.refreshPermissions() }

    // The bank-friendly build can't see inside apps, so it has no Shorts and Reels step.
    val steps = remember(perms.accessibilityOffered) { Step.entries.filter { it != Step.SHORTS || perms.accessibilityOffered } }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[stepIndex]
    var goal by rememberSaveable { mutableIntStateOf(120) }
    var goalTouched by rememberSaveable { mutableStateOf(false) }
    var avgMs by remember { mutableStateOf<Long?>(null) }
    var avgLoaded by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<PickerApp>?>(null) }
    var selected by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var shortsOn by rememberSaveable { mutableStateOf(true) }
    var targetsOff by rememberSaveable { mutableStateOf(listOf<String>()) }
    var tiktokBlock by rememberSaveable { mutableStateOf(true) }
    var stakeOn by rememberSaveable { mutableStateOf(false) }
    var stakeCents by rememberSaveable { mutableIntStateOf(500) }
    var recipient by rememberSaveable { mutableStateOf("") }
    var finishing by remember { mutableStateOf(false) }

    LaunchedEffect(perms.usageAccess) {
        val list = loadPickerApps(graph)
        apps = list
        if (selected == null) selected = list.filter { it.packageName in KnownDistractingApps }.map { it.packageName }
        if (perms.usageAccess) {
            val today = graph.clock.today()
            val excluded = graph.usage.defaultExcluded()
            val totals = (1..7).mapNotNull { back ->
                runCatching { graph.usage.usageForDay(today.plusDays(-back)) }.getOrNull()?.takeIf { it.hasData }?.totalMs(excluded)
            }
            avgMs = if (totals.isEmpty()) null else totals.sum() / totals.size
            if (!goalTouched) goal = suggestedGoalMinutes(avgMs)
        }
        avgLoaded = true
    }

    val installedTargets = remember(apps) { ShortsToggles.filter { platform.isInstalled(it.packageName) } }
    val installedTikTok = remember(apps) { TikTokPackages.filter { platform.isInstalled(it) } }

    fun next() { if (stepIndex < steps.size - 1) stepIndex++ }
    fun back() { if (stepIndex > 0) stepIndex-- }

    fun finish() {
        if (finishing) return
        finishing = true
        val chosen = selected.orEmpty()
        val labels = apps.orEmpty().associate { it.packageName to it.label }
        graph.launch {
            val repo = graph.repo
            repo.setDistracting(chosen.associateWith { labels[it] ?: platform.appLabel(it) })
            if (Step.SHORTS in steps) installedTikTok.forEach { pkg -> repo.updateAppRule(pkg, platform.appLabel(pkg)) { it.copy(alwaysBlocked = tiktokBlock) } }
            val today = graph.clock.today()
            repo.updateProfile { it.copy(lastEvaluatedDate = today.toString(), lastTierWeekStart = today.weekStart().toString()) }
            repo.updateSettings {
                it.copy(
                    dailyGoalMinutes = goal,
                    shortsEnabled = shortsOn,
                    shortsYoutube = ShortsTarget.YOUTUBE_SHORTS.name !in targetsOff,
                    shortsInstagram = ShortsTarget.INSTAGRAM_REELS.name !in targetsOff,
                    shortsFacebook = ShortsTarget.FACEBOOK_REELS.name !in targetsOff,
                    shortsSnapchat = ShortsTarget.SNAPCHAT_SPOTLIGHT.name !in targetsOff,
                    stakeEnabled = stakeOn,
                    stakeCentsPerMiss = stakeCents,
                    stakeRecipient = recipient.trim(),
                    createdAt = graph.clock.nowMillis(),
                    onboardingDone = true,
                )
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        if (step != Step.WELCOME) {
            LinearProgressIndicator(
                progress = { stepIndex.toFloat() / (steps.size - 1) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Gaps.screen, vertical = Gaps.s),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                Step.APPS -> AppsStep(apps, selected.orEmpty()) { pkg ->
                    val cur = selected.orEmpty()
                    selected = if (pkg in cur) cur - pkg else cur + pkg
                }
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gaps.screen, vertical = Gaps.l),
                    verticalArrangement = Arrangement.spacedBy(Gaps.m),
                ) {
                    when (step) {
                        Step.WELCOME -> WelcomeStep()
                        Step.USAGE -> UsageStep(perms.usageAccess)
                        Step.GOAL -> GoalStep(avgLoaded, perms.usageAccess, avgMs, goal) { goal = it; goalTouched = true }
                        Step.SHORTS -> ShortsStep(
                            shortsOn = shortsOn,
                            onShorts = { shortsOn = it },
                            targets = installedTargets,
                            targetsOff = targetsOff,
                            onTarget = { t, on -> targetsOff = if (on) targetsOff - t.name else targetsOff + t.name },
                            tiktokInstalled = installedTikTok.isNotEmpty(),
                            tiktokBlock = tiktokBlock,
                            onTikTok = { tiktokBlock = it },
                        )
                        Step.BLOCKING -> BlockingStep(perms, platform.sdkInt, platform::openAppInfo, platform::openOverlaySettings)
                        Step.RELIABILITY -> ReliabilityStep(
                            notifications = perms.notifications,
                            battery = perms.batteryUnrestricted,
                            admin = perms.deviceAdmin,
                            onNotifications = platform::requestNotificationPermission,
                            onBattery = platform::requestIgnoreBatteryOptimizations,
                            onAdmin = platform::requestDeviceAdmin,
                        )
                        Step.JAR -> JarStep(stakeOn, { stakeOn = it }, stakeCents, { stakeCents = it }, recipient, { recipient = it })
                        Step.DONE -> DoneStep(
                            goal = goal,
                            appCount = selected.orEmpty().size,
                            shortsText = when {
                                !perms.accessibilityOffered -> null
                                !shortsOn -> "Allowed"
                                perms.accessibility -> "Blocked"
                                else -> "Needs accessibility"
                            },
                            stakeText = if (stakeOn) "${formatMoney(stakeCents, "$")} per missed day" else null,
                            essentialsMissing = !perms.essentialsGranted,
                        )
                        Step.APPS -> Unit
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gaps.screen, vertical = Gaps.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stepIndex > 0) TextButton(onClick = ::back) { Text("Back") }
            Spacer(Modifier.weight(1f))
            when (step) {
                Step.USAGE -> if (perms.usageAccess) Button(onClick = ::next) { Text("Continue") } else {
                    TextButton(onClick = ::next) { Text("Skip") }
                    Spacer(Modifier.width(Gaps.s))
                    Button(onClick = platform::openUsageAccessSettings) { Text("Grant access") }
                }
                Step.BLOCKING -> if (perms.canBlock) Button(onClick = ::next) { Text("Continue") } else {
                    TextButton(onClick = ::next) { Text("Skip") }
                    Spacer(Modifier.width(Gaps.s))
                    Button(onClick = if (perms.accessibilityOffered) platform::openAccessibilitySettings else platform::openOverlaySettings) { Text("Open settings") }
                }
                Step.WELCOME -> Button(onClick = ::next) { Text("Get started") }
                Step.APPS -> Button(onClick = ::next) { Text("Continue (${selected.orEmpty().size})") }
                Step.DONE -> Button(onClick = ::finish, enabled = !finishing) { Text("Start") }
                else -> Button(onClick = ::next) { Text("Continue") }
            }
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, body: String) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(34.dp)) }
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Granted(text: String) {
    val game = LocalGameColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = game.good)
        Spacer(Modifier.width(Gaps.s))
        Text(text, style = MaterialTheme.typography.titleMedium, color = game.good)
    }
}

@Composable
private fun Numbered(lines: List<String>) {
    UCard {
        lines.forEachIndexed { i, line ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(24.dp))
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ColumnScope.WelcomeStep() {
    val game = LocalGameColors.current
    Spacer(Modifier.height(Gaps.xl))
    Box(
        Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).align(Alignment.CenterHorizontally),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Zen, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(48.dp)) }
    Text("Giantless", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
    Text(
        "Less scrolling. More of everything else.",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
    Spacer(Modifier.height(Gaps.m))
    Feature(AppIcons.Flame, game.flame, "Set a daily goal and build a streak")
    Feature(AppIcons.Shield, MaterialTheme.colorScheme.primary, "Block apps with focus sessions, schedules and limits")
    Feature(AppIcons.Video, game.xp, "Block Shorts and Reels inside apps")
    Feature(AppIcons.Coin, game.coin, "Earn coins on good days and spend them on rewards you pick")
    Spacer(Modifier.height(Gaps.s))
    Text(
        "No account. Your data stays on this phone.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
}

@Composable
private fun Feature(icon: ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(Gaps.m))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun UsageStep(granted: Boolean) {
    StepHeader(
        AppIcons.BarChart,
        "See your screen time",
        "Giantless reads Android's usage statistics to measure your screen time and score your days. Nothing leaves this phone.",
    )
    if (granted) Granted("Usage access is on") else Numbered(
        listOf("Tap Grant access.", "Find Giantless in the list.", "Turn on \"Permit usage access\".", "Come back here."),
    )
}

@Composable
private fun GoalStep(loaded: Boolean, granted: Boolean, avgMs: Long?, goal: Int, onGoal: (Int) -> Unit) {
    StepHeader(AppIcons.Timer, "Your daily goal", "Stay under it to grow your streak. You can change it any time.")
    UCard {
        when {
            !loaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Gaps.s))
                Text("Checking your last week…")
            }
            avgMs != null -> {
                Text("Last 7 days you averaged", style = MaterialTheme.typography.bodyMedium)
                Text("${formatDuration(avgMs)} a day", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "That's about ${avgMs * 365 / DAY_MS} full days a year.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            granted -> Text("No usage history yet. Start with a goal and adjust it after a few days.")
            else -> Text("Grant usage access to see your average. Until then, pick a goal that feels like a stretch.")
        }
    }
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Goal", style = MaterialTheme.typography.titleMedium)
                if (avgMs != null) Text(
                    "Suggested ${formatMinutes(suggestedGoalMinutes(avgMs))}, a 25% cut",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Stepper(goal, onGoal, 30..720, step = 15, format = ::formatMinutes)
        }
    }
}

@Composable
private fun AppsStep(apps: List<PickerApp>?, selected: List<String>, onToggle: (String) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Gaps.screen, vertical = Gaps.l),
        verticalArrangement = Arrangement.spacedBy(Gaps.xs),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Gaps.m)) {
                StepHeader(
                    AppIcons.Apps,
                    "Which apps pull you in?",
                    "These get blocked during focus sessions and schedules. Popular feed apps are pre-selected. Most used are at the top.",
                )
                Spacer(Modifier.height(Gaps.s))
            }
        }
        if (apps == null) item { CircularProgressIndicator() }
        items(apps.orEmpty(), key = { it.packageName }) { app ->
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onToggle(app.packageName) }.padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app.packageName, app.label, 36.dp)
                Spacer(Modifier.width(Gaps.m))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    if (app.recentMs >= MINUTE_MS) Text(
                        "${formatDuration(app.recentMs)} in the last 2 days",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(checked = app.packageName in selected, onCheckedChange = { onToggle(app.packageName) })
            }
        }
    }
}

@Composable
private fun ShortsStep(
    shortsOn: Boolean,
    onShorts: (Boolean) -> Unit,
    targets: List<ShortsTarget>,
    targetsOff: List<String>,
    onTarget: (ShortsTarget, Boolean) -> Unit,
    tiktokInstalled: Boolean,
    tiktokBlock: Boolean,
    onTikTok: (Boolean) -> Unit,
) {
    StepHeader(
        AppIcons.Video,
        "Block Shorts and Reels",
        "Giantless backs out of short-video feeds the moment they open. Messages, search and the rest of each app keep working.",
    )
    UCard {
        SwitchRow("Block short videos", null, shortsOn, onChange = onShorts)
        if (targets.isEmpty() && !tiktokInstalled) {
            Text(
                "None of the supported apps are installed right now. Blocking turns on automatically if you install one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        targets.forEach { t ->
            HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(t.packageName, t.title, 32.dp)
                Spacer(Modifier.width(Gaps.m))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.bodyLarge)
                    Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = shortsOn && t.name !in targetsOff, enabled = shortsOn, onCheckedChange = { onTarget(t, it) })
            }
        }
        if (tiktokInstalled) {
            HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(TikTokPackages.first(), "TikTok", 32.dp)
                Spacer(Modifier.width(Gaps.m))
                Column(Modifier.weight(1f)) {
                    Text("Block TikTok completely", style = MaterialTheme.typography.bodyLarge)
                    Text("It's all short video", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = tiktokBlock, onCheckedChange = onTikTok)
            }
        }
    }
    Text(
        "Apps change their screens with updates. If something slips through, use the capture tool in Focus › Shorts & Reels to teach Giantless the new screen.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun BlockingStep(perms: PermissionState, sdkInt: Int, openAppInfo: () -> Unit, openOverlay: () -> Unit) {
    StepHeader(
        AppIcons.Shield,
        "Turn on blocking",
        if (!perms.accessibilityOffered) "Giantless checks which app is open and shows a block or pause screen over the ones you choose. It can't see what's inside your apps, and sends nothing anywhere."
        else "Giantless uses Android's accessibility service to see which app is open and to back out of Shorts and Reels. It only acts on apps you block, and sends nothing anywhere.",
    )
    if (perms.canBlock) {
        Granted("Blocking is on")
        return
    }
    if (perms.accessibilityOffered) {
        Numbered(listOf("Tap Open settings.", "Open Installed apps (or Downloaded apps) and pick Giantless.", "Turn it on and confirm.", "Come back here."))
        UCard {
            Column(verticalArrangement = Arrangement.spacedBy(Gaps.s)) {
                Text("Use banking apps?", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Many of them won't open while an accessibility service is on. \"Display over other apps\" blocks and pauses apps without it, but can't block Shorts and Reels or protect strict mode.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(onClick = openOverlay) { Text("Use this instead") }
            }
        }
    } else {
        Numbered(listOf("Tap Open settings.", "Pick Giantless if you see a list of apps.", "Turn on \"Allow display over other apps\".", "Come back here."))
    }
    if (sdkInt >= 33) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(Gaps.l), verticalArrangement = Arrangement.spacedBy(Gaps.s)) {
                Text("Switch greyed out?", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Android restricts this for apps installed outside the Play Store. $ALLOW_RESTRICTED_SETTINGS_STEPS",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(onClick = openAppInfo) { Text("Open App info") }
            }
        }
    }
}

@Composable
private fun ReliabilityStep(
    notifications: Boolean,
    battery: Boolean,
    admin: Boolean,
    onNotifications: () -> Unit,
    onBattery: () -> Unit,
    onAdmin: () -> Unit,
) {
    StepHeader(AppIcons.Phone, "Keep it reliable", "Optional, but these make blocking and reminders work the way you expect.")
    UCard {
        OptionRow("Notifications", "Session timer, goal heads-up and daily results", notifications, onNotifications)
        HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
        OptionRow("Unrestricted battery", "Stops Android from putting the blocker to sleep", battery, onBattery)
        HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
        OptionRow("Uninstall protection", "Harder to delete Giantless in a weak moment. Turn it off any time in Settings.", admin, onAdmin)
    }
}

@Composable
private fun OptionRow(title: String, subtitle: String, on: Boolean, onEnable: () -> Unit) {
    val game = LocalGameColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Gaps.s))
        if (on) Icon(Icons.Default.CheckCircle, contentDescription = "On", tint = game.good) else FilledTonalButton(onClick = onEnable) { Text("Turn on") }
    }
}

@Composable
private fun JarStep(
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    cents: Int,
    onCents: (Int) -> Unit,
    recipient: String,
    onRecipient: (String) -> Unit,
) {
    StepHeader(
        AppIcons.Savings,
        "Put money on it?",
        "Optional. Giantless can't move money. When you miss your goal, it adds an amount to a jar and reminds you to pay it to whoever you choose.",
    )
    UCard {
        SwitchRow("Use the honor jar", "Lives protect your streak, not the jar", on, onChange = onToggle)
        if (on) {
            HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Per missed day", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Stepper(cents, onCents, 100..10_000, step = 100, format = { formatMoney(it, "$") })
            }
            Spacer(Modifier.height(Gaps.s))
            OutlinedTextField(
                recipient,
                { onRecipient(it.take(60)) },
                label = { Text("Who gets paid") },
                placeholder = { Text("A friend, a charity, your savings…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("You can change the currency in Settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DoneStep(goal: Int, appCount: Int, shortsText: String?, stakeText: String?, essentialsMissing: Boolean) {
    StepHeader(AppIcons.Celebration, "You're all set", "Here's your plan.")
    UCard {
        Summary(AppIcons.Timer, "Daily goal", formatMinutes(goal))
        Summary(AppIcons.Apps, "Distracting apps", "$appCount")
        if (shortsText != null) Summary(AppIcons.Video, "Shorts & Reels", shortsText)
        Summary(AppIcons.Savings, "Honor jar", stakeText ?: "Off")
    }
    Text(
        "Today is a warm-up and doesn't count. Your first scored day starts at midnight.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (essentialsMissing) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.large) {
            Text(
                "Blocking stays off until usage access and one of the blocking permissions are on. You can turn them on later from Settings.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Gaps.l),
            )
        }
    }
}

@Composable
private fun Summary(icon: ImageVector, label: String, value: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(Gaps.m))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}
