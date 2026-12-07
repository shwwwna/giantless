package app.unscroll.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.core.formatDuration
import app.unscroll.domain.game.DayStatus
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.StatPill
import app.unscroll.ui.components.UCard
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.today.AppUsageRow

data class DayBar(val key: String, val label: String, val ms: Long, val goalMs: Long, val status: DayStatus?, val isToday: Boolean)

data class DayDetail(val title: String, val totalMs: Long, val pickups: Int?, val statusText: String, val apps: List<AppUsageRow>)

data class CalendarCell(val key: String, val dayOfMonth: Int, val status: DayStatus?, val isToday: Boolean, val lifeUsed: Boolean)

data class StatsState(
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
    ScreenScaffold(title = "Stats") { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            item {
                UCard {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                    WeekSummary(state)
                    Spacer(Modifier.height(Gaps.m))
                    BarChart(state.bars, state.selected, onSelect)
                }
            }
            state.detail?.let { d -> item { DayDetailCard(d) } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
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
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
            bars.forEachIndexed { i, b ->
                val color = when {
                    b.isToday -> MaterialTheme.colorScheme.primary
                    b.status == DayStatus.MET -> game.good
                    b.status == DayStatus.MISSED -> game.bad
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).clickable { onSelect(i) }
                        .background(if (i == selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    val frac = (b.ms.toFloat() / max).coerceIn(0.02f, 1f)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth(0.6f).fillMaxHeight(frac).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(color))
                    }
                    Text(b.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.height(22.dp).padding(top = 4.dp))
                }
            }
        }
    }
    Text("Dashed line: your daily goal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
private fun CalendarGrid(cells: List<CalendarCell>) {
    val game = LocalGameColors.current
    Row(Modifier.fillMaxWidth()) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
            Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(Gaps.xs))
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            week.forEach { c ->
                val bg = when (c.status) {
                    DayStatus.MET -> game.good.copy(alpha = 0.85f)
                    DayStatus.MISSED -> if (c.lifeUsed) game.heart.copy(alpha = 0.55f) else game.bad.copy(alpha = 0.75f)
                    DayStatus.NO_DATA, null -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                    Text(
                        "${c.dayOfMonth}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (c.status == DayStatus.MET || c.status == DayStatus.MISSED) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(Gaps.s))
    Row(horizontalArrangement = Arrangement.spacedBy(Gaps.m), verticalAlignment = Alignment.CenterVertically) {
        Legend(game.good, "Goal met"); Legend(game.heart.copy(alpha = 0.55f), "Saved by a life"); Legend(game.bad.copy(alpha = 0.75f), "Missed")
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

