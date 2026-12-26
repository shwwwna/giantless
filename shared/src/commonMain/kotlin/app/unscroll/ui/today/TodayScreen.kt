package app.unscroll.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatDuration
import app.unscroll.core.plural
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Giant
import app.unscroll.domain.game.GiantMood
import app.unscroll.domain.game.Levels
import app.unscroll.domain.game.Tier
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.Banner
import app.unscroll.ui.components.BigNumber
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.Fact
import app.unscroll.ui.components.Hearts
import app.unscroll.ui.components.Panel
import app.unscroll.ui.components.Pebble
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.ThinProgress
import app.unscroll.ui.components.UCard
import app.unscroll.ui.giant.GiantHero
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.headingStyle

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
    val list = rememberLazyListState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Once the sky has scrolled away, the clock and battery need something to stand on.
    val skyGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = Gaps.xl)) {
            item { Hero(state, actions) }
            fun section(content: @Composable () -> Unit) =
                item { Box(Modifier.padding(horizontal = Gaps.screen).padding(top = Gaps.l)) { content() } }
            if (state.missingPermissions) {
                section { Banner("Blocking is off until Giantless has the permissions it needs.", "Fix", actions.fixPermissions) }
            }
            if (state.warmUp) {
                section { Banner("Warm-up day: today doesn't count. Your first scored day starts at midnight.", null, {}, tone = MaterialTheme.colorScheme.secondaryContainer) }
            }
            section { Facts(state) }
            section { FocusSessionCard(state, actions) }
            state.jarOwedText?.let { owed ->
                section { Banner("You owe $owed to your jar.", "View", actions.openRewards, tone = MaterialTheme.colorScheme.secondaryContainer) }
            }
            section { LevelCard(state, actions.openRewards) }
            section { SectionHeader("Most used today") }
            item { Box(Modifier.padding(horizontal = Gaps.screen).padding(top = Gaps.s)) { MostUsed(state) } }
        }
        if (skyGone) Box(Modifier.fillMaxWidth().height(statusBar).background(MaterialTheme.colorScheme.background))
    }
}

@Composable
private fun Hero(state: TodayState, actions: TodayActions) {
    val known = !state.loading && !state.usageError
    val mood = if (known) Giant.mood(state.usedMs, state.goalMs) else GiantMood.ASLEEP
    val rise = if (known && state.goalMs > 0) state.usedMs.toFloat() / state.goalMs else null
    val left = state.goalMs - state.usedMs
    GiantHero(mood, rise, Giant.trees(state.streak), Modifier.clickable(onClickLabel = "Open stats", onClick = actions.openStats)) {
        Column(Modifier.statusBarsPadding().padding(start = Gaps.screen, end = Gaps.s, top = Gaps.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        state.usageError -> "The giant's hiding"
                        state.loading -> "Looking for the giant…"
                        mood == GiantMood.ASLEEP -> "The giant's asleep"
                        mood == GiantMood.STIRRING -> "The giant's stirring"
                        else -> "The giant's awake"
                    },
                    style = headingStyle,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = actions.openSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
            }
            // Loading keeps the number's place, so nothing jumps when it arrives.
            if (!state.usageError) BigNumber(
                when {
                    !known -> " "
                    left >= 0 -> formatDuration(left)
                    else -> "${formatDuration(-left)} over"
                },
                Modifier.padding(end = Gaps.m),
            )
            Text(
                when {
                    state.usageError -> "Couldn't read your screen time. Giantless tries again every minute."
                    state.loading -> ""
                    left >= 0 -> "left of today's ${formatDuration(state.goalMs)}"
                    else -> "today's goal was ${formatDuration(state.goalMs)}"
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = Gaps.m),
            )
        }
    }
}

private val MainButton = Modifier.fillMaxWidth().heightIn(min = 52.dp)

