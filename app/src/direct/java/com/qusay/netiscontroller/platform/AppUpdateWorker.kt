package com.qusay.netiscontroller.platform

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.qusay.netiscontroller.data.internet.AppUpdates
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
internal class AppUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val updates: Lazy<AppUpdates>,
    private val workGate: LiveWorkGate,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = workGate.whileLive(Result.success()) {
        updates.get().check()
        // On a transient HTTP failure, leave the next scheduled run to WorkManager.
        Result.success()
    }
}

internal fun scheduleAppUpdateChecks(context: Context) {
    val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(24, TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("public_app_release_check", ExistingPeriodicWorkPolicy.KEEP, request)
}
