package com.mahfazati.netiscontroller.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mahfazati.netiscontroller.data.local.BlockHistoryDao
import com.mahfazati.netiscontroller.data.local.BlockHistoryEntity
import com.mahfazati.netiscontroller.data.local.DeviceDao
import com.mahfazati.netiscontroller.data.repository.RouterRepository
import com.mahfazati.netiscontroller.data.security.SecurityManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Worker to automatically unblock a device after a scheduled duration.
 * Survives app closure and phone restarts (if scheduled with WorkManager).
 */
@HiltWorker
class UnblockWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: RouterRepository,
    private val securityManager: SecurityManager,
    private val deviceDao: DeviceDao,
    private val blockHistoryDao: BlockHistoryDao
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val macAddress = inputData.getString(KEY_MAC_ADDRESS) ?: return Result.failure()

        // Restore session if needed
        if (!repository.restoreSession()) {
            return Result.retry() // Retry later if session is lost
        }

        return try {
            val success = repository.unblockDevice(macAddress).getOrNull() ?: false
            if (success) {
                blockHistoryDao.insertHistory(
                    BlockHistoryEntity(
                        mac = macAddress,
                        action = "unblock_scheduled",
                        timestamp = System.currentTimeMillis(),
                        success = true
                    )
                )
                deviceDao.updateBlockStatus(macAddress, false, System.currentTimeMillis())
                Result.success()
            } else {
                Result.failure()
            }
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_MAC_ADDRESS = "mac_address"
        const val WORK_NAME_PREFIX = "unblock_worker_"
    }
}
