package com.qusay.netiscontroller.domain.notifications

import com.qusay.netiscontroller.domain.devices.KnownDeviceView

interface DeviceEventNotifier {
    suspend fun notifyNewDevices(devices: List<KnownDeviceView>)
}
