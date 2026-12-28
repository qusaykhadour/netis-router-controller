package com.qusay.netiscontroller.domain.export

import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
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
