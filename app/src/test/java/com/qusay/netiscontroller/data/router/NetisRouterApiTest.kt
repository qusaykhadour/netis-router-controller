package com.qusay.netiscontroller.data.router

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

class NetisRouterApiTest {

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

    @Test
    fun `login sends base64 password only and parses SUCCESS`() = runBlocking {
        enqueue("[\"SUCCESS\"]")
        val result = api.login("secret")
        assertTrue(result is ApiResult.Success)
        val recorded = server.takeRequest()
        assertEquals("/cgi-bin/login.cgi", recorded.path)
        assertEquals("password=c2VjcmV0", recorded.body.readUtf8())
    }

    @Test
    fun `login rejects FAIL empty array and html`() = runBlocking {
        enqueue("[\"FAIL\"]")
        assertEquals(ApiResult.Failure(ApiFailure.LoginRejected), api.login("x"))
        server.takeRequest()

        enqueue("[]")
        assertEquals(ApiResult.Failure(ApiFailure.LoginRejected), api.login("x"))
        server.takeRequest()

        enqueue("<html>login</html>")
        assertEquals(ApiResult.Failure(ApiFailure.InvalidResponse), api.login("x"))
    }

    @Test
    fun `read methods send exact skk_get body`() = runBlocking {
        enqueue(fixture("base"))
        assertTrue(api.readBase() is ApiResult.Success)
        val baseRequest = server.takeRequest()
        assertEquals("/cgi-bin/skk_get.cgi", baseRequest.path)
        assertEquals("mode_name=skk_get&wl_link=0&app=base", baseRequest.body.readUtf8())

        enqueue(fixture("routerState"))
        assertTrue(api.readRouterState() is ApiResult.Success)
        val stateRequest = server.takeRequest()
        assertEquals("/cgi-bin/skk_get.cgi", stateRequest.path)
        assertEquals("mode_name=skk_get&wl_link=0&app=routerState", stateRequest.body.readUtf8())

        enqueue(fixture("routerInfo"))
        assertTrue(api.readRouterInfo() is ApiResult.Success)
        val infoRequest = server.takeRequest()
        assertEquals("/cgi-bin/skk_get.cgi", infoRequest.path)
        assertEquals("mode_name=skk_get&wl_link=0&app=routerInfo", infoRequest.body.readUtf8())
    }

    @Test
    fun `readBase parses identity connected and wlan slots`() = runBlocking {
        enqueue(fixture("base"))
        val result = api.readBase()
        assertTrue(result is ApiResult.Success)
        val base = (result as ApiResult.Success).value
        assertEquals("NETIS", base.identity.vender)
        assertEquals("WF2409E", base.identity.model)
        assertEquals("WF2409E-V4.0.1.4296", base.identity.version)
        assertEquals(0, base.identity.axSupport)
        assertEquals(0, base.identity.wl2gIdx)
        assertEquals("1", base.identity.passwdRaw)
        assertEquals(true, base.connected)
        assertEquals(6, base.wlanSlotFlags.size)
        assertEquals(WlanSlotFlag(1, true, 0), base.wlanSlotFlags[0])
        assertEquals(WlanSlotFlag(6, false, 1), base.wlanSlotFlags[5])
    }

    @Test
    fun `readRouterState parses live fixture with trailing commas`() = runBlocking {
        enqueue(fixture("routerState"))
        val result = api.readRouterState()
        assertTrue(result is ApiResult.Success)
        val state = (result as ApiResult.Success).value
        assertEquals("WF2409E", state.identity.model)
        assertEquals(392114L, state.uptimeSeconds)
        assertEquals(true, state.connected)
        assertEquals(310000L, state.connSpeedBytesPerSec)
        assertEquals("172.20.0.194", state.stWanIpAddr)
        assertEquals("255.255.255.255", state.stWanSubMask)
        assertEquals("172.20.0.1", state.stWanDefGw)
        assertEquals("30:07:5c:49:1b:c8", state.stWanMacAddr)
        assertEquals("8.8.8.8", state.stDns1)
        assertEquals("8.8.4.4", state.stDns2)
        assertEquals(2, state.macFilterNum)
        assertEquals(5, state.qosRuleNum)
        assertEquals(true, state.qosEnabled)
        // Live routerState carries no connectedv6 field.
        assertNull(state.connectedV6)
        assertEquals(6, state.arpList.size)
        val unnamed = state.arpList.first { it.id == 4 }
        assertEquals("Kg==", unnamed.hostNameRawB64)
        assertEquals("*", unnamed.hostName)
        assertFalse(unnamed.isQos)
        val qosClient = state.arpList.first { it.id == 6 }
        assertTrue(qosClient.isQos)
        assertEquals(5, qosClient.qosIndex)
        assertEquals(50, qosClient.qosUpLimit)
        assertEquals(50, qosClient.qosDownLimit)
        assertEquals(2, state.macFilterList.size)
        val first = state.macFilterList[0]
        assertEquals("Kg==", first.commentRawB64)
        assertEquals("*", first.comment)
        assertEquals(0, first.rule)
        assertEquals(127, first.day)
        assertEquals("all", first.time)
        assertEquals("0a:51:e4:3d:28:88", first.mac)
        assertNull(state.macFilterList[1].comment)
        assertEquals(6, state.wlanSlotFlags.size)
    }

