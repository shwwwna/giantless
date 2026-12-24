package app.unscroll.ui.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.unscroll.AppGraph
import app.unscroll.core.formatDuration
import app.unscroll.core.prev
import app.unscroll.core.today
import app.unscroll.platform.InstalledApp
import app.unscroll.ui.components.AppIcon
import app.unscroll.ui.components.EmptyState
import app.unscroll.ui.components.ScreenScaffold
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.Gaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Package names of popular feeds, pre-selected as distracting during onboarding when installed. */
val KnownDistractingApps = setOf(
    "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube",
    "com.facebook.katana", "com.twitter.android", "com.snapchat.android", "com.reddit.frontpage",
    "com.pinterest", "tv.twitch.android.app", "com.facebook.orca", "com.tumblr", "com.bereal.ft",
    "com.instagram.barcelona", "com.linkedin.android", "com.netflix.mediaclient", "com.discord",
)

data class PickerApp(val packageName: String, val label: String, val recentMs: Long)

/** Installed apps with recent usage (today + yesterday), most used first. */
suspend fun loadPickerApps(graph: AppGraph): List<PickerApp> = withContext(Dispatchers.Default) {
    val apps = graph.platform.installedApps()
    val today = graph.clock.today()
    val usage = runCatching {
        val a = graph.usage.usageForDay(today).perAppMs
        val b = graph.usage.usageForDay(today.prev()).perAppMs
        (a.keys + b.keys).associateWith { (a[it] ?: 0L) + (b[it] ?: 0L) }
    }.getOrDefault(emptyMap())
    apps.map { PickerApp(it.packageName, it.label, usage[it.packageName] ?: 0L) }
        .sortedWith(compareByDescending<PickerApp> { it.recentMs }.thenBy { it.label.lowercase() })
}

@Composable
fun AppMultiPicker(
    graph: AppGraph,
    title: String,
    initial: Set<String>,
    onBack: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    var apps by remember { mutableStateOf<List<PickerApp>?>(null) }
    var selected by rememberSaveable { mutableStateOf(initial.toList()) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = loadPickerApps(graph) }
    ScreenScaffold(
        title = title,
        onBack = onBack,
        actions = {
            TextButton(onClick = {
                val all = apps.orEmpty().associateBy { it.packageName }
                onSave(selected.associateWith { all[it]?.label ?: graph.platform.appLabel(it) })
            }) { Text("Save (${selected.size})") }
        },
    ) { padding ->
        AppList(
            apps = apps,
            query = query,
            onQuery = { query = it },
            modifier = Modifier.padding(padding),
            trailing = { app ->
                Checkbox(checked = app.packageName in selected, onCheckedChange = null)
            },
            isSelected = { it.packageName in selected },
            onClick = { app ->
                selected = if (app.packageName in selected) selected - app.packageName else selected + app.packageName
            },
        )
    }
}

@Composable
fun AppSinglePicker(graph: AppGraph, title: String, exclude: Set<String>, onBack: () -> Unit, onPick: (InstalledApp) -> Unit) {
    var apps by remember { mutableStateOf<List<PickerApp>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = loadPickerApps(graph).filter { it.packageName !in exclude } }
    ScreenScaffold(title = title, onBack = onBack) { padding ->
        AppList(
            apps = apps,
            query = query,
            onQuery = { query = it },
            modifier = Modifier.padding(padding),
            trailing = {},
            onClick = { onPick(InstalledApp(it.packageName, it.label)) },
        )
    }
}

@Composable
private fun AppList(
    apps: List<PickerApp>?,
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier,
    trailing: @Composable (PickerApp) -> Unit,
    /** Set when several apps can be chosen, so screen readers say which ones are. */
    isSelected: ((PickerApp) -> Boolean)? = null,
    onClick: (PickerApp) -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search apps") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Gaps.screen, vertical = Gaps.s),
        )
        if (apps == null) {
            Row(Modifier.fillMaxWidth().padding(Gaps.xl), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            return
        }
        val filtered = if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) || it.packageName.contains(query, true) }
        if (filtered.isEmpty() && query.isNotBlank()) {
            EmptyState(AppIcons.Apps, "No apps match \"${query.trim()}\"", "Try part of the app's name.")
            return
        }
        LazyColumn(contentPadding = PaddingValues(bottom = Gaps.xl)) {
            items(filtered, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().then(
                        if (isSelected == null) Modifier.clickable { onClick(app) }
                        else Modifier.toggleable(isSelected(app), role = Role.Checkbox) { onClick(app) },
                    ).padding(horizontal = Gaps.screen, vertical = Gaps.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.packageName, app.label, 40.dp)
                    Spacer(Modifier.width(Gaps.m))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (app.recentMs > 0) "${formatDuration(app.recentMs)} in the last 2 days" else app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    trailing(app)
                }
            }
        }
    }
}
