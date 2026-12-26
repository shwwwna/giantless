package app.unscroll.ui.block

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.unscroll.core.formatCountdown
import app.unscroll.core.formatMinutes
import app.unscroll.core.formatWhen
import app.unscroll.core.plural
import app.unscroll.domain.block.BlockReason
import app.unscroll.domain.block.PauseVerse
import app.unscroll.domain.game.BreakOption
import app.unscroll.ui.components.ActionButton
import app.unscroll.ui.components.Headline
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.rememberNow
import app.unscroll.ui.components.rememberResumeKey
import app.unscroll.ui.scene.AppFace
import app.unscroll.ui.scene.Moment
import app.unscroll.ui.scene.ScenePage
import app.unscroll.ui.scene.rememberAppFace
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
fun BlockScreen(ui: BlockUi, zone: TimeZone, clockNow: () -> Long, actions: BlockActions) {
    when (ui) {
        is BlockUi.Blocked -> BlockedPage(ui, zone, clockNow, actions)
        is BlockUi.Intention -> IntentionPage(ui, clockNow, actions)
        is BlockUi.Pause -> PausePage(ui, clockNow, actions)
    }
}

/** The message, then what's going on, in the sky. */
@Composable
internal fun SkyText(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = Gaps.screen).padding(top = Gaps.xl), verticalArrangement = Arrangement.spacedBy(Gaps.xs), content = content)
    }
}

/** What to do about it, on the ground. */
@Composable
internal fun Choices(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = Gaps.screen).padding(top = Gaps.xs, bottom = Gaps.l),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Gaps.s),
            content = content,
        )
    }
}

private val skyStyle @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 23.sp)

/** A choice that's fine to make, but not the one to nudge towards. Stays readable while it waits: its text counts down. */
@Composable
internal fun OtherButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ink, disabledContentColor = ink.copy(alpha = 0.68f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.45f)),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        content = content,
    )
}

/** Closing the app: the move this screen is for. */
@Composable
private fun WalkAwayButton(coins: Int, onClick: () -> Unit) =
    ActionButton(if (coins > 0) "Walk away  ·  +${plural(coins, "coin")}" else "Walk away", Modifier.fillMaxWidth(), onClick = onClick)

@Composable
private fun BlockedPage(ui: BlockUi.Blocked, zone: TimeZone, clockNow: () -> Long, actions: BlockActions) {
    val is24h = LocalIs24h.current
    val now by rememberNow(clockNow, 1_000)
    val app = ui.appLabel
    val face = rememberAppFace(ui.packageName, app)
    if (ui.until != null && now >= ui.until) {
        ScenePage(
            Moment.WON,
            face = face,
            top = {
                SkyText {
                    Headline("You held\nyour ground.")
                    Text("The block on $app has ended.", style = skyStyle)
                }
            },
            bottom = {
                Choices {
                    ActionButton("Stay away anyway", Modifier.fillMaxWidth(), onClick = actions.close)
                    OtherButton(actions.openApp) { Text("Open $app") }
                }
            },
        )
        return
    }
    val (title, body) = blockText(ui, ui.until?.let { formatWhen(it, now, zone, is24h) })
    val countdown = ui.until?.minus(now)?.takeIf { it in 1..(6 * 3_600_000L) }
    // Another suggestion each time the screen comes up, but the same one while it's open.
    val nudge = rememberSaveable(ui.packageName, ui.until) { Nudges[((clockNow() / 60_000L) % Nudges.size).toInt()] }
    ScenePage(
        Moment.BIGGER,
        face = face,
        top = {
            SkyText {
                Headline(blockMessage(ui), max = 84.dp)
                Text(title, style = skyStyle, fontWeight = FontWeight.Bold)
                Text(if (countdown != null) "$body ${formatCountdown(countdown)} to go." else body, style = skyStyle)
                Text("Instead: $nudge", style = skyStyle)
            }
        },
        bottom = {
            Choices {
                WalkAwayButton(ui.resistCoins, actions.close)
                if (ui.strict) {
                    Text("Strict mode can't be skipped.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Gaps.s))
                } else if (ui.breakOptions.isNotEmpty()) {
                    ui.breakOptions.forEach { option ->
                        OtherButton({ actions.takeBreak(option) }, enabled = ui.coins >= option.cost) {
                            Text("${option.minutes}-minute break  ·  ${option.cost} coins")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Coin, contentDescription = null, tint = LocalGameColors.current.coin, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Gaps.xs))
                        Text("You have ${ui.coins} ${if (ui.coins == 1L) "coin" else "coins"}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
    )
}

/** The message on a blocked app. The app is named, so it's clear who is facing whom. */
internal fun blockMessage(ui: BlockUi.Blocked): String = when (ui.reason) {
    BlockReason.STRICT_GUARD -> "Hold\nthe line."
    BlockReason.SHORTS -> "You're\nbigger than\nthe feed."
    else -> "You're\nbigger than\n${ui.appLabel}."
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
private fun IntentionPage(ui: BlockUi.Intention, clockNow: () -> Long, actions: BlockActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val wait = secondsLeft(ui.pauseSeconds ?: 0, visibleFor(clockNow))
    ScenePage(
        Moment.BIGGER,
        face = rememberAppFace(ui.packageName, ui.appLabel),
        top = {
            SkyText {
                Headline("You decide.\nWhy ${ui.appLabel}?", max = 64.dp)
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
                WalkAwayButton(ui.resistCoins, actions.close)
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
private fun PausePage(ui: BlockUi.Pause, clockNow: () -> Long, actions: BlockActions) {
    val elapsed = visibleFor(clockNow)
    val left = secondsLeft(ui.seconds, elapsed)
    val app = ui.appLabel
    val verse = ui.verse
    val breath = rememberBreath()
    ScenePage(
        Moment.BREATHE,
        breath = { breath.value },
        top = {
            SkyText {
                if (verse != null) {
                    // Long ones stay short enough to leave the sun its place.
                    Text(verse.text, style = MaterialTheme.typography.headlineSmall)
                    Text(verse.reference, style = MaterialTheme.typography.titleMedium)
                } else {
                    Headline(if (left > 0) "Breathe.\nYou choose." else "Your move.\nYou choose.", max = 84.dp)
                }
                Text(
                    when {
                        left == 0 -> openedText(ui.opensToday)
                        elapsed % BREATH_MS < BREATHE_IN_MS -> "Breathe in"
                        else -> "Breathe out"
                    },
                    style = skyStyle,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        bottom = {
            Choices {
                WalkAwayButton(ui.resistCoins, actions.close)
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

private fun openedText(times: Int) = when (times) {
    0 -> "Not opened yet today"
    1 -> "Opened once today"
    else -> "Opened $times times today"
}

/** A focus session just ended the way it was meant to. */
@Composable
fun WonPage(minutes: Int, xp: Int, coins: Int, face: AppFace?, again: () -> Unit, done: () -> Unit) = ScenePage(
    Moment.WON,
    face = face,
    top = {
        SkyText {
            Headline("You took\nback $minutes\nminutes.")
            Text("+$xp XP and +${plural(coins, "coin")}. This giant's down.", style = skyStyle, fontWeight = FontWeight.SemiBold)
        }
    },
    bottom = {
        Choices {
            ActionButton("Take back $minutes more", Modifier.fillMaxWidth(), onClick = again)
            OtherButton(done) { Text("Done") }
        }
    },
)

/** The sun's breath, 0 to 1: in for 4 seconds and out for 6. Stays still when the system's animations are turned off. */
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
