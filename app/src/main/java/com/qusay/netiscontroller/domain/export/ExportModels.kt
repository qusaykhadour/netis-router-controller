package com.qusay.netiscontroller.domain.export

import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.usage.DailyUsage
import com.qusay.netiscontroller.domain.usage.DateRange

data class ExportData(
    val generatedAt: Long,
    val devices: List<KnownDeviceView>,
    val usageDaily: List<DailyUsage>,
    val range: DateRange,
    val rangeLabel: String,
    val operations: List<ExportOperationRow>,
    val routerModel: String?,
    val routerVersion: String?,
)

data class ExportOperationRow(
    val requestedAt: Long,
    val type: String,
    val target: String?,
    val maskedNewValue: String?,
    val result: String,
    val verifiedReadBack: String?,
)
