package com.qusay.netiscontroller.data.operations

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationExecutorTest {
    @Test
    fun `disabled gate rejects before transport`() = runTest {
        val executor = OperationExecutor(DisabledRouterOperationGateway())

        val result = executor.run(OperationRequest.reboot())

        assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), result)
    }

    @Test
    fun `executor serializes concurrent operations`() = runTest {
        val gateway = RecordingGateway()
        val executor = OperationExecutor(gateway)

        val results = listOf(
            async { executor.run(OperationRequest.reboot()) },
            async { executor.run(OperationRequest.reboot()) },
        ).awaitAll()

        assertTrue(results.all { it is OperationResult.Success })
        assertEquals(2, gateway.calls)
        assertEquals(listOf(1, 1), gateway.maxConcurrentSamples)
    }

    @Test
    fun `block request rejects managing device and unknown identity`() {
        val managing = OperationValidator.validate(
            OperationRequest.blockMac("AA:BB:CC:DD:EE:01", nextRuleId = 1),
            OperationContext(filterEnabled = true, blacklistMode = true, managingMac = "aa:bb:cc:dd:ee:01"),
        )
        val unknown = OperationValidator.validate(
            OperationRequest.blockMac("AA:BB:CC:DD:EE:02", nextRuleId = 1),
            OperationContext(filterEnabled = true, blacklistMode = true, knownMacs = setOf("AA:BB:CC:DD:EE:03")),
        )

        assertEquals(ValidationFailure.ManagingDevice, managing)
        assertEquals(ValidationFailure.UnknownDevice, unknown)
    }

    @Test
    fun `block request requires a valid known target and a known managing device`() {
        val context = OperationContext(
            filterEnabled = true, blacklistMode = true,
            managingMac = "02:00:00:00:00:01", knownMacs = setOf("02:00:00:00:00:02"),
        )
        val target = OperationRequest.blockMac("02-00-00-00-00-02", nextRuleId = 1)
        assertEquals(null, OperationValidator.validate(target, context))
        assertEquals(ValidationFailure.UnknownDevice, OperationValidator.validate(target, context.copy(knownMacs = emptySet())))
        assertEquals(ValidationFailure.UnknownManagingDevice, OperationValidator.validate(target, context.copy(managingMac = null)))
        assertEquals(ValidationFailure.FilterNotReady, OperationValidator.validate(target, context.copy(blacklistMode = false)))
        for (mac in listOf("not a MAC", "01:00:00:00:00:01", "00:00:00:00:00:00")) {
            assertEquals(ValidationFailure.InvalidTarget, OperationValidator.validate(OperationRequest.blockMac(mac, nextRuleId = 1), context))
        }
    }

    @Test
    fun `qos and wifi command builders use documented fields`() {
        val block = OperationRequest.blockMac("02:00:00:00:00:02", nextRuleId = 3, commentB64 = "dGVzdA==")
        val unblock = OperationRequest.unblockMac(3, "02:00:00:00:00:02", commentB64 = "dGVzdA==")
        val qos = OperationRequest.qosLimit("AA:BB:CC:DD:EE:02", id = 4, modifying = true, upKBps = 5, downKBps = 10)
        assertTrue("mode_name" !in qos.fields)
        val wifi = OperationRequest.wifi(
            enabled = true,
            hidden = false,
            ssidB64 = "RWxpYTExMA==",
            encrypt = 4,
            passwordB64 = "c2VjcmV0",
            band = 11,
            width = 1,
            channel = 0,
        )

        assertEquals("3", block.fields["id"])
        assertEquals("dGVzdA==", block.fields["comment"])
        assertEquals("3", unblock.fields["id"])
        assertEquals("dGVzdA==", unblock.fields["comment"])
        assertEquals("qos", qos.fields["app"])
        assertEquals("mod", qos.fields["qosList"])
        assertEquals("4", qos.fields["id"])
        assertEquals("5", qos.fields["ceil_up"])
        assertEquals("10", qos.fields["ceil_down"])
        assertEquals("base", wifi.fields["app"])
        assertEquals("0", wifi.fields["broadSSID"])
        assertEquals("11", wifi.fields["wlanBand"])
        assertTrue(!wifi.toString().contains("c2VjcmV0"))
    }

    private class RecordingGateway(
        private val result: OperationResult = OperationResult.Success(OperationReceipt("test")),
    ) : RouterOperationGateway {
        var calls: Int = 0
        var active: Int = 0
        val maxConcurrentSamples = mutableListOf<Int>()

        override suspend fun execute(request: OperationRequest): OperationResult {
            calls++
            active++
            maxConcurrentSamples += active
            delay(10)
            active--
            return result
        }
    }
}
