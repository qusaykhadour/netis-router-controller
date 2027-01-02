package com.qusay.netiscontroller.ui

import android.content.ActivityNotFoundException
import com.qusay.netiscontroller.ui.components.tryOpenBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserLaunchTest {
    @Test fun successfulLaunchNeedsNoFallback() {
        var calls = 0
        assertTrue(tryOpenBrowser { calls++ })
        assertEquals(1, calls)
    }

    @Test fun missingBrowserRequestsFallback() {
        assertFalse(tryOpenBrowser { throw ActivityNotFoundException() })
    }

    @Test fun deniedLaunchRequestsFallbackWithoutRetry() {
        var calls = 0
        assertFalse(tryOpenBrowser {
            calls++
            throw SecurityException()
        })
        assertEquals(1, calls)
    }

    @Test(expected = IllegalStateException::class)
    fun unrelatedFailuresAreNotHidden() {
        tryOpenBrowser { error("Unexpected application failure") }
    }
}
