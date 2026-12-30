package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisPaths
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class WifiOperationTest {
    private val main = WifiSettings(0, 0, "Before", true, true, 4, 11, 1, 0, "02:00:00:00:00:01", regDomain = 3)
    private val password = "Example-pass9"
    private val changed = WifiEdit("Cafe + شبكة", false, 13, password)
    private val request get() = requireNotNull(main.plan(changed))

    @Test fun mainUsesExactFullFormAndUtf8() {
        assertEquals(mapOf(
            "mode_name" to "skk_set", "app" to "base", "wl_base_set" to "save", "wscConfigured" to "1",
            "wl_idx" to "0", "wl_link" to "0", "wlanEnabled" to "0", "broadSSID" to "1",
            "ssid" to Base64Codec.encodeUtf8(changed.ssid), "encrypt" to "4", "wpaPsk" to Base64Codec.encodeUtf8(password),
            "wlanBand" to "11", "channelWidth" to "1", "channel" to "13",
        ), request.fields)
        assertFalse(request.toString().contains(password))
        assertFalse(request.toString().contains(Base64Codec.encodeUtf8(password)))
        assertFalse(changed.toString().contains(password))
    }

    @Test fun mainUsesReadRadioIndexAndOpenDoesNotSendPsk() {
        val open = main.copy(slotIndex = 5, radioIndex = 5, encrypt = 0)
        val fields = requireNotNull(open.plan(WifiEdit("Open", true, 0, ""))).fields
        assertEquals("5", fields["wl_idx"])
        assertEquals("0", fields["channel"])
        assertFalse(fields.containsKey("wpaPsk"))
        assertNull(open.plan(WifiEdit("Open", true, 0, password)))
    }

    @Test fun guestUsesCurrentSlotMacAndNeverSendsChannel() {
        val guest = main.copy(slotIndex = 2, mac = "02:00:00:00:00:04", band = null, width = null, channel = null)
        assertEquals(mapOf(
            "mode_name" to "skk_set", "app" to "multiple_ssid", "multiple_ssid_set" to "save",
            "wl_link" to "0", "access" to "0", "wl_idx" to "2", "wlanMacAddr" to "02:00:00:00:00:04",
            "ssid" to Base64Codec.encodeUtf8("Guest"), "wlanEnabled" to "1", "encrypt" to "4",
            "wpaPsk" to Base64Codec.encodeUtf8(password), "broadSSID" to "1", "multiple_sele" to "1",
        ), requireNotNull(guest.plan(WifiEdit("Guest", true, null, password))).fields)
        assertNull(guest.plan(changed))
        assertNull(guest.copy(slotIndex = 3).plan(WifiEdit("Guest", true, null, password)))
        assertNull(guest.copy(mac = "FF:FF:FF:FF:FF:FF").plan(WifiEdit("Guest", true, null, password)))
    }

    @Test fun mainAppliesAndVerifiesExplicitSecurityModeWidthAndVisibility() = runTest {
        val edit = changed.copy(hidden = false, encrypt = 0, band = 3, width = 0, password = "")
        val planned = requireNotNull(main.plan(edit))
        assertEquals("0", planned.fields["broadSSID"])
        assertEquals("0", planned.fields["encrypt"])
        assertEquals("3", planned.fields["wlanBand"])
        assertEquals("0", planned.fields["channelWidth"])
        assertFalse(planned.fields.containsKey("wpaPsk"))
        assertNull(main.plan(edit.copy(width = 6)))
        val response = after(psk = "")
        val readback = response.copy(body = response.body.replace("\"broadSSID\":\"1\"", "\"broadSSID\":\"0\"")
            .replace("\"encrypt\":\"4\"", "\"encrypt\":\"0\"").replace("\"wlanBand\":\"11\"", "\"wlanBand\":\"3\"")
            .replace("\"channelWidth\":\"1\"", "\"channelWidth\":\"0\""))
        assertTrue(gateway(RecordingTransport(current(), reply("SUCCESS"), readback)).execute(planned) is OperationResult.Success)
    }

    @Test fun validationFailsClosedAtBoundaries() {
        val invalidEdits = listOf(changed.copy(ssid = " "), changed.copy(ssid = "ش".repeat(17)),
            changed.copy(ssid = "Net\nwork"), changed.copy(channel = -1), changed.copy(channel = 14),
            changed.copy(channel = null), changed.copy(password = ""), changed.copy(password = "a".repeat(7)),
            changed.copy(password = "a".repeat(64)), changed.copy(password = "\tExample99"))
        invalidEdits.forEach { assertNull(main.plan(it)) }
        assertNotNull(main.plan(changed.copy(ssid = "ش".repeat(16), password = "a".repeat(63))))
        assertNotNull(main.plan(changed.copy(password = "eight123")))
        assertNull(main.copy(encrypt = 20).plan(changed))
        assertNull(main.copy(band = null).plan(changed))
        assertNull(main.copy(encrypt = 0).plan(WifiEdit("Before", true, 0, "")))
    }

    @Test fun channelOptionsAndWidthFollowTheRouterRegionAndMode() {
        val usa = main.copy(regDomain = 1)
        assertEquals((0..11).toList(), usa.channelOptions)
        assertNull(usa.plan(changed))
        assertNotNull(usa.plan(changed.copy(channel = 11)))
        assertNull(main.plan(changed.copy(band = 3, width = 1)))
        assertNotNull(main.plan(changed.copy(band = 3, width = 0)))
        assertEquals(listOf(0, 7), main.copy(regDomain = null, channel = 7).channelOptions)
    }

    @Test fun disabledGateNeverContactsTransport() = runTest {
        val transport = RecordingTransport()
        assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), gateway(transport, false).execute(request))
        assertTrue(transport.calls.isEmpty())
    }

    @Test fun appliesOnlyOnceAndRequiresPollAckAndReadback() = runTest {
        val transport = RecordingTransport(current(), reply("SETTING"), reply("SETTING"), reply("SUCCESS"), after())
        assertTrue(gateway(transport).execute(request) is OperationResult.Success)
        assertEquals(listOf(NetisPaths.SKK_GET, NetisPaths.SKK_SET, NetisPaths.RESULT, NetisPaths.RESULT, NetisPaths.SKK_GET),
            transport.calls.map { it.first })
        assertEquals(request.fields, transport.calls[1].second)
        assertEquals(emptyMap<String, String>(), transport.calls[2].second)
        assertEquals(mapOf("mode_name" to "skk_get", "wl_link" to "0", "app" to "wlan"), transport.calls.last().second)
    }

    @Test fun staleOrMalformedBaselineNeverWrites() = runTest {
        val baselines = listOf(current(ssid = "Newer config"), current().let { it.copy(body = it.body.replace("\"broadSSID\":\"1\",", "")) })
        baselines.forEach { baseline ->
            val transport = RecordingTransport(baseline)
            assertEquals(OperationResult.Failure(OperationFailure.VerificationFailed), gateway(transport).execute(request))
            assertEquals(listOf(NetisPaths.SKK_GET), transport.calls.map { it.first })
        }
    }

    @Test fun noSuccessForMismatchMissingPasswordOrDisconnect() = runTest {
        val readbacks = listOf(after(psk = "Different-pass"), after(psk = ""), after(channel = 12), CgiOutcome.Http(200, "<html>"))
        readbacks.forEach { readback ->
            val transport = RecordingTransport(current(), reply("SUCCESS"), readback)
            assertEquals(OperationResult.Failure(OperationFailure.VerificationFailed), gateway(transport).execute(request))
            assertEquals(1, transport.calls.count { it.first == NetisPaths.SKK_SET })
        }
    }

    @Test fun lockAndInvalidHttpPollAreNotSuccess() = runTest {
        val locked = RecordingTransport(current(), reply("LOCK"))
        assertEquals(OperationResult.Failure(OperationFailure.Busy), gateway(locked).execute(request))
        val failedPoll = RecordingTransport(current(), reply("SETTING"), CgiOutcome.Http(500, "[\"SUCCESS\"]"))
        assertFalse(gateway(failedPoll).execute(request) is OperationResult.Success)
        assertEquals(NetisPaths.RESULT, failedPoll.calls.last().first)
    }

    @Test fun pendingPollHasSixtyAttemptLimitAndNeverResubmits() = runTest {
        val transport = RecordingTransport(current(), reply("SETTING"), *Array(60) { reply("SETTING") })
        assertFalse(gateway(transport).execute(request) is OperationResult.Success)
        assertEquals(60, transport.calls.count { it.first == NetisPaths.RESULT })
        assertEquals(1, transport.calls.count { it.first == NetisPaths.SKK_SET })
    }

    @Test fun transportNeverFollowsRedirectsOrRetriesAnExplicitWrite() = runTest {
        listOf(
            MockResponse().setResponseCode(307).setHeader("Location", "/cgi-bin/skk_set.cgi"),
            MockResponse().setResponseCode(503).setHeader("Retry-After", "0"),
        ).forEach { first ->
            MockWebServer().use { server ->
                server.start()
                server.enqueue(first)
                server.enqueue(MockResponse().setBody("[\"SUCCESS\"]"))
                val client = NetisCgiClient(OkHttpClient(), InMemoryCookieJar())
                assertTrue(client.setEndpoint("127.0.0.1", server.port))
                val outcome = client.postForm(NetisPaths.SKK_SET, request.fields) as CgiOutcome.Http
                assertEquals(first.status.split(' ')[1].toInt(), outcome.code)
                assertEquals(1, server.requestCount)
            }
        }
    }

    @Test fun mainWritePermissionDoesNotOpenTheGuestGate() = runTest {
        val guest = main.copy(slotIndex = 2, channel = null, mac = "02:00:00:00:00:04")
        val planned = requireNotNull(guest.plan(WifiEdit("Guest", true, null, password)))
        val transport = RecordingTransport()
        assertEquals(OperationResult.Failure(OperationFailure.NotEnabled), gateway(transport).execute(planned))
        assertTrue(transport.calls.isEmpty())
    }

    private fun gateway(transport: RecordingTransport, enabled: Boolean = true) = WifiOperationGateway(
        transport, NoopOperationHistoryWriter, object : RouterWriteGate { override val enabled = enabled }, pollDelayMs = 0,
    )

    private fun reply(token: String) = CgiOutcome.Http(200, "[\"$token\"]")
    private fun current(ssid: String = main.ssid) = readback(ssid, true, 0, "Old-example9")
    private fun after(psk: String = password, channel: Int = 13) = readback(changed.ssid, false, channel, psk)
    private fun readback(ssid: String, enabled: Boolean, channel: Int, psk: String) = CgiOutcome.Http(200, """
        {"vender":"NETIS","model":"WF2409E","version":"WF2409E-V4.0.1.4296","wl2g_idx":"0","wlanNum":"1","wlan":[{
         "id":"1","ssid":"${Base64Codec.encodeUtf8(ssid)}","wlanEnabled":"${if (enabled) 1 else 0}","broadSSID":"1",
          "encrypt":"4","wlanBand":"11","channel":"$channel","channelWidth":"1","regDomain":"3","wlanMacAddr":"${main.mac}",
         "wpaPsk":"${Base64Codec.encodeUtf8(psk)}"}]}
    """.trimIndent())

    private class RecordingTransport(private vararg val responses: CgiOutcome) : RouterWriteTransport {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        override suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome {
            calls += path to fields
            return responses[calls.lastIndex]
        }
    }
}
