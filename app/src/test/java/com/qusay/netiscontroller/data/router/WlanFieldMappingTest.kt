package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.operations.Feature
import com.qusay.netiscontroller.data.operations.snapshot
import com.qusay.netiscontroller.data.operations.wirelessFields
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class WlanFieldMappingTest {
    @Test fun flagsUseTheDocumentedPolarityAndMissingFlagsStayUnknown() {
        val json = JsonParser.parseString("""{"wl2g_idx":0,"wlan":[
            {"wlanEnabled":1,"broadSSID":0,"wscEnabled":1},
            {"wlanEnabled":"0","broadSSID":"1","wscEnabled":"0"},
            {"wlanEnabled":false,"wscEnabled":true}, {}, {}, {"wlanMode":1}]}""").asJsonObject
        val wlan = json.toWlanData()
        assertEquals(false, wlan.mainSlot?.hiddenState)
        assertEquals(true, wlan.mainSlot?.wscEnabled)
        assertEquals(listOf(1, 2, 3, 4), wlan.guestSlots.map { it.index })
        assertEquals(true, wlan.guestSlots[0].hiddenState)
        assertEquals(false, wlan.guestSlots[0].wscEnabled)
        assertEquals(false, wlan.guestSlots[1].enabledState)
        assertNull(wlan.guestSlots[1].hiddenState)
        assertNull(wlan.guestSlots[2].enabledState)
    }

    @Test fun guestPreviewPreservesWireArrayIndexWhenAnEarlierEntryIsMissing() {
        val json = JsonParser.parseString("""{"wl2g_idx":0,"wlan":[{}, null,
            {"ssid":"R3Vlc3Q=","wlanEnabled":true,"broadSSID":0},
            {"ssid":"T3RoZXI="}]}""").asJsonObject
        val fields = snapshot(Feature.GUEST, json).values
        assertEquals("Guest", fields["ssid"])
        assertEquals("1", fields["wlanEnabled"])
        assertEquals("0", fields["broadSSID"])
    }

    @Test fun guestPageDoesNotShowOtherFirmwareSlotsWhenItsSlotIsMissing() {
        val json = JsonParser.parseString("""{"wl2g_idx":0,"wlan":[{}, {"ssid":"T3RoZXI="}, null]}""").asJsonObject
        assertNull(json.toWlanData().webGuestSlot)
        assertTrue(snapshot(Feature.GUEST, json).values.isEmpty())
    }

    @Test fun polledAndExplicitWirelessReadsUseTheSameFlagsAndSettings() {
        val json = JsonParser.parseString("""{"wl2g_idx":1,"upnpEnabled":true,"wlan":[
            {"wscEnabled":1}, {"wscEnabled":"0","wscConfigured":1,"regDomain":"11","aggregation":false},
            null, {"ssid":"R3Vlc3Q=","wlanEnabled":0,"broadSSID":1,"encrypt":4}]}""").asJsonObject
        val wlan = json.toWlanData()
        assertEquals(3, wlan.webGuestSlot?.index)
        assertEquals(false, wlan.mainSlot?.wscEnabled)
        assertEquals(11, wlan.mainSlot?.regDomain)
        for (page in listOf(Feature.GUEST, Feature.WPS, Feature.ADVANCED)) {
            assertEquals(snapshot(page, json).values, wirelessFields(page, wlan))
        }
        assertEquals("0", wirelessFields(Feature.WPS, wlan)["wscEnabled"])
        assertEquals("1", wirelessFields(Feature.GUEST, wlan)["broadSSID"])
        assertEquals("1", wirelessFields(Feature.ADVANCED, wlan)["upnpEnabled"])
        assertEquals("0", wirelessFields(Feature.ADVANCED, wlan)["aggregation"])
    }

    @Test fun missingRadioAndClientListAreNotAnEmptyLiveClientList() {
        val missing = JsonParser.parseString("""{"wlanInfo":[null,{"st_channel":13}]}""").asJsonObject
        assertNull(missing.toWlanData().radio)
        val partial = JsonParser.parseString("""{"wlanInfo":[{"st_channel":3}]}""").asJsonObject
        assertEquals(3, partial.toWlanData().radio?.actualChannel)
        assertEquals(false, partial.toWlanData().radio?.clientsReported)
    }

    @Test fun repeaterReadsItsOwnSlotAndDoesNotCarryItsPassword() {
        val json = JsonParser.parseString("""{"wl2g_idx":0,"dhcpEnabled":2,"wlan":[{"ssid":"TWFpbg=="},
            null, null, null, null, {"ssid":"VXBsaW5r","encrypt":4,"wpaPskType":2,"wpaPsk":"masked-fixture"}]}""").asJsonObject
        val fields = snapshot(Feature.EXTENDER, json).values
        assertEquals(mapOf("radio" to "0", "dhcpEnabled" to "2", "ssid" to "Uplink", "encrypt" to "4", "wpaPskType" to "2"), fields)
    }

    @Test fun applicationFlagsKeepUnknownValuesAbsent() {
        val json = JsonParser.parseString("""{"igmpProxyEnabled":false,"igmpSnoopEnabled":"unknown"}""").asJsonObject
        assertEquals(mapOf("igmpProxyEnabled" to "0"), snapshot(Feature.IGMP, json).values)
    }
}
