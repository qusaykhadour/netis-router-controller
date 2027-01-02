package com.qusay.netiscontroller.data.router

import com.qusay.netiscontroller.data.operations.WifiSettings
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterCapabilityProfileTest {

    private val registry: RouterCapabilityRegistry = DefaultRouterCapabilityRegistry()

    private fun verifiedIdentity(
        vendor: String? = "NETIS",
        model: String? = "WF2409E",
        version: String? = "WF2409E-V4.0.1.4296",
        passwdRaw: String? = "1",
    ) = RouterIdentity(
        vender = vendor,
        model = model,
        version = version,
        deviceName = "Netis-WF2409E",
        axSupport = 0,
        wl2gIdx = 0,
        passwdRaw = passwdRaw,
    )

    @Test
    fun `verified WF2409E V4_0_1_4296 resolves to exact capability profile`() {
        val identity = verifiedIdentity()
        assertTrue(registry.isRecognizedModel(identity))
        val profile = registry.resolve(identity)
        assertEquals(RouterCapabilityRegistry.Wf2409eV4014296, profile)
        assertTrue(profile.allowsAnyWrite)
        assertTrue(profile.supportsWifiWrite)
        assertFalse(profile.supportsGuestWifiWrite)
        assertTrue(profile.supportsMacFilterWrite)
        assertTrue(profile.supportsQosWrite)
        assertTrue(profile.supportsToolsWrite)
        assertTrue(profile.supportsNetworkWrite)
        assertEquals(1, profile.expectedWlanNum)
        assertEquals(2, profile.guestSlotOffset)
        assertEquals(90, profile.rebootSeconds)
        assertEquals(2, profile.guestSlotIndex(0))
        assertEquals(3, profile.guestSlotIndex(1))
        assertNull(profile.guestSlotIndex(2))
    }

    @Test
    fun `unknown model vendor or firmware always resolves strictly to ReadOnly`() {
        val unknownIdentities = listOf(
            verifiedIdentity(version = "WF2409E-V4.0.1.9999"),
            verifiedIdentity(version = "WF2409E-V4.0.1.4296-beta"),
            verifiedIdentity(version = null),
            verifiedIdentity(model = "WF2409D"),
            verifiedIdentity(model = null),
            verifiedIdentity(vendor = "OTHER"),
            verifiedIdentity(vendor = null),
        )
        for (identity in unknownIdentities) {
            val profile = registry.resolve(identity)
            assertEquals("Expected ReadOnly for $identity", RouterCapabilityProfile.ReadOnly, profile)
            assertFalse(profile.allowsAnyWrite)
            assertFalse(profile.supportsWifiWrite)
            assertFalse(profile.supportsGuestWifiWrite)
            assertFalse(profile.supportsMacFilterWrite)
            assertFalse(profile.supportsQosWrite)
            assertFalse(profile.supportsToolsWrite)
            assertFalse(profile.supportsNetworkWrite)
        }
    }

    @Test
    fun `WifiSettings from rejects unknown firmware and accepts verified profile`() {
        val slot = WlanSlot(
            index = 0,
            id = 1,
            ssid = "Home",
            enabled = true,
            hidden = false,
            encrypt = 4,
            wlanBand = 11,
            channel = 6,
            channelWidth = 1,
            wlanMacAddr = "02:00:00:00:00:01",
            wscEnabled = true,
            wscConfigured = 1,
            wlanMode = 0,
            access = 0,
            rfPower = 100,
            writeFlagsKnown = true,
            regDomain = 3,
        )
        val verified = WlanData(verifiedIdentity(), wlanNum = 1, wl2gIdx = 0, slots = listOf(slot), radio = null)
        assertNotNull(WifiSettings.from(verified, 0, registry))

        val unknownFirmware = verified.copy(identity = verifiedIdentity(version = "WF2409E-V4.0.2.0001"))
        assertNull(WifiSettings.from(unknownFirmware, 0, registry))

        val wrongWlanNum = verified.copy(wlanNum = 2)
        assertNull(WifiSettings.from(wrongWlanNum, 0, registry))
    }

    @Test
    fun `SessionManager keeps unknown firmware strictly read-only and blocks verified write sessions`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            val jar = InMemoryCookieJar()
            val client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
            val api = NetisRouterApi(client, registry)
            val prefs = RouterPreferences(InMemoryPreferencesDataStore())
            val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
            val discovery = GatewayDiscovery(source, client, api, prefs, registry)
            val session = SessionManager(client, api, FakeCredentialStore(), prefs, discovery, capabilities = registry)

            assertTrue(client.setEndpoint("127.0.0.1", server.port))
            val unknownState = javaClass.classLoader!!.getResourceAsStream("fixtures/routerState.json")!!
                .bufferedReader().use { it.readText() }
                .replace("WF2409E-V4.0.1.4296", "WF2409E-V9.9.9.9999")
            server.enqueue(MockResponse().setResponseCode(200).setBody("[\"SUCCESS\"]"))
            server.enqueue(MockResponse().setResponseCode(200).setBody(unknownState))

            assertTrue(session.login("pw", remember = false) is ApiResult.Success)
            val loggedIn = session.authState.value as AuthState.LoggedIn
            assertEquals("WF2409E-V9.9.9.9999", loggedIn.router.version)
            assertEquals(RouterCapabilityProfile.ReadOnly, session.activeCapabilities)
            assertFalse(session.canWriteSupportedRouter)
            assertFalse(session.canWrite { it.supportsWifiWrite })
            assertFalse(session.canWrite { it.supportsMacFilterWrite })
            assertFalse(session.canWrite { it.supportsQosWrite })
            assertFalse(session.canWrite { it.supportsToolsWrite })
            assertFalse(session.canWrite { it.supportsNetworkWrite })

            var executed = false
            val outcome = session.withVerifiedWriteSession(loggedIn) {
                executed = true
                "wrote"
            }
            assertNull(outcome)
            assertFalse(executed)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `SessionManager allows verified write session on exact WF2409E V4_0_1_4296 profile`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            val jar = InMemoryCookieJar()
            val client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
            val api = NetisRouterApi(client, registry)
            val prefs = RouterPreferences(InMemoryPreferencesDataStore())
            val source = GatewayCandidateSource { listOf(RouterCandidate("127.0.0.1", server.port)) }
            val discovery = GatewayDiscovery(source, client, api, prefs, registry)
            val session = SessionManager(client, api, FakeCredentialStore(), prefs, discovery, capabilities = registry)

            assertTrue(client.setEndpoint("127.0.0.1", server.port))
            val verifiedState = javaClass.classLoader!!.getResourceAsStream("fixtures/routerState.json")!!
                .bufferedReader().use { it.readText() }
            server.enqueue(MockResponse().setResponseCode(200).setBody("[\"SUCCESS\"]"))
            server.enqueue(MockResponse().setResponseCode(200).setBody(verifiedState))
            server.enqueue(MockResponse().setResponseCode(200).setBody(verifiedState))

            assertTrue(session.login("pw", remember = false) is ApiResult.Success)
            val loggedIn = session.authState.value as AuthState.LoggedIn
            assertTrue(session.canWriteSupportedRouter)
            assertEquals(RouterCapabilityRegistry.Wf2409eV4014296, session.activeCapabilities)

            val outcome = session.withVerifiedWriteSession(loggedIn, { it.supportsWifiWrite }) { "ok" }
            assertEquals("ok", outcome)
        } finally {
            server.shutdown()
        }
    }
}
