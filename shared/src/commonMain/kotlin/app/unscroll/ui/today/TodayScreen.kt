package app.unscroll.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatDuration
import app.unscroll.core.plural
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Levels
import app.unscroll.domain.game.Tier
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.Banner
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.Hearts
import app.unscroll.ui.components.Pill
import app.unscroll.ui.components.ProgressRing
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.StatPill
import app.unscroll.ui.components.StatTile
import app.unscroll.ui.components.ThinProgress
import app.unscroll.ui.components.UCard
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.NumberStyle

data class AppUsageRow(val packageName: String, val label: String, val ms: Long)

data class SessionUi(val startedAt: Long, val endsAt: Long, val strict: Boolean)

data class TodayState(
    val usedMs: Long = 0,
    val goalMs: Long = 120 * 60_000L,
    val pickups: Int = 0,
    val topApps: List<AppUsageRow> = emptyList(),
    val streak: Int = 0,
    val lives: Int = GameRules.START_LIVES,
    val lifeProgress: Int = 0,
    val xp: Long = 0,
    val coins: Long = 0,
    val tier: Tier = Tier.BRONZE,
    val session: SessionUi? = null,
    val now: Long = 0,
    val missingPermissions: Boolean = false,
    val shortsBlockedToday: Int = 0,
    val jarOwedText: String? = null,
    val distractingCount: Int = 0,
    val loading: Boolean = false,
    /** Reading today's usage failed and there is nothing earlier to show. */
    val usageError: Boolean = false,
    /** What ending a regular session early adds to the honor jar, if anything. */
    val earlyExitFeeText: String? = null,
    /** Onboarding day: today isn't scored. */
    val warmUp: Boolean = false,
)

data class TodayActions(
    val openSettings: () -> Unit = {},
    val fixPermissions: () -> Unit = {},
    val startSession: (minutes: Int, strict: Boolean) -> Unit = { _, _ -> },
    val endSession: () -> Unit = {},
    val pickDistracting: () -> Unit = {},
    val openRewards: () -> Unit = {},
    val openStats: () -> Unit = {},
)

