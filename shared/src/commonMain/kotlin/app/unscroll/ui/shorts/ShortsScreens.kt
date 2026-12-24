package app.unscroll.ui.shorts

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.AppGraph
import app.unscroll.core.plural
import app.unscroll.data.ShortsRuleEntity
import app.unscroll.domain.shorts.ShortsMatchKind
import app.unscroll.domain.shorts.ShortsMatcher
import app.unscroll.domain.shorts.ShortsTarget
import app.unscroll.platform.CaptureResult
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.Banner
import app.unscroll.ui.components.ConfirmDialog
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.Pill
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.components.SectionHeader
import app.unscroll.ui.components.SwitchRow
import app.unscroll.ui.components.UCard
import app.unscroll.ui.components.launch
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import app.unscroll.ui.theme.LocalGameColors

val TikTokPackages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")

data class TargetUi(val target: ShortsTarget, val installed: Boolean, val enabled: Boolean, val ruleCount: Int)

data class ShortsState(
    val masterOn: Boolean = true,
    val accessibilityOn: Boolean = true,
    val targets: List<TargetUi> = emptyList(),
    val tiktokInstalled: Boolean = false,
    val tiktokBlocked: Boolean = false,
    val rules: List<ShortsRuleEntity> = emptyList(),
    val captureArmed: Boolean = false,
    val lastCapture: CaptureResult? = null,
    val blockedToday: Int = 0,
)

data class ShortsActions(
    val back: () -> Unit = {},
    val setMaster: (Boolean) -> Unit = {},
    val setTarget: (ShortsTarget, Boolean) -> Unit = { _, _ -> },
    val setTikTok: (Boolean) -> Unit = {},
    val toggleRule: (ShortsRuleEntity, Boolean) -> Unit = { _, _ -> },
    val editRule: (Long) -> Unit = {},
    val addRule: () -> Unit = {},
    val resetRules: () -> Unit = {},
    val startCapture: () -> Unit = {},
    val stopCapture: () -> Unit = {},
    val reviewCapture: () -> Unit = {},
    val fixAccessibility: () -> Unit = {},
)

