package com.qusay.netiscontroller.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

const val MIGRATION_1_2_VERSION = 2
const val MIGRATION_2_3_VERSION = 3

/**
 * Explicit v1 -> v2 migration.
 * - Rebuilds `devices` with the new safe columns and keeps user metadata.
 * - Drops legacy virtual tables (usage_history, block_history, learn_mode_logs).
 * - Creates all new tables with SQL matching the Room schema.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `devices_new` (" +
                "`mac` TEXT NOT NULL, " +
                "`customName` TEXT, " +
                "`category` TEXT, " +
                "`icon` TEXT, " +
                "`firstSeen` INTEGER NOT NULL, " +
                "`lastSeen` INTEGER NOT NULL, " +
                "`lastIp` TEXT, " +
                "`lastHostname` TEXT, " +
                "`lastSsid` TEXT, " +
                "`lastConnection` TEXT, " +
                "`lastRssi` INTEGER, " +
                "`lastTxPackets` INTEGER, " +
                "`lastRxPackets` INTEGER, " +
                "`isRandomMac` INTEGER NOT NULL, " +
                "`lastSeenOnline` INTEGER, " +
                "PRIMARY KEY(`mac`))"
        )
        db.execSQL(
            "INSERT INTO `devices_new` (`mac`, `customName`, `category`, `icon`, `firstSeen`, `lastSeen`, `isRandomMac`, `lastSeenOnline`) " +
                "SELECT `mac`, `customName`, `category`, NULL, `firstSeen`, `lastSeen`, 0, NULL FROM `devices`"
        )
        db.execSQL("DROP TABLE `devices`")
        db.execSQL("ALTER TABLE `devices_new` RENAME TO `devices`")

        db.execSQL("DROP TABLE IF EXISTS `usage_history`")
        db.execSQL("DROP TABLE IF EXISTS `block_history`")
        db.execSQL("DROP TABLE IF EXISTS `learn_mode_logs`")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `router_snapshots` (" +
                "`key` TEXT NOT NULL, " +
                "`payload` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`key`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `device_observations` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`mac` TEXT NOT NULL, " +
                "`ts` INTEGER NOT NULL, " +
                "`online` INTEGER NOT NULL, " +
                "`ip` TEXT, " +
                "`rssi` INTEGER, " +
                "`txPackets` INTEGER, " +
                "`rxPackets` INTEGER, " +
                "`ssid` TEXT)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `usage_samples` (" +
                "`id` INTEGER NOT NULL, " +
                "`sampledAt` INTEGER NOT NULL, " +
                "`bytesPerSec` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `usage_buckets` (" +
                "`bucketStart` INTEGER NOT NULL, " +
                "`secondsSampled` INTEGER NOT NULL, " +
                "`estimatedBytes` INTEGER NOT NULL, " +
                "`sampleCount` INTEGER NOT NULL, " +
                "PRIMARY KEY(`bucketStart`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `operation_history` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`type` TEXT NOT NULL, " +
                "`target` TEXT, " +
                "`currentValueMasked` TEXT, " +
                "`newValueMasked` TEXT, " +
                "`requestedAt` INTEGER NOT NULL, " +
                "`finishedAt` INTEGER, " +
                "`result` TEXT NOT NULL, " +
                "`verifiedReadBack` TEXT, " +
                "`error` TEXT)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `scheduled_unblocks` (" +
                "`mac` TEXT NOT NULL, " +
                "`entryId` INTEGER, " +
                "`commentB64` TEXT, " +
                "`fireAt` INTEGER NOT NULL, " +
                "`state` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`mac`))"
        )
    }
}

/**
 * Explicit v2 -> v3 migration.
 * - Adds composite `(mac, ts)` and `(ts)` indices on `device_observations` so
 *   per-device latest lookups and retention pruning avoid full table scans.
 */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_device_observations_mac_ts` " +
                "ON `device_observations` (`mac`, `ts`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_device_observations_ts` " +
                "ON `device_observations` (`ts`)"
        )
    }
}
