package com.qusay.netiscontroller.domain.export

import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.DailyUsage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object CsvExporter {
    private const val BOM = "\uFEFF"
    private const val CRLF = "\r\n"
    private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')

    fun devicesCsv(
        devices: List<KnownDeviceView>,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String {
        val isArabic = locale.language == "ar"
        val header = if (isArabic) {
            "mac,الاسم,اسم_المضيف,العنوان,الاتصال,ssid,rssi,حزم_الارسال,حزم_الاستقبال,mac_عشوائي,الحالة,اول_ظهور,آخر_ظهور"
        } else {
            "mac,display_name,hostname,ip,connection,ssid,rssi,tx_packets,rx_packets,random_mac,status,first_seen,last_seen"
        }
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val rows = devices.map { device ->
            listOf(
                escapeText(device.mac),
                escapeText(device.displayName ?: device.customName ?: device.routerHostname),
                escapeText(device.routerHostname),
                escapeText(device.ip),
                escapeRaw(device.connection?.let { if (it == DeviceConnection.WIFI) "Wi-Fi" else "Wired / other" }),
                escapeText(device.ssid),
                escapeRaw(device.rssi?.toString()),
                escapeRaw(device.txPackets?.toString()),
                escapeRaw(device.rxPackets?.toString()),
                escapeRaw(device.isRandomMac.toString()),
                escapeRaw(device.status.name.lowercase().replaceFirstChar { it.uppercase() }),
                escapeRaw(Instant.ofEpochMilli(device.firstSeen).atZone(zone).format(formatter)),
                escapeRaw(Instant.ofEpochMilli(device.lastSeen).atZone(zone).format(formatter)),
            ).joinToString(",")
        }
        return buildCsv(listOf(header) + rows)
    }

    fun usageCsv(
        daily: List<DailyUsage>,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
    ): String {
        val isArabic = locale.language == "ar"
        val header = if (isArabic) {
            "التاريخ,البايتات_التقديرية,الثواني_المغطاة,نسبة_التغطية"
        } else {
            "date,estimated_bytes,seconds_covered,coverage_percent"
        }
        val rows = daily.map { day ->
            listOf(
                escapeRaw(day.date.toString()),
                escapeRaw(day.estimatedBytes?.toString() ?: ""),
                escapeRaw(day.secondsCovered.toString()),
                escapeRaw(formatPercent(day.coverageRatio)),
            ).joinToString(",")
        }
        return buildCsv(listOf(header) + rows)
    }

    fun operationsCsv(
        rows: List<ExportOperationRow>,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
    ): String {
        val isArabic = locale.language == "ar"
        val header = if (isArabic) {
            "وقت_الطلب,النوع,الهدف,القيمة_الجديدة_المقنعة,النتيجة,قراءة_التحقق"
        } else {
            "requested_at,type,target,masked_new_value,result,verified_read_back"
        }
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val lines = rows.map { row ->
            listOf(
                escapeRaw(Instant.ofEpochMilli(row.requestedAt).atZone(zone).format(formatter)),
                escapeText(row.type),
                escapeText(row.target),
                escapeText(row.maskedNewValue),
                escapeText(row.result),
                escapeText(row.verifiedReadBack),
            ).joinToString(",")
        }
        return buildCsv(listOf(header) + lines)
    }

    private fun formatPercent(ratio: Double): String =
        String.format(Locale.US, "%.1f", ratio * 100.0)

    private fun buildCsv(lines: List<String>): String =
        BOM + lines.joinToString(CRLF) + CRLF

    private fun escapeText(value: String?): String =
        if (value == null) "" else escapeRaw(neutralizeFormula(value))

    private fun neutralizeFormula(value: String): String {
        if (value.isEmpty()) return value
        val first = value[0]
        val firstNonWhitespace = value.firstOrNull { !it.isWhitespace() }
        val needsPrefix = first in FORMULA_PREFIXES ||
            (firstNonWhitespace != null && firstNonWhitespace in FORMULA_PREFIXES)
        return if (needsPrefix) "'$value" else value
    }

    private fun escapeRaw(value: String?): String {
        if (value == null) return ""
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }
}
