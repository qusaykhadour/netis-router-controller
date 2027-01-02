package com.qusay.netiscontroller

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.di.ApplicationScope
import com.qusay.netiscontroller.platform.MonitoringScheduler
import com.qusay.netiscontroller.platform.NotificationChannels
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltAndroidApp
class NetisApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var monitoringScheduler: MonitoringScheduler

    @Inject
    lateinit var prefs: RouterPreferences

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.sync(this, AppAppearance())
        applicationScope.launch(Dispatchers.IO) {
            val appearance = try {
                prefs.settings.first().appearance
            } catch (_: IOException) {
                return@launch
            }
            NotificationChannels.sync(this@NetisApplication, appearance)
        }
        monitoringScheduler.start()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    companion object {
        const val CHANNEL_NEW_DEVICES = "new_devices"
        const val CHANNEL_DAILY_USAGE = "daily_usage"
    }
}
