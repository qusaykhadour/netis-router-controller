package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.domain.export.ExportData
import com.qusay.netiscontroller.domain.export.ExportOperationRow
import com.qusay.netiscontroller.domain.model.DashboardSnapshot
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.domain.usage.UsageAggregator
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportRepository @Inject constructor(
    private val deviceRepo: DeviceRepository,
    private val usageRepo: UsageRepository,
    private val operationDao: OperationDao,
    private val snapshotStore: RouterSnapshotStore,
    private val clock: Clock,
) {
    suspend fun collect(range: DateRange, zone: ZoneId): ExportData {
        val devices = deviceRepo.devices.first()
        val summary = usageRepo.observeSummary(range).first()
        val daily = UsageAggregator.daily(summary.buckets, range, zone)
        val operations = operationDao.getAll().map { record ->
            ExportOperationRow(
                requestedAt = record.requestedAt,
                type = record.type,
                target = record.target,
                maskedNewValue = record.newValueMasked,
                result = record.result,
                verifiedReadBack = record.verifiedReadBack,
            )
        }
        val dashboard = snapshotStore.get(SnapshotKey.DASHBOARD, DashboardSnapshot.serializer())?.value
        val infoIdentity = if (dashboard?.model == null || dashboard.version == null) {
            snapshotStore.get(SnapshotKey.INFO, com.qusay.netiscontroller.data.router.RouterInfo.serializer())
                ?.value?.identity
        } else {
            null
        }
        val model = dashboard?.model ?: infoIdentity?.model
        val version = dashboard?.version ?: infoIdentity?.version
        val startDate = Instant.ofEpochMilli(range.startInclusive).atZone(zone).toLocalDate()
        val endDate = Instant.ofEpochMilli((range.endExclusive - 1).coerceAtLeast(range.startInclusive))
            .atZone(zone).toLocalDate()
        return ExportData(
            generatedAt = clock.now(),
            devices = devices,
            usageDaily = daily,
            range = range,
            rangeLabel = "$startDate – $endDate",
            operations = operations,
            routerModel = model,
            routerVersion = version,
        )
    }
}
