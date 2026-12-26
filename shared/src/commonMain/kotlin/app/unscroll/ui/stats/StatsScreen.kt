package app.unscroll.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatDuration
import app.unscroll.core.plural
import app.unscroll.domain.game.DayStatus
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.Fact
import app.unscroll.ui.components.GroundPage
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.readableOn
import app.unscroll.ui.components.section
import app.unscroll.ui.scene.SceneHeader
import app.unscroll.ui.scene.drawRock
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.headingStyle
import app.unscroll.ui.today.AppUsageRow

data class DayBar(val key: String, val label: String, val ms: Long, val goalMs: Long, val status: DayStatus?, val isToday: Boolean)

data class DayDetail(val title: String, val totalMs: Long, val pickups: Int?, val statusText: String, val apps: List<AppUsageRow>)

data class CalendarCell(
    val key: String,
    val dayOfMonth: Int,
    val status: DayStatus?,
    val isToday: Boolean,
    val lifeUsed: Boolean,
    /** Spoken by screen readers, e.g. "Dec 3". Falls back to [key]. */
    val dateText: String = "",
)

data class StatsState(
    val loading: Boolean = false,
    /** Reading usage failed and there is nothing to show. */
    val error: Boolean = false,
    val bars: List<DayBar> = emptyList(),
    val selected: Int = 6,
    val detail: DayDetail? = null,
    val weekAvgMs: Long? = null,
    val prevWeekAvgMs: Long? = null,
    /** Days of the last week that have screen time to count. */
    val weekDays: Int = 7,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val sessionsThisWeek: Int = 0,
    val focusMinutesThisWeek: Int = 0,
    val calendar: List<CalendarCell> = emptyList(),
)

