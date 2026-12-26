package app.unscroll.android

import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import app.unscroll.ui.components.SystemBarIcons

/** Draws behind the system bars, without the veil Android puts behind the navigation buttons: [Apply] keeps those readable. */
internal fun ComponentActivity.drawBehindSystemBars() {
    val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
}

/** Makes the clock and the navigation buttons light or dark, by what the screen says is behind them. */
@Composable
internal fun SystemBarIcons.Apply(activity: ComponentActivity) {
    val dark = isSystemInDarkTheme()
    val (status, navigation) = current
    SideEffect {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !(status ?: dark)
            isAppearanceLightNavigationBars = !(navigation ?: dark)
        }
    }
}
