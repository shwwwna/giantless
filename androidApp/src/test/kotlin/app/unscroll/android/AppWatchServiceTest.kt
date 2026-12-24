package app.unscroll.android

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real service in the real application: Android kills an app whose foreground service starts wrongly. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = AppWatchServiceTest.App::class)
class AppWatchServiceTest {
    /** Robolectric skips the startup provider that normally sets up WorkManager. */
    class App : UnscrollApplication() {
        override fun onCreate() {
            WorkManager.initialize(this, Configuration.Builder().build())
            super.onCreate()
        }
    }

    private val app = ApplicationProvider.getApplicationContext<UnscrollApplication>()

    @Test fun startsInTheForegroundAndSurvivesTheScreenGoingOffAndOn() {
        // Real phones grant an app its own signature permission; Robolectric doesn't.
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val controller = Robolectric.buildService(AppWatchService::class.java).create()
        val service = controller.get()
        assertNotNull(shadowOf(service).lastForegroundNotification)
        if (Build.VERSION.SDK_INT >= 34) {
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, service.foregroundServiceType)
        }
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(shadowOf(service).isStoppedBySelf)
        // Nothing is granted in this test, so a start request must end the service instead of leaving it running.
        controller.startCommand(0, 1)
        assertTrue(shadowOf(service).isStoppedBySelf)
        controller.destroy()
    }
}
