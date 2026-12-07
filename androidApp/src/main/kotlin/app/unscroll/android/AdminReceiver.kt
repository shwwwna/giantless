package app.unscroll.android

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Device admin with no policies. While active, Android refuses to uninstall the app. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_disable_warning)

    override fun onEnabled(context: Context, intent: Intent) {
        UnscrollApplication.from(context).bridge.refreshPermissions()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        UnscrollApplication.from(context).bridge.refreshPermissions()
    }

    companion object {
        fun component(context: Context) = ComponentName(context, AdminReceiver::class.java)
    }
}
