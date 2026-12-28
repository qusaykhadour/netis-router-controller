package com.qusay.netiscontroller.domain.blocking

import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacFilterPlannerTest {
    private val target = "02:00:00:00:00:02"
    private val filter = FilterData(true, 1, emptyList(), false, false)
    private val protected = ProtectedDevices(localIps = setOf("192.168.1.102"), routerMacs = setOf("30:07:5c:49:1b:c8"), routerIps = setOf("192.168.1.1"))

    @Test fun `blacklist allows documented deny plan`() {
        val result = MacFilterPlanner.planBlock(target, "Kg==", filter, protected, "192.168.1.120", "phone")
        assertTrue(result is BlockPlanResult.Ready)
        val request = (result as BlockPlanResult.Ready).request
        assertEquals("mac_filter", request.fields["app"])
        assertEquals("add", request.fields["macFilterList"])
        assertEquals("0", request.fields["rule"])
    }

    @Test fun `disabled or whitelist filters refuse block`() {
        assertEquals(BlockRefusal.FilterDisabled, (MacFilterPlanner.planBlock(target, "", filter.copy(enabled = false), protected, null, null) as BlockPlanResult.Refused).reason)
        assertEquals(BlockRefusal.WhitelistMode, (MacFilterPlanner.planBlock(target, "", filter.copy(mode = 0), protected, null, null) as BlockPlanResult.Refused).reason)
    }

    @Test fun `router and local device are protected`() {
        assertEquals(BlockRefusal.ProtectedDevice, (MacFilterPlanner.planBlock(target, "", filter, protected, "192.168.1.102", null) as BlockPlanResult.Refused).reason)
        assertEquals(BlockRefusal.ProtectedDevice, (MacFilterPlanner.planBlock("30:07:5c:49:1b:c8", "", filter, protected, null, null) as BlockPlanResult.Refused).reason)
    }

    @Test fun `deny entries are normalized and isBlocked is read only`() {
        val data = filter.copy(list = listOf(MacFilterEntry(4, "02-00-00-00-00-02", 0, "Kg==", "*", 127, "all")))
        assertEquals(target, MacFilterInspector.denyEntries(data).single().mac)
        assertTrue(MacFilterInspector.isBlocked(target, data))
        assertEquals(BlockRefusal.AlreadyBlocked, (MacFilterPlanner.planBlock(target, "", data, protected, null, null) as BlockPlanResult.Refused).reason)
    }

    @Test fun `unblock requires existing deny rule and preserves id and comment`() {
        val entry = MacFilterEntry(4, target, 0, "Kg==", "*", 127, "all")
        val result = MacFilterPlanner.planUnblock(entry, filter.copy(list = listOf(entry)))
        assertTrue(result is BlockPlanResult.Ready)
        val request = (result as BlockPlanResult.Ready).request
        assertEquals("del", request.fields["macFilterList"])
        assertEquals("4", request.fields["id"])
        assertEquals("Kg==", request.fields["comment"])
    }
}
