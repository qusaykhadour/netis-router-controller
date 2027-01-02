package com.qusay.netiscontroller.data.security

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecurityManagerInstrumentedTest {

    private lateinit var context: Context
    private lateinit var manager: SecurityManager
    private val target = RouterCredentialTarget("192.168.1.1", 80, "10:20:30:40:50:60")

    @Before
    fun setUp() {
        // Instrumentation runs in the installed app. Never clear its real password store.
        context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences("instrumentation_$name", mode)
        }
        context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        manager = SecurityManager(context)
    }

    @After
    fun tearDown() {
        manager.clearAll()
    }

    @Test
    fun saveLoadAndClearPassword() {
        manager.saveRouterPassword(target, "secret-pw")
        assertEquals("secret-pw", SecurityManager(context).loadRouterPassword(target))
        assertNull(manager.loadRouterPassword(target.copy(host = "192.168.1.2")))
        assertNull(manager.loadRouterPassword(target.copy(port = 81)))
        assertNull(manager.loadRouterPassword(target.copy(wanMac = "10:20:30:40:50:61")))

        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        val stored = prefs.getString("enc_router_password_v2", null)
        assertNotNull(stored)
        assertNotEquals("secret-pw", stored)
        assertNotEquals(Base64.encodeToString("secret-pw".toByteArray(), Base64.NO_WRAP), stored)

        manager.clearRouterPassword()
        assertNull(manager.loadRouterPassword(target))
    }

    @Test
    fun wrongPreferenceTypeDoesNotCrashOrEraseTheRecord() {
        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("enc_router_password_v2", 42).commit()
        assertNull(manager.loadRouterPassword(target))
        assertEquals(42, prefs.getInt("enc_router_password_v2", 0))
    }

    @Test
    fun clearAllRemovesStoredPassword() {
        manager.saveRouterPassword(target, "secret-pw")
        manager.clearAll()
        assertNull(manager.loadRouterPassword(target))
        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        assertEquals(0, prefs.all.size)
    }

    @Test
    fun legacyKeysNeverExist() {
        manager.saveRouterPassword(target, "secret-pw")
        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        assertNull(prefs.getString("enc_username", null))
        assertNull(prefs.getString("enc_session", null))
        assertNull(prefs.getString("enc_password", null))
        assertNull(prefs.getString("router_ip", null))
    }
}
