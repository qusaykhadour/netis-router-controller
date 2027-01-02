package com.qusay.netiscontroller.platform

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.domain.notifications.reachedDailyUsageLimit
import com.qusay.netiscontroller.domain.notifications.runMonitoringCheck
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.util.Clock
import com.qusay.netiscontroller.utils.NetworkUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

@HiltWorker
class MonitoringWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val prefs: RouterPreferences,
    private val session: SessionManager,
    private val routers: RouterRepository,
    private val usage: UsageRepository,
    private val network: NetworkUtils,
    private val clock: Clock,
    private val notifier: AndroidDeviceNotifier,
    private val workGate: LiveWorkGate,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = workGate.whileLive(Result.success()) {
        val active = session.authState.value as? AuthState.LoggedIn ?: return@whileLive Result.success()
        runMonitoringCheck(
            settings = prefs.settings.first(),
            loggedIn = true,
            refreshDevices = {
                val gatewayNetwork = session.monitoringNetwork
                if (gatewayNetwork != null) {
                    routers.refreshDevicesInBackground(active) {
                        session.monitoringNetwork == gatewayNetwork && network.directGatewayNetwork(active.host) == gatewayNetwork
                    }
                }
            },
            checkDailyUsage = { limit ->
                val now = clock.now()
                val zone = ZoneId.systemDefault()
                val range = BillingCycle.lastDaysRange(now, 1, zone)
                val summary = usage.observeSummary(range).first()
                val epochDay = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
                if (session.authState.value === active && reachedDailyUsageLimit(summary, limit)) {
                    notifier.notifyDailyUsage(epochDay, limit)
                }
            },
        )
        Result.success()
    }
}
