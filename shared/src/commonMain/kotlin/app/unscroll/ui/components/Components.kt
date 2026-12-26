package app.unscroll.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.unscroll.core.formatTimeOfDay
import app.unscroll.domain.block.Schedules
import app.unscroll.platform.PlatformBridge
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.OnGround
import app.unscroll.ui.theme.headingStyle
import kotlinx.datetime.DayOfWeek

/** Null in previews and screenshot tests. */
val LocalPlatform = staticCompositionLocalOf<PlatformBridge?> { null }
val LocalIs24h = staticCompositionLocalOf { false }

@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

@Composable
fun UCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentPadding: PaddingValues = PaddingValues(Gaps.l),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = color)
    val shape = MaterialTheme.shapes.large
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, colors = colors) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** Sits closer to the cards it names than to the ones above. A button in [action] brings its own space, so that row gets no more. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = if (action == null) Gaps.l else Gaps.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = headingStyle, modifier = Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

@Composable
fun AppIcon(packageName: String, label: String, size: Dp = 40.dp) {
    val bitmap = LocalPlatform.current?.appIcon(packageName)
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size / 4)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                // Sized to the tile, like the icon it stands in for, so not affected by the system font size.
                fontSize = with(LocalDensity.current) { (size * 0.45f).toSp() },
                lineHeight = 1.em,
            )
        }
    }
}

/** A number that matters, with what it counts underneath. A row of these stands on the page itself, without cards. */
@Composable
fun Fact(value: String, label: String, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        // With a large font the label goes under the icon.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            icon()
            // Up to where the longest word still fits a third of a small phone.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.6f))) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Fact(value: String, label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) =
    Fact(value, label, modifier) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp)) }

/**
 * The message a screen is about, as large as it goes: \n decides the lines, and the longest one fills the width. Doesn't
 * grow with the system font size, since it's far larger than any text already.
 */
@Composable
fun Headline(text: String, modifier: Modifier = Modifier, max: Dp = 92.dp) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wanted = remember(text, style, constraints.maxWidth, density) {
            val reference = with(density) { 100.dp.toSp() }
            val widest = measurer.measure(text, style.copy(fontSize = reference), softWrap = false).size.width
            // A little less than fits, since glyphs don't scale perfectly.
            100.dp * (constraints.maxWidth / widest.coerceAtLeast(1).toFloat()) * 0.985f
        }
        // A very long app name wraps rather than shrink the message to nothing.
        val size = wanted.coerceIn(minOf(44.dp, max), max)
        Text(
            text,
            style = style.copy(fontSize = with(density) { size.toSp() }, lineHeight = 1.06.em),
            softWrap = wanted < size,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** A number to act on, such as a countdown. Shrinks to stay on one line, however long the time or large the font. */
@Composable
fun BigNumber(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayLarge) {
    BasicText(
        text,
        modifier = modifier,
        style = style.copy(color = LocalContentColor.current, lineHeight = 1.em),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

/** A dark card on a light page, for what the page is about. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = OnGround {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp), content = content)
    }
}

/** The one next move on a screen, in the colour of the hero's cloak. */
@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val scene = LocalScene.current
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = scene.cloak, contentColor = scene.onCloak),
        modifier = modifier.heightIn(min = 56.dp),
    ) { Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/**
 * A tab: a scene at the top, and below it the ground you stand on.
 *
 * @param lightHeader whether the top of the header needs a light clock and battery.
 */
@Composable
fun GroundPage(lightHeader: Boolean, header: @Composable () -> Unit, content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Once the sky has scrolled away, the clock and battery stand on the ground.
    val skyGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    SystemBars(lightStatus = lightHeader || skyGone)
    OnGround {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = Gaps.xl)) {
                item { header() }
                content()
            }
            if (skyGone) Box(Modifier.fillMaxWidth().height(statusBar).background(MaterialTheme.colorScheme.background))
        }
    }
}

/** One thing on a [GroundPage], with the space above it. */
fun LazyListScope.section(key: Any? = null, gap: Dp = Gaps.m, content: @Composable () -> Unit) =
    item(key) { Column(Modifier.padding(horizontal = Gaps.screen).padding(top = gap)) { content() } }

