package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.repository.RouterSnapshotStore
import kotlinx.serialization.encodeToString
import com.qusay.netiscontroller.data.operations.Feature
import com.qusay.netiscontroller.data.operations.WifiSettings
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetisRouterApiReadsTest {

    private lateinit var server: MockWebServer
    private lateinit var client: NetisCgiClient
    private lateinit var api: NetisRouterApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = NetisCgiClient(TestOkHttp.client(), InMemoryCookieJar())
        assertTrue(client.setEndpoint("127.0.0.1", server.port))
        api = NetisRouterApi(client)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name.json")!!
            .bufferedReader().use { it.readText() }

    private fun enqueue(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private suspend fun <T> success(result: ApiResult<T>): T {
        assertTrue("expected Success but was $result", result is ApiResult.Success)
        return (result as ApiResult.Success).value
    }

    @Test
    fun `all Pulse reloads use read only path and only log adds timestamp`() = runBlocking {
        for (page in Feature.entries.filter { it.readApp != null }) {
            enqueue(if (page == Feature.LOG) """{"sys_log_list":[]}""" else "{}")
            success(api.readPreview(page))
            val request = server.takeRequest()
            assertEquals("/cgi-bin/skk_get.cgi", request.path)
            val expected = "mode_name=skk_get&wl_link=0&app=${page.readApp}"
            val body = request.body.readUtf8()
            if (page == Feature.LOG) assertTrue(body.matches(Regex("${Regex.escape(expected)}&time=[0-9]+")))
            else assertEquals(expected, body)
        }
    }

    @Test
    fun `actions have no read path even for backup or reset preflight`() = runBlocking {
        for (page in listOf(Feature.BACKUP, Feature.RESET, Feature.REBOOT, Feature.PASSWORD, Feature.DIAGNOSTIC, Feature.WIFI_SCHEDULE)) {
            assertTrue(runCatching { api.readPreview(page) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `log reload rejects missing array rather than misreporting empty log`() = runBlocking {
        enqueue("{}")
        assertTrue(api.readPreview(Feature.LOG) is ApiResult.Failure)
    }

    @Test
    fun `wireless editor reads only the designated guest and excludes credentials`() = runBlocking {
        enqueue("""{"wl2g_idx":0,"wlan":[{},{},{"ssid":"Z3Vlc3Q=","encrypt":4,"wpaPsk":"private","pin_code":"private"}]}""")
        val data = success(api.readPreview(Feature.GUEST))
        assertEquals(mapOf("radio" to "0", "ssid" to "guest", "encrypt" to "4"), data.values)
    }

    @Test
    fun `main editor reads a password only for the matching live baseline`() = runBlocking<Unit> {
        val response = fixture("wlan")
        enqueue(response)
        val main = requireNotNull(WifiSettings.from(success(api.readWlan()), 0))
        server.takeRequest()

        enqueue(response)
        assertTrue(success(api.readMainWifiPassword(main))?.isNotBlank() == true)
        assertEquals("mode_name=skk_get&wl_link=0&app=wlan", server.takeRequest().body.readUtf8())

        enqueue(response)
        assertNull(success(api.readMainWifiPassword(main.copy(ssid = "Stale network"))))
        server.takeRequest()

        enqueue(response.replace("\"wpaPsk\":\"U0VDUkVUX1dQQV9QU0s=\"", "\"wpaPsk\":\"\""))
        assertNull(success(api.readMainWifiPassword(main)))
        server.takeRequest()
    }

    @Test
    fun `wan status and editor both use primary wan not array order`() = runBlocking {
        val response = """{"wan":[{"id":2,"ifIndex":2,"type":2,"dhcp":2},{"id":1,"ifIndex":1,"type":1,"dhcp":0}]}"""
        enqueue(response)
        assertEquals(WanConnectionType.DHCP, success(api.readWanLan()).connectionType)
        enqueue(response)
        assertEquals("1", success(api.networkConfiguration())["id"])
    }

    @Test
    fun `read methods send exact skk_get body for each app`() = runBlocking {
        val calls = listOf<Pair<String, suspend () -> ApiResult<*>>>(
            "wlan" to { api.readWlan() },
            "wan_lan" to { api.readWanLan() },
            "time" to { api.readTime() },
            "filter" to { api.readFilter() },
            "qos" to { api.readQos() },
            "sys_log" to { api.readSysLog() },
        )
        for ((app, call) in calls) {
            enqueue(fixture(app))
            success(call())
            val recorded = server.takeRequest()
            assertEquals("/cgi-bin/skk_get.cgi", recorded.path)
            assertEquals("mode_name=skk_get&wl_link=0&app=$app", recorded.body.readUtf8())
        }
    }

    @Test
    fun `readWlan parses live fixture slots and radio clients`() = runBlocking {
        enqueue(fixture("wlan"))
        val data = success(api.readWlan())

        assertEquals("WF2409E", data.identity.model)
        assertEquals("WF2409E-V4.0.1.4296", data.identity.version)
        assertEquals(1, data.wlanNum)
        assertEquals(0, data.wl2gIdx)
        assertEquals(6, data.slots.size)

        val main = data.slots[0]
        assertEquals(0, main.index)
        assertEquals(1, main.id)
        assertEquals("Elia110", main.ssid)
        assertEquals(true, main.enabled)
        assertEquals(false, main.hidden)
        assertEquals(4, main.encrypt)
        assertEquals(11, main.wlanBand)
        assertEquals(0, main.channel)
        assertEquals(1, main.channelWidth)
        assertEquals("30:07:5c:49:1b:c8", main.wlanMacAddr)
        assertEquals(true, main.wscEnabled)
        assertEquals(1, main.wscConfigured)
        assertEquals(0, main.wlanMode)
        assertEquals(0, main.access)
        assertEquals(100, main.rfPower)

        for (i in 1..4) {
            val guest = data.slots[i]
            assertEquals(false, guest.enabled)
            assertEquals("netis-VIP", guest.ssid)
        }
        val fifth = data.slots[5]
        assertEquals(6, fifth.id)
        assertEquals(false, fifth.enabled)
        assertEquals(1, fifth.wlanMode)

        val radio = data.radio!!
        assertEquals(3, radio.actualChannel)
        assertEquals(4, radio.clients.size)
        val first = radio.clients[0]
        assertEquals("a2:db:84:84:0b:93", first.mac)
        assertEquals("Galaxy-A10", first.host)
        assertEquals("Elia110", first.ssid)
        assertEquals(44, first.rssi)
        assertEquals(2759955L, first.txPackets)
        assertEquals(2647661L, first.rxPackets)
        val unnamed = radio.clients.first { it.mac == "5a:bf:e5:bc:51:f0" }
        assertEquals("*", unnamed.host)
        assertEquals("Redmi-Note-13-Pro", radio.clients.last().host)
    }

    @Test
    fun `readWanLan parses live fixture and has no ppp fields`() = runBlocking {
        enqueue(fixture("wan_lan"))
        val data = success(api.readWanLan())

        assertEquals("WF2409E", data.identity.model)
        assertEquals(true, data.connected)
        assertEquals("172.20.0.194", data.wanIp)
        assertEquals("255.255.255.255", data.wanSubnetMask)
        assertEquals("172.20.0.1", data.wanDefGw)
        assertEquals("30:07:5c:49:1b:c8", data.wanMac)
        assertEquals("8.8.8.8", data.dns1)
        assertEquals("8.8.4.4", data.dns2)
        assertEquals("192.168.1.1", data.lanIpAddr)
        assertEquals("255.255.255.0", data.lanSubMask)
        assertEquals(2, data.dhcpEnabledRaw)
        assertEquals("192.168.1.100", data.dhcpClientStart)
        assertEquals("192.168.1.200", data.dhcpClientEnd)
        assertEquals(86400L, data.dhcpLeaseTime)
        assertEquals(false, data.stpEnabled)
        assertEquals("Netis-WF2409E", data.deviceName)
        assertEquals("netis.cc", data.domainName)
        assertEquals("30:07:5c:49:1b:c6", data.nic0Addr)
        assertEquals("30:07:5c:49:1b:c7", data.nic1Addr)
        assertEquals(0, data.lanAutoDns)

        val json = RouterSnapshotStore.DefaultJson.encodeToString(data)
        assertFalse(json.contains("pppUsername"))
        assertFalse(json.contains("pppPassword"))
    }

    @Test
    fun `readTime parses live fixture with decoded timezone`() = runBlocking {
        enqueue(fixture("time"))
        val data = success(api.readTime())

        assertEquals("2026/12/28 01:40:10", data.timeNow)
        assertEquals("2026", data.sysDate)
        assertEquals(true, data.ntpEnabled)
        assertEquals("0 1", data.ntpTimeZone)
        assertEquals("time.windows.com", data.ntpServIp)
    }

    @Test
    fun `readFilter parses live fixture mac rules`() = runBlocking {
        enqueue(fixture("filter"))
        val data = success(api.readFilter())

        assertEquals(true, data.enabled)
        assertEquals(1, data.mode)
        assertEquals(false, data.ipFilterEnabled)
        assertEquals(false, data.urlFilterEnabled)
        assertEquals(2, data.list.size)
        val first = data.list[0]
        assertEquals(0, first.rule)
        assertEquals("0a:51:e4:3d:28:88", first.mac)
        assertEquals("Kg==", first.commentRawB64)
        assertEquals("*", first.comment)
        assertEquals(127, first.day)
        assertEquals("all", first.time)
        val second = data.list[1]
        assertEquals("7e:ac:b4:5e:ac:f8", second.mac)
        assertNull(second.comment)
    }

    @Test
    fun `readQos parses live fixture rules`() = runBlocking {
        enqueue(fixture("qos"))
        val data = success(api.readQos())

        assertEquals(true, data.enabled)
        assertEquals(0L, data.speedUp)
        assertEquals(0L, data.speedDown)
        assertEquals(5, data.ruleCount)
        assertEquals(5, data.rules.size)
        val first = data.rules[0]
        assertEquals(1, first.id)
        assertEquals("Galaxy-A10", first.comment)
        assertEquals("36:b9:3c:ec:f5:2b", first.macAddr)
        assertEquals(0L, first.rateUp)
        assertEquals(0L, first.rateDown)
        assertEquals(50L, first.ceilUp)
        assertEquals(100L, first.ceilDown)
        val last = data.rules[4]
        assertEquals(5, last.id)
        assertEquals("Galaxy-A10", last.comment)
        assertEquals("a2:db:84:84:0b:93", last.macAddr)
        assertEquals(50L, last.ceilUp)
        assertEquals(50L, last.ceilDown)
    }

    @Test
    fun `readSysLog parses live fixture entries`() = runBlocking {
        enqueue(fixture("sys_log"))
        val data = success(api.readSysLog())

        assertEquals(32, data.entries.size)
        val first = data.entries[0]
        assertEquals("1", first.id)
        assertEquals("Dec 27 03:37:23", first.time)
        assertTrue(first.msg!!.contains("DHCPREQUEST(br0) 192.168.1.101"))
        assertEquals("32", data.entries.last().id)
    }

    @Test
    fun `public models never serialize secret keys or fixture secret values`() = runBlocking {
        val serializer = RouterSnapshotStore.DefaultJson
        val serialized = mutableListOf<Pair<String, String>>()
        enqueue(fixture("wlan")); serialized.add("WlanData" to serializer.encodeToString(success(api.readWlan())))
        enqueue(fixture("wan_lan")); serialized.add("WanLanData" to serializer.encodeToString(success(api.readWanLan())))
        enqueue(fixture("time")); serialized.add("TimeData" to serializer.encodeToString(success(api.readTime())))
        enqueue(fixture("filter")); serialized.add("FilterData" to serializer.encodeToString(success(api.readFilter())))
        enqueue(fixture("qos")); serialized.add("QosData" to serializer.encodeToString(success(api.readQos())))

        val forbidden = listOf(
            "wpaPsk", "wepKey", "wscPin", "pppUsername", "pppPassword",
            "U0VDUkVUX1dQQV9QU0s=", "U0VDUkVUX1dFUF9LRVk=", "U0VDUkVUX1BQUF9VU0VS", "U0VDUkVUX1BQUF9QQVNT",
        )
        for ((name, json) in serialized) {
            for (needle in forbidden) {
                assertFalse("model $name leaked $needle", json.contains(needle))
            }
        }
    }

    @Test
    fun `html response maps to SessionExpired for every read`() = runBlocking {
        val calls = listOf<suspend () -> ApiResult<*>>(
            { api.readWlan() },
            { api.readWanLan() },
            { api.readTime() },
            { api.readFilter() },
            { api.readQos() },
            { api.readSysLog() },
        )
        for (call in calls) {
            enqueue("<html>login</html>")
            assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), call())
            server.takeRequest()
        }
    }

    @Test
    fun `missing fields produce nulls and empty lists without exceptions`() = runBlocking {
        enqueue("{}")
        val wlan = success(api.readWlan())
        assertTrue(wlan.slots.isEmpty())
        assertNull(wlan.radio)
        assertNull(wlan.wlanNum)
        assertNull(wlan.wl2gIdx)
        assertNull(wlan.identity.model)

        enqueue("{}")
        val wanLan = success(api.readWanLan())
        assertNull(wanLan.connected)
        assertNull(wanLan.wanIp)
        assertNull(wanLan.lanIpAddr)
        assertNull(wanLan.dhcpLeaseTime)
        assertNull(wanLan.stpEnabled)

        enqueue("{\"wlanInfo\":[],\"wlan\":[5,{\"id\":\"1\"}]}")
        val partial = success(api.readWlan())
        assertEquals(1, partial.slots.size)
        assertNull(partial.slots[0].ssid)
        assertEquals(false, partial.slots[0].enabled)
        assertNull(partial.radio)

        enqueue("{\"sys_log_list\":[3,{\"id\":\"7\"}]}")
        val log = success(api.readSysLog())
        assertEquals(1, log.entries.size)
        assertEquals("7", log.entries[0].id)
        assertNull(log.entries[0].msg)
    }
}
