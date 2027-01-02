package com.qusay.netiscontroller.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import com.qusay.netiscontroller.ui.theme.TabularMetricLargeStyle
import com.qusay.netiscontroller.ui.theme.TabularMetricStyle
import com.qusay.netiscontroller.ui.theme.netisColorScheme
import com.qusay.netiscontroller.ui.theme.netisTypography
import com.qusay.netiscontroller.ui.theme.pulseColors
import com.qusay.netiscontroller.ui.theme.tabular
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
            assertContrast(scheme.onSecondary, scheme.secondary)
            assertContrast(scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertContrast(scheme.onTertiary, scheme.tertiary)
            assertContrast(scheme.onTertiaryContainer, scheme.tertiaryContainer)
            assertContrast(scheme.onError, scheme.error)
            assertContrast(scheme.onErrorContainer, scheme.errorContainer)
            assertContrast(scheme.onSurface, scheme.surface)
            assertContrast(scheme.onSurfaceVariant, scheme.surfaceVariant)
        }
    }

    @Test
    fun `M3 tertiary and error palettes override default Material purple and red tokens`() {
        val defaultLight = lightColorScheme()
        val defaultDark = darkColorScheme()
        val light = netisColorScheme(darkTheme = false)
        val dark = netisColorScheme(darkTheme = true)

        assertNotEquals(defaultLight.tertiary, light.tertiary)
        assertNotEquals(defaultLight.tertiaryContainer, light.tertiaryContainer)
        assertNotEquals(defaultDark.tertiary, dark.tertiary)
        assertNotEquals(defaultDark.tertiaryContainer, dark.tertiaryContainer)
        assertNotEquals(defaultDark.errorContainer, dark.errorContainer)
    }

    @Test
    fun `pulseColors exposes explicit dark flag and WCAG-compliant semantic accents`() {
        val lightScheme = netisColorScheme(darkTheme = false)
        val darkScheme = netisColorScheme(darkTheme = true)
        val lightPulse = pulseColors(darkTheme = false)
        val darkPulse = pulseColors(darkTheme = true)

        assertFalse(lightPulse.isDark)
        assertTrue(darkPulse.isDark)

        for (accent in listOf(lightPulse.success, lightPulse.warning, lightPulse.caution)) {
            assertContrast(accent, lightScheme.surface)
            assertContrast(accent, lightScheme.background)
        }
        for (accent in listOf(darkPulse.success, darkPulse.warning, darkPulse.caution)) {
            assertContrast(accent, darkScheme.surface)
            assertContrast(accent, darkScheme.background)
        }
    }

    @Test
    fun `RTL typography forces zero letterSpacing on all text styles and defines bodySmall and labelSmall`() {
        val rtl = netisTypography(isRtl = true)
        val ltr = netisTypography(isRtl = false)

        val rtlStyles = listOf(
            rtl.displayLarge,
            rtl.headlineLarge,
            rtl.headlineMedium,
            rtl.titleLarge,
            rtl.titleMedium,
            rtl.titleSmall,
            rtl.bodyLarge,
            rtl.bodyMedium,
            rtl.bodySmall,
            rtl.labelLarge,
            rtl.labelMedium,
            rtl.labelSmall,
        )
        for (style in rtlStyles) {
            assertEquals("RTL style $style must have 0.sp letterSpacing", 0.sp, style.letterSpacing)
        }

        assertEquals(12.sp, rtl.bodySmall.fontSize)
        assertEquals(16.sp, rtl.bodySmall.lineHeight)
        assertEquals(11.sp, rtl.labelSmall.fontSize)
        assertEquals(16.sp, rtl.labelSmall.lineHeight)

        // LTR preserves deliberate positive tracking on body/label styles.
        assertEquals(0.5.sp, ltr.bodyLarge.letterSpacing)
        assertEquals(0.25.sp, ltr.bodyMedium.letterSpacing)
        assertEquals(0.5.sp, ltr.labelMedium.letterSpacing)
    }

    @Test
    fun `tabular numeric styles enable tnum feature with zero letterSpacing`() {
        assertEquals("tnum", TabularMetricStyle.fontFeatureSettings)
        assertEquals(0.sp, TabularMetricStyle.letterSpacing)
        assertEquals("tnum", TabularMetricLargeStyle.fontFeatureSettings)
        assertEquals(0.sp, TabularMetricLargeStyle.letterSpacing)

        val derived = netisTypography(isRtl = false).bodyLarge.tabular()
        assertEquals("tnum", derived.fontFeatureSettings)
        assertEquals(0.sp, derived.letterSpacing)
    }

    private fun assertContrast(foreground: Color, background: Color) {
        val a = foreground.luminance()
        val b = background.luminance()
        assertTrue("Expected at least 4.5:1 for $foreground on $background", (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f)
    }
}
