package app.unscroll.ui.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.data.JarEntryEntity
import app.unscroll.data.JarReason
import app.unscroll.data.RedemptionEntity
import app.unscroll.data.RewardEntity
import app.unscroll.domain.game.GameRules
import app.unscroll.domain.game.Levels
import app.unscroll.domain.game.Tier
import app.unscroll.domain.game.TierEngine
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.Pill
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.ThinProgress
import app.unscroll.ui.components.UCard
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors

data class JarUi(
    val enabled: Boolean,
    val owedText: String,
    val owedCents: Int,
    val recipient: String,
    val perMissText: String,
    val entries: List<JarEntryEntity>,
    val format: (Int) -> String,
)

data class RewardsState(
    val coins: Long = 0,
    val xp: Long = 0,
    val tier: Tier = Tier.BRONZE,
    val rewards: List<RewardEntity> = emptyList(),
    val redemptions: List<RedemptionEntity> = emptyList(),
    val jar: JarUi? = null,
    val dateText: (Long) -> String = { "" },
)

data class RewardsActions(
    val redeem: (RewardEntity) -> Unit = {},
    val save: (RewardEntity) -> Unit = {},
    val archive: (Long) -> Unit = {},
    val markPaid: (Long) -> Unit = {},
    val markAllPaid: () -> Unit = {},
    val openStakeSettings: () -> Unit = {},
)

