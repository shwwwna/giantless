package app.unscroll.android

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.format.DateFormat
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.graphics.drawable.toBitmap
import app.unscroll.platform.InstalledApp
import app.unscroll.platform.PermissionState
import app.unscroll.platform.PlatformBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class AndroidPlatformBridge(private val app: Application) : PlatformBridge {
    private val pm: PackageManager = app.packageManager
    private val _permissions = MutableStateFlow(PermissionState())
    override val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()
    override val sdkInt: Int = Build.VERSION.SDK_INT
    override val is24Hour: Boolean get() = DateFormat.is24HourFormat(app)
    override val ownPackageName: String = app.packageName
    override val appVersion: String = BuildConfig.VERSION_NAME

    /** Set by the visible activity so runtime permissions can be requested. */
    var notificationPermissionRequester: (() -> Unit)? = null

    /** Set by the visible activity: opens Android's file picker. The choice comes back through [onFilePicked]. */
    var filePicker: ((Array<String>) -> Unit)? = null
    private var pendingPick: CompletableDeferred<Uri?>? = null

    private val prefs = app.getSharedPreferences("platform", 0)
    private val icons = LruCache<String, ImageBitmap>(80)
    private val labels = HashMap<String, String>()

    /** The bank-friendly build leaves the accessibility service out completely. */
    private val guardIncluded = runCatching { pm.getServiceInfo(ComponentName(app, GuardService::class.java), 0) }.isSuccess

    override fun refreshPermissions() {
        _permissions.value = PermissionState(
            usageAccess = hasUsageAccess(),
            accessibility = isGuardEnabled(),
            overlay = Settings.canDrawOverlays(app),
            accessibilityOffered = guardIncluded,
            notifications = NotificationManagerCompat.from(app).areNotificationsEnabled(),
            batteryUnrestricted = app.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ownPackageName) == true,
            deviceAdmin = app.getSystemService(DevicePolicyManager::class.java)?.isAdminActive(AdminReceiver.component(app)) == true,
        )
        AppWatchService.sync(app, _permissions.value)
    }

    private fun hasUsageAccess(): Boolean {
        val ops = app.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ownPackageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ownPackageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            app.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    private fun isGuardEnabled(): Boolean {
        val enabled = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(app, GuardService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun start(intent: Intent): Boolean = try {
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun packageUri() = Uri.fromParts("package", ownPackageName, null)

    override fun openUsageAccessSettings() {
        start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri())) || start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    override fun openAccessibilitySettings() {
        if (Build.VERSION.SDK_INT >= 33) {
            // Opens Giantless's own page in accessibility settings where supported; falls back to the list.
            val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(app, GuardService::class.java).flattenToString())
            if (start(details)) return
        }
        start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    override fun openOverlaySettings() {
        start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri())) || start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    }

    override fun openAppInfo() {
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
    }

    override fun requestNotificationPermission() {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val requester = notificationPermissionRequester
        val askedBefore = prefs.getBoolean("notif_asked", false)
        if (!granted && requester != null && !askedBefore) {
            prefs.edit { putBoolean("notif_asked", true) }
            requester()
            return
        }
        // Already asked once (Android may not show the dialog again): open the app's notification settings.
        if (!start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ownPackageName))) openAppInfo()
    }

    override fun requestIgnoreBatteryOptimizations() {
        @Suppress("BatteryLife")
        val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$ownPackageName".toUri())
        start(ask) || start(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    override fun requestDeviceAdmin() {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(app))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, app.getString(R.string.admin_description))
        start(intent)
    }

    override fun removeDeviceAdmin() {
        runCatching { app.getSystemService(DevicePolicyManager::class.java)?.removeActiveAdmin(AdminReceiver.component(app)) }
        refreshPermissions()
    }

    override suspend fun installedApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ownPackageName }
            .map { InstalledApp(it, appLabel(it)) }
            .sortedBy { it.label.lowercase() }
    }

    override fun appIcon(packageName: String): ImageBitmap? {
        icons.get(packageName)?.let { return it }
        return try {
            pm.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap().also { icons.put(packageName, it) }
        } catch (_: Exception) {
            null
        }
    }

    override fun appLabel(packageName: String): String = synchronized(labels) {
        labels.getOrPut(packageName) {
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }

    override fun isInstalled(packageName: String): Boolean = try {
        pm.getApplicationInfo(packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun launchApp(packageName: String) {
        pm.getLaunchIntentForPackage(packageName)?.let { start(it) }
    }

    override suspend fun shareFile(fileName: String, mimeType: String, content: String) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            File(dir, fileName).apply { writeText(content) }
        }
        val uri = FileProvider.getUriForFile(app, "$ownPackageName.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, fileName)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(Intent.createChooser(send, "Export Giantless data"))
    }

    override suspend fun pickTextFile(): String? {
        val uri = withContext(Dispatchers.Main) {
            val open = filePicker ?: return@withContext null
            pendingPick?.complete(null)
            val pick = CompletableDeferred<Uri?>().also { pendingPick = it }
            // Many file managers don't know .json files, so allow anything that could be one.
            open(arrayOf("application/json", "text/*", "application/octet-stream"))
            pick.await()
        } ?: return null
        return withContext(Dispatchers.IO) { readText(uri) }
    }

    /** [uri] is null if the user went back without choosing. */
    fun onFilePicked(uri: Uri?) {
        pendingPick?.complete(uri)
        pendingPick = null
    }

    private fun readText(uri: Uri): String {
        val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        return input.use {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_FILE_BYTES) throw IOException("File is too large")
            }
            out.toString("UTF-8")
        }
    }

    private companion object {
        /** Far more than years of history take up; stops a wrongly chosen video from filling the memory. */
        const val MAX_FILE_BYTES = 32 * 1024 * 1024
    }
}
