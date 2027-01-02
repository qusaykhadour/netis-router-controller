package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec
import org.junit.Assert.*
import org.junit.Test

class ApplicationPreviewTest {
    private val virtual = mapOf("comment" to "desk", "ipAddr" to "192.0.2.8", "proto" to "3", "extA" to "443", "intA" to "8443")
    private val common = mapOf("comment" to "quiet", "rule" to "0", "day" to "127", "proto" to "3")
    private fun bad(page: Feature, values: Fields, action: String = "save") {
        assertThrows(IllegalArgumentException::class.java) { review(page, values, action) }
    }

    @Test fun templateListAndUdpExceptions() {
        assertEquals(13, portTemplates.size)
        assertEquals(listOf(53, 500, 22321), portTemplates.filter { it.proto == "2" }.map { it.port }.sorted())
        assertEquals(3389, portTemplates.single { it.label == R.string.service_windows_terminal }.port)
    }
    @Test fun singlePortAndRangesAndId() {
        val add = review(PORT, virtual, "add").steps.single()
        assertEquals("443-443", add["extPort"]); assertEquals("8443-8443", add["intPort"])
        assertEquals("virtual", add["app"]); assertFalse("id" in add)
        val edit = virtual + mapOf("extB" to "448", "intB" to "8448", "id" to "0")
        assertEquals("0", review(PORT, edit, "mod").steps.single()["id"])
        assertEquals("desk", review(PORT, edit, "del").steps.single()["comment"])
    }
    @Test fun portRangeRejectsShapeAndAddressErrors() {
        for (k in listOf("extB" to "442", "intB" to "8444", "proto" to "-1", "ipAddr" to "256.1.1.1",
            "extA" to "0", "intA" to "65536", "comment" to "x".repeat(32))) bad(PORT, virtual + k, "add")
        bad(PORT, virtual, "mod"); bad(PORT, virtual, "del")
    }
    @Test fun portClearOnlyTargetsPortList() {
        val f = review(PORT, virtual, "del_all").steps.single()
        assertEquals("del_all", f["portFwList_set"]); assertFalse("ipAddr" in f)
    }
    @Test fun dmzOmitsStaleHostWhenDisabled() {
        assertFalse("dmzHost" in review(DMZ, mapOf("dmzEnabled" to "0", "dmzHost" to "bad")).steps.single())
        bad(DMZ, mapOf("dmzEnabled" to "1"))
        assertEquals("192.0.2.3", review(DMZ, mapOf("dmzEnabled" to "1", "dmzHost" to "192.0.2.3")).steps.single()["dmzHost"])
    }
    @Test fun ddnsMasksBothCredentialsAndEnforcesProvider() {
        val f = mapOf("ddnsEnabled" to "1", "ddnsType" to "5", "ddnsUsername" to "test-user", "ddnsPassword" to "test-input", "ddnsDomainName" to "box.example")
        val p = review(DDNS, f)
        assertEquals("add", p.steps.single()["ddns_set"])
        listOf("test-user", "test-input").forEach { assertFalse(p.steps.toString().contains(it)); assertFalse(p.steps.toString().contains(Base64Codec.encodeUtf8(it))) }
        bad(DDNS, f + ("ddnsType" to "1")); bad(DDNS, f + ("ddnsPassword" to "x".repeat(33)))
    }
    @Test fun remoteMaskOmitsUnavailableAndReadOnlyServices() {
        val f = mapOf("HTTPPort" to "80", "HTTPLan" to "1", "HTTPWan" to "1", "PINGWan" to "1", "remoteHTTPS" to "443,3", "SSHAbsent" to "1", "TR069Absent" to "1")
        val out = review(REMOTE, f).steps.single()
        assertEquals("80,3", out["remoteHTTP"]); assertEquals("0,2", out["remotePING"])
        assertTrue(setOf("remoteSSH", "remoteHTTPS", "remoteFTP", "mode_name", "remoteTR069").none(out::containsKey))
        bad(REMOTE, f + ("HTTPPort" to "0"))
    }
    @Test fun proxyAndSnoopingAreIndependent() {
        val out = review(IGMP, mapOf("igmpSnoopEnabled" to "1", "igmpProxyEnabled" to "0")).steps.single()
        assertEquals("1", out["igmpSnoopEnabled"]); assertEquals("0", out["igmpProxyEnabled"]); assertFalse("mode_name" in out)
        bad(IGMP, mapOf("igmpProxyEnabled" to "2"))
    }
    @Test fun vpnHasFourSeparatePassThroughFlags() {
        val out = review(VPN, mapOf("vpnPassthruIPsecEnabled" to "1")).steps.single()
        assertEquals(4, out.keys.count { it.startsWith("vpnPassthru") }); assertEquals("1", out["vpnPassthruIPsecEnabled"])
    }
    @Test fun iptvModesNeverMixFields() {
        val auto = review(IPTV, mapOf("iptvMode" to "0", "iptvPort" to "1")).steps.single()
        assertFalse("iptvPort" in auto)
        assertEquals("1", review(IPTV, mapOf("iptvMode" to "1", "iptvPort" to "1")).steps.single()["iptvPort"])
        bad(IPTV, mapOf("iptvMode" to "1", "iptvPort" to "2"))
    }
    @Test fun vlanLimitsAndHardwareLanCount() {
        val v = mapOf("iptvMode" to "2", "vlanNetVid" to "0", "vlanIptvVid" to "1", "vlanVoipVid" to "4094",
            "vlanNetPri" to "0", "vlanIptvPri" to "7", "vlanVoipPri" to "4", "iptvLanNumber" to "1", "iptvLan1Mode" to "2")
        val out = review(IPTV, v).steps.single()
        assertEquals("1", out["iptvTagEnabled"]); assertFalse("iptvLan2Mode" in out)
        for (k in listOf("vlanVoipVid" to "0", "vlanIptvVid" to "4095", "vlanNetPri" to "8", "iptvLanNumber" to "5")) bad(IPTV, v + k)
    }
    @Test fun dnsFilterUsesDifferentAppsForDeletion() {
        val f = common + ("url" to "example.org")
        val add = review(DNS, f, "add").steps.single()
        assertEquals("dns_filter", add["app"]); assertEquals("all", add["time"])
        assertEquals("example.org", Base64Codec.decodeUtf8(add["url"]))
        assertEquals(mapOf("app" to "url_filter", "wl_link" to "0", "urlFilterList" to "del", "id" to "3"), review(DNS, mapOf("id" to "3"), "del").steps.single())
        assertEquals("del_all", review(DNS, emptyMap(), "del_all").steps.single()["urlFilterList_set"])
    }
    @Test fun globalModeNeverBecomesAnIndividualRule() {
        for (page in listOf(IP, MAC, DNS, IPV6)) {
            val f = review(page, mapOf("enabled" to "1", "mode" to "0", "rule" to "1")).steps.single()
            assertEquals("0", f.entries.single { it.key.endsWith("FilterMode") }.value); assertFalse("rule" in f)
        }
    }
    @Test fun parentalDaysAndTimesAreStrict() {
        val row = common + mapOf("macAddr" to "02:00:00:00:00:01", "day" to "96", "from" to "00:00", "until" to "23:59")
        assertEquals("all", review(MAC, row, "add").steps.single()["time"])
        assertEquals("00:00-19:00", review(MAC, row + ("until" to "19:00"), "add").steps.single()["time"])
        for (k in listOf("day" to "0", "day" to "128", "until" to "24:00", "from" to "", "macAddr" to "bad")) bad(MAC, row + k, "add")
    }
    @Test fun ipv4RangeAndProtocolPortBranch() {
        val row = common + mapOf("srcKind" to "3", "src1" to "192.0.2.4", "src2" to "192.0.2.6", "destKind" to "0", "proto" to "1", "start" to "65535")
        val out = review(IP, row, "add").steps.single()
        assertEquals("0,0.0.0.0,0.0.0.0", out["destHost"]); assertEquals("65535-65535", out["port"])
        assertFalse("port" in review(IP, row + ("proto" to "4"), "add").steps.single())
        bad(IP, row + ("src2" to "192.0.2.1"), "add")
    }
    @Test fun ipv6AllLiteralAndPrefix() {
        assertEquals("0 ::/128", review(IPV6, common + ("kind" to "0"), "add").steps.single()["host"])
        val f = common + mapOf("kind" to "2", "address" to "2001:db8::", "prefix" to "64", "proto" to "5")
        assertEquals("2,2001:db8::/64", review(IPV6, f, "add").steps.single()["host"])
        bad(IPV6, f + ("prefix" to "129"), "add"); bad(IPV6, f + ("address" to "example.org"), "add")
    }
    @Test fun noRawCredentialsInSnapshots() {
        val raw = Json.parseToJsonElement("""{"ddnsPassword":"never-copy","ddnsUsername":"private","ddnsEnabled":1,"ddnsInfo":"connected","unknown":"hidden"}""").jsonObject
        assertEquals(mapOf("ddnsEnabled" to "1", "ddnsInfo" to "connected"), snapshot(DDNS, raw).values)
    }
    @Test fun storedRowsAreEditableWithoutReencodingText() {
        val raw = Json.parseToJsonElement("""{"portFwList":[{"comment":"ZGVzaw==","id":1,"extPort":"82-83","intPort":"80-81","ipAddr":"192.0.2.1","proto":1}]}""").jsonObject
        val row = snapshot(PORT, raw).rows.single()
        assertEquals("desk", row["comment"]); assertEquals("82-83", review(PORT, row, "mod").steps.single()["extPort"])
    }
}
