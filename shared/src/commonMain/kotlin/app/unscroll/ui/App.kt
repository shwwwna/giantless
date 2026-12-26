package app.unscroll.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.unscroll.AppGraph
import app.unscroll.ExternalDestination
import app.unscroll.data.SettingsEntity
import app.unscroll.ui.components.LocalIs24h
import app.unscroll.ui.components.LocalPlatform
import app.unscroll.ui.components.LocalSystemBars
import app.unscroll.ui.components.SystemBarIcons
import app.unscroll.ui.components.SystemBars
import app.unscroll.ui.focus.LimitEditorRoute
import app.unscroll.ui.focus.ScheduleEditorRoute
import app.unscroll.ui.onboarding.OnboardingRoute
import app.unscroll.ui.shorts.ShortsRuleEditorRoute
import app.unscroll.ui.theme.AppIcons
import app.unscroll.ui.theme.LocalScene
import app.unscroll.ui.theme.OnGround
import app.unscroll.ui.theme.UnscrollTheme
import kotlinx.serialization.Serializable

@Serializable object TodayDest
@Serializable object FocusDest
@Serializable object StatsDest
@Serializable object RewardsDest
@Serializable object SettingsDest
@Serializable object ShortsDest
@Serializable data class ShortsRuleDest(val id: Long = 0, val pkg: String = "", val kind: String = "", val pattern: String = "")
@Serializable object CaptureReviewDest
@Serializable data class ScheduleDest(val id: Long = 0)
@Serializable data class LimitDest(val pkg: String)
@Serializable object LimitPickDest
@Serializable object DistractingDest
@Serializable object ExcludedDest

private data class Tab(val route: Any, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    Tab(TodayDest, "Today", AppIcons.Today),
    Tab(FocusDest, "Focus", AppIcons.Shield),
    Tab(StatsDest, "Stats", AppIcons.Insights),
    Tab(RewardsDest, "Rewards", AppIcons.Gift),
)

/** Root of the app UI: onboarding until it's done, then the tabbed app. */
@Composable
fun UnscrollApp(graph: AppGraph, bars: SystemBarIcons? = null) {
    val settings: SettingsEntity? by graph.repo.settings.collectAsState(initial = null)
    UnscrollTheme {
        CompositionLocalProvider(LocalPlatform provides graph.platform, LocalIs24h provides graph.platform.is24Hour, LocalSystemBars provides bars) {
            val s = settings
            when {
                s == null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                !s.onboardingDone -> OnboardingRoute(graph)
                else -> MainNav(graph)
            }
        }
    }
}

/** Shows why an action is unavailable while strict mode runs. */
class LockedNotice {
    var message by mutableStateOf<String?>(null)
}

@Composable
private fun MainNav(graph: AppGraph) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val showBar = Tabs.any { dest?.hasRoute(it.route::class) == true }
    val locked = remember { LockedNotice() }
    ForegroundChores(graph)
    // The tab bar is the ground in both modes. Other pages follow the theme.
    if (showBar) SystemBars(lightNavigation = true)

    LaunchedEffect(Unit) {
        graph.externalNav.collect { d ->
            when (d) {
                null -> return@collect
                ExternalDestination.CAPTURE_REVIEW -> nav.navigate(CaptureReviewDest) { launchSingleTop = true }
                ExternalDestination.FOCUS -> nav.switchTab(FocusDest)
                ExternalDestination.REWARDS -> nav.switchTab(RewardsDest)
                // Not switchTab: that brings back a page left open on top of Today, such as Settings.
                ExternalDestination.TODAY -> nav.popBackStack(TodayDest, inclusive = false)
            }
            graph.externalNav.value = null
        }
    }

    val won by graph.sessions.won.collectAsState()
    Scaffold(
        // The win covers all of this, for screen readers too.
        modifier = if (won != null) Modifier.clearAndSetSemantics { } else Modifier,
        bottomBar = {
            if (showBar) {
                OnGround { NavigationBar(containerColor = LocalScene.current.bar) {
                    Tabs.forEach { t ->
                        NavigationBarItem(
                            selected = dest?.hasRoute(t.route::class) == true,
                            onClick = { nav.switchTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = LocalScene.current.cloak,
                                selectedIconColor = LocalScene.current.onCloak,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                } }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { outer ->
        NavHost(
            navController = nav,
            startDestination = TodayDest,
            modifier = Modifier.padding(outer).consumeWindowInsets(outer),
            enterTransition = { fadeIn(tween(160)) },
            exitTransition = { fadeOut(tween(160)) },
        ) {
            val back: () -> Unit = { nav.popBackStack() }
            composable<TodayDest> { TodayRoute(graph, nav) }
            composable<FocusDest> { FocusRoute(graph, nav, locked) }
            composable<StatsDest> { StatsRoute(graph) }
            composable<RewardsDest> { RewardsRoute(graph, nav) }
            composable<SettingsDest> { SettingsRoute(graph, nav, locked) }
            composable<ShortsDest> { ShortsRoute(graph, nav, locked) }
            composable<ShortsRuleDest> {
                val r = it.toRoute<ShortsRuleDest>()
                ShortsRuleEditorRoute(graph, r.id, r.pkg, r.kind, r.pattern, onDone = back)
            }
            composable<CaptureReviewDest> { CaptureReviewRoute(graph, nav) }
            composable<ScheduleDest> { ScheduleEditorRoute(graph, it.toRoute<ScheduleDest>().id, onDone = back) }
            composable<LimitDest> { LimitEditorRoute(graph, it.toRoute<LimitDest>().pkg, onDone = back) }
            composable<LimitPickDest> { LimitPickRoute(graph, nav) }
            composable<DistractingDest> { DistractingRoute(graph, nav) }
            composable<ExcludedDest> { ExcludedRoute(graph, nav) }
        }
    }

    won?.let { WonRoute(graph, it) }

    locked.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { locked.message = null },
            confirmButton = { TextButton(onClick = { locked.message = null }) { Text("OK") } },
            icon = { Icon(AppIcons.Lock, contentDescription = null) },
            title = { Text("Locked during strict mode") },
            text = { Text(msg) },
        )
    }
}

internal fun NavController.switchTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
