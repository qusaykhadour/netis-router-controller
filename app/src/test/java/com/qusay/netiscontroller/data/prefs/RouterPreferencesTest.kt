package com.qusay.netiscontroller.data.prefs

import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterPreferencesTest {

    @Test
    fun `defaults are null host and remember password enabled`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val settings = prefs.settings.first()
        assertNull(settings.preferredHost)
        assertTrue(settings.rememberPassword)
    }

    @Test
    fun `values persist after recreation over the same store`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        val first = RouterPreferences(store)
        first.setPreferredHost("192.168.1.1")
        first.setRememberPassword(false)
        assertEquals("192.168.1.1", first.settings.first().preferredHost)
        assertEquals(false, first.settings.first().rememberPassword)

        val recreated = RouterPreferences(store)
        val settings = recreated.settings.first()
        assertEquals("192.168.1.1", settings.preferredHost)
        assertEquals(false, settings.rememberPassword)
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
