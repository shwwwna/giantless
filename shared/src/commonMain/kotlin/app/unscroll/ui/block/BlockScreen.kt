package app.unscroll.ui.block

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatMinutes
import app.unscroll.core.formatWhen
import app.unscroll.core.plural
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.block.PauseVerse
import app.unscroll.domain.game.BreakOption
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.BigNumber
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.rememberNow
import app.unscroll.ui.components.rememberResumeKey
import app.unscroll.ui.giant.GiantPage
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalScene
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
        /** Seconds before "Open" can be tapped; null for no wait. */
        val pauseSeconds: Int? = null,
    ) : BlockUi

    data class Pause(
        override val packageName: String,
        override val appLabel: String,
        val seconds: Int,
        val opensToday: Int,
        val resistCoins: Int,
        /** Shown instead of the breathing prompt. */
        val verse: PauseVerse? = null,
    ) : BlockUi
}

data class BlockActions(
    val close: () -> Unit = {},
    val takeBreak: (BreakOption) -> Unit = {},
    val open: (intention: String) -> Unit = {},
    /** The pause is over and the user still wants the app. */
    val openAfterPause: () -> Unit = {},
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
fun BlockScreen(ui: BlockUi, zone: TimeZone, clockNow: () -> Long, actions: BlockActions, trees: Int = 0) {
    when (ui) {
        is BlockUi.Blocked -> BlockedPage(ui, zone, clockNow, actions, trees)
        is BlockUi.Intention -> IntentionPage(ui, clockNow, actions, trees)
        is BlockUi.Pause -> PausePage(ui, clockNow, actions, trees)
    }
}

/** The app this is about, then what's going on, in the sky above the giant. */
@Composable
private fun SkyText(ui: BlockUi, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = Gaps.xl, vertical = Gaps.l), verticalArrangement = Arrangement.spacedBy(Gaps.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(ui.packageName, ui.appLabel, 32.dp)
                Spacer(Modifier.width(Gaps.s))
                Text(ui.appLabel, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

/** What to do about it, on the giant. */
@Composable
private fun Choices(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = Gaps.xl, end = Gaps.xl, bottom = Gaps.l),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Gaps.s),
            content = content,
        )
    }
}

private val ButtonHeight = 54.dp

/** A choice that's fine to make, but not the one to nudge towards. Stays readable while it waits: its text counts down. */
@Composable
private fun OtherButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val ink = LocalScene.current.onPanel
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ink, disabledContentColor = ink.copy(alpha = 0.68f)),
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight),
        content = content,
    )
}

@Composable
private fun CloseButton(app: String, coins: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = ButtonHeight)) {
        Text(if (coins > 0) "Close $app  ·  +${plural(coins, "coin")}" else "Close $app", textAlign = TextAlign.Center)
    }
}

