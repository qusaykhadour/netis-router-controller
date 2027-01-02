package com.qusay.netiscontroller.platform

import com.qusay.netiscontroller.BuildConfig
import com.qusay.netiscontroller.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistributionFlavorTest {
    @Test fun directFlavorEnablesSelfUpdatesAndIncludesReleaseClasses() {
        assertEquals("direct", BuildConfig.FLAVOR)
        assertEquals("com.qusay.netiscontroller", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.SELF_UPDATES_ENABLED)
        assertNotNull(Class.forName("com.qusay.netiscontroller.data.internet.AppUpdates"))
        assertNotNull(Class.forName("com.qusay.netiscontroller.platform.AppUpdateWorker"))
        assertNotNull(Class.forName("com.qusay.netiscontroller.platform.AppUpdateNotifier"))
        assertNotNull(Class.forName("com.qusay.netiscontroller.ui.screens.settings.AppUpdateViewModel"))
        assertTrue(
            "Direct flavor should define app_update_settings_badge",
            R.string::class.java.declaredFields.any { it.name == "app_update_settings_badge" },
        )
    }
}
