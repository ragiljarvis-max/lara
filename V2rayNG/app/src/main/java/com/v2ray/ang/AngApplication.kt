package net.ragiljarvis.lara

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import net.ragiljarvis.lara.AppConfig.ANG_PACKAGE
import net.ragiljarvis.lara.handler.AppLocaleManager
import net.ragiljarvis.lara.handler.MmkvManager
import net.ragiljarvis.lara.handler.SettingsManager
import net.ragiljarvis.lara.ui.mobile.compose.ThemeManager

class AngApplication : Application() {
    companion object {
        lateinit var application: AngApplication
    }

    /**
     * Attaches the base context to the application.
     * @param base The base context.
     */
    override fun attachBaseContext(base: Context?) {
        // AppCompat reads the system locale from this context on Android 12 and earlier.
        super.attachBaseContext(base)
        application = this
        // Install the crash logger as early as possible (earlier than onCreate) so even a
        // very-early launch-time force-close is captured to a .txt file (no adb needed).
        CrashHandler.install(this)
    }

    private val workManagerConfiguration: Configuration = Configuration.Builder()
        .setDefaultProcessName("${ANG_PACKAGE}:bg")
        .build()

    /**
     * Initializes the application.
     */
    override fun onCreate() {
        super.onCreate()

        MmkvManager.initialize(this)

        AppLocaleManager.initialize(this)

        // Initialize WorkManager with the custom configuration
        WorkManager.initialize(this, workManagerConfiguration)

        // Ensure critical preference defaults are present in MMKV early
        SettingsManager.initApp(this)

        // Initialize theme state from MMKV
        ThemeManager.refresh()
    }
}