@Composable
private fun BlockedPage(ui: BlockUi.Blocked, zone: TimeZone, clockNow: () -> Long, actions: BlockActions, trees: Int) {
    val is24h = LocalIs24h.current
    val now by rememberNow(clockNow, 1_000)
    val app = ui.appLabel
    if (ui.until != null && now >= ui.until) {
        GiantPage(
            trees,
            top = {
                SkyText(ui) {
                    Text("You're free", style = MaterialTheme.typography.headlineLarge)
                    Text("The block on $app has ended.", style = MaterialTheme.typography.bodyLarge)
                }
            },
            bottom = {
                Choices {
                    Button(onClick = actions.close, modifier = Modifier.fillMaxWidth().heightIn(min = ButtonHeight)) { Text("Stay away anyway") }
                    OtherButton(actions.openApp) { Text("Open $app") }
                }
            },
        )
        return
    }
    val (title, body) = blockText(ui, ui.until?.let { formatWhen(it, now, zone, is24h) })
    // Another suggestion each time the screen comes up, but the same one while it's open.
    val nudge = rememberSaveable(ui.packageName, ui.until) { Nudges[((clockNow() / 60_000L) % Nudges.size).toInt()] }
    GiantPage(
        trees,
        top = {
            SkyText(ui) {
                Text(title, style = MaterialTheme.typography.headlineLarge)
                if (ui.until != null && ui.until - now in 1..(6 * 3_600_000L)) BigNumber(formatCountdown(ui.until - now))
                Text(body, style = MaterialTheme.typography.bodyLarge)
                Text("Instead: $nudge", style = MaterialTheme.typography.bodyLarge)
            }
        },
        bottom = {
            Choices {
                CloseButton(app, ui.resistCoins, actions.close)
                if (ui.strict) {
                    Text("Strict mode can't be skipped.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Gaps.s))
                } else if (ui.breakOptions.isNotEmpty()) {
                    ui.breakOptions.forEach { option ->
                        OtherButton({ actions.takeBreak(option) }, enabled = ui.coins >= option.cost) {
                            Text("${option.minutes}-minute break  ·  ${option.cost} coins")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Coin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Gaps.xs))
                        Text("You have ${ui.coins} ${if (ui.coins == 1L) "coin" else "coins"}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
    )
}

/** Why the app is blocked, as a title and a sentence. [until] is when it opens again, such as "9:15 PM" or "tomorrow 7:00 AM". */
internal fun blockText(ui: BlockUi.Blocked, until: String?): Pair<String, String> {
    val app = ui.appLabel
    val blocked = "$app is blocked${until?.let { " until $it" } ?: ""}."
    return when (ui.reason) {
        BlockReason.FOCUS_SESSION -> (if (ui.strict) "Strict focus session" else "You're in a focus session") to blocked
        BlockReason.SCHEDULE -> "${ui.scheduleName ?: "A schedule"} is on" to blocked
        BlockReason.DAILY_LIMIT -> "Daily limit reached" to
            "You've used your ${ui.dailyLimitMinutes?.let(::formatMinutes) ?: "time"} on $app today. It opens again tomorrow."
        BlockReason.OPENS_USED_UP -> "No opens left today" to when (ui.opensPerDay) {
            null -> "You've used your opens of $app for today. They reset tomorrow."
            1 -> "You've used your one open of $app for today. It resets tomorrow."
            else -> "You've used all ${ui.opensPerDay} opens of $app for today. They reset tomorrow."
        }
        BlockReason.ALWAYS_BLOCKED -> "$app is blocked" to "You chose to block it completely. You can change that in Focus › App limits."
        BlockReason.GOAL_REACHED -> "You've hit today's goal" to "Distracting apps stay blocked until tomorrow."
        BlockReason.STRICT_GUARD -> "Locked during strict mode" to
            "Giantless's settings stay closed until ${until ?: "strict mode ends"}."
        BlockReason.SHORTS -> "Short videos are blocked" to "The rest of $app keeps working."
    }
}

private val QuickIntentions = listOf("Reply to someone", "Look something up", "Post something", "Just bored")

@Composable
private fun IntentionPage(ui: BlockUi.Intention, clockNow: () -> Long, actions: BlockActions, trees: Int) {
    var text by rememberSaveable { mutableStateOf("") }
    val wait = secondsLeft(ui.pauseSeconds ?: 0, visibleFor(clockNow))
    GiantPage(
        trees,
        top = {
            SkyText(ui) {
                Text("Why are you opening ${ui.appLabel}?", style = MaterialTheme.typography.headlineMedium)
                val limits = buildList {
                    if (ui.opensPerDay != null && ui.opensLeft != null) add("${ui.opensLeft} of ${plural(ui.opensPerDay, "open")} left today")
                    add("${plural(ui.minutesPerOpen, "minute")} per open")
                }
                Text(limits.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.s), modifier = Modifier.fillMaxWidth()) {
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
                    Text("Bored is fine. It might pass faster without the feed.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        bottom = {
            Choices {
                Button(onClick = actions.close, modifier = Modifier.fillMaxWidth().heightIn(min = ButtonHeight)) {
                    Text(if (ui.resistCoins > 0) "Never mind  ·  +${plural(ui.resistCoins, "coin")}" else "Never mind")
                }
                OtherButton({ actions.open(text.trim()) }, enabled = text.isNotBlank() && wait == 0) {
                    Text(if (wait > 0) "Open in ${wait}s" else "Open for ${ui.minutesPerOpen} min")
                }
            }
        },
    )
}

private const val BREATHE_IN_MS = 4_000
private const val BREATH_MS = 10_000

@Composable
private fun PausePage(ui: BlockUi.Pause, clockNow: () -> Long, actions: BlockActions, trees: Int) {
    val elapsed = visibleFor(clockNow)
    val left = secondsLeft(ui.seconds, elapsed)
    val app = ui.appLabel
    val verse = ui.verse
    val breath = rememberBreath()
    GiantPage(
        trees,
        breath = { breath.value },
        top = {
            SkyText(ui) {
                if (verse != null) {
                    Text(verse.text, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 26.sp))
                    Text(verse.reference, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(
                        when {
                            left == 0 -> "Still want to open $app?"
                            elapsed % BREATH_MS < BREATHE_IN_MS -> "Breathe in"
                            else -> "Breathe out"
                        },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                }
                // Screen readers get the wait from the button below.
                if (left > 0) BigNumber("$left", Modifier.clearAndSetSemantics {})
                Text(
                    when (ui.opensToday) {
                        0 -> "Not opened yet today"
                        1 -> "Opened once today"
                        else -> "Opened ${ui.opensToday} times today"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        },
        bottom = {
            Choices {
                CloseButton(app, ui.resistCoins, actions.close)
                OtherButton(
                    actions.openAfterPause,
                    // Screen readers hear when the wait is over, not every second of it.
                    Modifier.semantics { if (left == 0) liveRegion = LiveRegionMode.Polite },
                    enabled = left == 0,
                ) {
                    Text(if (left > 0) "Open $app in ${left}s" else "Open $app")
                }
            }
        },
    )
}

/** The giant's breath, 0 to 1: in for 4 seconds and out for 6. Stays still when the system's animations are turned off. */
@Composable
private fun rememberBreath(): State<Float> = rememberInfiniteTransition().animateFloat(
    initialValue = 0f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(
        keyframes {
            durationMillis = BREATH_MS
            0f at 0 using FastOutSlowInEasing
            1f at BREATHE_IN_MS using FastOutSlowInEasing
        },
    ),
)

/** Millis since this screen last came into view, so leaving and coming back starts the wait again. */
@Composable
private fun visibleFor(clockNow: () -> Long): Long {
    val visit = rememberResumeKey()
    return key(visit) {
        val since = remember { clockNow() }
        val now by rememberNow(clockNow, 200)
        (now - since).coerceAtLeast(0)
    }
}

private fun secondsLeft(seconds: Int, elapsedMs: Long): Int = ((seconds * 1_000L - elapsedMs + 999) / 1_000).coerceAtLeast(0).toInt()
