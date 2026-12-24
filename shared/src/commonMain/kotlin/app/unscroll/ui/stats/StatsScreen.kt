package app.unscroll.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatDuration
import app.unscroll.domain.game.DayStatus
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.StatPill
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.readableOn
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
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
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val sessionsThisWeek: Int = 0,
    val focusMinutesThisWeek: Int = 0,
    val calendar: List<CalendarCell> = emptyList(),
)

@Composable
fun StatsScreen(state: StatsState, onSelect: (Int) -> Unit) {
    val game = LocalGameColors.current
    val hasData = state.bars.any { it.ms > 0 }
    ScreenScaffold(title = "Stats") { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            item {
                // Narrow side padding so seven bars stay at least 44dp wide on a 360dp phone.
                UCard(contentPadding = PaddingValues(horizontal = Gaps.s, vertical = Gaps.l)) {
                    Column(Modifier.padding(horizontal = Gaps.s)) {
                        Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                        when {
                            state.loading -> Row(Modifier.padding(top = Gaps.m), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(Gaps.s))
                                Text("Loading your week…", style = MaterialTheme.typography.bodyMedium)
                            }
                            state.error -> Text(
                                "Couldn't read your screen time. Giantless tries again every minute.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = Gaps.s),
                            )
                            hasData -> WeekSummary(state)
                        }
                    }
                    if (!state.loading && !state.error) {
                        if (hasData) {
                            Spacer(Modifier.height(Gaps.m))
                            BarChart(state.bars, state.selected, onSelect)
                        } else {
                            EmptyState(
                                AppIcons.BarChart,
                                "No screen time yet",
                                "This fills in as you use your phone. Each day is scored after midnight.",
                            )
                        }
                    }
                }
            }
            if (hasData) state.detail?.let { d -> item { DayDetailCard(d) } }
            item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                    StatPill(AppIcons.Flame, game.flame, "${state.streak}", "streak", Modifier.weight(1f))
                    StatPill(AppIcons.Medal, game.coin, "${state.bestStreak}", "best streak", Modifier.weight(1f))
                    StatPill(AppIcons.Timer, MaterialTheme.colorScheme.primary, formatDuration(state.focusMinutesThisWeek * 60_000L), "${state.sessionsThisWeek} sessions", Modifier.weight(1f))
                }
            }
            item { SectionHeader("Last 5 weeks") }
            item { UCard { CalendarGrid(state.calendar) } }
        }
    }
}

@Composable
private fun WeekSummary(state: StatsState) {
    val game = LocalGameColors.current
    val avg = state.weekAvgMs ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${formatDuration(avg)} a day on average", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        val prev = state.prevWeekAvgMs
        if (prev != null && prev > 0) {
            val pct = ((avg - prev) * 100 / prev).toInt()
            val better = pct <= 0
            Text(
                if (better) "▼ ${-pct}% vs week before" else "▲ $pct% vs week before",
                style = MaterialTheme.typography.labelLarge,
                color = if (better) game.good else game.bad,
            )
        }
    }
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

@Composable
private fun BarChart(bars: List<DayBar>, selected: Int, onSelect: (Int) -> Unit) {
    if (bars.isEmpty()) return
    val game = LocalGameColors.current
    val goal = bars.maxOf { it.goalMs }
    val max = maxOf(bars.maxOf { it.ms }, goal).coerceAtLeast(1)
    val lineColor = MaterialTheme.colorScheme.outline
    Box(Modifier.fillMaxWidth().height(170.dp)) {
        Canvas(Modifier.fillMaxSize().padding(bottom = 22.dp)) {
            val y = size.height * (1f - goal.toFloat() / max)
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
        // No gaps between columns: each column is the tap target, the visible bar is 60% of it.
        Row(Modifier.fillMaxSize()) {
            bars.forEachIndexed { i, b ->
                val color = when {
                    b.isToday -> MaterialTheme.colorScheme.primary
                    b.status == DayStatus.MET -> game.good
                    b.status == DayStatus.MISSED -> game.bad
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                        .selectable(selected = i == selected, role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = b.spoken() }
                        .background(if (i == selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    val frac = (b.ms.toFloat() / max).coerceIn(0.02f, 1f)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth(0.6f).fillMaxHeight(frac).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(color))
                    }
                    Text(
                        b.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        modifier = Modifier.height(22.dp).padding(top = 4.dp).clearAndSetSemantics { },
                    )
                }
            }
        }
    }
    Text(
        "Dashed line: your daily goal",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Gaps.s),
    )
}

@Composable
private fun DayDetailCard(d: DayDetail) {
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.titleMedium)
                Text(d.statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatDuration(d.totalMs), style = MaterialTheme.typography.titleLarge)
                d.pickups?.let { Text("$it pickups", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                    DayMark.MET -> game.good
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
                    DayMark.MET -> readableOn(game.good)
                    DayMark.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Box(
                    Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(CircleShape).background(fill)
                        .let { if (ring != null) it.border(2.dp, ring, CircleShape) else it }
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
        val swatch = Modifier.size(12.dp).clip(CircleShape)
        when (mark) {
            DayMark.MET -> Box(swatch.background(game.good))
            DayMark.MISSED -> Box(swatch.border(2.dp, game.bad, CircleShape))
            DayMark.SAVED -> Icon(AppIcons.Heart, contentDescription = null, tint = game.heart, modifier = Modifier.size(12.dp))
            DayMark.NONE -> Unit
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
