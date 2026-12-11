package net.ragiljarvis.lara.vm

import android.app.Application
import net.ragiljarvis.lara.BuildConfig
import net.ragiljarvis.lara.core.CoreNativeManager

class AboutViewModel(application: Application) : BaseViewModel(application) {

    val versionText: String by lazy {
        val libVersion = CoreNativeManager.getLibVersion()
        "v${BuildConfig.VERSION_NAME} ($libVersion)"
    }

    val appIdText: String = BuildConfig.APPLICATION_ID
}
