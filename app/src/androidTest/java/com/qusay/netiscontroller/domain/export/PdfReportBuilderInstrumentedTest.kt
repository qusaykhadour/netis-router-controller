package com.qusay.netiscontroller.domain.export

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class PdfReportBuilderInstrumentedTest {

    @Test
    fun buildsValidPdfBytesWithoutSecrets() {
        val data = ExportData(
            generatedAt = 1_767_268_800_000L,
            devices = listOf(
                KnownDeviceView(
                    mac = "AA:BB:CC:DD:EE:01",
                    displayName = "Living Room",
                    routerHostname = "TV",
                    customName = "Living Room",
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

        val bytes = PdfReportBuilder.build(data, ZoneOffset.UTC, Locale("ar"))

        assertTrue(bytes.size > 500)
        assertTrue(String(bytes, 0, 4, Charsets.US_ASCII).startsWith("%PDF"))
        val raw = String(bytes, Charsets.ISO_8859_1)
        assertFalse(raw.contains("SuperSecretWifiPass123"))
    }
}
