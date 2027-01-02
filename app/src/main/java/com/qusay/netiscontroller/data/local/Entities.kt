package com.qusay.netiscontroller.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "router_snapshots")
data class RouterSnapshotEntity(
    @PrimaryKey val key: String,
    val payload: String,
    val updatedAt: Long,
)

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val mac: String,
    val customName: String? = null,
    val category: String? = null,
    val icon: String? = null,
    val firstSeen: Long,
    val lastSeen: Long,
    val lastIp: String? = null,
    val lastHostname: String? = null,
    val lastSsid: String? = null,
    val lastConnection: String? = null,
    val lastRssi: Int? = null,
    val lastTxPackets: Long? = null,
    val lastRxPackets: Long? = null,
    val isRandomMac: Boolean = false,
    val lastSeenOnline: Long? = null,
)

@Entity(
    tableName = "device_observations",
    indices = [
        Index(value = ["mac", "ts"]),
        Index(value = ["ts"]),
    ],
)
data class DeviceObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mac: String,
    val ts: Long,
    val online: Boolean,
    val ip: String? = null,
    val rssi: Int? = null,
    val txPackets: Long? = null,
    val rxPackets: Long? = null,
    val ssid: String? = null,
)

@Entity(tableName = "usage_samples")
data class UsageSampleEntity(
    @PrimaryKey val id: Int = 1,
    val sampledAt: Long,
    val bytesPerSec: Long,
)

@Entity(tableName = "usage_buckets")
data class UsageBucketEntity(
    @PrimaryKey val bucketStart: Long,
    val secondsSampled: Long,
    val estimatedBytes: Long,
    val sampleCount: Int,
)

@Entity(tableName = "operation_history")
data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val target: String? = null,
    val currentValueMasked: String? = null,
    val newValueMasked: String? = null,
    val requestedAt: Long,
    val finishedAt: Long? = null,
    val result: String,
    val verifiedReadBack: String? = null,
    val error: String? = null,
)

@Entity(tableName = "scheduled_unblocks")
data class ScheduledUnblockEntity(
    @PrimaryKey val mac: String,
    val entryId: Int? = null,
    val commentB64: String? = null,
    val fireAt: Long,
    val state: String,
    val createdAt: Long,
)
