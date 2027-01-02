package com.qusay.netiscontroller.ui.screens.export

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.platform.ExportFileWriter
import com.qusay.netiscontroller.ui.components.InfoCard

@Composable
fun ExportSection(
    onExport: (ExportAction, Uri, DateRange?) -> Unit,
    message: ExportMessage?,
    modifier: Modifier = Modifier,
    range: DateRange? = null,
) {
    val devicesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFileWriter.MIME_CSV),
    ) { uri -> if (uri != null) onExport(ExportAction.DEVICES_CSV, uri, range) }
    val usageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFileWriter.MIME_CSV),
    ) { uri -> if (uri != null) onExport(ExportAction.USAGE_CSV, uri, range) }
    val operationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFileWriter.MIME_CSV),
    ) { uri -> if (uri != null) onExport(ExportAction.OPERATIONS_CSV, uri, range) }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFileWriter.MIME_PDF),
    ) { uri -> if (uri != null) onExport(ExportAction.PDF_REPORT, uri, range) }
    val devicesFilename = stringResource(R.string.export_devices_filename)
    val usageFilename = stringResource(R.string.export_usage_filename)
    val operationsFilename = stringResource(R.string.export_operations_filename)
    val reportFilename = stringResource(R.string.export_report_filename)
    val canExport = message != ExportMessage.IN_PROGRESS

    InfoCard(title = stringResource(R.string.export_section_title)) {
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { devicesLauncher.launch(devicesFilename) },
                enabled = canExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.export_devices_csv))
            }
            OutlinedButton(
                onClick = { usageLauncher.launch(usageFilename) },
                enabled = canExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.export_usage_csv))
            }
            OutlinedButton(
                onClick = { operationsLauncher.launch(operationsFilename) },
                enabled = canExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.export_operations_csv))
            }
            OutlinedButton(
                onClick = { pdfLauncher.launch(reportFilename) },
                enabled = canExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.export_pdf_report))
            }
            if (message != null) {
                Text(
                    text = stringResource(
                        when (message) {
                            ExportMessage.IN_PROGRESS -> R.string.export_in_progress
                            ExportMessage.SAVED -> R.string.export_saved
                            ExportMessage.FAILED -> R.string.export_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message == ExportMessage.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}
