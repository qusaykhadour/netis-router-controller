package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.DeviceDao
import com.qusay.netiscontroller.data.local.DeviceEntity
import com.qusay.netiscontroller.data.local.DeviceObservationDao
import com.qusay.netiscontroller.data.local.DeviceObservationEntity
import com.qusay.netiscontroller.di.ApplicationScope
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.DeviceStatusCalculator
import com.qusay.netiscontroller.domain.devices.DeviceSyncResult
import com.qusay.netiscontroller.domain.devices.DevicesSyncSnapshot
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.devices.MergedClient
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.domain.notifications.DeviceEventNotifier
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks known devices locally: merges router observations, keeps user metadata,
 * throttles history observations and notifies only for devices seen for the first time.
 */
@Singleton
class DeviceRepository @Inject constructor(
    private val deviceDao: DeviceDao,
    private val observationDao: DeviceObservationDao,
    private val snapshotStore: RouterSnapshotStore,
    private val clock: Clock,
    private val notifier: DeviceEventNotifier,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val devices: StateFlow<List<KnownDeviceView>> = combine(
        deviceDao.observeAll(),
        snapshotStore.observe(SnapshotKey.DEVICES, DevicesSyncSnapshot.serializer()),
    ) { entities, cached ->
        entities
            .map { toView(it, cached?.updatedAt, clock.now()) }
            .sortedWith(compareBy({ it.displayName?.lowercase() ?: "\uFFFF" }, { it.mac }))
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun observeDevice(mac: String): Flow<KnownDeviceView?> = combine(
        deviceDao.observe(mac),
        snapshotStore.observe(SnapshotKey.DEVICES, DevicesSyncSnapshot.serializer()),
    ) { entity, cached ->
        entity?.let { toView(it, cached?.updatedAt, clock.now()) }
    }

    suspend fun loadCache() {
        snapshotStore.get(SnapshotKey.DEVICES, DevicesSyncSnapshot.serializer())
    }

    suspend fun sync(merged: List<MergedClient>, now: Long = clock.now()): DeviceSyncResult {
        val newDeviceViews = mutableListOf<KnownDeviceView>()
        deviceDao.writeDeviceState {
            persistSync(merged, now, newDeviceViews)
        }
        if (newDeviceViews.isNotEmpty()) {
            notifier.notifyNewDevices(newDeviceViews)
        }
        return DeviceSyncResult(newDevices = newDeviceViews, totalKnown = deviceDao.allMacs().size)
    }

    private suspend fun persistSync(
        merged: List<MergedClient>,
        now: Long,
        newDeviceViews: MutableList<KnownDeviceView>,
    ) {
        val existingMacs = deviceDao.allMacs().toSet()
        val newMacs = merged.map { it.mac }.filter { it !in existingMacs }.toSet()

        for (item in merged) {
            val prev = deviceDao.get(item.mac)
            val entity = DeviceEntity(
                mac = item.mac,
                customName = prev?.customName,
                category = prev?.category,
                icon = prev?.icon,
                firstSeen = prev?.firstSeen ?: now,
                lastSeen = now,
                lastIp = item.ip ?: prev?.lastIp,
                lastHostname = item.hostname ?: prev?.lastHostname,
                lastSsid = item.ssid ?: prev?.lastSsid,
                lastConnection = item.connection.name,
                lastRssi = item.rssi ?: prev?.lastRssi,
                lastTxPackets = item.txPackets ?: prev?.lastTxPackets,
                lastRxPackets = item.rxPackets ?: prev?.lastRxPackets,
                isRandomMac = item.isRandomMac,
                lastSeenOnline = now,
            )
            deviceDao.upsert(entity)
            if (item.mac in newMacs) {
                newDeviceViews.add(toView(entity, now, now))
            }

            val latest = observationDao.latest(item.mac)
            if (latest == null || now - latest.ts >= OBSERVATION_INTERVAL_MS) {
                observationDao.insert(
                    DeviceObservationEntity(
                        mac = item.mac,
                        ts = now,
                        online = true,
                        ip = entity.lastIp,
                        rssi = item.rssi,
                        txPackets = item.txPackets,
                        rxPackets = item.rxPackets,
                        ssid = item.ssid,
                    ),
                )
            }
        }

        observationDao.deleteOlderThan(now - OBSERVATION_RETENTION_MS)
        snapshotStore.put(SnapshotKey.DEVICES, DevicesSyncSnapshot(merged.size), now)
    }

    suspend fun updateMetadata(mac: String, customName: String?, category: String?, icon: String?) {
        deviceDao.updateMetadata(
            mac = mac,
            name = customName?.trim()?.takeIf { it.isNotEmpty() },
            category = category?.trim()?.takeIf { it.isNotEmpty() },
            icon = icon?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    suspend fun clear() = deviceDao.writeDeviceState {
        deviceDao.clear()
        observationDao.clear()
        snapshotStore.put(SnapshotKey.DEVICES, DevicesSyncSnapshot(0), clock.now())
    }

    private fun toView(entity: DeviceEntity, lastSyncAt: Long?, at: Long): KnownDeviceView {
        val connection = entity.lastConnection?.let { name ->
            DeviceConnection.values().firstOrNull { it.name == name }
        }
        return KnownDeviceView(
            mac = entity.mac,
            displayName = entity.customName ?: entity.lastHostname,
            routerHostname = entity.lastHostname,
            customName = entity.customName,
            category = entity.category,
            icon = entity.icon,
            ip = entity.lastIp,
            connection = connection,
            ssid = entity.lastSsid,
            rssi = entity.lastRssi,
            txPackets = entity.lastTxPackets,
            rxPackets = entity.lastRxPackets,
            isRandomMac = entity.isRandomMac,
            status = DeviceStatusCalculator.status(entity.lastSeenOnline, lastSyncAt, at),
            firstSeen = entity.firstSeen,
            lastSeen = entity.lastSeen,
            lastSeenOnline = entity.lastSeenOnline,
        )
    }

    companion object {
        const val OBSERVATION_INTERVAL_MS = 300_000L
        const val OBSERVATION_RETENTION_MS = 7L * 24 * 60 * 60 * 1000
    }
}