@Composable
fun TodayScreen(state: TodayState, actions: TodayActions) {
    ScreenScaffold(
        title = "Today",
        actions = { IconButton(onClick = actions.openSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            if (state.missingPermissions) {
                item { Banner("Blocking is off until Giantless has the permissions it needs.", "Fix", actions.fixPermissions) }
            }
            if (state.warmUp) {
                item { Banner("Warm-up day: today doesn't count. Your first scored day starts at midnight.", null, {}, tone = MaterialTheme.colorScheme.secondaryContainer) }
            }
            item { UsageHero(state, actions.openStats) }
            item { GameRow(state) }
            item { LevelCard(state, actions.openRewards) }
            item { FocusSessionCard(state, actions) }
            state.jarOwedText?.let { owed ->
                item { Banner("You owe $owed to your jar.", "View", actions.openRewards, tone = MaterialTheme.colorScheme.secondaryContainer) }
            }
            item { SectionHeader("Most used today") }
            if (state.topApps.isEmpty()) {
                item {
                    Text(
                        when {
                            state.usageError -> "Couldn't read your screen time. Giantless tries again every minute."
                            state.loading -> "Loading…"
                            else -> "Nothing yet today."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item { TopAppsCard(state.topApps) }
            }
        }
    }
}

@Composable
private fun UsageHero(state: TodayState, onClick: () -> Unit) {
    val game = LocalGameColors.current
    val fraction = if (state.goalMs > 0) state.usedMs.toFloat() / state.goalMs else 0f
    val color = when {
        fraction > 1f -> game.bad
        fraction >= 0.8f -> game.warn
        else -> MaterialTheme.colorScheme.primary
    }
    UCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(fraction, color, Modifier.size(150.dp), overColor = game.bad) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatDuration(state.usedMs), style = NumberStyle.copy(fontSize = NumberStyle.fontSize * 0.7f))
                    Text("of ${formatDuration(state.goalMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(Gaps.l))
            Column(Modifier.weight(1f)) {
                val left = state.goalMs - state.usedMs
                Text(
                    if (left >= 0) "${formatDuration(left)} left" else "${formatDuration(-left)} over",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (left >= 0) MaterialTheme.colorScheme.onSurface else game.bad,
                )
                Text("of today's screen-time goal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Gaps.m))
                Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                    Pill("${plural(state.pickups, "pickup")}", MaterialTheme.colorScheme.secondary)
                }
                if (state.shortsBlockedToday > 0) {
                    Spacer(Modifier.height(Gaps.xs))
                    Pill("${plural(state.shortsBlockedToday, "short")} dodged", game.xp)
                }
            }
        }
    }
}

@Composable
private fun GameRow(state: TodayState) {
    val game = LocalGameColors.current
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
        StatPill(AppIcons.Flame, game.flame, "${state.streak}", "day streak", Modifier.weight(1f))
        StatTile(Modifier.weight(1f)) {
            Hearts(state.lives, GameRules.MAX_LIVES, 20.dp)
            Spacer(Modifier.height(Gaps.xs + 3.dp))
            Text("${state.lives}/${GameRules.MAX_LIVES}", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text("lives", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        StatPill(AppIcons.Coin, game.coin, "${state.coins}", "coins", Modifier.weight(1f))
    }
}

@Composable
private fun LevelCard(state: TodayState, onClick: () -> Unit) {
    val game = LocalGameColors.current
    val p = Levels.progress(state.xp)
    UCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Bolt, contentDescription = null, tint = game.xp)
            Spacer(Modifier.width(Gaps.s))
            Text("Level ${p.level}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(AppIcons.Trophy, contentDescription = null, tint = game.coin, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Gaps.xs))
            Text("${state.tier.title} tier", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Gaps.s))
        ThinProgress(p.fraction, game.xp)
        Spacer(Modifier.height(Gaps.xs))
        Text(
            "${p.intoLevel} / ${p.levelSize} XP to level ${p.level + 1} · next life in ${plural(GameRules.DAYS_PER_LIFE - state.lifeProgress, "goal day")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FocusSessionCard(state: TodayState, actions: TodayActions) {
    val session = state.session
    val game = LocalGameColors.current
    if (session != null) {
        var confirm by rememberSaveable { mutableStateOf(false) }
        val remaining = (session.endsAt - state.now).coerceAtLeast(0)
        val total = (session.endsAt - session.startedAt).coerceAtLeast(1)
        UCard(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(Gaps.s))
                Text("Focus session", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (session.strict) Pill("Strict", game.bad)
            }
            Spacer(Modifier.height(Gaps.s))
            Text(formatCountdown(remaining), style = NumberStyle, color = MaterialTheme.colorScheme.onPrimaryContainer)
            ThinProgress(1f - remaining.toFloat() / total, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(Gaps.s))
            if (session.strict) {
                Text("Strict mode: this session can't be ended early.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            } else {
                OutlinedButton(onClick = { confirm = true }) { Text("End early") }
            }
        }
        if (confirm) {
            ConfirmDialog(
                title = "End this session?",
                text = state.earlyExitFeeText?.let { "You won't get XP or coins for it, and $it goes into your honor jar." }
                    ?: "You won't get XP or coins for it.",
                confirmLabel = "End session",
                onConfirm = actions.endSession,
                onDismiss = { confirm = false },
            )
        }
        return
    }
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var strict by rememberSaveable { mutableStateOf(false) }
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Gaps.s))
            Text("Start a focus session", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(Gaps.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
            listOf(25, 45, 60, 90).forEach { m ->
                FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("${m}m") }, modifier = Modifier.weight(1f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Strict mode", style = MaterialTheme.typography.bodyLarge)
                Text("Can't be ended early. 1.5× XP.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = strict, onCheckedChange = { strict = it }, modifier = Modifier.semantics { contentDescription = "Strict mode" })
        }
        Spacer(Modifier.height(Gaps.s))
        if (state.distractingCount == 0) {
            OutlinedButton(onClick = actions.pickDistracting, modifier = Modifier.fillMaxWidth()) { Text("Choose your distracting apps first") }
        } else {
            Button(onClick = { actions.startSession(minutes, strict) }, modifier = Modifier.fillMaxWidth()) {
                Text("Block ${plural(state.distractingCount, "app")} for ${minutes}m  ·  +${GameRules.sessionXp(minutes, strict)} XP")
            }
        }
    }
}

@Composable
private fun TopAppsCard(apps: List<AppUsageRow>) {
    val max = apps.maxOf { it.ms }.coerceAtLeast(1)
    UCard {
        apps.forEachIndexed { i, app ->
            if (i > 0) Spacer(Modifier.height(Gaps.m))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, app.label, 36.dp)
                Spacer(Modifier.width(Gaps.m))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatDuration(app.ms), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    }
                    Spacer(Modifier.height(4.dp))
                    ThinProgress(app.ms.toFloat() / max, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                }
            }
        }
    }
}

