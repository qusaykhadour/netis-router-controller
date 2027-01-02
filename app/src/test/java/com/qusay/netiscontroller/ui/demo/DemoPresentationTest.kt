package com.qusay.netiscontroller.ui.demo

import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.PulseRoutes
import com.qusay.netiscontroller.ui.screens.pulseTabRoute
import com.qusay.netiscontroller.ui.screens.settings.NetworkPanel
import org.junit.Assert.assertEquals
import org.junit.Test

class DemoPresentationTest {
    @Test fun `LAN and WAN shortcuts show only their own status card`() {
        assertEquals(listOf(NetworkPanel.LAN), demoNetworkPanels(PulseRoutes.LAN))
        assertEquals(listOf(NetworkPanel.WAN), demoNetworkPanels(PulseRoutes.WAN))
    }

    @Test fun `both network overviews retain addressing and time cards`() {
        val overview = listOf(NetworkPanel.WAN, NetworkPanel.LAN, NetworkPanel.TIME)
        assertEquals(overview, demoNetworkPanels(PulseRoutes.NETWORK))
        assertEquals(overview, demoNetworkPanels(AppRoutes.NETWORK))
    }

    @Test fun `application shortcuts retain their tab even through global limits`() {
        for (child in listOf(PulseRoutes.CLIENTS, PulseRoutes.BLOCKED)) {
            assertEquals(PulseRoutes.APPS, pulseTabRoute(child, demoParent = PulseRoutes.APPS))
        }
        assertEquals(PulseRoutes.APPS, pulseTabRoute(PulseRoutes.CLIENTS, demoParent = PulseRoutes.QOS))
    }

    @Test fun `home and devices shortcuts and live routes keep their original tabs`() {
        assertEquals(PulseRoutes.HOME, pulseTabRoute(PulseRoutes.CLIENTS, demoParent = AppRoutes.DEVICES))
        assertEquals(PulseRoutes.HOME, pulseTabRoute(PulseRoutes.BLOCKED, demoParent = PulseRoutes.HOME))
        assertEquals(PulseRoutes.HOME, pulseTabRoute(PulseRoutes.CLIENTS))
        assertEquals(PulseRoutes.HOME, pulseTabRoute(PulseRoutes.BLOCKED))
        assertEquals(PulseRoutes.NETWORK, pulseTabRoute(PulseRoutes.LAN))
        assertEquals(PulseRoutes.APPS, pulseTabRoute(AppRoutes.USAGE))
        assertEquals(AppRoutes.SETTINGS, pulseTabRoute(AppRoutes.ROUTER_INFO))
    }
}
