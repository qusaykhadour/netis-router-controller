package com.qusay.netiscontroller.ui

import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.ui.demo.DemoRouterFixtures
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PasswordSaveTest : DemoModeFixture() {
    private val identity = DemoRouterFixtures.identity.copy(passwdRaw = "1")
    private val mac = "00:00:5e:00:53:02"

    private suspend fun verifiedLogin(discoveryMac: String? = mac): AppViewModel {
        discoveredBase = BaseInfo(identity, true, emptyList(), discoveryMac)
        verifiedState = RouterState(identity, 1L, true, null, null, null, mac, null, null, null,
            0, emptyList(), false, 0, emptyList(), emptyList(), null)
        val vm = createViewModel()
        vm.connectToHost("192.168.1.10")
        testDispatcher.scheduler.runCurrent()
        vm.login("sample-only")
        vm.uiState.first { it.auth is AuthState.LoggedIn && !it.isLoggingIn }
        return vm
    }

    @Test fun `late UI sees verified offer and bytes survive until commit then are wiped`() = runTest(testDispatcher) {
        val vm = verifiedLogin(discoveryMac = null)
        val offer = requireNotNull(vm.pendingPasswordSave.value)
        assertSame(offer, createViewModel().pendingPasswordSave.first())
        assertTrue(vm.canOfferPasswordSave(offer))
        assertEquals(offer.id, vm.uiState.value.passwordManagerId)
        assertNull(credentials.saved)
        lateinit var buffer: ByteArray
        val committed = offer.consume { bytes ->
            buffer = bytes
            bytes.contentEquals("sample-only".toByteArray())
        }
        assertEquals(true, committed)
        assertTrue(buffer.all { it == 0.toByte() })
        assertNull(offer.consume { it.size })
        vm.finishPasswordSave(offer)
        assertNull(vm.pendingPasswordSave.value)
    }

    @Test fun `logout discards the offer but retains account and vault fill does not prompt again`() = runTest(testDispatcher) {
        val vm = verifiedLogin()
        val offer = requireNotNull(vm.pendingPasswordSave.value)
        vm.logout(false)
        testScheduler.runCurrent()
        assertFalse(vm.canOfferPasswordSave(offer))
        assertNull(offer.consume { it.size })
        assertEquals(offer.id, vm.uiState.value.passwordManagerId)
        vm.login("sample-only", passwordManagerId = offer.id, fromBiometricVault = true)
        vm.uiState.first { it.auth is AuthState.LoggedIn && !it.isLoggingIn }
        assertNull(vm.pendingPasswordSave.value)
    }

    @Test fun `unanswered offer expires even if login remains active`() = runTest(testDispatcher) {
        val vm = verifiedLogin()
        val offer = requireNotNull(vm.pendingPasswordSave.value)
        testScheduler.advanceTimeBy(120_001L)
        assertTrue(session.authState.value is AuthState.LoggedIn)
        assertNull(vm.pendingPasswordSave.value)
        assertNull(offer.consume { it.size })
    }

    @Test fun `session ending outside the UI revokes the offer`() = runTest(testDispatcher) {
        val vm = verifiedLogin()
        val offer = requireNotNull(vm.pendingPasswordSave.value)
        session.logout()
        testScheduler.runCurrent()
        assertNull(vm.pendingPasswordSave.value)
        assertNull(offer.consume { it.size })
    }
}
