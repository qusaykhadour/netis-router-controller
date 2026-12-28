package com.qusay.netiscontroller.platform

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class MonitoringScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: RouterPreferences,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            prefs.settings.map { it.backgroundMonitoring && (it.newDeviceNotifications || it.dailyUsageLimitMiB != null) }
                .distinctUntilChanged().collect { enabled ->
                    val manager = WorkManager.getInstance(context)
                    if (enabled) {
                        val request = PeriodicWorkRequestBuilder<MonitoringWorker>(15, TimeUnit.MINUTES)
                            .setInitialDelay(15, TimeUnit.MINUTES)
                            // The worker checks the local gateway itself: Wi-Fi need not have internet.
                            .build()
                        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
                    } else {
                        manager.cancelUniqueWork(WORK_NAME)
                    }
                }
        }
    }

    private companion object {
        const val WORK_NAME = "read_only_router_monitoring"
    }
}
