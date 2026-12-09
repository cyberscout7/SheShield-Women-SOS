package com.sheshield.sos

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.sheshield.sos.core.LifecycleLogger
import com.sheshield.sos.di.AppContainer
import com.sheshield.sos.service.NotificationHelper

class SheShieldApp : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)
        // SYLLABUS: App lifecycle - logs when the whole app goes foreground/background.
        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleLogger("Process"))
    }

    /** On-demand WorkManager initialisation (default initializer removed in the manifest). */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.ERROR)
            .build()
}

/** Convenience accessor: `context.appContainer`. */
val android.content.Context.appContainer: AppContainer
    get() = (applicationContext as SheShieldApp).container