    @Test
    fun `readRouterInfo parses cpu mem device name and fields`() = runBlocking {
        enqueue(fixture("routerInfo"))
        val result = api.readRouterInfo()
        assertTrue(result is ApiResult.Success)
        val info = (result as ApiResult.Success).value
        assertEquals(14, info.cpuPercent)
        assertEquals(56, info.memPercent)
        assertEquals("Netis-WF2409E", info.deviceName)
        assertEquals("Netis-WF2409E", info.identity.deviceName)
        assertEquals("192.168.1.1", info.lanIp)
        assertEquals("255.255.255.0", info.lanSubnetMask)
        assertEquals("192.168.1.100", info.dhcpClientStart)
        assertEquals("192.168.1.200", info.dhcpClientEnd)
        assertEquals(2, info.dhcpEnabledRaw)
        assertEquals("300Mbps", info.wirelessRate)
        assertEquals("64MB", info.flash)
        assertEquals(3496L, info.connSpeedBytesPerSec)
        assertEquals(true, info.connected)
        // routerInfo live response carries no uptime field.
        assertNull(info.uptimeSeconds)
    }

    @Test
    fun `routerInfo trailing commas are cleaned without reading uptime or altering text`() = runBlocking {
        enqueue("""{"deviceName":"test,}","uptime":"999","wan":[{"id":"1",},],}""")
        val info = (api.readRouterInfo() as ApiResult.Success).value
        assertEquals("test,}", info.deviceName)
        assertNull(info.uptimeSeconds)
        assertNull(info.wirelessRate)
        assertNull(info.flash)
        assertEquals(1, server.requestCount)

        enqueue("""{"uptime":"0",}""")
        assertEquals(0L, (api.readRouterState() as ApiResult.Success).value.uptimeSeconds)
        enqueue("""{"model":"WF2409E",}""")
        assertNull((api.readRouterState() as ApiResult.Success).value.uptimeSeconds)
    }

    @Test
    fun `html response maps to SessionExpired and non object json to InvalidResponse`() = runBlocking {
        enqueue("<html>login</html>")
        assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), api.readBase())
        server.takeRequest()

        enqueue("[\"SUCCESS\"]")
        assertEquals(ApiResult.Failure(ApiFailure.InvalidResponse), api.readRouterState())
        server.takeRequest()

        enqueue("oops", code = 502)
        assertEquals(ApiResult.Failure(ApiFailure.Http(502)), api.readRouterInfo())
    }

    @Test
    fun `empty and truncated state responses are not session expiry`() = runBlocking {
        for (body in listOf("", "  ", "{", "{}", "{\"uptime\":")) {
            enqueue(body)
            assertEquals(ApiResult.Failure(ApiFailure.InvalidResponse), api.readRouterState())
        }
        enqueue("<!DOCTYPE html><html>login</html>")
        assertEquals(ApiResult.Failure(ApiFailure.SessionExpired), api.readRouterState())
    }

    @Test
    fun `unexpected password field is never copied into the public identity`() = runBlocking {
        enqueue("""{"passwd":"not-a-flag","cpu":null,"mem":{},"conn_speed":""}""")
        val info = (api.readRouterInfo() as ApiResult.Success).value
        assertNull(info.identity.passwdRaw)
        assertNull(info.cpuPercent)
        assertNull(info.memPercent)
        assertNull(info.connSpeedBytesPerSec)
    }

    @Test
    fun `missing fields produce nulls without exceptions`() = runBlocking {
        enqueue("{\"vender\":\"NETIS\"}")
        val result = api.readRouterInfo()
        assertTrue(result is ApiResult.Success)
        val info = (result as ApiResult.Success).value
        assertEquals("NETIS", info.identity.vender)
        assertNull(info.identity.model)
        assertNull(info.cpuPercent)
        assertNull(info.connSpeedBytesPerSec)
        assertNull(info.lanIp)
        assertNull(info.connected)
    }

    @Test
    fun `invalid list entries are skipped without inventing values`() = runBlocking {
        enqueue(
            "{\"vender\":\"NETIS\",\"arpList\":[{\"arp_mac\":\"aa:bb:cc:dd:ee:ff\"},{\"arp_ip\":\"192.168.1.9\",\"arp_mac\":\"11:22:33:44:55:66\",\"arp_host_name\":\"@@@\"},5,],\"macFilterList\":[{\"comment\":\"Kg==\"},{\"macAddr\":\"aa:bb:cc:dd:ee:01\",\"rule\":\"1\"},],\"wlan\":[{\"id\":\"x\"},{\"id\":\"1\",\"wlanEnabled\":\"1\"}],}"
        )
        val result = api.readRouterState()
        assertTrue(result is ApiResult.Success)
        val state = (result as ApiResult.Success).value
        assertEquals(1, state.arpList.size)
        val client = state.arpList[0]
        assertEquals("192.168.1.9", client.ip)
        assertEquals("11:22:33:44:55:66", client.mac)
        assertNull(client.hostName)
        assertEquals(1, state.macFilterList.size)
        assertEquals("aa:bb:cc:dd:ee:01", state.macFilterList[0].mac)
        assertEquals(1, state.macFilterList[0].rule)
        assertNull(state.macFilterList[0].comment)
        assertEquals(1, state.wlanSlotFlags.size)
        assertEquals(WlanSlotFlag(1, true, null), state.wlanSlotFlags[0])
    }
}
