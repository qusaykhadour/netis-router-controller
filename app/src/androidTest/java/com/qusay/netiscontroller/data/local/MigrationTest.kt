package com.qusay.netiscontroller.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To2KeepsDevicesDropsLegacyTablesAndCreatesNewTables() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO devices (mac, customName, category, firstSeen, lastSeen, isBlocked) " +
                    "VALUES ('aa:bb:cc:dd:ee:ff', 'Phone', 'phone', 100, 200, 1)"
            )
            execSQL("INSERT INTO usage_history (timestamp, downloadBytes, uploadBytes, totalBytes) VALUES (1, 2, 3, 5)")
            execSQL("INSERT INTO block_history (mac, action, timestamp, success) VALUES ('aa:bb:cc:dd:ee:ff', 'block', 1, 1)")
            execSQL(
                "INSERT INTO learn_mode_logs (timestamp, method, url, requestBody, responseCode, responseBody, isHighlighted) " +
                    "VALUES (1, 'POST', '/x', NULL, 200, NULL, 0)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)

        db.query(
            "SELECT mac, customName, category, icon, firstSeen, lastSeen, isRandomMac, lastSeenOnline " +
                "FROM devices WHERE mac = 'aa:bb:cc:dd:ee:ff'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Phone", cursor.getString(1))
            assertEquals("phone", cursor.getString(2))
            assertNull(cursor.getString(3))
            assertEquals(100L, cursor.getLong(4))
            assertEquals(200L, cursor.getLong(5))
            assertEquals(0, cursor.getInt(6))
            assertNull(cursor.getString(7))
            assertEquals(1, cursor.count)
        }

        db.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('usage_history','block_history','learn_mode_logs')"
        ).use { cursor ->
            assertEquals(0, cursor.count)
        }

        db.execSQL("INSERT INTO router_snapshots (`key`, payload, updatedAt) VALUES ('dashboard', '{}', 10)")
        db.execSQL("INSERT INTO device_observations (mac, ts, online) VALUES ('aa:bb:cc:dd:ee:ff', 5, 1)")
        db.execSQL("INSERT INTO usage_samples (id, sampledAt, bytesPerSec) VALUES (1, 5, 100)")
        db.execSQL("INSERT INTO usage_buckets (bucketStart, secondsSampled, estimatedBytes, sampleCount) VALUES (0, 5, 500, 1)")
        db.execSQL("INSERT INTO operation_history (type, requestedAt, result) VALUES ('block', 5, 'success')")
        db.execSQL("INSERT INTO scheduled_unblocks (mac, fireAt, state, createdAt) VALUES ('aa:bb:cc:dd:ee:ff', 50, 'pending', 5)")

        db.query("SELECT payload FROM router_snapshots WHERE `key` = 'dashboard'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("{}", cursor.getString(0))
        }
        db.close()
    }

    @Test
    fun migrate2To3AddsObservationIndicesAndPreservesRows() {
        helper.createDatabase(TEST_DB_2_3, 2).apply {
            execSQL(
                "INSERT INTO device_observations (mac, ts, online, ip, rssi, txPackets, rxPackets, ssid) " +
                    "VALUES ('aa:bb:cc:dd:ee:01', 1000, 1, '192.168.1.10', -52, 10, 20, 'Netis')"
            )
            execSQL(
                "INSERT INTO device_observations (mac, ts, online, ip, rssi, txPackets, rxPackets, ssid) " +
                    "VALUES ('aa:bb:cc:dd:ee:01', 2000, 1, '192.168.1.10', -48, 30, 40, 'Netis')"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB_2_3, 3, true, MIGRATION_2_3)

        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list('device_observations')").use { cursor ->
            val nameCol = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                indices += cursor.getString(nameCol)
            }
        }
        assertTrue("index_device_observations_mac_ts" in indices)
        assertTrue("index_device_observations_ts" in indices)

        db.query("SELECT ts, rssi FROM device_observations WHERE mac = 'aa:bb:cc:dd:ee:01' ORDER BY ts DESC LIMIT 1")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2000L, cursor.getLong(0))
                assertEquals(-48, cursor.getInt(1))
            }

        db.close()
    }

    @Test
    fun migrate1To3ChainsBothMigrationsCleanly() {
        helper.createDatabase(TEST_DB_1_3, 1).apply {
            execSQL(
                "INSERT INTO devices (mac, customName, category, firstSeen, lastSeen, isBlocked) " +
                    "VALUES ('aa:bb:cc:dd:ee:ff', 'Laptop', 'laptop', 10, 20, 0)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB_1_3, 3, true, MIGRATION_1_2, MIGRATION_2_3)
        db.query("SELECT customName FROM devices WHERE mac = 'aa:bb:cc:dd:ee:ff'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Laptop", cursor.getString(0))
        }
        db.close()
    }

    companion object {
        private const val TEST_DB = "migration-test.db"
        private const val TEST_DB_2_3 = "migration-test-2-3.db"
        private const val TEST_DB_1_3 = "migration-test-1-3.db"
    }
}
