package com.qusay.netiscontroller.domain.notifications

import com.qusay.netiscontroller.data.prefs.AppSettings
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.domain.usage.UsageSummary
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringCheckTest {
    @Test fun disabledOrLoggedOutDoesNotRunAnyEffects() = runTest {
        suspend fun check(settings: AppSettings, loggedIn: Boolean) = runMonitoringCheck(
            settings, loggedIn, { error("Unexpected router read") }, { error("Unexpected usage check") },
        )
        check(AppSettings(), true)
        check(AppSettings(backgroundMonitoring = true, dailyUsageLimitMiB = 50), false)
    }

    @Test fun onlyTheEnabledAlertPathsRun() = runTest {
        val calls = mutableListOf<String>()
        suspend fun check(devices: Boolean, limit: Int?) = runMonitoringCheck(
            AppSettings(backgroundMonitoring = true, newDeviceNotifications = devices, dailyUsageLimitMiB = limit),
            true, { calls += "devices" }, { calls += "usage:$it" },
        )
        check(false, 12)
        assertEquals(listOf("usage:12"), calls)
        calls.clear()
        check(true, null)
        assertEquals(listOf("devices"), calls)
        calls.clear()
        check(false, null)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun limitUsesBinaryMegabytesAndRequiresMeasuredCoverage() {
        val limit = 10L * 1024 * 1024
        fun summary(bytes: Long, seconds: Long) = UsageSummary(0, 100, bytes, seconds, 0.2, emptyList())
        assertFalse(reachedDailyUsageLimit(summary(limit - 1, 5), 10))
        assertFalse(reachedDailyUsageLimit(summary(limit, 0), 10))
        assertFalse(reachedDailyUsageLimit(summary(limit, 5), 0))
        assertTrue(reachedDailyUsageLimit(summary(limit, 5), 10))
    }

    @Test fun limitInputSupportsArabicDigitsAndRejectsNonPositiveOrUnboundedValues() {
        assertEquals(128, parseDailyUsageLimit(" ١٢٨ "))
        assertEquals(1, parseDailyUsageLimit("1"))
        assertEquals(null, parseDailyUsageLimit("0"))
        assertEquals(null, parseDailyUsageLimit("1.5"))
        assertEquals(null, parseDailyUsageLimit("9999999999999999"))
    }

    @Test fun dailyAlertClaimSurvivesRecreationAndRejectsStaleSettings() = runTest {
        val store = InMemoryPreferencesDataStore()
        val prefs = RouterPreferences(store)
        prefs.setDailyUsageLimitMiB(10)
        assertFalse(prefs.claimDailyUsageAlert(20, 10))
        prefs.setBackgroundMonitoring(true)
        assertFalse(prefs.claimDailyUsageAlert(20, 9))
        assertTrue(prefs.claimDailyUsageAlert(20, 10))
        assertFalse(RouterPreferences(store).claimDailyUsageAlert(20, 10))
        assertTrue(prefs.claimDailyUsageAlert(21, 10))
        prefs.setDailyUsageLimitMiB(null)
        assertFalse(prefs.claimDailyUsageAlert(22, 10))
    }
}
