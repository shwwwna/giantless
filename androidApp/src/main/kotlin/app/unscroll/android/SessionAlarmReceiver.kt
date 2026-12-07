package app.unscroll.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

/** Finishes a focus session whose time is up when the app isn't running. */
class SessionAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val graph = UnscrollApplication.from(context).graph
        graph.scope.launch {
            try {
                graph.sessions.completeDue()
            } finally {
                pending.finish()
            }
        }
    }
}
