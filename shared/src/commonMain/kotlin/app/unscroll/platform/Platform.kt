package app.unscroll.platform

import androidx.compose.ui.graphics.ImageBitmap
import app.unscroll.domain.usage.UsageSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate

data class InstalledApp(val packageName: String, val label: String)

data class PermissionState(
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
    val notifications: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val deviceAdmin: Boolean = false,
    /** "Display over other apps": enough to block apps without the accessibility service. */
    val overlay: Boolean = false,
    /** False in the bank-friendly build, which has no accessibility service. */
    val accessibilityOffered: Boolean = true,
) {
    val canBlock: Boolean get() = accessibility || overlay
    val essentialsGranted: Boolean get() = usageAccess && canBlock
}

/** Everything the shared code needs from the operating system. */
interface PlatformBridge {
    val permissions: StateFlow<PermissionState>
    val sdkInt: Int
    val is24Hour: Boolean
    val ownPackageName: String
    val appVersion: String

    fun refreshPermissions()
    fun openUsageAccessSettings()
    fun openAccessibilitySettings()
    fun openOverlaySettings()
    fun openAppInfo()
    fun requestNotificationPermission()
    fun requestIgnoreBatteryOptimizations()
    fun requestDeviceAdmin()
    fun removeDeviceAdmin()

    suspend fun installedApps(): List<InstalledApp>
    fun appIcon(packageName: String): ImageBitmap?
    fun appLabel(packageName: String): String
    fun isInstalled(packageName: String): Boolean
    fun launchApp(packageName: String)
    /** Writes [content] to a temporary file and opens the share sheet for it. */
    suspend fun shareFile(fileName: String, mimeType: String, content: String)
    /** Lets the user choose a file and returns its text, or null if they changed their mind. Throws if it can't be read. */
    suspend fun pickTextFile(): String?
}

interface UsageProvider {
    /** Usage for a whole day; for today, up to now. */
    suspend fun usageForDay(date: LocalDate): UsageSummary

    /** Packages never counted toward screen time (home screen, system UI, this app). */
    fun defaultExcluded(): Set<String>
}

/** Notifications. Every method has a no-op default so tests and previews can pass an empty object. */
interface Notifier {
    fun sessionStarted(endsAt: Long, strict: Boolean, minutes: Int) {}
    fun sessionEnded(completed: Boolean, xp: Int, coins: Int, feeText: String?, minutes: Int) {}
    fun goalWarning(usedMs: Long, goalMs: Long, reached: Boolean) {}
    fun dayResult(title: String, body: String) {}
    fun tierResult(title: String, body: String) {}
    fun jarReminder(owedText: String, recipient: String) {}
    fun captureSaved(appLabel: String) {}
}

object NoopNotifier : Notifier

data class CaptureResult(
    val packageName: String,
    val appLabel: String,
    val at: Long,
    val viewIds: List<String>,
    val descriptions: List<String>,
    val texts: List<String>,
)

/** Hand-off between the capture screen and the accessibility service. */
class CaptureController {
    private val _armed = MutableStateFlow(false)
    val armed: StateFlow<Boolean> = _armed.asStateFlow()
    private val _last = MutableStateFlow<CaptureResult?>(null)
    val last: StateFlow<CaptureResult?> = _last.asStateFlow()

    fun arm() { _armed.value = true }
    fun disarm() { _armed.value = false }
    fun submit(result: CaptureResult) {
        _last.value = result
        _armed.value = false
    }
    fun clear() { _last.value = null }
}
