package com.qusay.netiscontroller.domain.export

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object PdfReportBuilder {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40

    fun reportLines(data: ExportData, zone: ZoneId, locale: Locale): List<String> {
        val isArabic = locale.language == "ar"
        val unavailable = if (isArabic) "غير متاح" else "Unavailable"
        val lines = mutableListOf<String>()
        lines += if (isArabic) "تقرير راوتر Netis (استهلاك تقديري)" else "Netis Router Report (estimated usage)"
        lines += if (isArabic) {
            "الموديل: ${data.routerModel ?: unavailable}"
        } else {
            "Model: ${data.routerModel ?: unavailable}"
        }
        lines += if (isArabic) {
            "الإصدار: ${data.routerVersion ?: unavailable}"
        } else {
            "Version: ${data.routerVersion ?: unavailable}"
        }
        val generatedAt = Instant.ofEpochMilli(data.generatedAt).atZone(zone)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val rangeEnd = Instant.ofEpochMilli((data.range.endExclusive - 1).coerceAtLeast(data.range.startInclusive))
            .atZone(zone)
            .toLocalDate()
            .toString()
        val rangeStart = Instant.ofEpochMilli(data.range.startInclusive)
            .atZone(zone)
            .toLocalDate()
            .toString()
        lines += if (isArabic) {
            "تاريخ الإنشاء: $generatedAt"
        } else {
            "Generated at: $generatedAt"
        }
        lines += if (isArabic) {
            "فترة الاستهلاك: $rangeStart – $rangeEnd"
        } else {
            "Usage period: $rangeStart – $rangeEnd"
        }
        lines += if (isArabic) {
            "ملخص الاستهلاك التقديري:"
        } else {
            "Estimated usage summary:"
        }
        val daysWithData = data.usageDaily.filter { it.estimatedBytes != null }
        val nonNullBytes = daysWithData.mapNotNull { it.estimatedBytes }
        val totalBytes = if (nonNullBytes.isEmpty()) null else nonNullBytes.sum()
        val totalSeconds = data.usageDaily.sumOf { it.secondsCovered }
        lines += if (isArabic) {
            "الإجمالي التقديري: ${totalBytes?.let { "${formatBytes(it)} (${it} بايت)" } ?: "لا توجد بيانات"}"
        } else {
            "Estimated total: ${totalBytes?.let { "${formatBytes(it)} (${it} bytes)" } ?: "No data"}"
        }
        lines += if (isArabic) {
            "أيام ببيانات: ${daysWithData.size} من ${data.usageDaily.size} — الثواني المغطاة: $totalSeconds"
        } else {
            "Days with data: ${daysWithData.size} of ${data.usageDaily.size} — seconds covered: $totalSeconds"
        }
        lines += if (isArabic) {
            "قيمة تقديرية والفجوات غير محسوبة"
        } else {
            "Estimated value; gaps are not counted"
        }
        lines += ""
        lines += if (isArabic) "التفاصيل اليومية:" else "Daily details:"
        for (day in data.usageDaily) {
            val bytes = day.estimatedBytes
            lines += if (bytes == null) {
                if (isArabic) "${day.date}: لا توجد بيانات" else "${day.date}: No data"
            } else {
                if (isArabic) {
                    "${day.date}: ${formatBytes(bytes)} (${(day.coverageRatio * 1000).toLong() / 10.0}%)"
                } else {
                    "${day.date}: ${formatBytes(bytes)} (${(day.coverageRatio * 1000).toLong() / 10.0}%)"
                }
            }
        }
        lines += ""
        lines += if (isArabic) "الأجهزة (لقطة حالية):" else "Devices (current snapshot):"
        if (data.devices.isEmpty()) {
            lines += if (isArabic) "لا توجد أجهزة" else "No devices"
        } else {
            for (device in data.devices) {
                val name = device.displayName ?: device.customName ?: device.routerHostname ?: unavailable
                val status = when (device.status) {
                    DeviceStatus.ONLINE -> if (isArabic) "متصل" else "Online"
                    DeviceStatus.OFFLINE -> if (isArabic) "غير متصل" else "Offline"
                    DeviceStatus.STALE -> if (isArabic) "قديم" else "Stale"
                }
                lines += "$name | ${device.mac} | ${device.ip ?: unavailable} | $status"
            }
        }
        lines += ""
        lines += if (isArabic) "سجل العمليات (كل التواريخ):" else "Operations (all dates):"
        if (data.operations.isEmpty()) {
            lines += if (isArabic) "لا توجد عمليات" else "No operations"
        } else {
            for (op in data.operations) {
                val at = Instant.ofEpochMilli(op.requestedAt).atZone(zone)
                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                lines += "$at | ${op.type} | ${op.target ?: "-"} | ${op.maskedNewValue ?: "-"} | ${op.result} | ${op.verifiedReadBack ?: "-"}"
            }
        }
        return lines
    }

    private fun formatBytes(value: Long): String {
        if (value < 1024L) return "$value B"
        val units = listOf("KB", "MB", "GB", "TB")
        var scaled = value.toDouble() / 1024.0
        var index = 0
        while (scaled >= 1024.0 && index < units.lastIndex) {
            scaled /= 1024.0
            index++
        }
        return String.format(Locale.US, "%.1f %s", scaled, units[index])
    }

    // Only successfully started pages are owned. Nested use keeps cleanup failures secondary.
    internal fun <P> renderPages(
        document: Closeable,
        startPage: (Int) -> P,
        finishPage: (P) -> Unit,
        write: () -> ByteArray,
        drawPage: (P) -> Boolean,
    ): ByteArray = document.use {
        var number = 1
        do {
            val page = startPage(number++)
            val more = Closeable { finishPage(page) }.use { drawPage(page) }
        } while (more)
        write()
    }

    fun build(data: ExportData, zone: ZoneId, locale: Locale): ByteArray {
        val isArabic = locale.language == "ar"
        val lines = reportLines(data, zone, locale)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = android.graphics.Color.BLACK
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
            color = android.graphics.Color.BLACK
            typeface = Typeface.DEFAULT_BOLD
        }
        val direction = if (isArabic) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        val alignment = if (isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val contentWidth = PAGE_WIDTH - MARGIN * 2

        val pageBottom = PAGE_HEIGHT - MARGIN
        fun layoutLine(index: Int): StaticLayout {
            val line = lines[index]
            val paint = if (index == 0) titlePaint else textPaint
            return StaticLayout.Builder
                .obtain(line, 0, line.length, paint, contentWidth)
                .setAlignment(alignment)
                .setTextDirection(direction)
                .setIncludePad(false)
                .setLineSpacing(2f, 1f)
                .build()
        }

        var index = 0
        val document = PdfDocument()
        return renderPages(
            document = Closeable { document.close() },
            startPage = { number ->
                document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
            },
            finishPage = document::finishPage,
            write = {
                val out = ByteArrayOutputStream()
                document.writeTo(out)
                out.toByteArray()
            },
        ) { page ->
            val canvas = page.canvas
            var y = MARGIN.toFloat()
            while (index < lines.size) {
                val layout = layoutLine(index)
                // Leave the first non-fitting line for the next page, but always make progress.
                if (y > MARGIN && y + layout.height > pageBottom) break
                canvas.save()
                Closeable { canvas.restore() }.use {
                    canvas.translate(MARGIN.toFloat(), y)
                    layout.draw(canvas)
                }
                y += layout.height + 6f
                index++
            }
            index < lines.size
        }
    }
}