@Composable
fun StatsScreen(state: StatsState, onSelect: (Int) -> Unit) {
    val hasData = state.bars.any { it.ms > 0 }
    GroundPage(lightHeader = LocalScene.current.ahead.ink == Color.White, header = { StatsHeader(state, hasData) }) {
        section(gap = Gaps.s) {
            when {
                state.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(Gaps.s))
                    Text("Loading your week…", style = MaterialTheme.typography.bodyMedium)
                }
                state.error -> Text(
                    "Couldn't read your screen time. Giantless tries again every minute.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                hasData -> Column { BarChart(state.bars, state.selected, onSelect) }
                else -> UCard {
                    EmptyState(
                        AppIcons.BarChart,
                        "No screen time yet",
                        "This fills in as you use your phone. Each day is scored after midnight.",
                    )
                }
            }
        }
        if (hasData) state.detail?.let { d -> section(gap = Gaps.l) { DayDetailCard(d) } }
        section(gap = Gaps.xl) {
            val colors = LocalGameColors.current
            Row(horizontalArrangement = Arrangement.spacedBy(Gaps.m)) {
                Fact("${state.streak}", if (state.streak == 1) "day standing" else "days standing", AppIcons.Flame, colors.flame, Modifier.weight(1.15f))
                Fact("${state.bestStreak}", "best run", AppIcons.Trophy, colors.coin, Modifier.weight(0.85f))
                // Not "3h 10m": the longest fact, on the narrowest phone.
                Fact("${state.focusMinutesThisWeek}", "focus min", AppIcons.Timer, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
        section(gap = Gaps.l) { SectionHeader("Last 5 weeks") }
        section(gap = Gaps.s) { UCard { CalendarGrid(state.calendar) } }
    }
}

/** The week in one message, and the numbers behind it. [days] is how many days the average is over. */
internal fun weekMessage(avgMs: Long?, previousAvgMs: Long?, days: Int = 7): Pair<String, String> {
    if (avgMs == null) return "Know your\ngiants." to "Your days show up here as you use your phone."
    val average = "${formatDuration(avgMs)} a day over the last week"
    if (previousAvgMs == null || previousAvgMs <= 0) return "${formatDuration(avgMs)}\na day." to "Your average over the last week."
    val less = (previousAvgMs - avgMs) / 60_000L * 60_000L
    return when {
        less > 0 -> "${formatDuration(less * days)}\ntaken back." to "$average, ${formatDuration(less)} less than the week before."
        less < 0 -> "Take it\nback." to "$average, ${formatDuration(-less)} more than the week before."
        else -> "Holding\nsteady." to "$average, the same as the week before."
    }
}

@Composable
private fun StatsHeader(state: StatsState, hasData: Boolean) {
    val (message, numbers) = weekMessage(state.weekAvgMs.takeIf { hasData }, state.prevWeekAvgMs, state.weekDays)
    SceneHeader(message) { Text(numbers, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) }
}

private fun DayBar.spoken(): String {
    val word = when {
        isToday -> "in progress"
        status == DayStatus.MET -> "goal met"
        status == DayStatus.MISSED -> "over goal"
        else -> "not scored"
    }
    return "$label, ${formatDuration(ms)}, $word"
}

/** What a day's rock is made of: stone for a day you held, warm for one that got away. */
@Composable
private fun rockColor(status: DayStatus?, over: Boolean): Color = when {
    status == DayStatus.MISSED || over -> LocalGameColors.current.bad
    status == DayStatus.MET -> StoneBlue
    else -> MaterialTheme.colorScheme.outlineVariant
}

private val StoneBlue = Color(0xFF6FA3CF)

/** Each day is a giant as tall as its screen time. */
@Composable
private fun BarChart(bars: List<DayBar>, selected: Int, onSelect: (Int) -> Unit) {
    if (bars.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val goal = bars.maxOf { it.goalMs }
    val max = maxOf(bars.maxOf { it.ms }, goal).coerceAtLeast(1)
    val lineColor = scheme.onSurface
    Box(
        Modifier.fillMaxWidth().height(200.dp).drawWithContent {
            drawContent()
            // The same ground and ceiling as the bars. In front of them, to show how far over a day went.
            val ground = size.height - 26.dp.toPx()
            val y = 8.dp.toPx() + (ground - 8.dp.toPx()) * (1f - goal.toFloat() / max)
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx())))
        },
    ) {
        // No gaps between columns: each column is the tap target, the visible giant a little narrower.
        Row(Modifier.fillMaxSize()) {
            bars.forEachIndexed { i, b ->
                val rock = if (b.isToday && b.ms <= b.goalMs) scheme.primary else rockColor(b.status, b.isToday)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.small)
                        .selectable(selected = i == selected, role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = b.spoken() }
                        .background(if (i == selected) scheme.surfaceContainerHigh else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                        val height = (size.height * (b.ms.toFloat() / max)).coerceAtLeast(4.dp.toPx())
                        drawRock(rock, 4.dp.toPx(), size.height - height, size.width - 8.dp.toPx())
                    }
                    Text(
                        b.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i == selected) scheme.onSurface else scheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.height(26.dp).padding(top = 5.dp).clearAndSetSemantics { },
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(Gaps.xs))
    Text("Dotted line: your daily goal", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
}

@Composable
private fun DayDetailCard(d: DayDetail) {
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.title, style = headingStyle)
                Text(d.statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatDuration(d.totalMs), style = MaterialTheme.typography.titleLarge)
                d.pickups?.let { Text(plural(it, "pickup"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (d.apps.isNotEmpty()) Spacer(Modifier.height(Gaps.m))
        d.apps.forEach { app ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, app.label, 28.dp)
                Spacer(Modifier.width(Gaps.m))
                Text(app.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatDuration(app.ms), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A small rock. */
private val DayShape = CutCornerShape(topStartPercent = 34, topEndPercent = 26, bottomEndPercent = 6, bottomStartPercent = 6)

/** How a calendar day is drawn. Each kind differs in shape as well as colour. */
private enum class DayMark { MET, MISSED, SAVED, NONE }

private fun CalendarCell.mark(): DayMark = when (status) {
    DayStatus.MET -> DayMark.MET
    DayStatus.MISSED -> if (lifeUsed) DayMark.SAVED else DayMark.MISSED
    DayStatus.NO_DATA, null -> DayMark.NONE
}

@Composable
private fun CalendarGrid(cells: List<CalendarCell>) {
    val game = LocalGameColors.current
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
            Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(Gaps.xs))
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            week.forEach { c ->
                val mark = c.mark()
                val spoken = buildString {
                    append(c.dateText.ifEmpty { c.key })
                    append(
                        when (mark) {
                            DayMark.MET -> ", goal met"
                            DayMark.MISSED -> ", over goal"
                            DayMark.SAVED -> ", over goal, saved by a life"
                            DayMark.NONE -> ""
                        },
                    )
                    if (c.isToday) append(", today")
                }
                val fill = when (mark) {
                    DayMark.MET -> StoneBlue
                    DayMark.NONE -> MaterialTheme.colorScheme.surfaceContainerHigh
                    DayMark.MISSED, DayMark.SAVED -> Color.Transparent
                }
                val ring = when {
                    mark == DayMark.MISSED -> game.bad
                    mark == DayMark.SAVED -> game.heart
                    c.isToday -> MaterialTheme.colorScheme.primary
                    else -> null
                }
                val textColor = when (mark) {
                    DayMark.MET -> readableOn(StoneBlue)
                    DayMark.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Box(
                    Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(DayShape).background(fill)
                        .let { if (ring != null) it.border(2.dp, ring, DayShape) else it }
                        .clearAndSetSemantics { contentDescription = spoken },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${c.dayOfMonth}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (c.isToday) FontWeight.Bold else null,
                            color = textColor,
                        )
                        if (mark == DayMark.SAVED) Icon(AppIcons.Heart, contentDescription = null, tint = game.heart, modifier = Modifier.size(8.dp))
                    }
                }
            }
        }
    }
    if (cells.none { it.mark() != DayMark.NONE }) {
        Spacer(Modifier.height(Gaps.s))
        Text(
            "Days show up here once they're scored, the morning after.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(Gaps.s))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Gaps.m),
        verticalArrangement = Arrangement.spacedBy(Gaps.xs),
        modifier = Modifier.clearAndSetSemantics { },
    ) {
        Legend(DayMark.MET, "Goal met")
        Legend(DayMark.SAVED, "Saved by a life")
        Legend(DayMark.MISSED, "Missed")
    }
}

@Composable
private fun Legend(mark: DayMark, label: String) {
    val game = LocalGameColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val swatch = Modifier.size(13.dp).clip(DayShape)
        when (mark) {
            DayMark.MET -> Box(swatch.background(StoneBlue))
            DayMark.MISSED -> Box(swatch.border(2.dp, game.bad, DayShape))
            DayMark.SAVED -> Icon(AppIcons.Heart, contentDescription = null, tint = game.heart, modifier = Modifier.size(12.dp))
            DayMark.NONE -> Unit
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
