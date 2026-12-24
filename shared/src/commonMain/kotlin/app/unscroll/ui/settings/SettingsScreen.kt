package app.unscroll.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatMinutes
import app.unscroll.core.formatMoney
import app.unscroll.core.formatTimeOfDay
import app.unscroll.data.SettingsEntity
import app.unscroll.domain.game.scoringText
import app.unscroll.platform.PermissionState
import app.unscroll.service.RestoreState
import app.unscroll.ui.components.ALLOW_RESTRICTED_SETTINGS_STEPS
import app.unscroll.ui.components.Banner
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.Stepper
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.ValueRow
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import kotlinx.coroutines.delay

data class SettingsState(
    val settings: SettingsEntity,
    val permissions: PermissionState = PermissionState(),
    val distractingCount: Int = 0,
    val excludedCount: Int = 0,
    /** Set while strict mode runs: settings that would weaken blocking are locked until then. */
    val strictUntilText: String? = null,
    val sdkInt: Int = 34,
    val versionName: String = "",
    val exportFailed: Boolean = false,
    val restore: RestoreState = RestoreState.Idle,
    /** What's in the chosen file, for [RestoreState.Ready]. */
    val restoreText: String = "",
)

data class SettingsActions(
    val back: () -> Unit = {},
    val update: ((SettingsEntity) -> SettingsEntity) -> Unit = {},
    val openUsageAccess: () -> Unit = {},
    val openAccessibility: () -> Unit = {},
    val openOverlay: () -> Unit = {},
    val openAppInfo: () -> Unit = {},
    val requestNotifications: () -> Unit = {},
    val requestBattery: () -> Unit = {},
    val requestAdmin: () -> Unit = {},
    val removeAdmin: () -> Unit = {},
    val editDistracting: () -> Unit = {},
    val editExcluded: () -> Unit = {},
    val openShorts: () -> Unit = {},
    val export: () -> Unit = {},
    val dismissExportError: () -> Unit = {},
    val restore: () -> Unit = {},
    val confirmRestore: () -> Unit = {},
    val dismissRestore: () -> Unit = {},
    val resetProgress: () -> Unit = {},
    val showLocked: () -> Unit = {},
)

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    val s = state.settings
    val locked = state.strictUntilText != null
    // A higher goal, or fewer apps counted, would lift "Block at goal".
    val goalLocked = locked && s.hardLimitAtGoal
    val is24h = LocalIs24h.current
    var confirmReset by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    ScreenScaffold(title = "Settings", onBack = actions.back) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Gaps.screen),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            if (locked) Banner("Strict mode is on until ${state.strictUntilText}. Settings that would weaken blocking are locked.", null, {})

            SectionHeader("Permissions")
            UCard {
                PermissionRow("Usage access", "Measures your screen time", state.permissions.usageAccess, actions.openUsageAccess)
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                val p = state.permissions
                if (p.accessibilityOffered) {
                    PermissionRow(
                        "Accessibility service",
                        "Blocks apps, Shorts and Reels. Many banking apps won't open while it's on.",
                        p.accessibility,
                        actions.openAccessibility,
                        optional = p.overlay,
                    )
                    HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                }
                PermissionRow(
                    "Display over other apps",
                    if (p.accessibilityOffered) "Blocks and pauses apps when the accessibility service is off, so banking apps keep working" else "Shows the block and pause screens",
                    p.overlay,
                    actions.openOverlay,
                    optional = p.accessibility,
                )
                if (!p.canBlock && state.sdkInt >= 33) {
                    Text(
                        "If Android says the setting is restricted: $ALLOW_RESTRICTED_SETTINGS_STEPS",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = actions.openAppInfo) { Text("Open App info") }
                }
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                PermissionRow("Notifications", "Session timer, goal warnings and daily results", state.permissions.notifications, actions.requestNotifications)
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                PermissionRow("Unrestricted battery", "Stops Android from pausing the blocker", state.permissions.batteryUnrestricted, actions.requestBattery)
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusIcon(state.permissions.deviceAdmin, optional = true)
                    Spacer(Modifier.width(Gaps.m))
                    Column(Modifier.weight(1f)) {
                        Text("Uninstall protection", style = MaterialTheme.typography.bodyLarge)
                        Text("Giantless can't be uninstalled until you turn this off", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.permissions.deviceAdmin) {
                        TextButton(onClick = { if (locked) actions.showLocked() else actions.removeAdmin() }) { Text("Turn off") }
                    } else {
                        FilledTonalButton(onClick = actions.requestAdmin) { Text("Turn on") }
                    }
                }
            }

            SectionHeader("Daily goal")
            UCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Screen time goal", style = MaterialTheme.typography.bodyLarge)
                        Text("Stay under this to keep your streak", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Stepper(s.dailyGoalMinutes, { v -> if (goalLocked && v > s.dailyGoalMinutes) actions.showLocked() else actions.update { it.copy(dailyGoalMinutes = v) } }, 15..720, step = 15, format = ::formatMinutes)
                }
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Heads-up at", style = MaterialTheme.typography.bodyLarge)
                        Text("A notification when you get close", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Stepper(s.warnAtPercent, { v -> actions.update { it.copy(warnAtPercent = v) } }, 0..95, step = 5, format = { if (it == 0) "Off" else "$it%" })
                }
                HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                SwitchRow("Block at goal", "Block distracting apps for the rest of the day once you reach your goal", s.hardLimitAtGoal) { v ->
                    if (!v && locked) actions.showLocked() else actions.update { it.copy(hardLimitAtGoal = v) }
                }
            }

            SectionHeader("Apps")
            UCard(contentPadding = PaddingValues(vertical = Gaps.s)) {
                ValueRow("Distracting apps", "${state.distractingCount}", "Blocked by focus sessions and schedules") { if (locked) actions.showLocked() else actions.editDistracting() }
                ValueRow("Not counted toward goal", "${state.excludedCount}", "e.g. maps, music or work apps") { if (goalLocked) actions.showLocked() else actions.editExcluded() }
                if (state.permissions.accessibilityOffered) {
                    ValueRow("Shorts & Reels", if (s.shortsEnabled && state.permissions.accessibility) "On" else "Off", null, actions.openShorts)
                }
            }

            SectionHeader("Pause screen")
            UCard {
                SwitchRow("Show a Bible verse", "Instead of the breathing prompt (King James Version)", s.pauseVerses) { v ->
                    actions.update { it.copy(pauseVerses = v) }
                }
            }

            if (state.permissions.accessibilityOffered) SectionHeader("Strict mode")
            if (state.permissions.accessibilityOffered) UCard {
                SwitchRow(
                    "Protect strict mode",
                    (if (state.permissions.accessibility) "" else "Needs the accessibility service. ") + "While a strict session or schedule runs, Giantless closes Android's settings pages for Giantless so it can't be force-stopped, switched off or uninstalled.",
                    s.strictGuard,
                ) { v -> if (!v && locked) actions.showLocked() else actions.update { it.copy(strictGuard = v) } }
            }

            SectionHeader("Honor jar")
            UCard {
                SwitchRow("Put money on it", "When you miss your goal, an amount goes into a jar for you to pay out yourself", s.stakeEnabled) { v ->
                    actions.update { it.copy(stakeEnabled = v) }
                }
                if (s.stakeEnabled) {
                    HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Per missed day", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Stepper(s.stakeCentsPerMiss, { v -> actions.update { it.copy(stakeCentsPerMiss = v) } }, 100..10_000, step = 100, format = { formatMoney(it, s.currencySymbol) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ending a session early", style = MaterialTheme.typography.bodyLarge)
                            Text("Regular sessions only; strict ones can't be ended", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Stepper(s.earlyExitFeeCents, { v -> actions.update { it.copy(earlyExitFeeCents = v) } }, 0..5_000, step = 50, format = { if (it == 0) "Free" else formatMoney(it, s.currencySymbol) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Reminder to pay", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Stepper(s.jarReminderHour, { v -> actions.update { it.copy(jarReminderHour = v) } }, 6..23, format = { formatTimeOfDay(it * 60, is24h) })
                    }
                    Spacer(Modifier.height(Gaps.s))
                    var recipient by rememberSaveable { mutableStateOf(s.stakeRecipient) }
                    LaunchedEffect(recipient) {
                        delay(400)
                        if (recipient.trim() != s.stakeRecipient) actions.update { st -> st.copy(stakeRecipient = recipient.trim()) }
                    }
                    OutlinedTextField(
                        recipient,
                        { recipient = it.take(60) },
                        label = { Text("Who gets paid") },
                        placeholder = { Text("A friend, a charity, your savings…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Gaps.s))
                    var symbol by rememberSaveable { mutableStateOf(s.currencySymbol) }
                    LaunchedEffect(symbol) {
                        delay(400)
                        val v = symbol.trim().ifEmpty { "$" }
                        if (v != s.currencySymbol) actions.update { st -> st.copy(currencySymbol = v) }
                    }
                    OutlinedTextField(
                        symbol,
                        { symbol = it.take(3) },
                        label = { Text("Currency symbol") },
                        singleLine = true,
                        modifier = Modifier.width(160.dp),
                    )
                }
            }

            SectionHeader("Notifications")
            UCard {
                SwitchRow("Daily result", "Each morning: how yesterday went", s.dailySummary) { v -> actions.update { it.copy(dailySummary = v) } }
            }

            SectionHeader("Data")
            UCard(contentPadding = PaddingValues(vertical = Gaps.s)) {
                ValueRow("Export my data", "JSON", "Everything stays on this phone unless you share it", actions.export)
                ValueRow("Restore an export", "", "Bring back your streak, history, rules and settings from a file", actions.restore)
                ValueRow("Reset progress", "", "Clears XP, coins, streaks and history. Keeps your rules and rewards.") { confirmReset = true }
            }

            SectionHeader("About")
            UCard(contentPadding = PaddingValues(vertical = Gaps.s)) {
                ValueRow("How scoring works", "", null) { showRules = true }
                ValueRow("Version", state.versionName, "No accounts, no ads, no tracking")
            }
            Spacer(Modifier.height(Gaps.xl))
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            "Reset progress?",
            "Your XP, coins, streak, lives, tier and day history will be cleared. Rules, schedules, rewards and the jar stay.",
            "Reset",
            onConfirm = { confirmReset = false; actions.resetProgress() },
            onDismiss = { confirmReset = false },
        )
    }
    if (state.exportFailed) {
        AlertDialog(
            onDismissRequest = actions.dismissExportError,
            confirmButton = { TextButton(onClick = actions.dismissExportError) { Text("OK") } },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            title = { Text("Couldn't export your data") },
            text = { Text("Nothing was shared. Try again in a moment.") },
        )
    }
    RestoreDialogs(state, actions)
    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            confirmButton = { TextButton(onClick = { showRules = false }) { Text("Got it") } },
            icon = { Icon(Icons.Default.Info, contentDescription = null) },
            title = { Text("How scoring works") },
            text = { Text(scoringText(), modifier = Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}

@Composable
private fun RestoreDialogs(state: SettingsState, actions: SettingsActions) {
    when (val r = state.restore) {
        RestoreState.Idle -> Unit
        // Not ConfirmDialog: that also dismisses on confirm, which would drop the file before it's restored.
        is RestoreState.Ready -> AlertDialog(
            onDismissRequest = actions.dismissRestore,
            confirmButton = { TextButton(onClick = actions.confirmRestore) { Text("Restore") } },
            dismissButton = { TextButton(onClick = actions.dismissRestore) { Text("Cancel") } },
            title = { Text("Restore this export?") },
            text = { Text(state.restoreText) },
        )
        is RestoreState.Failed -> AlertDialog(
            onDismissRequest = actions.dismissRestore,
            confirmButton = { TextButton(onClick = actions.dismissRestore) { Text("OK") } },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            title = { Text("Couldn't restore") },
            text = { Text(r.message) },
        )
        RestoreState.Done -> AlertDialog(
            onDismissRequest = actions.dismissRestore,
            confirmButton = { TextButton(onClick = actions.dismissRestore) { Text("OK") } },
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
            title = { Text("Everything is back") },
            text = { Text("Your streak, history, rules and settings were restored.") },
        )
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onFix: () -> Unit, optional: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(granted, optional)
        Spacer(Modifier.width(Gaps.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!granted) FilledTonalButton(onClick = onFix) { Text("Turn on") }
    }
}

@Composable
private fun StatusIcon(on: Boolean, optional: Boolean) {
    val game = LocalGameColors.current
    val (icon, tint) = when {
        on -> Icons.Default.CheckCircle to game.good
        optional -> Icons.Default.Info to MaterialTheme.colorScheme.onSurfaceVariant
        else -> Icons.Default.Warning to game.warn
    }
    Icon(icon, contentDescription = if (on) "On" else "Off", tint = tint, modifier = Modifier.size(24.dp))
}