@Composable
fun RewardsScreen(state: RewardsState, actions: RewardsActions) {
    val game = LocalGameColors.current
    var editing by remember { mutableStateOf<RewardEntity?>(null) }
    var redeeming by remember { mutableStateOf<RewardEntity?>(null) }
    var showAllJar by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold(title = "Rewards") { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            item {
                UCard(color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Coin, contentDescription = null, tint = game.coin, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(Gaps.m))
                        Column(Modifier.weight(1f)) {
                            Text("${state.coins}", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("coins to spend", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val p = Levels.progress(state.xp)
                            Text("Level ${p.level}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("${state.tier.title} tier", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Spacer(Modifier.height(Gaps.m))
                    Text(
                        "Earn coins by meeting your daily goal, finishing focus sessions and closing a blocked app instead of opening it. " +
                            "Spend them here, or on the block screen for a ${GameRules.BREAK_OPTIONS.first().minutes}-minute break (${GameRules.BREAK_OPTIONS.first().cost} coins).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            item {
                SectionHeader("Reward shop") {
                    TextButton(onClick = { editing = RewardEntity(title = "", emoji = "🎁", cost = 100) }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add")
                    }
                }
            }
            if (state.rewards.isEmpty()) {
                item { UCard { EmptyState(AppIcons.Gift, "No rewards yet", "Add treats you want to earn, like a takeout night or a new book.") } }
            }
            items(state.rewards, key = { it.id }) { r ->
                UCard(onClick = { editing = r }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.emoji, fontSize = 30.sp)
                        Spacer(Modifier.width(Gaps.m))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleMedium)
                            Text("${r.cost} coins", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val affordable = state.coins >= r.cost
                        FilledTonalButton(onClick = { redeeming = r }, enabled = affordable) {
                            Text(if (affordable) "Redeem" else "${r.cost - state.coins} more")
                        }
                    }
                    if (state.coins < r.cost) {
                        Spacer(Modifier.height(Gaps.s))
                        ThinProgress(state.coins.toFloat() / r.cost, game.coin)
                    }
                }
            }
            state.jar?.let { jar -> item { JarCard(jar, showAllJar, { showAllJar = !showAllJar }, actions, state.dateText) } }
            if (state.redemptions.isNotEmpty()) {
                item { SectionHeader("Recently redeemed") }
                item {
                    UCard {
                        state.redemptions.take(8).forEachIndexed { i, r ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = Gaps.s))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.emoji, fontSize = 20.sp)
                                Spacer(Modifier.width(Gaps.m))
                                Text(r.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(state.dateText(r.at), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                SectionHeader("Weekly tiers")
                UCard {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.xs), verticalArrangement = Arrangement.spacedBy(Gaps.xs)) {
                        Tier.entries.forEach { t ->
                            val on = t == state.tier
                            // "(you)" marks the current tier without relying on colour.
                            Pill(if (on) "${t.title} (you)" else t.title, if (on) game.coin else MaterialTheme.colorScheme.outline)
                        }
                    }
                    Spacer(Modifier.height(Gaps.s))
                    Text(TierEngine.rulesText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    editing?.let { r ->
        RewardDialog(r, onDismiss = { editing = null }, onSave = { actions.save(it); editing = null }, onArchive = if (r.id != 0L) ({ actions.archive(r.id); editing = null }) else null)
    }
    redeeming?.let { r ->
        ConfirmDialog(
            title = "Redeem ${r.emoji} ${r.title}?",
            text = "This spends ${r.cost} coins. Enjoy it, you earned it.",
            confirmLabel = "Redeem",
            onConfirm = { actions.redeem(r) },
            onDismiss = { redeeming = null },
        )
    }
}

@Composable
private fun JarCard(jar: JarUi, showAll: Boolean, toggleAll: () -> Unit, actions: RewardsActions, dateText: (Long) -> String) {
    val game = LocalGameColors.current
    SectionHeader("Honor jar") { TextButton(onClick = actions.openStakeSettings) { Text("Settings") } }
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Savings, contentDescription = null, tint = if (jar.owedCents > 0) game.bad else game.good, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(Gaps.m))
            Column(Modifier.weight(1f)) {
                Text(if (jar.owedCents > 0) "You owe ${jar.owedText}" else "All paid up", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        !jar.enabled -> "Stakes are off."
                        jar.recipient.isNotBlank() -> "${jar.perMissText} per missed day goes to ${jar.recipient}."
                        else -> "${jar.perMissText} per missed day."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (jar.owedCents > 0) {
            Spacer(Modifier.height(Gaps.s))
            Button(onClick = actions.markAllPaid, modifier = Modifier.fillMaxWidth()) { Text("I paid it all") }
            Text(
                "Honor system: pay it yourself, then mark it paid here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val list = if (showAll) jar.entries else jar.entries.filter { !it.paid }.take(5)
        list.forEach { e ->
            HorizontalDivider(Modifier.padding(vertical = Gaps.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (e.reason == JarReason.ENDED_EARLY) "Ended a session early" else "Missed goal on ${e.date}", style = MaterialTheme.typography.bodyMedium)
                    Text(if (e.paid) "Paid ${e.paidAt?.let(dateText) ?: ""}" else "Unpaid", style = MaterialTheme.typography.bodySmall, color = if (e.paid) game.good else game.bad)
                }
                Text(jar.format(e.amountCents), style = MaterialTheme.typography.titleMedium)
                if (!e.paid) TextButton(onClick = { actions.markPaid(e.id) }) { Text("Paid") }
            }
        }
        if (jar.entries.isNotEmpty()) {
            TextButton(onClick = toggleAll) { Text(if (showAll) "Show unpaid only" else "Show history (${jar.entries.size})") }
        }
    }
}

@Composable
private fun RewardDialog(initial: RewardEntity, onDismiss: () -> Unit, onSave: (RewardEntity) -> Unit, onArchive: (() -> Unit)?) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var emoji by rememberSaveable { mutableStateOf(initial.emoji) }
    var cost by rememberSaveable { mutableStateOf(initial.cost.toString()) }
    val costInt = cost.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New reward" else "Edit reward") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gaps.s)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                    OutlinedTextField(emoji, { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.width(88.dp))
                    OutlinedTextField(title, { title = it }, label = { Text("Reward") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    cost,
                    { cost = it.filter(Char::isDigit).take(5) },
                    label = { Text("Cost in coins") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.xs)) {
                    listOf("☕", "🎮", "🍕", "🎬", "📚", "🛍️").forEach { e -> TextButton(onClick = { emoji = e }) { Text(e, fontSize = 20.sp) } }
                }
                if (onArchive != null) TextButton(onClick = onArchive) { Text("Remove from shop", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(initial.copy(title = title.trim(), emoji = emoji.ifBlank { "🎁" }, cost = costInt ?: 0)) },
                enabled = title.isNotBlank() && costInt != null && costInt > 0,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
