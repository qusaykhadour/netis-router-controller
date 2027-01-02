package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.NetisPaths
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NetworkSettingsTest {
    private val mac = "02:00:00:00:00:10"
    private val second = "02:00:00:00:00:20"
    private val lan = Lan4("192.0.2.1", "255.255.255.0", true, "192.0.2.10", "192.0.2.200", "86400")
    private val row = Binding(7, "Desk", "192.0.2.10", mac)
    private val book = Reservations(lan.ip, lan.mask, lan.start, lan.end, true, 1, listOf(row))
    private val base = NetworkSnapshot("unit", mapOf("dhcpEnabled" to "13", "lanIpAddr" to lan.ip,
        "nic1Addr" to second, "macClone" to mac, "type" to "2", "dhcp" to "2"), book,
        mapOf("opMode" to "0", "dhcpEnabled" to "15", "wl2g_idx" to "0"))
    private fun wan(kind: WanKind) = Wan4(kind, mac, kind.maxMtu.toString(), user = "example", password = "test-input",
        ip = "198.51.100.3", mask = lan.mask, gateway = "198.51.100.1", server = "vpn.example.test")
    private fun bad(block: () -> Unit) { assertThrows(IllegalArgumentException::class.java) { block() } }

    @Test fun sixWireTypesUseTypeAndDhcpNotDropdownValues() {
        val expected = listOf("2:2", "1:0", "1:1", "2:0", "3:0", "4:0")
        assertEquals(expected, WanKind.values().map { kind ->
            val f = wan(kind).plan().fields
            assertEquals("skk_set", f["mode_name"]); assertEquals("wan", f["app"])
            assertEquals("mod", f["wan"]); assertFalse("wanType" in f)
            "${f["type"]}:${f["dhcp"]}"
        })
    }

    @Test fun mtuBoundariesByProtocol() {
        val maxima = listOf(1492, 1500, 1500, 1492, 1460, 1400)
        WanKind.values().forEachIndexed { i, k ->
            assertEquals(maxima[i], wan(k).plan().fields[k.mtuKey]?.toInt())
            wan(k).copy(mtu = "576").plan()
            bad { wan(k).copy(mtu = "575").plan() }; bad { wan(k).copy(mtu = "${maxima[i]+1}").plan() }
        }
    }

    @Test fun staticAndDualAccessDifferOnGateway() {
        assertEquals("198.51.100.1", wan(WanKind.STATIC).plan().fields["defGw"])
        val dual = wan(WanKind.DUAL).copy(staticLink = true).plan().fields
        assertEquals("1", dual["dhcp"]); assertTrue("ipAddr" in dual); assertFalse("defGw" in dual)
        assertFalse("ipAddr" in wan(WanKind.PPTP).plan().fields)
        assertEquals("1", wan(WanKind.PPTP).copy(staticLink = true, mppe = true).plan().fields["mppe"])
        bad { wan(WanKind.L2TP).copy(server = "").plan() }
    }

    @Test fun credentialsAreTransientAndMasked() {
        val input = wan(WanKind.PPPOE); val plan = input.plan()
        assertEquals(Base64Codec.encodeUtf8(input.password), plan.fields["pppPassword"])
        assertFalse(input.toString().contains(input.password)); assertFalse(plan.toString().contains("pppPassword"))
        assertFalse("pppPassword" in wan(WanKind.DYNAMIC).plan().fields)
        bad { input.copy(password = "").plan() }
    }

    @Test fun cloneAndRestoreOnlyFillTheWanField() {
        val input = wan(WanKind.DYNAMIC)
        assertEquals(mac, input.copy(mac = base.config.getValue("macClone")).plan().fields["mac"])
        assertEquals(second, input.copy(mac = base.config.getValue("nic1Addr")).plan().fields["mac"])
        bad { input.copy(mac = "ff:ff:ff:ff:ff:ff").plan() }; bad { input.copy(mac = "00:00:00:00:00:00").plan() }
    }

    @Test fun dnsAndStaticValidation() {
        val input = wan(WanKind.STATIC)
        assertEquals("0", input.plan().fields["dnsMode"])
        assertEquals("1", input.copy(dns2 = "192.0.2.3").plan().fields["dnsMode"])
        bad { input.copy(dns1 = "999.0.2.3").plan() }; bad { input.copy(mask = "255.0.255.0").plan() }
    }

    @Test fun dhcpOnlyChangesBitTwoAndNotTheWholeMask() {
        for (bits in 0..15) {
            val before = base.copy(config = base.config + ("dhcpEnabled" to bits.toString()))
            assertEquals((bits or 2).toString(), lan.plan(before).fields["dhcpEnabled"])
            assertEquals((bits and 13).toString(), lan.copy(enabled = false).plan(before).fields["dhcpEnabled"])
        }
        bad { lan.plan(base.copy(config = emptyMap())) }
    }

    @Test fun onlyIpChangeRequestsReboot() {
        assertEquals("lan", lan.plan(base).fields["app"]); assertFalse("reboot_set" in lan.plan(base).fields)
        val f = lan.copy(ip = "192.0.2.2").plan(base).fields
        assertEquals("reboot", f["app"]); assertEquals("1", f["reboot_set"]); assertEquals("save", f["lan_ip_set"])
    }

    @Test fun leasePoolAndMaskAreValidatedNumerically() {
        listOf("60", "2592000").forEach { lan.copy(lease = it).plan(base) }
        listOf("59", "2592001", "-1", "1e3").forEach { bad { lan.copy(lease = it).plan(base) } }
        bad { lan.copy(start = "192.0.2.201").plan(base) }; bad { lan.copy(end = "192.0.3.1").plan(base) }
        bad { lan.copy(start = lan.ip).plan(base) }; bad { lan.copy(end = "192.0.2.255").plan(base) }
        bad { lan.copy(ip = "192.0.2.030").plan(base) }
    }

    @Test fun lanDnsPreservesHiddenValues() {
        assertEquals("192.0.2.8", lan.copy(dns1 = "192.0.2.8").plan(base).fields["lanDns1"])
        bad { lan.copy(manualDns = true).plan(base) }
        assertEquals("1", lan.copy(manualDns = true, dns1 = "192.0.2.8").plan(base).fields["lanAutoDns"])
    }

    @Test fun statefulDhcpConvertsHexOnlyForStatefulMode() {
        assertFalse("ipv6LanDhcpMin" in Lan6(1).plan().fields)
        assertEquals("255", Lan6(2, "00FF", "ffff").plan().fields["ipv6LanDhcpMin"])
        bad { Lan6(2, "ff", "a").plan() }; bad { Lan6(2, "0", "10000").plan() }
    }

    @Test fun wanV6StaticUsesManualPrefixAndDnsWithoutModeName() {
        val input = Wan6(true, 1, ip = "2001:db8::2", gateway = "2001:db8::1", lan = "2001:db8:1::1", dns1 = "2001:db8::a")
        val f = input.plan(base).fields
        assertEquals("2001:db8::2/64", f["ipv6WanIpAddr"]); assertEquals("::/0", f["ipv6Dns2"])
        assertFalse("mode_name" in f); assertFalse("ipv6DnsAuto" in f)
        bad { input.copy(lanPrefix = "65").plan(base) }; bad { input.copy(ip = "router.example.test").plan(base) }
    }

    @Test fun pppV6SharesOnlyWithEligibleSession() {
        val input = Wan6(true, 2, share = true, connection = 1, idle = "30")
        val f = input.plan(base).fields
        assertFalse("ipv6Password" in f); assertEquals("30", f["ipv6IdleTime"])
        bad { input.copy(idle = "31").plan(base) }; bad { input.plan(base.copy(config = emptyMap())) }
        assertEquals("1", Wan6(false, 0).plan(base).fields["ver"])
    }

    @Test fun wispUsesOperationModeNotWan() {
        val input = ModeInput(Mode.WISP, ssid = "شبكة", password = "sample-pass", encryption = 6)
        val f = input.plan(base).fields
        assertFalse("app" in f); assertFalse("mode_name" in f); assertEquals("2", f["opMode"])
        assertEquals("11", f["dhcpEnabled"]); assertEquals("4", f["encrypt"]); assertEquals("5", f["wl_idx"])
        assertEquals("0", f["wispWanId"]); assertEquals("2", f["wpaPskType"])
        assertEquals("شبكة", Base64Codec.decodeUtf8(f["ssid"]))
        bad { input.copy(password = "").plan(base) }; bad { input.plan(base.copy(mode = emptyMap())) }
    }

    @Test fun openNetworkNeverReusesHiddenPassword() {
        val f = ModeInput(Mode.WISP, ssid = "Open", password = "previous", encryption = 0).plan(base).fields
        assertEquals("", f["wpaPsk"]); assertFalse("wpaPskType" in f)
    }

    @Test fun routerAccessPointAndExtenderPreserveUnrelatedBits() {
        assertFalse("wl_link" in ModeInput(Mode.ROUTER).plan(base).fields)
        val ap = ModeInput(Mode.AP, dhcp = false, ip = lan.ip, mask = lan.mask, gateway = "192.0.2.2", dns1 = "192.0.2.2")
        assertEquals("1", ap.plan(base).fields["dnsMode"])
        assertEquals("15", ModeInput(Mode.EXTENDER, ssid = "Test", encryption = 0).plan(base).fields["dhcpEnabled"])
    }

    @Test fun reservationAddEditDeleteUseRealRowId() {
        val add = book.plan(BindingAction.ADD, Binding(null, "مكتب", lan.end, second)).fields
        assertFalse("id" in add); assertFalse("mode_name" in add); assertEquals("مكتب", Base64Codec.decodeUtf8(add["comment"]))
        assertEquals("7", book.plan(BindingAction.EDIT, row.copy(name = "New")).fields["id"])
        assertEquals("del", book.plan(BindingAction.DELETE, row).fields["dhcpRsvdIpList"])
        bad { book.plan(BindingAction.DELETE, row.copy(id = 0)) }; bad { book.plan(BindingAction.DELETE, row.copy(mac = second)) }
    }

    @Test fun reservationRejectsDuplicatesOutOfRangeAndIncompleteLists() {
        val new = Binding(null, "Next", lan.end, second)
        bad { book.plan(BindingAction.ADD, new.copy(ip = row.ip)) }; bad { book.plan(BindingAction.ADD, new.copy(mac = mac.replace(':', '-'))) }
        bad { book.plan(BindingAction.ADD, new.copy(ip = "192.0.2.201")) }; bad { book.plan(BindingAction.ADD, new.copy(name = "x".repeat(32))) }
        bad { book.copy(count = 2).plan(BindingAction.ADD, new) }
    }

    @Test fun deleteAllNeedsItsOwnConfirmation() {
        bad { book.plan(BindingAction.CLEAR) }
        val f = book.plan(BindingAction.CLEAR, confirmed = true).fields
        assertEquals("del_all", f["dhcpRsvdIpList_set"]); assertEquals("del_all", f["dhcpRsvdIpList"])
    }

    @Test fun parserWhitelistsConfigurationAndDoesNotInventRowIndices() {
        val raw = Json.parseToJsonElement("""{"wan":[{"id":1,"type":2,"pppPassword":"discard","pppUsername":"discard"}],"macClone":"$mac"}""").jsonObject
        val config = networkFields(raw)
        assertEquals("2", config["type"]); assertFalse(config.values.contains("discard")); assertEquals(mac, config["macClone"])
        val rows = Json.parseToJsonElement("""{"dhcpRsvdIpNum":1,"dhcpRsvdIpList":[{"ipAddr":"${row.ip}","macAddr":"$mac","comment":"RGVzaw=="}]}""").jsonObject
        val item = reservations(rows).rows.single()
        assertEquals("Desk", item.name); assertNull(item.id)
    }

    @Test fun closedGateDoesNotReadOrSend() = runBlocking {
        val gateway = NetworkGateway(DisabledRouterWriteGate(), { error("read") }) { _, _ -> error("post") }
        assertEquals(NetworkResult.LOCKED, gateway.apply(base, lan.plan(base)))
    }

    private val open = object : RouterWriteGate { override val enabled = true }
    @Test fun missingOrWrongWanTargetCannotBeWritten() = runBlocking {
        val raw = Json.parseToJsonElement("""{"wan":[{"id":2,"type":1,"dhcp":0}]}""").jsonObject
        assertNull(WanKind.from(networkFields(raw)))
        val gateway = NetworkGateway(open, { base }) { _, _ -> error("post") }
        assertEquals(NetworkResult.STALE, gateway.apply(base, wan(WanKind.DYNAMIC).plan()))
    }

    @Test fun credentialOnlyChangeIsNotProvenByUnchangedPublicFields() = runBlocking {
        val plan = wan(WanKind.PPPOE).plan()
        val snapshot = base.copy(config = plan.fields - setOf("pppUsername", "pppPassword"))
        val gateway = NetworkGateway(open, { snapshot }) { _, _ -> "SUCCESS" }
        assertEquals(NetworkResult.UNVERIFIED, gateway.apply(snapshot, plan))
    }

    @Test fun busyRouterIsNotRetried() = runBlocking {
        var count = 0
        val gateway = NetworkGateway(open, { base }) { _, _ -> count++; "LOCK" }
        assertEquals(NetworkResult.BUSY, gateway.apply(base, lan.plan(base)))
        assertEquals(1, count)
    }

    @Test fun wanCredentialReadbackMustMatchWithoutPuttingCredentialsInSnapshot() {
        val plan = wan(WanKind.PPPOE).plan()
        val wanted = plan.fields.getValue("pppPassword")
        val user = plan.fields.getValue("pppUsername")
        fun json(password: String) = Json.parseToJsonElement(
            """{"wan":[{"id":"1","ifIndex":"1","pppUsername":"$user","pppPassword":"$password"}]}"""
        ).jsonObject
        assertTrue(networkCredentialsMatch(json(wanted), plan.fields, mode = false))
        assertFalse(networkCredentialsMatch(json(""), plan.fields, mode = false))
        assertFalse(wanted in networkFields(json(wanted)).values)
    }

    @Test fun operationModeReadsDocumentedWirelessSlotRatherThanRootFields() {
        val plan = ModeInput(Mode.WISP, ssid = "Test", password = "fixture-pass", encryption = 4).plan(base)
        val config = Json.parseToJsonElement("""{"opMode":"2","dhcpEnabled":"11","wl2g_idx":"0",
            "wlan":[{}, {}, {}, {}, {}, {"wlanEnabled":"1","ssid":"VGVzdA==","encrypt":"4","wpaPskType":"2","wpaPskFormat":"0"}]}""").jsonObject
        assertTrue(plan.matches(base.copy(mode = modeFields(config))))
        assertFalse(plan.matches(base.copy(mode = modeFields(config).minus("ssid"))))
    }

    @Test fun staleBaselineNeverPosts() = runBlocking {
        val gateway = NetworkGateway(open, { base.copy(host = "changed") }) { _, _ -> error("post") }
        assertEquals(NetworkResult.STALE, gateway.apply(base, lan.plan(base)))
    }

    @Test fun successAloneIsNotReadback() = runBlocking {
        val gateway = NetworkGateway(open, { base }) { _, _ -> "SUCCESS" }
        assertEquals(NetworkResult.UNVERIFIED, gateway.apply(base, book.plan(BindingAction.DELETE, row)))
    }

    @Test fun verifiedDeleteIsSubmittedOnce() = runBlocking {
        var writes = 0
        val gateway = NetworkGateway(open, { if (writes == 0) base else base.copy(book = book.copy(count = 0, rows = emptyList())) }) { path, _ ->
            assertEquals(NetisPaths.SKK_SET, path); writes++; "SUCCESS"
        }
        assertEquals(NetworkResult.VERIFIED, gateway.apply(base, book.plan(BindingAction.DELETE, row)))
        assertEquals(1, writes)
    }
}
