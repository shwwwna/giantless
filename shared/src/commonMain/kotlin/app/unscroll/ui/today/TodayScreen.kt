package app.unscroll.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatDuration
import app.unscroll.core.plural
import app.unscroll.domain.game.Cairn
import app.unscroll.domain.game.Footing
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Levels
import app.unscroll.domain.game.Tier
import app.unscroll.ui.components.ActionButton
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.Banner
import app.unscroll.ui.components.BigNumber
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.Fact
import app.unscroll.ui.components.GroundPage
import app.unscroll.ui.components.Headline
import app.unscroll.ui.components.Hearts
import app.unscroll.ui.components.Pebble
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.ThinProgress
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.section
import app.unscroll.ui.scene.TodayScene
import app.unscroll.ui.scene.rememberAppFace
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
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
    val known = !state.loading && !state.usageError
    val footing = if (known) Footing.of(state.usedMs, state.goalMs) else Footing.AHEAD
    GroundPage(lightHeader = LocalScene.current.sky(footing).ink == Color.White, header = { Hero(state, footing, known, actions) }) {
        if (state.missingPermissions) {
            section { Banner("Blocking is off until Giantless has the permissions it needs.", "Fix", actions.fixPermissions) }
        }
        if (state.warmUp) {
            section { Banner("Warm-up day: today doesn't count. Your first scored day starts at midnight.", null, {}, tone = MaterialTheme.colorScheme.secondaryContainer) }
        }
        section(gap = Gaps.s) { FocusSession(state, actions) }
        section(gap = Gaps.xl) { Facts(state) }
        state.jarOwedText?.let { owed ->
            section(gap = Gaps.l) { Banner("You owe $owed to your jar.", "View", actions.openRewards, tone = MaterialTheme.colorScheme.secondaryContainer) }
        }
        section(gap = Gaps.l) { LevelCard(state, actions.openRewards) }
        section(gap = Gaps.l) { SectionHeader("Today's giants") }
        section(gap = Gaps.xs) { MostUsed(state) }
    }
}

/** What the app has to say about today. */
fun todayMessage(footing: Footing): String = when (footing) {
    Footing.AHEAD -> "Your time\nis yours."
    Footing.CLOSE -> "Stand your\nground."
    Footing.OVER -> "Get back\nup."
}

@Composable
private fun Hero(state: TodayState, footing: Footing, known: Boolean, actions: TodayActions) {
    val rise = if (known && state.goalMs > 0) state.usedMs.toFloat() / state.goalMs else null
    val left = state.goalMs - state.usedMs
    val biggest = state.topApps.firstOrNull()
    val face = biggest?.let { rememberAppFace(it.packageName, it.label) }
    Box {
        TodayScene(footing, rise, face, Cairn.stones(state.streak), Modifier.clickable(onClickLabel = "Open stats", onClick = actions.openStats)) {
            Column(Modifier.statusBarsPadding().padding(horizontal = Gaps.screen).padding(top = Gaps.l)) {
                // Clear of the settings button, which sits in the corner above the second line.
                Headline(todayMessage(footing), Modifier.padding(end = 28.dp))
                Spacer(Modifier.height(Gaps.xs))
                val number = MaterialTheme.typography.headlineMedium.toSpanStyle()
                Text(
                    buildAnnotatedString {
                        when {
                            state.usageError -> append("Couldn't read your screen time. Giantless tries again every minute.")
                            // Keeps the line's place, so nothing jumps when the number arrives.
                            state.loading -> withStyle(number) { append(" ") }
                            left >= 0 -> {
                                withStyle(number) { append(formatDuration(left)) }
                                append(" left of today's ${formatDuration(state.goalMs)}")
                            }
                            else -> {
                                withStyle(number) { append(formatDuration(-left)) }
                                append(" over today's ${formatDuration(state.goalMs)}. You're still standing.")
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        IconButton(onClick = actions.openSettings, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = Gaps.xs, end = Gaps.xs)) {
            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = LocalScene.current.sky(footing).ink)
        }
    }
}

@Composable
private fun Facts(state: TodayState) {
    val game = LocalGameColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(Gaps.m)) {
        Fact("${state.streak}", if (state.streak == 1) "day standing" else "days standing", AppIcons.Flame, game.flame, Modifier.weight(1.15f))
        Fact("${state.lives}", if (state.lives == 1) "life" else "lives", Modifier.weight(1f)) { Hearts(state.lives, GameRules.MAX_LIVES, 15.dp) }
        Fact("${state.coins}", if (state.coins == 1L) "coin" else "coins", AppIcons.Coin, game.coin, Modifier.weight(0.85f))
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
            Cairn.daysToNextStone(state.streak)?.let { "next stone in ${plural(it, "day")}" },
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

/** Starting a focus session, or the one that's running. Stands on the ground itself, without a card. */
@Composable
fun FocusSession(state: TodayState, actions: TodayActions) {
    val session = state.session
    if (session != null) {
        var confirm by rememberSaveable { mutableStateOf(false) }
        val remaining = (session.endsAt - state.now).coerceAtLeast(0)
        val total = (session.endsAt - session.startedAt).coerceAtLeast(1)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("You're taking it back", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
                if (session.strict) Icon(AppIcons.Lock, contentDescription = "Strict", modifier = Modifier.size(20.dp))
            }
            BigNumber(formatCountdown(remaining))
            Spacer(Modifier.height(Gaps.s))
            ThinProgress(1f - remaining.toFloat() / total, LocalScene.current.cloak)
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
    Column {
        Text("Take back your time", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            if (state.distractingCount == 0) "A focus session blocks the apps you choose."
            else "Blocks ${plural(state.distractingCount, "app")} for the minutes you pick.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Gaps.m))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
            listOf(25, 45, 60, 90).forEach { m -> Pebble("$m", minutes == m, spoken = "$m minutes") { minutes = m } }
        }
        SwitchRow("Strict", "Can't be ended early. 1.5× XP.", strict) { strict = it }
        Spacer(Modifier.height(Gaps.xs))
        if (state.distractingCount == 0) {
            ActionButton("Choose your distracting apps", Modifier.fillMaxWidth(), onClick = actions.pickDistracting)
        } else {
            ActionButton("Take back $minutes minutes  ·  +${GameRules.sessionXp(minutes, strict)} XP", Modifier.fillMaxWidth()) { actions.startSession(minutes, strict) }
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

