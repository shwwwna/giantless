package app.unscroll.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.unscroll.AppGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Current time in millis, updated every [periodMs]. */
@Composable
fun rememberNow(clockNow: () -> Long, periodMs: Long): State<Long> {
    val state = remember { mutableLongStateOf(clockNow()) }
    LaunchedEffect(periodMs) {
        while (true) {
            state.longValue = clockNow()
            delay(periodMs - (state.longValue % periodMs).coerceAtMost(periodMs - 1))
        }
    }
    return state
}

/** A counter that increases every time the screen resumes; use as a key to reload data. */
@Composable
fun rememberResumeKey(): Int {
    var key by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        key++
        onPauseOrDispose { }
    }
    return key
}

/** Runs [block] on the application scope so it finishes even if the screen closes. */
fun AppGraph.launch(block: suspend () -> Unit) {
    scope.launch { block() }
}

