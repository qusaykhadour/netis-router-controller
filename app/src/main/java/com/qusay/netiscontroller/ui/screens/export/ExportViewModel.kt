package com.qusay.netiscontroller.ui.screens.export

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.repository.ExportRepository
import com.qusay.netiscontroller.domain.export.CsvExporter
import com.qusay.netiscontroller.domain.export.PdfReportBuilder
import com.qusay.netiscontroller.domain.usage.BillingCycle
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.platform.ExportFileWriter
import com.qusay.netiscontroller.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

enum class ExportAction {
    DEVICES_CSV,
    USAGE_CSV,
    OPERATIONS_CSV,
    PDF_REPORT,
}

enum class ExportMessage { SAVED, FAILED }

@HiltViewModel
class ExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exportRepo: ExportRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {

    private val _message = MutableStateFlow<ExportMessage?>(null)
    val message: StateFlow<ExportMessage?> = _message.asStateFlow()

    fun export(action: ExportAction, uri: Uri, range: DateRange? = null) {
        viewModelScope.launch {
            try {
                val targetRange = range ?: BillingCycle.lastDaysRange(clock.now(), 30, zone)
                val data = exportRepo.collect(targetRange, zone)
                val locale = Locale.getDefault()
                val bytes = when (action) {
                    ExportAction.DEVICES_CSV ->
                        CsvExporter.devicesCsv(data.devices, zone, locale).toByteArray(Charsets.UTF_8)
                    ExportAction.USAGE_CSV ->
                        CsvExporter.usageCsv(data.usageDaily, zone, locale).toByteArray(Charsets.UTF_8)
                    ExportAction.OPERATIONS_CSV ->
                        CsvExporter.operationsCsv(data.operations, zone, locale).toByteArray(Charsets.UTF_8)
                    ExportAction.PDF_REPORT ->
                        PdfReportBuilder.build(data, zone, locale)
                }
                ExportFileWriter.write(context.contentResolver, uri, bytes)
                _message.value = ExportMessage.SAVED
            } catch (e: Exception) {
                _message.value = ExportMessage.FAILED
            }
        }
    }
}
