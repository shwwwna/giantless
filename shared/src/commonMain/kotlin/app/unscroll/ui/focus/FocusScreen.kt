package app.unscroll.ui.focus

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.GroundPage
import app.unscroll.ui.components.Pill
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.section
import app.unscroll.ui.scene.SceneHeader
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.today.FocusSession
import app.unscroll.ui.today.TodayActions
import app.unscroll.ui.today.TodayState

data class ScheduleUi(
    val id: Long,
    val name: String,
    val daysText: String,
    val timeText: String,
    val appsText: String,
    val strict: Boolean,
    val enabled: Boolean,
    val activeNow: Boolean,
)

data class LimitUi(val packageName: String, val label: String, val summary: String)

data class FocusState(
    val session: TodayState = TodayState(),
    val distractingLabels: List<String> = emptyList(),
    val schedules: List<ScheduleUi> = emptyList(),
    val limits: List<LimitUi> = emptyList(),
    /** Null in the bank-friendly build, which can't block Shorts and Reels. */
    val shortsSummary: String? = "",
)

data class FocusActions(
    val session: TodayActions = TodayActions(),
    val editDistracting: () -> Unit = {},
    val addSchedule: () -> Unit = {},
    val editSchedule: (Long) -> Unit = {},
    val toggleSchedule: (Long, Boolean) -> Unit = { _, _ -> },
    val addLimit: () -> Unit = {},
    val editLimit: (String) -> Unit = {},
    val openShorts: () -> Unit = {},
)

@Composable
fun FocusScreen(state: FocusState, actions: FocusActions) {
    GroundPage(
        lightHeader = LocalScene.current.ahead.ink == Color.White,
        header = { SceneHeader(if (state.session.session != null) "Hold\nthe line." else "Choose your\nbattles.") { Text(if (state.session.session != null) "Your apps are blocked. Go do something good." else "Choose when the giants stay out.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) } },
    ) {
        section(gap = Gaps.s) { FocusSession(state.session, actions.session) }
        section(gap = Gaps.xl) {
            UCard(onClick = actions.editDistracting) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(Gaps.m))
                    Column(Modifier.weight(1f)) {
                        Text("Your giants (${state.distractingLabels.size})", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (state.distractingLabels.isEmpty()) "Choose the apps to block" else state.distractingLabels.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
        if (state.shortsSummary != null) section {
            UCard(onClick = actions.openShorts) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Video, contentDescription = null, tint = LocalGameColors.current.xp)
                    Spacer(Modifier.width(Gaps.m))
                    Column(Modifier.weight(1f)) {
                        Text("Shorts & Reels", style = MaterialTheme.typography.titleMedium)
                        Text(state.shortsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
        section {
            SectionHeader("Schedules") {
                TextButton(onClick = actions.addSchedule) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add") }
            }
        }
        if (state.schedules.isEmpty()) {
            section { UCard { EmptyState(AppIcons.Bedtime, "No schedules", "Block distracting apps automatically, e.g. at bedtime or during work hours.") } }
        }
        state.schedules.forEach { s -> section("s${s.id}") {
            UCard(onClick = { actions.editSchedule(s.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            if (s.strict) { Spacer(Modifier.width(Gaps.s)); Pill("Strict", MaterialTheme.colorScheme.onSurface) }
                            if (s.activeNow && s.enabled) { Spacer(Modifier.width(Gaps.s)); Pill("On now", MaterialTheme.colorScheme.primary) }
                        }
                        Text("${s.timeText} · ${s.daysText}", style = MaterialTheme.typography.bodyMedium)
                        Text(s.appsText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = s.enabled, onCheckedChange = { actions.toggleSchedule(s.id, it) }, modifier = Modifier.semantics { contentDescription = s.name })
                }
            }
        } }
        section {
            SectionHeader("App limits") {
                TextButton(onClick = actions.addLimit) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add") }
            }
        }
        if (state.limits.isEmpty()) {
            section { UCard { EmptyState(AppIcons.Hourglass, "No app limits", "Add a short pause before an app opens, give it a daily time budget or a number of opens, or block it completely.") } }
        }
        state.limits.forEach { l -> section("l${l.packageName}") {
            UCard(onClick = { actions.editLimit(l.packageName) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(l.packageName, l.label, 40.dp)
                    Spacer(Modifier.width(Gaps.m))
                    Column(Modifier.weight(1f)) {
                        Text(l.label, style = MaterialTheme.typography.titleMedium)
                        Text(l.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        } }
        section { Spacer(Modifier.height(Gaps.s)) }
    }
}
