package app.unscroll.ui.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.unscroll.AppGraph
import app.unscroll.core.formatMinutes
import app.unscroll.core.plural
import app.unscroll.data.AppRuleEntity
import app.unscroll.data.ScheduleEntity
import app.unscroll.data.csvToSet
import app.unscroll.domain.block.Schedules
import app.unscroll.ui.apps.AppMultiPicker
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.DayChips
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.Stepper
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.TimeField
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.launch
import app.unscroll.ui.theme.Gaps

@Composable
fun ScheduleEditorRoute(graph: AppGraph, id: Long, onDone: () -> Unit) {
    var loaded by remember { mutableStateOf(id == 0L) }
    var name by rememberSaveable { mutableStateOf("Bedtime") }
    var days by rememberSaveable { mutableIntStateOf(Schedules.EVERY_DAY) }
    var start by rememberSaveable { mutableIntStateOf(22 * 60) }
    var end by rememberSaveable { mutableIntStateOf(7 * 60) }
    var strict by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var useDistracting by rememberSaveable { mutableStateOf(true) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (id != 0L) {
            graph.repo.schedule(id)?.let { s ->
                name = s.name; days = s.daysMask; start = s.startMinute; end = s.endMinute; strict = s.strict
                val pk = csvToSet(s.packagesCsv)
                useDistracting = pk == null
                custom = pk?.toList().orEmpty()
            }
            loaded = true
        }
    }
    if (picking) {
        AppMultiPicker(graph, "Apps to block", custom.toSet(), onBack = { picking = false }) { sel ->
            custom = sel.keys.toList()
            picking = false
        }
        return
    }
    ScreenScaffold(
        title = if (id == 0L) "New schedule" else "Edit schedule",
        onBack = onDone,
        actions = {
            if (id != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        },
    ) { padding ->
        if (!loaded) return@ScreenScaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Gaps.screen),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                listOf("Bedtime" to (22 * 60 to 7 * 60), "Work" to (9 * 60 to 17 * 60), "Morning" to (6 * 60 to 9 * 60)).forEach { (label, range) ->
                    FilterChip(
                        selected = start == range.first && end == range.second,
                        onClick = { start = range.first; end = range.second; if (name.isBlank() || name in listOf("Bedtime", "Work", "Morning")) name = label },
                        label = { Text(label) },
                    )
                }
            }
            UCard {
                TimeField("Starts", start) { start = it }
                HorizontalDivider()
                TimeField("Ends", end) { end = it }
                if (start == end) Text("Same start and end blocks the whole day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else if (end < start) Text("Runs overnight into the next morning.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Gaps.s))
                DayChips(days) { days = it }
            }
            UCard {
                SwitchRow("Block my distracting apps", "Turn off to choose specific apps", useDistracting) { useDistracting = it }
                if (!useDistracting) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (custom.isEmpty()) "Choose apps" else "${plural(custom.size, "app")} chosen")
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = Gaps.s))
                // An all-day strict schedule would lock Giantless's settings for good, so strict needs a gap.
                val canBeStrict = start != end
                SwitchRow(
                    "Strict",
                    if (canBeStrict) "Can't be skipped with coins, and Giantless's settings are locked while it runs" else "Not available for all-day schedules",
                    strict && canBeStrict,
                    enabled = canBeStrict,
                ) { strict = it }
            }
            Button(
                onClick = {
                    val entity = ScheduleEntity(
                        id = id,
                        name = name.ifBlank { "Schedule" },
                        daysMask = days,
                        startMinute = start,
                        endMinute = end,
                        strict = strict && start != end,
                        enabled = true,
                        packagesCsv = if (useDistracting) "" else custom.joinToString(","),
                    )
                    graph.launch { graph.repo.saveSchedule(entity) }
                    onDone()
                },
                enabled = days != 0 && (useDistracting || custom.isNotEmpty()),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save schedule") }
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Delete schedule?", "\"$name\" will stop blocking apps.", "Delete", onConfirm = {
            graph.launch { graph.repo.deleteSchedule(id) }
            onDone()
        }, onDismiss = { confirmDelete = false })
    }
}

