package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.MacFilterEntry
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacFilterOperationGatewayTest {
    private val mac = "02:00:00:00:00:02"

    @Test
    fun `disabled write gate never sends block command`() = runTest {
        val transport = RecordingTransport()
        val gateway = gateway(transport = transport, enabled = false)

        val result = gateway.execute(OperationRequest.blockMac(mac, nextRuleId = 2))

        assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), result)
        assertTrue(transport.paths.isEmpty())
    }

    @Test
    fun `block sends documented command and verifies deny entry`() = runTest {
        val transport = RecordingTransport(responses = listOf(CgiOutcome.Http(200, "[\"SUCCESS\"]")))
        val api = FakeRouterApi(filter = filter(listOf(entry(mac)), enabled = true, mode = 1))
        val gateway = gateway(transport = transport, api = api, enabled = true)

        val result = gateway.execute(OperationRequest.blockMac(mac, nextRuleId = 2, commentB64 = "Kg=="))

        assertTrue(result is OperationResult.Success)
        assertEquals("/cgi-bin/skk_set.cgi", transport.paths.single())
        assertEquals("mac_filter", transport.forms.single()["app"])
        assertEquals("add", transport.forms.single()["macFilterList"])
        assertEquals("2", transport.forms.single()["id"])
        assertEquals("0", transport.forms.single()["rule"])
        assertEquals("127", transport.forms.single()["day"])
        assertEquals("all", transport.forms.single()["time"])
        assertEquals(mac, transport.forms.single()["macAddr"])
        assertEquals("Kg==", transport.forms.single()["comment"])
    }

    @Test
    fun `setting response polls result before readback`() = runTest {
        val transport = RecordingTransport(
            responses = listOf(
                CgiOutcome.Http(200, "[\"SETTING\"]"),
                CgiOutcome.Http(200, "[\"SUCCESS\"]"),
            ),
        )
        val api = FakeRouterApi(filter = filter(listOf(entry(mac)), enabled = true, mode = 1))
        val gateway = gateway(transport = transport, api = api, enabled = true)

        val result = gateway.execute(OperationRequest.blockMac(mac, nextRuleId = 1))

        assertTrue(result is OperationResult.Success)
        assertEquals(listOf("/cgi-bin/skk_set.cgi", "/cgi-bin/result.cgi"), transport.paths)
    }

    @Test
    fun `unblock verifies the deny entry was removed`() = runTest {
        val transport = RecordingTransport(responses = listOf(CgiOutcome.Http(200, "[\"SUCCESS\"]")))
        val api = FakeRouterApi(filter = filter(emptyList(), enabled = true, mode = 1))
        val gateway = gateway(transport = transport, api = api, enabled = true)

        val result = gateway.execute(OperationRequest.unblockMac(id = 4, mac = mac))

        assertTrue(result is OperationResult.Success)
        assertEquals("del", transport.forms.single()["macFilterList"])
        assertEquals("4", transport.forms.single()["id"])
    }

    @Test
    fun `successful transport without matching readback is unverified`() = runTest {
        val transport = RecordingTransport(responses = listOf(CgiOutcome.Http(200, "[\"SUCCESS\"]")))
        val api = FakeRouterApi(filter = filter(emptyList(), enabled = true, mode = 1))
        val gateway = gateway(transport = transport, api = api, enabled = true)

        val result = gateway.execute(OperationRequest.blockMac(mac, nextRuleId = 1))

        assertEquals(OperationResult.Failure(OperationFailure.VerificationFailed), result)
    }

    private fun gateway(
        transport: RecordingTransport,
        api: RouterApi = FakeRouterApi(filter(emptyList(), enabled = true, mode = 1)),
        enabled: Boolean,
    ) = MacFilterOperationGateway(
        transport = transport,
        api = api,
        history = NoopOperationHistoryWriter,
        writeGate = object : RouterWriteGate { override val enabled = enabled },
        pollDelayMs = 0,
    )

    private fun filter(list: List<MacFilterEntry>, enabled: Boolean, mode: Int) = FilterData(
        enabled = enabled,
        mode = mode,
        list = list,
        ipFilterEnabled = false,
        urlFilterEnabled = false,
    )

    private fun entry(mac: String) = MacFilterEntry(1, mac, 0, null, null, 127, "all")

    private class RecordingTransport(
        private val responses: List<CgiOutcome> = emptyList(),
    ) : RouterWriteTransport {
        val paths = mutableListOf<String>()
        val forms = mutableListOf<Map<String, String>>()
        private var index = 0

        override suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome {
            paths += path
            forms += fields.toMap()
            return responses.getOrElse(index++) { CgiOutcome.Http(200, "[\"SUCCESS\"]") }
        }
    }

    private class FakeRouterApi(private val filter: FilterData) : RouterApi by UnsupportedRouterApi() {
        override suspend fun readFilter(): ApiResult<FilterData> = ApiResult.Success(filter)
    }

    private open class UnsupportedRouterApi : RouterApi {
        override suspend fun login(password: String) = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readBase() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readRouterState() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readRouterInfo() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readWlan() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readWanLan() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readTime() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readFilter() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readQos() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
        override suspend fun readSysLog() = ApiResult.Failure(com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse)
    }
}
