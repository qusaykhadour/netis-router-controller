package com.qusay.netiscontroller.ui.screens.export

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.ExportRepository
import com.qusay.netiscontroller.domain.export.CsvExporter
import com.qusay.netiscontroller.domain.export.ExportData
import com.qusay.netiscontroller.domain.export.PdfReportBuilder
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.platform.ExportFileWriter
import com.qusay.netiscontroller.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

enum class ExportAction {
    DEVICES_CSV,
    USAGE_CSV,
    OPERATIONS_CSV,
    PDF_REPORT,
}

enum class ExportMessage { IN_PROGRESS, SAVED, FAILED }

internal class ExportAttempts {
    private val _message = MutableStateFlow<ExportMessage?>(null)
    val message: StateFlow<ExportMessage?> = _message.asStateFlow()

    suspend fun run(export: suspend () -> Unit) {
        val previous = _message.value
        if (previous == ExportMessage.IN_PROGRESS ||
            !_message.compareAndSet(previous, ExportMessage.IN_PROGRESS)
        ) return

        // Keep ownership until even a non-cooperative provider has returned.
        var result: ExportMessage? = null
        try {
            currentCoroutineContext().ensureActive()
            val outcome = try {
                export()
                ExportMessage.SAVED
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ExportMessage.FAILED
            }
            currentCoroutineContext().ensureActive()
            result = outcome
        } finally {
            _message.value = result
        }
    }
}

@HiltViewModel
class ExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exportRepo: ExportRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {

    private val attempts = ExportAttempts()
    val message: StateFlow<ExportMessage?> = attempts.message

    fun export(action: ExportAction, uri: Uri, range: DateRange? = null, locale: Locale = Locale.getDefault()) {
        viewModelScope.launch {
            attempts.run {
                val targetRange = range ?: BillingCycle.lastDaysRange(clock.now(), 30, zone)
                exportToStream(
                    action = action,
                    zone = zone,
                    locale = locale,
                    collect = { exportRepo.collect(targetRange, zone) },
                    open = { context.contentResolver.openOutputStream(uri) },
                )
            }
        }
    }
}

internal suspend fun exportToStream(
    action: ExportAction,
    zone: ZoneId,
    locale: Locale,
    collect: suspend () -> ExportData,
    open: () -> OutputStream?,
    renderPdf: (ExportData, ZoneId, Locale) -> ByteArray = PdfReportBuilder::build,
    cpu: CoroutineDispatcher = Dispatchers.Default,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    val bytes = withContext(cpu) {
        val data = collect()
        ensureActive()
        when (action) {
            ExportAction.DEVICES_CSV ->
                CsvExporter.devicesCsv(data.devices, zone, locale).toByteArray(Charsets.UTF_8)
            ExportAction.USAGE_CSV ->
                CsvExporter.usageCsv(data.usageDaily, zone, locale).toByteArray(Charsets.UTF_8)
            ExportAction.OPERATIONS_CSV ->
                CsvExporter.operationsCsv(data.operations, zone, locale).toByteArray(Charsets.UTF_8)
            ExportAction.PDF_REPORT -> renderPdf(data, zone, locale)
        }
    }
    ExportFileWriter.write(bytes, open, io)
}
