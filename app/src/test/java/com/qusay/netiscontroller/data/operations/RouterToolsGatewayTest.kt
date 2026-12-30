package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.FakeCredentialStore
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayDiscovery
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisPaths
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.di.OperationsModule
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RouterToolsGatewayTest {
    @Test fun productionGateStopsEveryToolBeforeAnyTransportWhenLoggedOut() = runTest {
        val wire = Wire()
        val cookies = InMemoryCookieJar()
        val client = NetisCgiClient(OkHttpClient.Builder().cookieJar(cookies).build(), cookies)
        val api = NetisRouterApi(client)
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val discovery = GatewayDiscovery(GatewayCandidateSource { emptyList() }, client, api, prefs)
        val session = SessionManager(client, api, FakeCredentialStore(), prefs, discovery)
        val tools = RouterToolsGateway(wire, OperationsModule.provideToolsWriteGate(session))
        for (request in listOf(ping(), stop(), OperationRequest.reboot())) {
            assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), tools.execute(request) { error("Unexpected tick") })
        }
        assertTrue(tools.observeDiagnostic(1).toList().isEmpty())
        assertTrue(wire.calls.isEmpty())
    }

    @Test fun exactPingStartAndTracertStopFormsAndAckPolling() = runTest {
        val wire = Wire(setting, success, success)
        val tools = enabled(wire)
        assertTrue(tools.execute(ping()) is OperationResult.Success)
        assertEquals(1_000L, testScheduler.currentTime)
        assertTrue(tools.execute(stop()) is OperationResult.Success)
        assertEquals(listOf(
            NetisPaths.SKK_SET to mapOf("IpAddr" to "example.test", "type" to "1", "tools_set" to "1", "app" to "diagnostic", "wl_link" to "0"),
            NetisPaths.RESULT to emptyMap(),
            NetisPaths.SKK_SET to mapOf("IpAddr" to "example.test", "type" to "2", "tools_set" to "0", "app" to "diagnostic", "wl_link" to "0"),
        ), wire.calls)
    }

    @Test fun rejectsInvalidTargetsAndUnrecognizedFieldsBeforeTransport() = runTest {
        val wire = Wire()
        val tools = enabled(wire)
        for (target in listOf("", "https://example.test", "a.test b.test", "x/test", "256.0.0.1", "-x.test", "a".repeat(32))) {
            assertNull(validDiagnosticTarget(target))
            assertEquals(rejected, tools.execute(ping(target)))
        }
        assertEquals("10.0.0.1", validDiagnosticTarget(" 10.0.0.1 "))
        assertEquals("gateway", validDiagnosticTarget("gateway"))
        assertEquals(rejected, tools.execute(ping().copy(fields = ping().fields + ("mode_name" to "skk_set"))))
        assertEquals(rejected, tools.execute(OperationRequest.diagnostic("example.test", 3, true)))
        assertTrue(wire.calls.isEmpty())
    }

    @Test fun pollsEachSecondAndPreservesOrderedOutputBeforeIdle() = runTest {
        val wire = Wire(idle, """{"result":"header;reply time=12.5 ms;;2 95 ms;3 200 ms;4 *",}""", idle)
        val snapshots = enabled(wire).observeDiagnostic(8).toList().filterNotNull()
        assertEquals(3_000L, testScheduler.currentTime)
        assertEquals(List(3) { NetisPaths.SKK_GET to fields("diagnostic") }, wire.calls)
        assertEquals(listOf(true, false, true), snapshots.map { it.idle })
        assertEquals(listOf("header", "reply time=12.5 ms", "2 95 ms", "3 200 ms", "4 *"), snapshots[1].lines.map { it.text })
        assertEquals(listOf(null, LatencyBand.Good, LatencyBand.Fair, LatencyBand.High, null), snapshots[1].lines.map { it.band })
        assertEquals(12.5, snapshots[1].lines[1].latencyMs!!, 0.0)
    }

    @Test fun diagnosticPollRejectsInvalidOutputAndIsBounded() = runTest {
        val wire = Wire("<html>Login</html>", """{"result":10}""", """{"result":""}""")
        assertEquals(listOf(null, null, null), enabled(wire).observeDiagnostic(3).toList())
        assertEquals(3_000L, testScheduler.currentTime)
        assertEquals(3, wire.calls.size)
    }

    @Test fun stopReadCanConfirmIdleWithoutInventingAnyOutput() = runTest {
        val wire = Wire(idle)
        val result = enabled(wire).observeDiagnostic(15, awaitIdle = true).toList().single()
        assertEquals(DiagnosticSample(idle = true), result)
        assertEquals(1_000L, testScheduler.currentTime)
    }

    @Test fun lockedOrUnresolvedAckNeverResendsTheWrite() = runTest {
        val busy = Wire("[\"LOCK\"]")
        assertEquals(OperationResult.Failure(OperationFailure.Busy), enabled(busy).execute(ping()))
        assertEquals(listOf(NetisPaths.SKK_SET), busy.calls.map { it.first })

        val pending = Wire(*Array(61) { setting })
        assertEquals(unverified, enabled(pending).execute(ping()))
        assertEquals(60_000L, testScheduler.currentTime)
        assertEquals(listOf(NetisPaths.SKK_SET) + List(60) { NetisPaths.RESULT }, pending.calls.map { it.first })
    }

    @Test fun rebootCountsDownAndRequiresReachabilityAndResetUptime() = runTest {
        val wire = Wire(uptime, success, "<html>Offline</html>", """{"uptime":"19"}""")
        val ticks = mutableListOf<Int>()
        assertTrue(enabled(wire).execute(OperationRequest.reboot()) { ticks += it } is OperationResult.Success)
        assertEquals((90 downTo 0).toList(), ticks)
        assertEquals(91_000L, testScheduler.currentTime)
        assertEquals(listOf(
            NetisPaths.SKK_GET to fields("routerState"),
            NetisPaths.SKK_SET to mapOf("mode_name" to "skk_set", "reboot_set" to "1", "app" to "reboot", "wl_link" to "0"),
            NetisPaths.SKK_GET to fields("routerState"),
            NetisPaths.SKK_GET to fields("routerState"),
        ), wire.calls)
    }

    @Test fun rebootNeverWritesWithoutBaselineOrResendsAfterUncertainAck() = runTest {
        val missing = Wire("{}")
        val noAck = Wire(uptime, "<html>Offline</html>")
        for (wire in listOf(missing, noAck)) assertEquals(unverified, enabled(wire).execute(OperationRequest.reboot()))
        assertEquals(listOf(NetisPaths.SKK_GET to fields("routerState")), missing.calls)
        assertEquals(listOf(NetisPaths.SKK_GET, NetisPaths.SKK_SET), noAck.calls.map { it.first })
    }

    @Test fun rebootDoesNotTreatUnchangedUptimeAsSuccess() = runTest {
        val wire = Wire(uptime, success, *Array(31) { uptime })
        assertEquals(unverified, enabled(wire).execute(OperationRequest.reboot()))
        assertEquals(120_000L, testScheduler.currentTime)
        assertEquals(1, wire.calls.count { it.first == NetisPaths.SKK_SET })
    }

    private fun enabled(wire: RouterWriteTransport) = RouterToolsGateway(wire, object : RouterWriteGate {
        override val enabled = true
    })
    private fun ping(target: String = "example.test") = OperationRequest.diagnostic(target, 1, true)
    private fun stop() = OperationRequest.diagnostic("example.test", 2, false)
    private fun fields(app: String) = mapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to app)

    private class Wire(vararg bodies: String) : RouterWriteTransport {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        private val replies = bodies.iterator()
        override suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome {
            calls += path to fields
            return CgiOutcome.Http(200, replies.next())
        }
    }

    companion object {
        private const val setting = "[\"SETTING\"]"
        private const val success = "[\"SUCCESS\"]"
        private const val idle = """{"result":"The Router is ready."}"""
        private const val uptime = """{"uptime":"501"}"""
        private val rejected = OperationResult.Failure(OperationFailure.Rejected())
        private val unverified = OperationResult.Failure(OperationFailure.VerificationFailed)
    }
}
