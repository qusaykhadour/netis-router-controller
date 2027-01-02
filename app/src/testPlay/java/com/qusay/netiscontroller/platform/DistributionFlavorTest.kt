package com.qusay.netiscontroller.platform

import com.qusay.netiscontroller.BuildConfig
import com.qusay.netiscontroller.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistributionFlavorTest {
    @Test fun playFlavorDisablesSelfUpdatesAndExcludesAllGitHubReleaseClasses() {
        assertEquals("play", BuildConfig.FLAVOR)
        assertEquals("com.qusay.netiscontroller", BuildConfig.APPLICATION_ID)
        assertFalse(BuildConfig.SELF_UPDATES_ENABLED)

        val forbiddenClasses = listOf(
            "com.qusay.netiscontroller.data.internet.AppUpdates",
            "com.qusay.netiscontroller.data.internet.ReleaseMetadataKt",
            "com.qusay.netiscontroller.data.internet.PublicRelease",
            "com.qusay.netiscontroller.platform.AppUpdateWorker",
            "com.qusay.netiscontroller.platform.AppUpdateNotifier",
            "com.qusay.netiscontroller.ui.screens.settings.AppUpdateViewModel",
            "com.qusay.netiscontroller.ui.screens.settings.AppUpdateSettingsKt",
        )
        for (className in forbiddenClasses) {
            val loaded = runCatching { Class.forName(className) }.getOrNull()
            assertNull("Play flavor must not include $className", loaded)
        }

        val leakedStrings = R.string::class.java.declaredFields
            .map { it.name }
            .filter { it.startsWith("app_update") }
        assertTrue("Play flavor must not include app_update* strings: $leakedStrings", leakedStrings.isEmpty())
    }
}
