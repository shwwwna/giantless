package app.unscroll.ui.block

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatWhen
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.game.BreakOption
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.rememberNow
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import kotlinx.datetime.TimeZone

sealed interface BlockUi {
    val packageName: String
    val appLabel: String

    data class Blocked(
        override val packageName: String,
        override val appLabel: String,
        val reason: BlockReason,
        val until: Long?,
        val strict: Boolean,
        val scheduleName: String?,
        /** Empty when breaks aren't allowed. */
        val breakOptions: List<BreakOption>,
        val coins: Long,
        /** Coins for closing the app instead; 0 once today's cap is reached. */
        val resistCoins: Int,
        val dailyLimitMinutes: Int?,
        val opensPerDay: Int?,
    ) : BlockUi

    data class Intention(
        override val packageName: String,
        override val appLabel: String,
        val opensLeft: Int?,
        val opensPerDay: Int?,
        val minutesPerOpen: Int,
        val resistCoins: Int,
    ) : BlockUi
}

data class BlockActions(
    val close: () -> Unit = {},
    val takeBreak: (BreakOption) -> Unit = {},
    val open: (intention: String) -> Unit = {},
    /** The block has ended while this screen was showing. */
    val openApp: () -> Unit = {},
)

private val Nudges = listOf(
    "Stand up and stretch for a minute.",
    "Drink a glass of water.",
    "Look out of a window for a bit.",
    "Text someone you like, then put the phone down.",
    "Take three slow breaths.",
    "Tidy one small thing near you.",
    "Step outside for two minutes.",
)

@Composable
fun BlockScreen(ui: BlockUi, zone: TimeZone, clockNow: () -> Long, actions: BlockActions) {
    // Flat on purpose: the earlier teal gradient dropped the strict-mode line to 3:1 in dark mode (see DESIGN.md).
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Gaps.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            AppIcon(ui.packageName, ui.appLabel, 72.dp)
            when (ui) {
                is BlockUi.Blocked -> BlockedContent(ui, zone, clockNow, actions)
                is BlockUi.Intention -> IntentionContent(ui, actions)
            }
        }
    }
}

@Composable
private fun BlockedContent(ui: BlockUi.Blocked, zone: TimeZone, clockNow: () -> Long, actions: BlockActions) {
    val game = LocalGameColors.current
    val is24h = LocalIs24h.current
    val now by rememberNow(clockNow, 1_000)
    val app = ui.appLabel
    if (ui.until != null && now >= ui.until) {
        Text("You're free", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("The block on $app has ended.", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Gaps.s))
        Button(onClick = actions.openApp, modifier = Modifier.fillMaxWidth()) { Text("Open $app") }
        TextButton(onClick = actions.close) { Text("Stay away anyway") }
        return
    }
    val untilText = ui.until?.let { formatWhen(it, now, zone, is24h) }
    val (title, body) = when (ui.reason) {
        BlockReason.FOCUS_SESSION -> (if (ui.strict) "Strict focus session" else "You're in a focus session") to
            "$app is blocked${untilText?.let { " until $it" } ?: ""}."
        BlockReason.SCHEDULE -> "${ui.scheduleName ?: "A schedule"} is on" to "$app is blocked${untilText?.let { " until $it" } ?: ""}."
        BlockReason.DAILY_LIMIT -> "Daily limit reached" to
            "You've used your ${ui.dailyLimitMinutes?.let { "$it minutes" } ?: "time"} on $app today. It opens again tomorrow."
        BlockReason.OPENS_USED_UP -> "No opens left today" to
            "You've used all ${ui.opensPerDay?.let { "$it " } ?: ""}opens of $app for today. It resets tomorrow."
        BlockReason.ALWAYS_BLOCKED -> "$app is blocked" to "You chose to block it completely. You can change that in Focus › App limits."
        BlockReason.GOAL_REACHED -> "You've hit today's goal" to "Distracting apps stay blocked until tomorrow."
        BlockReason.STRICT_GUARD -> "Locked during strict mode" to
            "Unscroll's settings open again${untilText?.let { " at $it" } ?: " when strict mode ends"}."
        BlockReason.SHORTS -> "Short videos are blocked" to "The rest of $app keeps working."
    }
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    if (ui.until != null && ui.until - now in 1..(6 * 3_600_000L)) {
        Text(formatCountdown(ui.until - now), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
    }
    val nudge = Nudges[((now / 86_400_000L) % Nudges.size).toInt()]
    Text("Instead: $nudge", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Gaps.s))
    Button(onClick = actions.close, modifier = Modifier.fillMaxWidth()) {
        Text(if (ui.resistCoins > 0) "Close $app  ·  +${ui.resistCoins} coin" else "Close $app")
    }
    when {
        ui.strict -> Text("Strict mode can't be skipped.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        ui.breakOptions.isNotEmpty() -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Coin, contentDescription = null, tint = game.coin, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("You have ${ui.coins} coins", style = MaterialTheme.typography.bodyMedium)
            }
            ui.breakOptions.forEach { option ->
                OutlinedButton(onClick = { actions.takeBreak(option) }, enabled = ui.coins >= option.cost, modifier = Modifier.fillMaxWidth()) {
                    Text("${option.minutes}-minute break  ·  ${option.cost} coins")
                }
            }
        }
    }
}

private val QuickIntentions = listOf("Reply to someone", "Look something up", "Post something", "Just bored")

@Composable
private fun IntentionContent(ui: BlockUi.Intention, actions: BlockActions) {
    var text by rememberSaveable { mutableStateOf("") }
    Text("Why are you opening ${ui.appLabel}?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val limits = buildList {
        if (ui.opensPerDay != null && ui.opensLeft != null) add("${ui.opensLeft} of ${ui.opensPerDay} opens left today")
        add("${ui.minutesPerOpen} minutes per open")
    }
    Text(limits.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.s, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
        QuickIntentions.forEach { q -> FilterChip(selected = text == q, onClick = { text = q }, label = { Text(q) }) }
    }
    OutlinedTextField(
        text,
        { text = it.take(120) },
        placeholder = { Text("Or type your own") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
    if (text == "Just bored") {
        Text("Bored is fine. It might pass faster without the feed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(onClick = { actions.open(text.trim()) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text("Open for ${ui.minutesPerOpen} min")
    }
    TextButton(onClick = actions.close) { Text(if (ui.resistCoins > 0) "Never mind  ·  +${ui.resistCoins} coin" else "Never mind") }
}