@Composable
private fun Facts(state: TodayState) {
    val game = LocalGameColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(Gaps.m)) {
        Fact("${state.streak}", "day streak", AppIcons.Flame, game.flame, Modifier.weight(1f))
        Fact("${state.lives}", if (state.lives == 1) "life" else "lives", Modifier.weight(1f)) { Hearts(state.lives, GameRules.MAX_LIVES, 15.dp) }
        Fact("${state.coins}", if (state.coins == 1L) "coin" else "coins", AppIcons.Coin, game.coin, Modifier.weight(1f))
    }
}

@Composable
private fun LevelCard(state: TodayState, onClick: () -> Unit) {
    val game = LocalGameColors.current
    val p = Levels.progress(state.xp)
    UCard(onClick = onClick) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Bolt, contentDescription = null, tint = game.xp)
                Spacer(Modifier.width(Gaps.xs))
                Text("Level ${p.level}", style = headingStyle)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Trophy, contentDescription = null, tint = game.coin, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Gaps.xs))
                Text("${state.tier.title} tier", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Gaps.m))
        ThinProgress(p.fraction, game.xp)
        Spacer(Modifier.height(Gaps.s))
        Text(
            "${p.intoLevel} of ${p.levelSize} XP to level ${p.level + 1}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val next = listOfNotNull(
            Giant.daysToNextTree(state.streak)?.let { "next tree in ${plural(it, "day")}" },
            // With every life in place, more goal days don't add one.
            if (state.lives < GameRules.MAX_LIVES) "next life in ${plural(GameRules.DAYS_PER_LIFE - state.lifeProgress, "goal day")}" else null,
        )
        if (next.isNotEmpty()) {
            Text(
                next.joinToString(" · ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun FocusSessionCard(state: TodayState, actions: TodayActions) {
    val session = state.session
    if (session != null) {
        var confirm by rememberSaveable { mutableStateOf(false) }
        val remaining = (session.endsAt - state.now).coerceAtLeast(0)
        val total = (session.endsAt - session.startedAt).coerceAtLeast(1)
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your phone's asleep", style = headingStyle, modifier = Modifier.weight(1f).semantics { heading() })
                if (session.strict) Icon(AppIcons.Lock, contentDescription = "Strict", modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(Gaps.s))
            BigNumber(formatCountdown(remaining))
            Spacer(Modifier.height(Gaps.s))
            ThinProgress(1f - remaining.toFloat() / total, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(Gaps.m))
            if (session.strict) {
                Text("Strict focus session. It can't be ended early.", style = MaterialTheme.typography.bodyMedium)
            } else {
                OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("End early") }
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
    Panel {
        Text("Put your phone to sleep", style = headingStyle, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(2.dp))
        Text(
            if (state.distractingCount == 0) "A focus session blocks the apps you choose."
            else "A focus session blocks ${plural(state.distractingCount, "app")}. Pick the minutes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Gaps.l))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
            listOf(25, 45, 60, 90).forEach { m -> Pebble("$m", minutes == m, spoken = "$m minutes") { minutes = m } }
        }
        Spacer(Modifier.height(Gaps.xs))
        SwitchRow("Strict", "Can't be ended early. 1.5× XP.", strict) { strict = it }
        Spacer(Modifier.height(Gaps.xs))
        if (state.distractingCount == 0) {
            Button(onClick = actions.pickDistracting, modifier = MainButton) { Text("Choose your distracting apps", textAlign = TextAlign.Center) }
        } else {
            Button(onClick = { actions.startSession(minutes, strict) }, modifier = MainButton) {
                Text("Start $minutes minutes  ·  +${GameRules.sessionXp(minutes, strict)} XP", textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MostUsed(state: TodayState) {
    if (state.topApps.isEmpty()) {
        Text(
            when {
                state.usageError -> "This comes back with your screen time."
                state.loading -> "Loading…"
                else -> "Nothing yet today."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Gaps.m)) {
        Text(
            listOfNotNull(
                "${formatDuration(state.usedMs)} in all",
                plural(state.pickups, "pickup"),
                if (state.shortsBlockedToday > 0) "${plural(state.shortsBlockedToday, "Short")} dodged" else null,
            ).joinToString("  ·  "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TopAppsCard(state.topApps)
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
                    ThinProgress(app.ms.toFloat() / max, MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

