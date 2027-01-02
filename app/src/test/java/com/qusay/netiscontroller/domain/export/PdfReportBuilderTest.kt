package com.qusay.netiscontroller.domain.export

import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class PdfReportBuilderTest {

    private val utc = ZoneOffset.UTC

    private val data = ExportData(
        generatedAt = 1_767_268_800_000L,
        devices = listOf(
            KnownDeviceView(
                mac = "AA:BB:CC:DD:EE:01",
                displayName = "Living Room, TV",
                routerHostname = "TV",
                customName = "Living Room, TV",
                category = null,
                icon = null,
                ip = "192.168.1.105",
                connection = DeviceConnection.WIFI,
                ssid = "Elia110",
                rssi = -55,
                txPackets = 100L,
                rxPackets = 200L,
                isRandomMac = false,
                status = DeviceStatus.ONLINE,
                firstSeen = 1_700_000_000_000L,
                lastSeen = 1_700_003_600_000L,
                lastSeenOnline = 1_700_003_600_000L,
            ),
        ),
        usageDaily = listOf(
            DailyUsage(LocalDate.of(2026, 1, 1), 2_048L, 3_600L, 0.04),
            DailyUsage(LocalDate.of(2026, 1, 2), null, 0L, 0.0),
        ),
        range = DateRange(1_767_225_600_000L, 1_767_398_400_000L),
        rangeLabel = "2026-01-01 – 2026-01-02",
        operations = listOf(
            ExportOperationRow(
                requestedAt = 1_767_268_800_000L,
                type = "WIFI_EDIT",
                target = "wlan0",
                maskedNewValue = "***",
                result = "SUCCESS",
                verifiedReadBack = "ok",
            ),
        ),
        routerModel = "WF2409E",
        routerVersion = "WF2409E-V4.0.1.4296",
    )

    @Test
    fun usageRangeDoesNotLimitSnapshotOrOperationHistory() {
        val op = data.operations.single()
        val mixed = data.copy(operations = listOf(op, op.copy(requestedAt = 0L, target = "old")))
        for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ar-SY"))) {
            val ar = locale.language == "ar"
            val lines = PdfReportBuilder.reportLines(mixed, utc, locale)
            val heading = if (ar) "فترة الاستهلاك" else "Usage period"
            assertTrue("$heading: 2026-01-01 – 2026-01-02" in lines)
            val snapshot = lines.indexOf(if (ar) "الأجهزة (لقطة حالية):" else "Devices (current snapshot):")
            assertTrue(snapshot > 0 && lines[snapshot + 1].startsWith("Living Room, TV | "))
            val history = lines.indexOf(if (ar) "سجل العمليات (كل التواريخ):" else "Operations (all dates):")
            assertTrue(history > snapshot)
            assertEquals(listOf(
                "2026-01-01T12:00:00Z | WIFI_EDIT | wlan0 | *** | SUCCESS | ok",
                "1970-01-01T00:00:00Z | WIFI_EDIT | old | *** | SUCCESS | ok",
            ), lines.drop(history + 1))
            val empty = data.copy(range = BillingCycle.lastDaysRange(data.generatedAt, 30, utc),
                usageDaily = emptyList(), devices = emptyList(), operations = emptyList())
            val defaults = PdfReportBuilder.reportLines(empty, utc, locale)
            assertTrue("$heading: 2025-12-03 – 2026-01-01" in defaults)
            assertTrue(defaults.contains(if (ar) "لا توجد أجهزة" else "No devices"))
            assertTrue(defaults.contains(if (ar) "لا توجد عمليات" else "No operations"))
        }
    }

    @Test
    fun deviceStatusesMatchEachLocaleWithoutChangingIdentity() {
        val devices = listOf(DeviceStatus.ONLINE, DeviceStatus.OFFLINE, DeviceStatus.STALE)
            .map { data.devices.single().copy(status = it) }
        for ((locale, labels) in listOf(
            Locale.ENGLISH to listOf("Online", "Offline", "Stale"),
            Locale.forLanguageTag("ar-SY") to listOf("متصل", "غير متصل", "قديم"),
        )) {
            val lines = PdfReportBuilder.reportLines(data.copy(devices = devices), utc, locale)
            assertEquals(labels.map { "Living Room, TV | AA:BB:CC:DD:EE:01 | 192.168.1.105 | $it" },
                lines.filter { it.startsWith("Living Room, TV |") })
        }
    }

    private class Pages(private vararg val faults: String) {
        val events = mutableListOf<String>()
        val primary = IOException("first")
        private fun step(name: String) {
            events += name
            if (name in faults) throw if (name == faults.first()) primary else IOException(name)
        }

        fun render() = PdfReportBuilder.renderPages(
            document = Closeable { step("close") },
            startPage = { number: Int -> step("start$number"); number },
            finishPage = { number: Int -> step("finish$number") },
            write = { step("write"); byteArrayOf(1, 2, 3) },
            drawPage = { number: Int -> step("draw$number"); number < 2 },
        )
    }

    @Test
    fun multiplePagesFinishBeforeWriteAndCloseOnce() {
        val pages = Pages()
        assertArrayEquals(byteArrayOf(1, 2, 3), pages.render())
        assertEquals("start1 draw1 finish1 start2 draw2 finish2 write close", pages.events.joinToString(" "))
    }

    @Test
    fun drawFailureFinishesActivePageAndPreservesPrimaryError() {
        val pages = Pages("draw2", "finish2", "close")
        val error = runCatching { pages.render() }.exceptionOrNull()
        assertSame(pages.primary, error)
        assertEquals(listOf("finish2", "close"), pages.primary.suppressed.map { it.message })
        assertEquals("start1 draw1 finish1 start2 draw2 finish2 close", pages.events.joinToString(" "))
    }

    @Test
    fun writeFailureClosesWithoutFinishingAgain() {
        val pages = Pages("write", "close")
        assertSame(pages.primary, runCatching { pages.render() }.exceptionOrNull())
        assertEquals("start1 draw1 finish1 start2 draw2 finish2 write close", pages.events.joinToString(" "))
    }

    @Test
    fun startFinishAndCloseFailuresAreNotRetriedOrHidden() {
        for ((fault, sequence) in listOf(
            "start1" to "start1 close",
            "start2" to "start1 draw1 finish1 start2 close",
            "finish1" to "start1 draw1 finish1 close",
            "close" to "start1 draw1 finish1 start2 draw2 finish2 write close",
        )) {
            val pages = Pages(fault)
            assertSame(pages.primary, runCatching { pages.render() }.exceptionOrNull())
            assertEquals(sequence, pages.events.joinToString(" "))
        }
    }

    @Test
    fun `arabic report lines contain title model version usage summary and disclaimer`() {
        val text = PdfReportBuilder.reportLines(data, utc, Locale("ar")).joinToString("\n")

        assertTrue(text.contains("تقرير"))
        assertTrue(text.contains("WF2409E"))
        assertTrue(text.contains("WF2409E-V4.0.1.4296"))
        assertTrue(text.contains("2026-01-01 – 2026-01-02"))
        assertTrue(text.contains("2.0 KB"))
        assertTrue(text.contains("لا توجد بيانات"))
        assertTrue(text.contains("قيمة تقديرية والفجوات غير محسوبة"))
        assertTrue(text.contains("Living Room, TV"))
        assertTrue(text.contains("WIFI_EDIT"))
    }

    @Test
    fun `english report lines contain english labels and disclaimer`() {
        val text = PdfReportBuilder.reportLines(data, utc, Locale.ENGLISH).joinToString("\n")

        assertTrue(text.contains("Report"))
        assertTrue(text.contains("WF2409E"))
        assertTrue(text.contains("2026-01-01 – 2026-01-02"))
        assertTrue(text.contains("2.0 KB"))
        assertTrue(text.contains("No data"))
        assertTrue(text.contains("Estimated value; gaps are not counted"))
    }

    @Test
    fun `report lines never contain secrets`() {
        val secretData = data.copy(
            devices = data.devices + data.devices.first().copy(
                mac = "AA:BB:CC:DD:EE:02",
                customName = "Guest",
                routerHostname = "Guest",
            ),
        )
        val secret = "SuperSecretWifiPass123"
        val lines = PdfReportBuilder.reportLines(secretData, utc, Locale("ar")) +
            PdfReportBuilder.reportLines(secretData, utc, Locale.ENGLISH)
        val text = lines.joinToString("\n")

        for (term in listOf(secret, "password", "wpaPsk", "wepKey", "wscPin", "pppPassword", "pppUsername", "Set-Cookie")) {
            assertFalse("found $term", text.contains(term, ignoreCase = true))
        }
        assertTrue(text.contains("***"))
    }

    @Test
    fun `missing router identity falls back honestly`() {
        val text = PdfReportBuilder.reportLines(data.copy(routerModel = null, routerVersion = null), utc, Locale.ENGLISH)
            .joinToString("\n")

        assertTrue(text.contains("Unavailable"))
    }
}
