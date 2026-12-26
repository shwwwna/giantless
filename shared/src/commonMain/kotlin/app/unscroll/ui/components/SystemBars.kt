package app.unscroll.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the clock and the navigation buttons should be light. Skies and ground don't follow light and dark mode, so the
 * screens say what is behind the bars, and the activity applies it.
 */
class SystemBarIcons {
    private val screens = mutableStateMapOf<Any, Pair<Boolean?, Boolean?>>()
    private var order = emptyList<Any>()

    /** The most recent screen that has an opinion wins, so one that is fading out doesn't matter. Null: follow the theme. */
    val lightStatus: Boolean? get() = order.lastOrNull { screens[it]?.first != null }?.let { screens[it]?.first }
    val lightNavigation: Boolean? get() = order.lastOrNull { screens[it]?.second != null }?.let { screens[it]?.second }

    /** Read this to be told about changes. */
    val current: Pair<Boolean?, Boolean?> get() = if (screens.isEmpty()) null to null else lightStatus to lightNavigation

    internal fun set(key: Any, status: Boolean?, navigation: Boolean?) {
        if (key !in order) order = order + key
        if (screens[key] != status to navigation) screens[key] = status to navigation
    }

    internal fun remove(key: Any) {
        order = order - key
        screens.remove(key)
    }
}

/** Null in previews and screenshot tests. */
val LocalSystemBars = staticCompositionLocalOf<SystemBarIcons?> { null }

/** What this screen has behind the system bars. Null leaves it to the screen around it. */
@Composable
fun SystemBars(lightStatus: Boolean? = null, lightNavigation: Boolean? = null) {
    val style = LocalSystemBars.current ?: return
    val key = remember { Any() }
    SideEffect { style.set(key, lightStatus, lightNavigation) }
    DisposableEffect(style) { onDispose { style.remove(key) } }
}