@Composable
fun LimitEditorRoute(graph: AppGraph, packageName: String, onDone: () -> Unit) {
    val label = remember(packageName) { graph.platform.appLabel(packageName) }
    var loaded by remember { mutableStateOf(false) }
    var always by rememberSaveable { mutableStateOf(false) }
    var dailyOn by rememberSaveable { mutableStateOf(false) }
    var daily by rememberSaveable { mutableIntStateOf(30) }
    var opensOn by rememberSaveable { mutableStateOf(false) }
    var opens by rememberSaveable { mutableIntStateOf(3) }
    var perOpen by rememberSaveable { mutableIntStateOf(10) }
    var pauseOn by rememberSaveable { mutableStateOf(false) }
    var pause by rememberSaveable { mutableIntStateOf(10) }
    LaunchedEffect(packageName) {
        graph.repo.appRule(packageName)?.let { r ->
            always = r.alwaysBlocked
            dailyOn = r.dailyLimitMinutes != null; daily = r.dailyLimitMinutes ?: 30
            opensOn = r.opensPerDay != null || r.minutesPerOpen != null
            opens = r.opensPerDay ?: 3; perOpen = r.minutesPerOpen ?: 10
            pauseOn = r.pauseSeconds != null; pause = r.pauseSeconds ?: 10
        }
        loaded = true
    }
    ScreenScaffold(title = "App limit", onBack = onDone) { padding ->
        if (!loaded) return@ScreenScaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Gaps.screen),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(packageName, label, 48.dp)
                Spacer(Modifier.width(Gaps.m))
                Column {
                    Text(label, style = MaterialTheme.typography.titleLarge)
                    Text(packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            UCard {
                SwitchRow("Pause before opening", "Take a breath first, then choose. Never blocks the app.", pauseOn, enabled = !always) { pauseOn = it }
                if (pauseOn && !always) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Stepper(pause, { pause = it }, 5..30, 5) { "$it sec" }
                    }
                }
            }
            UCard {
                SwitchRow("Block completely", "You can still buy a short break with coins", always) { always = it }
            }
            UCard {
                SwitchRow("Daily time limit", "Blocked for the rest of the day once used up", dailyOn, enabled = !always) { dailyOn = it }
                if (dailyOn && !always) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Stepper(daily, { daily = it }, 5..480, 5) { formatMinutes(it) }
                    }
                }
            }
            UCard {
                SwitchRow("Limit opens", "Ask for your intention each time, with a set number of opens per day", opensOn, enabled = !always) { opensOn = it }
                if (opensOn && !always) {
                    Text("Opens per day", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Stepper(opens, { opens = it }, 1..30) { "$it" }
                    }
                    Text("Minutes per open", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Stepper(perOpen, { perOpen = it }, 1..120) { formatMinutes(it) }
                    }
                }
            }
            Button(
                onClick = {
                    graph.launch {
                        graph.repo.updateAppRule(packageName, label) {
                            it.copy(
                                alwaysBlocked = always,
                                dailyLimitMinutes = if (dailyOn && !always) daily else null,
                                opensPerDay = if (opensOn && !always) opens else null,
                                minutesPerOpen = if (opensOn && !always) perOpen else null,
                                pauseSeconds = if (pauseOn && !always) pause else null,
                            )
                        }
                    }
                    onDone()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
            OutlinedButton(onClick = { graph.launch { graph.repo.clearLimits(packageName) }; onDone() }, modifier = Modifier.fillMaxWidth()) {
                Text("Remove all limits")
            }
        }
    }
}

fun limitSummary(r: AppRuleEntity): String = buildList {
    if (r.alwaysBlocked) add("Blocked")
    r.pauseSeconds?.let { add("$it sec pause") }
    r.dailyLimitMinutes?.let { add("${formatMinutes(it)} a day") }
    if (r.opensPerDay != null || r.minutesPerOpen != null) {
        val opens = r.opensPerDay?.let { plural(it, "open") } ?: "Unlimited opens"
        add("$opens × ${formatMinutes(r.minutesPerOpen ?: 10)}")
    }
}.joinToString(" · ")