@Composable
fun ShortsScreen(state: ShortsState, actions: ShortsActions) {
    val game = LocalGameColors.current
    var confirmReset by remember { mutableStateOf(false) }
    ScreenScaffold(title = "Shorts & Reels", onBack = actions.back) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            if (!state.accessibilityOn) item { Banner("Needs the Giantless accessibility service to see what's on screen.", "Turn on", actions.fixAccessibility) }
            item {
                UCard(color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Video, contentDescription = null, tint = game.xp, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(Gaps.m))
                        Column(Modifier.weight(1f)) {
                            Text("Block short videos", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                "Giantless backs out of Shorts and Reels the moment they open. The rest of each app keeps working." +
                                    if (state.blockedToday > 0) " Dodged today: ${state.blockedToday}." else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Switch(checked = state.masterOn, onCheckedChange = actions.setMaster, modifier = Modifier.semantics { contentDescription = "Block short videos" })
                    }
                }
            }
            item {
                UCard {
                    state.targets.forEachIndexed { i, t ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                        Row(Modifier.padding(vertical = Gaps.xs), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(t.target.packageName, t.target.title, 36.dp)
                            Spacer(Modifier.width(Gaps.m))
                            Column(Modifier.weight(1f)) {
                                Text(t.target.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (t.installed) "${t.target.subtitle} · ${plural(t.ruleCount, "rule")}" else "Not installed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = t.enabled && state.masterOn, enabled = state.masterOn, onCheckedChange = { actions.setTarget(t.target, it) }, modifier = Modifier.semantics { contentDescription = t.target.title })
                        }
                    }
                    if (state.tiktokInstalled) {
                        HorizontalDivider(Modifier.padding(vertical = Gaps.xs))
                        Row(Modifier.padding(vertical = Gaps.xs), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(TikTokPackages.first(), "TikTok", 36.dp)
                            Spacer(Modifier.width(Gaps.m))
                            Column(Modifier.weight(1f)) {
                                Text("TikTok", style = MaterialTheme.typography.bodyLarge)
                                Text("It's all short video, so the whole app is blocked", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = state.tiktokBlocked, onCheckedChange = actions.setTikTok, modifier = Modifier.semantics { contentDescription = "TikTok" })
                        }
                    }
                }
            }
            item {
                SectionHeader("Teach Giantless a screen")
                UCard {
                    if (state.captureArmed) {
                        Text("Capture is on", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Open the app and go to the screen you want blocked. Tap the floating \"Capture\" button there, then come back.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(Gaps.s))
                        OutlinedButton(onClick = actions.stopCapture) { Text("Cancel capture") }
                    } else {
                        Text(
                            "Apps change their screens with updates. If a Shorts or Reels screen slips through, capture it and pick what identifies it.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(Gaps.s))
                        Row(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                            Button(onClick = actions.startCapture, enabled = state.accessibilityOn) { Icon(AppIcons.Capture, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Start capture") }
                            if (state.lastCapture != null) OutlinedButton(onClick = actions.reviewCapture) { Text("Review last") }
                        }
                    }
                }
            }
            item {
                SectionHeader("Detection rules") {
                    Row {
                        TextButton(onClick = { confirmReset = true }) { Text("Reset") }
                        TextButton(onClick = actions.addRule) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text("Add") }
                    }
                }
            }
            if (state.rules.isEmpty()) {
                item { UCard { EmptyState(AppIcons.Video, "No detection rules", "Tap Reset to bring back the built-in rules, or add your own.") } }
            }
            items(state.rules, key = { it.id }) { r ->
                val target = runCatching { ShortsTarget.valueOf(r.target) }.getOrNull()
                UCard(onClick = { actions.editRule(r.id) }, contentPadding = PaddingValues(horizontal = Gaps.l, vertical = Gaps.m)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(target?.title ?: r.target, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                if (!r.builtIn) { Spacer(Modifier.width(Gaps.s)); Pill("Yours", game.xp) }
                            }
                            Text(r.pattern, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(runCatching { ShortsMatchKind.valueOf(r.kind).title }.getOrNull(), if (r.selectedOnly) "when selected" else null, r.note.ifBlank { null }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = r.enabled, onCheckedChange = { actions.toggleRule(r, it) }, modifier = Modifier.semantics { contentDescription = r.pattern })
                    }
                }
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog("Reset built-in rules?", "Restores the rules Giantless ships with. Rules you added stay.", "Reset", actions.resetRules, { confirmReset = false })
    }
}

@Composable
fun ShortsRuleEditorRoute(graph: AppGraph, id: Long, prefillPackage: String, prefillKind: String, prefillPattern: String, onDone: () -> Unit) {
    var loaded by remember { mutableStateOf(id == 0L) }
    var target by rememberSaveable { mutableStateOf(ShortsTarget.entries.firstOrNull { it.packageName == prefillPackage && it.packageName.isNotEmpty() } ?: ShortsTarget.CUSTOM) }
    var pkg by rememberSaveable { mutableStateOf(prefillPackage) }
    var kind by rememberSaveable { mutableStateOf(runCatching { ShortsMatchKind.valueOf(prefillKind) }.getOrDefault(ShortsMatchKind.VIEW_ID)) }
    var pattern by rememberSaveable { mutableStateOf(prefillPattern) }
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var enabled by rememberSaveable { mutableStateOf(true) }
    var note by rememberSaveable { mutableStateOf("") }
    var builtIn by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != 0L) {
            // Flow first-value read; rules are few.
            graph.repo.shortsRules.collect { list ->
                list.firstOrNull { it.id == id }?.let { r ->
                    target = runCatching { ShortsTarget.valueOf(r.target) }.getOrDefault(ShortsTarget.CUSTOM)
                    pkg = r.packageName; kind = runCatching { ShortsMatchKind.valueOf(r.kind) }.getOrDefault(ShortsMatchKind.VIEW_ID)
                    pattern = r.pattern; selectedOnly = r.selectedOnly; enabled = r.enabled; note = r.note; builtIn = r.builtIn
                }
                loaded = true
                return@collect
            }
        }
    }
    ScreenScaffold(
        title = if (id == 0L) "New rule" else "Edit rule",
        onBack = onDone,
        actions = {
            if (id != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        },
    ) { padding ->
        if (confirmDelete) {
            ConfirmDialog(
                "Delete this rule?",
                if (builtIn) "Tap Reset on the rules list to bring it back." else "You can't undo this.",
                "Delete",
                { graph.launch { graph.repo.deleteShortsRule(id) }; onDone() },
                { confirmDelete = false },
            )
        }
        if (!loaded) return@ScreenScaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Gaps.screen),
            verticalArrangement = Arrangement.spacedBy(Gaps.m),
        ) {
            Text("Applies to", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                ShortsTarget.entries.forEach { t ->
                    FilterChip(selected = target == t, onClick = {
                        target = t
                        if (t.packageName.isNotEmpty()) pkg = t.packageName
                    }, label = { Text(t.title) })
                }
            }
            OutlinedTextField(pkg, { pkg = it.trim() }, label = { Text("App package") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Match", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Gaps.s)) {
                ShortsMatchKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.title) }) }
            }
            OutlinedTextField(
                pattern,
                { pattern = it },
                label = { Text(if (kind == ShortsMatchKind.VIEW_ID) "View ID, e.g. reel_recycler" else "Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (kind == ShortsMatchKind.VIEW_ID && pkg.isNotBlank() && pattern.isNotBlank()) {
                Text("Matches ${ShortsMatcher.fullViewId(pkg, pattern)}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            SwitchRow("Only when selected", "For tabs: match only while this tab is the selected one", selectedOnly) { selectedOnly = it }
            SwitchRow("Enabled", null, enabled) { enabled = it }
            OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val rule = ShortsRuleEntity(
                        id = id,
                        target = target.name,
                        packageName = pkg,
                        kind = kind.name,
                        pattern = pattern.trim(),
                        selectedOnly = selectedOnly,
                        enabled = enabled,
                        builtIn = builtIn,
                        note = note.trim(),
                    )
                    graph.launch { graph.repo.saveShortsRule(rule) }
                    onDone()
                },
                enabled = pkg.isNotBlank() && pattern.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save rule") }
            Text(
                "Tip: rules act by pressing Back as soon as they match. Test a new rule by opening the screen it targets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CaptureReviewScreen(capture: CaptureResult?, dateText: (Long) -> String, onBack: () -> Unit, onUse: (pkg: String, kind: ShortsMatchKind, pattern: String) -> Unit) {
    ScreenScaffold(title = "Captured screen", onBack = onBack) { padding ->
        if (capture == null) {
            Column(Modifier.padding(padding).padding(Gaps.screen)) { Text("Nothing captured yet. Start a capture from the Shorts & Reels screen.") }
            return@ScreenScaffold
        }
        val suggestions = ShortsMatcher.suggestViewIds(capture.viewIds)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Gaps.screen, end = Gaps.screen, bottom = Gaps.xl),
            verticalArrangement = Arrangement.spacedBy(Gaps.s),
        ) {
            item {
                UCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(capture.packageName, capture.appLabel, 40.dp)
                        Spacer(Modifier.width(Gaps.m))
                        Column {
                            Text(capture.appLabel, style = MaterialTheme.typography.titleMedium)
                            Text("${capture.viewIds.size} view IDs · ${dateText(capture.at)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(Gaps.s))
                    Text(
                        "Pick something that appears only on the screen you want blocked. Names containing reel, short, clips or spotlight are listed first.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item { SectionHeader("View IDs") }
            items(suggestions) { id ->
                CaptureRow(id.substringAfter(":id/"), id) { onUse(capture.packageName, ShortsMatchKind.VIEW_ID, id.substringAfter(":id/")) }
            }
            if (capture.descriptions.isNotEmpty()) {
                item { SectionHeader("Descriptions") }
                items(capture.descriptions) { d -> CaptureRow(d, null) { onUse(capture.packageName, ShortsMatchKind.DESC_CONTAINS, d) } }
            }
        }
    }
}

@Composable
private fun CaptureRow(title: String, subtitle: String?, onUse: () -> Unit) {
    UCard(contentPadding = PaddingValues(horizontal = Gaps.l, vertical = Gaps.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onUse) { Text("Use") }
        }
    }
}
