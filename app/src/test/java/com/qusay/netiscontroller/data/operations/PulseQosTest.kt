package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.*
import com.qusay.netiscontroller.ui.theme.netisColorScheme
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PulseQosTest {
    private val mac = "02:00:00:00:00:02"
    private val client = ArpClient(1, "192.0.2.10", mac, "Kg==", null, false, 0, 0, 0)
    private val q = QosData(true, 10, 25, 0, emptyList())
    private val base = QosSnapshot(q, listOf(client), "02:00:00:00:00:01")
    private val rule = QosRule(3, null, mac, 0, 0, 0, 65535)
    private val limited = base.copy(qos = q.copy(ruleCount = 1, rules = listOf(rule)),
        clients = listOf(client.copy(isQos = true, qosIndex = 3, qosUpLimit = 0, qosDownLimit = 65535)))

    @Test fun pulseUsesReferenceDarkPalette() {
        val colors = netisColorScheme(true)
        assertEquals(Color(0xff66d8ff), colors.primary)
        assertEquals(Color(0xfff3f9ff), colors.onSurface)
        assertEquals(Color(0xff111e2f), colors.surface)
        assertNotEquals(colors.background, netisColorScheme(false).background)
    }

    @Test fun deviceCeilingsAreNotLineRates() {
        val f = base.device(mac, "0", "65535")!!.fields
        assertEquals(mapOf("app" to "qos", "qosList" to "add", "id" to "0", "macAddr" to mac,
            "comment" to "Kg==", "rate_up" to "0", "rate_down" to "0", "ceil_up" to "0",
            "ceil_down" to "65535", "wl_link" to "0"), f)
        for (bad in listOf("", "-1", "+3", "1.1", "65536", "000000", "42 ")) {
            assertNull(base.device(mac, bad, "1")); assertNull(base.device(mac, "1", bad))
        }
    }

    @Test fun disableNeedsExplicitConfirmationAndNeverClearsRules() {
        assertNull(limited.line(false, "0", "1000", false))
        val f = limited.line(false, "0", "1000", true)!!.fields
        assertEquals(mapOf("mode_name" to "skk_set", "app" to "qos", "qos_arg_set" to "save",
            "wl_link" to "0", "qosEnabled" to "0", "qosSpeed_up" to "0", "qosSpeed_down" to "1000"), f)
        assertNull(base.line(true, "1001", "0", true))
        assertNull(base.copy(qos = q.copy(wireRateMbps = 100)).line(true, "10", "101", false))
    }

    @Test fun updateAndRemoveAreDifferentActions() {
        val f = limited.device(mac, "0", "0")!!.fields
        assertEquals("mod", f["qosList"]); assertEquals("3", f["id"])
        assertEquals("del", limited.device(mac, "0", "0", remove = true)!!.fields["qosList"])
        assertNull(base.device(mac, "0", "0", remove = true))
        assertNull(base.copy(qos = q.copy(enabled = false)).device(mac, "0", "5"))
        assertNull(base.copy(clients = limited.clients).device(mac, "1", "1"))
        assertNull(base.device("02:00:00:00:00:99", "1", "1"))
    }

    @Test fun closedGateMakesNoRequests() = runTest {
        val gateway = QosGateway(DisabledRouterWriteGate(), { error("no reads") }, { _, _ -> error("no writes") })
        assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), gateway.execute(base.device(mac,"0","65535")!!))
    }

    @Test fun successNeedsFreshBaselineOnePostAndReadback() = runTest {
        val open = object : RouterWriteGate { override val enabled = true }
        val request = base.device(mac, "0", "65535")!!
        for ((first, last, expected) in listOf(Triple(base, limited, true), Triple(limited, limited, false), Triple(base, base, false))) {
            var reads = 0
            val paths = mutableListOf<String>()
            val gateway = QosGateway(open, { if (reads++ == 0) first else last }, { path, _ ->
                paths += path
                if (paths.size == 1) "SETTING" else "SUCCESS"
            })
            assertEquals(expected, gateway.execute(request) is OperationResult.Success)
            assertEquals(if (first == base) listOf(NetisPaths.SKK_SET, NetisPaths.RESULT) else emptyList(), paths)
        }
    }
}
