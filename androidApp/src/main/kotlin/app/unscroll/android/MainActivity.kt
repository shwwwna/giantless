package app.unscroll.android

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import app.unscroll.ExternalDestination
import app.unscroll.ui.UnscrollApp
import app.unscroll.ui.components.SystemBarIcons

class MainActivity : ComponentActivity() {
    private val app get() = UnscrollApplication.from(this)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        app.bridge.refreshPermissions()
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { app.bridge.onFilePicked(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindSystemBars()
        super.onCreate(savedInstanceState)
        // When Android restores the app, it passes the old intent again. Following it would leave the restored page.
        if (savedInstanceState == null) handleIntent(intent)
        val icons = SystemBarIcons()
        setContent {
            UnscrollApp(app.graph, icons)
            icons.Apply(this)
        }
    }

    override fun onResume() {
        super.onResume()
        app.bridge.notificationPermissionRequester = {
            if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        app.bridge.filePicker = { filePicker.launch(it) }
        app.bridge.refreshPermissions()
    }

    override fun onPause() {
        app.bridge.notificationPermissionRequester = null
        app.bridge.filePicker = null
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        // The goal, or which apps count toward it, may have changed.
        GoalWidget.refresh(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val dest = intent?.getStringExtra(EXTRA_DEST)?.let { runCatching { ExternalDestination.valueOf(it) }.getOrNull() } ?: return
        intent.removeExtra(EXTRA_DEST)
        app.graph.externalNav.value = dest
    }

    companion object {
        const val EXTRA_DEST = "dest"
    }
}
