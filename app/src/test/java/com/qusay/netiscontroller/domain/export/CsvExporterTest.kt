package com.qusay.netiscontroller.domain.export

import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class CsvExporterTest {

    private val utc = ZoneOffset.UTC

    private fun device(
        mac: String = "AA:BB:CC:DD:EE:01",
        customName: String? = null,
        routerHostname: String? = "Phone",
        ssid: String? = "Elia110",
    ) = KnownDeviceView(
        mac = mac,
        displayName = customName ?: routerHostname,
        routerHostname = routerHostname,
        customName = customName,
        category = null,
        icon = null,
        ip = "192.168.1.105",
        connection = DeviceConnection.WIFI,
        ssid = ssid,
        rssi = -55,
        txPackets = 100L,
        rxPackets = 200L,
        isRandomMac = false,
        status = DeviceStatus.ONLINE,
        firstSeen = 1_700_000_000_000L,
        lastSeen = 1_700_003_600_000L,
        lastSeenOnline = 1_700_003_600_000L,
    )

    private fun lines(csv: String): List<String> = csv.removePrefix("\uFEFF").split("\r\n")

    @Test
    fun `every csv starts with utf8 bom and uses crlf`() {
        val devices = CsvExporter.devicesCsv(listOf(device()), utc, Locale.ENGLISH)
        val usage = CsvExporter.usageCsv(
            listOf(DailyUsage(LocalDate.of(2026, 1, 1), 2_048L, 3_600L, 0.04)),
            utc,
            Locale.ENGLISH,
        )
        val ops = CsvExporter.operationsCsv(
            listOf(ExportOperationRow(1_700_000_000_000L, "BLOCK", "AA:BB", "***", "SUCCESS", "verified")),
            utc,
            Locale.ENGLISH,
        )

        for (csv in listOf(devices, usage, ops)) {
            assertTrue(csv.startsWith("\uFEFF"))
            assertTrue(csv.contains("\r\n"))
            assertFalse(csv.removePrefix("\uFEFF").replace("\r\n", "").contains("\n"))
        }
    }

    @Test
    fun `devices csv has expected headers and quotes comma names`() {
        val csv = CsvExporter.devicesCsv(
            listOf(device(customName = "Living Room, TV")),
            utc,
            Locale.ENGLISH,
        )
        val rows = lines(csv)

        assertEquals("mac,display_name,hostname,ip,connection,ssid,rssi,tx_packets,rx_packets,random_mac,status,first_seen,last_seen", rows[0])
        assertTrue(rows[1].startsWith("AA:BB:CC:DD:EE:01,\"Living Room, TV\",Phone,192.168.1.105,Wi-Fi,Elia110,-55,100,200,false,Online,"))
        assertEquals(3, rows.size)
    }

    @Test
    fun `csv escapes commas quotes and newlines per rfc4180`() {
        val csv = CsvExporter.devicesCsv(
            listOf(device(customName = "He said \"hi\",\nbye")),
            utc,
            Locale.ENGLISH,
        )
        assertTrue(csv.contains("\"He said \"\"hi\"\",\nbye\""))
    }

    @Test
    fun `usage null day is an empty cell not zero and timestamps are local iso`() {
        val csv = CsvExporter.usageCsv(
            listOf(
                DailyUsage(LocalDate.of(2026, 1, 1), 2_048L, 3_600L, 0.041666),
                DailyUsage(LocalDate.of(2026, 1, 2), null, 0L, 0.0),
            ),
            utc,
            Locale.ENGLISH,
        )
        val rows = lines(csv)

        assertEquals("date,estimated_bytes,seconds_covered,coverage_percent", rows[0])
        assertEquals("2026-01-01,2048,3600,4.2", rows[1])
        assertEquals("2026-01-02,,0,0.0", rows[2])
    }

    @Test
    fun `operations timestamps use the given zone local iso format`() {
        val ops = CsvExporter.operationsCsv(
            listOf(
                ExportOperationRow(
                    requestedAt = 1_767_261_600_000L, // 2026-01-01T10:00:00Z
                    type = "WIFI_EDIT",
                    target = "wlan0",
                    maskedNewValue = "***",
                    result = "SUCCESS",
                    verifiedReadBack = "ok",
                ),
            ),
            ZoneOffset.ofHours(3),
            Locale.ENGLISH,
        )
        val rows = lines(ops)

        assertEquals("requested_at,type,target,masked_new_value,result,verified_read_back", rows[0])
        assertEquals("2026-01-01T13:00:00+03:00,WIFI_EDIT,wlan0,***,SUCCESS,ok", rows[1])
    }

    @Test
    fun `headers switch between arabic and english by locale`() {
        val english = lines(CsvExporter.devicesCsv(emptyList(), utc, Locale.ENGLISH))[0]
        val arabic = lines(CsvExporter.devicesCsv(emptyList(), utc, Locale("ar")))[0]

        assertEquals("mac,display_name,hostname,ip,connection,ssid,rssi,tx_packets,rx_packets,random_mac,status,first_seen,last_seen", english)
        assertEquals("mac,الاسم,اسم_المضيف,العنوان,الاتصال,ssid,rssi,حزم_الارسال,حزم_الاستقبال,mac_عشوائي,الحالة,اول_ظهور,آخر_ظهور", arabic)
        assertTrue(lines(CsvExporter.usageCsv(emptyList(), utc, Locale("ar")))[0].contains("التاريخ"))
        assertTrue(lines(CsvExporter.operationsCsv(emptyList(), utc, Locale("ar")))[0].contains("النوع"))
    }

    @Test
    fun `no secret columns or values are exported`() {
        val devices = CsvExporter.devicesCsv(listOf(device(ssid = "Elia110")), utc, Locale.ENGLISH)
        val usage = CsvExporter.usageCsv(emptyList(), utc, Locale.ENGLISH)
        val ops = CsvExporter.operationsCsv(
            listOf(ExportOperationRow(1_000L, "WIFI_EDIT", "wlan0", "***", "SUCCESS", null)),
            utc,
            Locale.ENGLISH,
        )
        val forbidden = listOf("password", "wpaPsk", "wepKey", "wscPin", "pppPassword", "pppUsername", "Cookie", "Set-Cookie")
        for (csv in listOf(devices, usage, ops)) {
            for (term in forbidden) {
                assertFalse("found $term", csv.contains(term, ignoreCase = true))
            }
        }
    }

    @Test
    fun `empty lists still produce header row and trailing crlf`() {
        val csv = CsvExporter.usageCsv(emptyList(), utc, Locale.ENGLISH)
        assertEquals("\uFEFFdate,estimated_bytes,seconds_covered,coverage_percent\r\n", csv)
    }

    @Test
    fun `devices csv neutralizes formula prefixes in free text while preserving negative numeric rssi`() {
        val devices = listOf(
            device(
                customName = "=CMD|' /C calc'!A0",
                routerHostname = "+1+1",
                ssid = "@SUM(1+1)",
            ),
            device(
                mac = "AA:BB:CC:DD:EE:02",
                customName = "  =HYPERLINK(\"http://evil\",\"click\")",
                routerHostname = "-2+3",
                ssid = "\tGuest",
            ),
            device(
                mac = "AA:BB:CC:DD:EE:03",
                customName = "\r=1+1",
                routerHostname = "My-Router",
                ssid = " \n+cmd",
            ),
        )

        val csv = CsvExporter.devicesCsv(devices, utc, Locale.ENGLISH)
        val rows = lines(csv)

        assertTrue(
            rows[1].startsWith(
                "AA:BB:CC:DD:EE:01,'=CMD|' /C calc'!A0,'+1+1,192.168.1.105,Wi-Fi,'@SUM(1+1),-55,",
            ),
        )
        assertTrue(
            rows[2].startsWith(
                "AA:BB:CC:DD:EE:02,\"'  =HYPERLINK(\"\"http://evil\"\",\"\"click\"\")\",'-2+3,192.168.1.105,Wi-Fi,'\tGuest,-55,",
            ),
        )
        // Row 3 has embedded \r and \n inside quoted cells, so verify directly on the raw CSV payload.
        assertTrue(csv.contains("AA:BB:CC:DD:EE:03,\"'\r=1+1\",My-Router,192.168.1.105,Wi-Fi,\"' \n+cmd\",-55,"))
    }

    @Test
    fun `operations csv neutralizes formula prefixes across text columns`() {
        val ops = CsvExporter.operationsCsv(
            listOf(
                ExportOperationRow(
                    requestedAt = 1_767_261_600_000L, // 2026-01-01T10:00:00Z
                    type = "=WIFI_EDIT",
                    target = "+wlan0,guest",
                    maskedNewValue = "-secret",
                    result = "@ERR",
                    verifiedReadBack = "  =IMPORTXML(\"http://evil\",\"//a\")",
                ),
            ),
            ZoneOffset.UTC,
            Locale.ENGLISH,
        )
        val rows = lines(ops)

        assertEquals(
            "2026-01-01T10:00:00Z,'=WIFI_EDIT,\"'+wlan0,guest\",'-secret,'@ERR,\"'  =IMPORTXML(\"\"http://evil\"\",\"\"//a\"\")\"",
            rows[1],
        )
    }
}
