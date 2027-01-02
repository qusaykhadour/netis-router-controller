package com.qusay.netiscontroller.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RouterPreferencesTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private class ReadFaultStore(val saved: DataStore<Preferences>) : DataStore<Preferences> {
        var fault: Exception? = null
        var reads = 0
        override val data = flow {
            reads++
            fault?.let { throw it }
            emitAll(saved.data)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            error("Reading settings must not write to the store")
    }

    @Test
    fun `unreadable snapshot refuses device alerts without changing opt out or daily settings`() = runTest {
        val store = ReadFaultStore(InMemoryPreferencesDataStore())
        val writer = RouterPreferences(store.saved)
        writer.setNewDeviceNotifications(false)
        writer.setBackgroundMonitoring(true)
        writer.setDailyUsageLimitMiB(50)
        val original = store.saved.data.first().asMap().toMap()
        val prefs = RouterPreferences(store)
        store.fault = IOException()
        // Same one-shot read and gate as AndroidDeviceNotifier.notifyNewDevices.
        val unavailable = prefs.settings.first()
        assertFalse(unavailable.newDeviceNotifications)
        assertFalse(unavailable.backgroundMonitoring)
        assertNull(unavailable.dailyUsageLimitMiB)
        assertEquals(1, store.reads)
        store.fault = null
        val recovered = prefs.settings.first()
        assertFalse(recovered.newDeviceNotifications)
        assertTrue(recovered.backgroundMonitoring)
        assertEquals(50, recovered.dailyUsageLimitMiB)
        assertEquals(original, store.saved.data.first().asMap())
    }

    @Test
    fun `active reader withdraws eligibility after success then recovers saved opt in`() = runTest {
        val saved = InMemoryPreferencesDataStore()
        RouterPreferences(saved).setNewDeviceNotifications(true)
        var reads = 0
        val store = object : DataStore<Preferences> by saved {
            override val data = flow {
                emit(saved.data.first())
                if (++reads == 1) throw IOException()
            }
        }
        val values = withTimeout(60_000) { RouterPreferences(store).settings.take(3).toList() }
        assertEquals(listOf(true, false, true), values.map { it.newDeviceNotifications })
    }

    @Test
    fun `read cancellation and non IO failures propagate without retry`() = runTest {
        for (failure in listOf(CancellationException(), IllegalStateException())) {
            val store = ReadFaultStore(InMemoryPreferencesDataStore()).apply { fault = failure }
            val prefs = RouterPreferences(store)
            assertSame(failure, runCatching { prefs.settings.first() }.exceptionOrNull())
            assertEquals(1, store.reads)
        }
    }

    @Test
    fun `defaults are null host and remember password disabled`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val settings = prefs.settings.first()
        assertNull(settings.preferredHost)
        assertEquals(false, settings.rememberPassword)
    }

    @Test
    fun `values persist after recreation over the same store`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        val first = RouterPreferences(store)
        first.setPreferredHost("192.168.1.1")
        first.setRememberPassword(true)
        assertEquals("192.168.1.1", first.settings.first().preferredHost)
        assertTrue(first.settings.first().rememberPassword)

        val recreated = RouterPreferences(store)
        val settings = recreated.settings.first()
        assertEquals("192.168.1.1", settings.preferredHost)
        assertTrue(settings.rememberPassword)
    }

    @Test
    fun `clearing preferred host removes it`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        prefs.setPreferredHost("10.0.0.1")
        prefs.setPreferredHost(null)
        assertNull(prefs.settings.first().preferredHost)
    }

    @Test
    fun `new device notifications default to true and can be disabled`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        val prefs = RouterPreferences(store)
        assertTrue(prefs.settings.first().newDeviceNotifications)

        prefs.setNewDeviceNotifications(false)
        assertEquals(false, prefs.settings.first().newDeviceNotifications)
        assertEquals(false, RouterPreferences(store).settings.first().newDeviceNotifications)

        prefs.setNewDeviceNotifications(true)
        assertTrue(prefs.settings.first().newDeviceNotifications)
    }

    @Test
    fun `stored billing days match effective cycle bounds without rewriting preferences`() = runTest {
        val store = InMemoryPreferencesDataStore()
        val day = intPreferencesKey("billing_cycle_start_day")
        val limit = intPreferencesKey("daily_usage_limit_mib")
        val prefs = RouterPreferences(ReadFaultStore(store))
        assertEquals(AppSettings(), prefs.settings.first())

        val cases = listOf(Int.MIN_VALUE to 1, 0 to 1, 1 to 1, 15 to 15, 31 to 31, 32 to 31, Int.MAX_VALUE to 31)
        for ((raw, expected) in cases) {
            store.edit {
                it[day] = raw
                it[limit] = raw
                it[booleanPreferencesKey("new_device_notifications")] = false
                it[stringPreferencesKey("future_setting")] = "keep"
            }
            val original = store.data.first().asMap().toMap()
            val settings = prefs.settings.first()
            assertEquals("stored day $raw", expected, settings.billingCycleStartDay)
            assertEquals(if (raw > 0) raw else null, settings.dailyUsageLimitMiB)
            assertFalse(settings.newDeviceNotifications)
            assertEquals(original, store.data.first().asMap())
        }
    }

    @Test
    fun `reopened mixed preferences preserve the raw day and independent settings`() = runBlocking {
        val file = File(temporaryFolder.root, "mixed.preferences_pb")
        suspend fun openStore(block: suspend (DataStore<Preferences>) -> Unit) {
            val job = SupervisorJob()
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            try {
                block(store)
            } finally {
                job.cancelAndJoin()
            }
        }
        val day = intPreferencesKey("billing_cycle_start_day")
        openStore { store ->
            store.edit {
                it[day] = 32
                it[intPreferencesKey("daily_usage_limit_mib")] = 64
                it[booleanPreferencesKey("background_monitoring")] = true
                it[booleanPreferencesKey("new_device_notifications")] = false
                it[stringPreferencesKey("app_language")] = "ar"
                it[stringPreferencesKey("app_theme")] = "future-theme"
            }
        }
        val bytes = file.readBytes()
        openStore { store ->
            val settings = RouterPreferences(store).settings.first()
            assertEquals(31, settings.billingCycleStartDay)
            assertEquals(64, settings.dailyUsageLimitMiB)
            assertTrue(settings.backgroundMonitoring)
            assertFalse(settings.newDeviceNotifications)
            assertEquals(AppAppearance(AppLanguage.ARABIC, AppTheme.SYSTEM), settings.appearance)
            assertEquals(32, store.data.first()[day])
        }
        assertTrue(bytes.contentEquals(file.readBytes()))
    }

    @Test
    fun `billing cycle start day defaults to 1 and rejects values outside 1 to 31`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        val prefs = RouterPreferences(store)
        assertEquals(1, prefs.settings.first().billingCycleStartDay)

        prefs.setBillingCycleStartDay(15)
        assertEquals(15, prefs.settings.first().billingCycleStartDay)

        prefs.setBillingCycleStartDay(0)
        assertEquals(15, prefs.settings.first().billingCycleStartDay)
        prefs.setBillingCycleStartDay(32)
        assertEquals(15, prefs.settings.first().billingCycleStartDay)
        prefs.setBillingCycleStartDay(-1)
        assertEquals(15, RouterPreferences(store).settings.first().billingCycleStartDay)

        prefs.setBillingCycleStartDay(31)
        assertEquals(31, prefs.settings.first().billingCycleStartDay)
    }
}
