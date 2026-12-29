package com.qusay.netiscontroller.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.qusay.netiscontroller.ui.theme.netisColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetisPaletteTest {
    @Test
    fun `both Netis schemes use sky blue and readable semantic pairs`() {
        val light = netisColorScheme(darkTheme = false)
        val dark = netisColorScheme(darkTheme = true)
        assertEquals(Color(0xFF006D9E), light.primary)
        assertEquals(Color(0xFF66D8FF), dark.primary)
        assertEquals(Color(0xFF031C31), dark.onPrimary)
        assertEquals(Color(0xFFA1B4CA), dark.onSurfaceVariant)
        assertTrue(light.background.luminance() > dark.background.luminance())
        for (scheme in listOf(light, dark)) {
            assertContrast(scheme.onPrimary, scheme.primary)
            assertContrast(scheme.onPrimaryContainer, scheme.primaryContainer)
            assertContrast(scheme.onSurface, scheme.surface)
            assertContrast(scheme.onSurfaceVariant, scheme.surfaceVariant)
        }
    }

    private fun assertContrast(foreground: Color, background: Color) {
        val a = foreground.luminance()
        val b = background.luminance()
        assertTrue("Expected at least 4.5:1 for $foreground on $background", (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f)
    }
}
