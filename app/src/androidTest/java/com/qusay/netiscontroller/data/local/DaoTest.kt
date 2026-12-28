package com.qusay.netiscontroller.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DaoTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun snapshotDaoRoundTripAndFlow() = runBlocking {
        val dao = db.routerSnapshotDao()
        assertNull(dao.get("dashboard"))
        dao.put(RouterSnapshotEntity("dashboard", "{\"a\":1}", 100))
        assertEquals("{\"a\":1}", dao.get("dashboard")?.payload)

        assertEquals(100L, dao.observe("dashboard").first()?.updatedAt)
        dao.put(RouterSnapshotEntity("dashboard", "{\"a\":2}", 200))
        assertEquals("{\"a\":2}", dao.observe("dashboard").first()?.payload)

        dao.clear()
        assertNull(dao.get("dashboard"))
    }

    @Test
    fun deviceDaoUpsertMetadataAndFlow() = runBlocking {
        val dao = db.deviceDao()
        dao.upsert(DeviceEntity(mac = "aa:bb:cc:dd:ee:ff", firstSeen = 10, lastSeen = 20))
        assertEquals(listOf("aa:bb:cc:dd:ee:ff"), dao.allMacs())
        assertEquals(1, dao.observeAll().first().size)

        dao.updateMetadata("aa:bb:cc:dd:ee:ff", "Living room", "tv", "tv")
        val device = dao.get("aa:bb:cc:dd:ee:ff")
        assertEquals("Living room", device?.customName)
        assertEquals("tv", device?.category)
        assertEquals("tv", device?.icon)

        dao.clear()
        assertNull(dao.get("aa:bb:cc:dd:ee:ff"))
    }

    @Test
    fun deviceObservationDaoInsertLatestAndPrune() = runBlocking {
        val dao = db.deviceObservationDao()
        dao.insert(DeviceObservationEntity(mac = "aa:bb:cc:dd:ee:ff", ts = 10, online = true, ip = "192.168.1.5"))
        dao.insert(DeviceObservationEntity(mac = "aa:bb:cc:dd:ee:ff", ts = 20, online = false))
        assertEquals(20L, dao.latest("aa:bb:cc:dd:ee:ff")?.ts)
        dao.deleteOlderThan(15)
        assertEquals(20L, dao.latest("aa:bb:cc:dd:ee:ff")?.ts)
        dao.clear()
        assertNull(dao.latest("aa:bb:cc:dd:ee:ff"))
    }

    @Test
    fun usageDaoSampleBucketAndFlow() = runBlocking {
        val dao = db.usageDao()
        assertNull(dao.sample())
        dao.putSample(UsageSampleEntity(sampledAt = 50, bytesPerSec = 1000))
        assertEquals(1000L, dao.sample()?.bytesPerSec)

        dao.putBucket(UsageBucketEntity(bucketStart = 0, secondsSampled = 5, estimatedBytes = 5000, sampleCount = 1))
        dao.putBucket(UsageBucketEntity(bucketStart = 60, secondsSampled = 5, estimatedBytes = 2000, sampleCount = 1))
        assertEquals(5000L, dao.bucket(0)?.estimatedBytes)
        assertEquals(2, dao.allBuckets().size)
        assertEquals(1, dao.observeBuckets(0, 59).first().size)
        assertEquals(2, dao.observeBuckets(0, 60).first().size)

        dao.clearSample()
        dao.clearBuckets()
        assertNull(dao.sample())
        assertTrue(dao.allBuckets().isEmpty())
    }

    @Test
    fun operationDaoUpsertAndRecentFlow() = runBlocking {
        val dao = db.operationDao()
        dao.upsert(OperationHistoryEntity(type = "block", requestedAt = 10, result = "success"))
        dao.upsert(OperationHistoryEntity(type = "unblock", requestedAt = 20, result = "success"))
        assertEquals(2, dao.getAll().size)
        assertEquals("unblock", dao.observeRecent(1).first().first().type)
        dao.clear()
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun scheduledUnblockDaoCrudAndPending() = runBlocking {
        val dao = db.scheduledUnblockDao()
        dao.upsert(ScheduledUnblockEntity(mac = "aa:bb:cc:dd:ee:ff", fireAt = 100, state = "pending", createdAt = 1))
        dao.upsert(ScheduledUnblockEntity(mac = "11:22:33:44:55:66", fireAt = 50, state = "done", createdAt = 1))
        assertEquals(100L, dao.get("aa:bb:cc:dd:ee:ff")?.fireAt)
        assertEquals(listOf("aa:bb:cc:dd:ee:ff"), dao.pending().map { it.mac })
        assertEquals(2, dao.observeAll().first().size)
        dao.delete("aa:bb:cc:dd:ee:ff")
        assertNull(dao.get("aa:bb:cc:dd:ee:ff"))
        dao.clear()
        assertTrue(dao.observeAll().first().isEmpty())
    }
}