@Composable
fun Hearts(lives: Int, max: Int, size: Dp = 18.dp) {
    val game = LocalGameColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(max) { i ->
            Icon(
                AppIcons.Heart,
                contentDescription = null,
                tint = if (i < lives) game.heart else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(size),
            )
        }
    }
}

@Composable
fun ThinProgress(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        drawStopIndicator = {},
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Gaps.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(Gaps.s))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Steps for Android 13+ "restricted settings", shown in onboarding and Settings. */
const val ALLOW_RESTRICTED_SETTINGS_STEPS =
    "Open App info, tap ⋮ in the top corner, choose \"Allow restricted settings\", then try again."

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        // One control for screen readers: "title, subtitle, switch, on". The height is what the switch's touch target gave it.
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp).padding(vertical = Gaps.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(Gaps.m))
        }
        Column(Modifier.weight(1f).padding(end = Gaps.m)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** [inset] is the space left and right of the text. Use it in a card without its own padding, so a tap lights up the full width. */
@Composable
fun ValueRow(title: String, value: String, subtitle: String? = null, inset: Dp = 0.dp, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .padding(horizontal = inset, vertical = Gaps.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Gaps.m)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A setting with a [Stepper]: what it's for on the left, the buttons on the right. */
@Composable
fun StepperRow(title: String, subtitle: String? = null, stepper: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Gaps.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Gaps.s)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        stepper()
    }
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, step: Int = 1, format: (Int) -> String = { it.toString() }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange((value - step).coerceIn(range)) }, enabled = value > range.first) {
            Icon(AppIcons.Minus, contentDescription = "Less")
        }
        Text(format(value), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(76.dp), maxLines = 1, textAlign = TextAlign.Center)
        FilledTonalIconButton(onClick = { onChange((value + step).coerceIn(range)) }, enabled = value < range.last) {
            Icon(Icons.Default.Add, contentDescription = "More")
        }
    }
}

/** One of a few short choices that share a row equally. */
@Composable
fun RowScope.Pebble(label: String, selected: Boolean, spoken: String = label, role: Role = Role.RadioButton, height: Dp = 54.dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.weight(1f).height(height).clip(CircleShape)
            .background(if (selected) scheme.inverseSurface else scheme.surfaceContainerHigh)
            .selectable(selected, role = role, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = headingStyle,
            color = if (selected) scheme.inverseOnSurface else scheme.onSurface,
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = spoken },
        )
    }
}

@Composable
fun DayChips(mask: Int, onChange: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Gaps.xs)) {
        DayOfWeek.entries.forEach { d ->
            val full = d.name.lowercase().replaceFirstChar { it.uppercase() }
            Pebble(d.name.take(1), Schedules.isDayOn(mask, d), spoken = full, role = Role.Checkbox, height = 48.dp) {
                onChange(mask xor Schedules.dayBit(d))
            }
        }
    }
}

@Composable
fun TimeField(label: String, minuteOfDay: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val is24h = LocalIs24h.current
    ValueRow(label, formatTimeOfDay(minuteOfDay, is24h), onClick = { open = true })
    if (open) {
        val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, is24h)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onChange(state.hour * 60 + state.minute); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = state) } },
        )
    }
}

@Composable
fun Banner(text: String, actionLabel: String?, onAction: () -> Unit, tone: Color = MaterialTheme.colorScheme.tertiaryContainer) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(tone).padding(horizontal = Gaps.l, vertical = Gaps.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** Black or white, whichever reads better on [background] (at least 4.5:1 for any opaque colour). */
fun readableOn(background: Color): Color {
    val l = background.luminance()
    return if ((l + 0.05f) / 0.05f >= 1.05f / (l + 0.05f)) Color.Black else Color.White
}

/** Centred spinner under a normal top bar, for screens whose data hasn't loaded yet. */
@Composable
fun LoadingScreen(title: String, onBack: (() -> Unit)? = null) {
    ScreenScaffold(title = title, onBack = onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        // The raw tone is too light on its own tint (2.2:1 for coin); 60% toward onSurface clears 4.5:1 in both themes.
        color = lerp(color, MaterialTheme.colorScheme.onSurface, 0.6f),
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
