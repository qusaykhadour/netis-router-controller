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
        manager.saveRouterPassword("secret-pw")
        assertEquals("secret-pw", manager.loadRouterPassword())

        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        val stored = prefs.getString("enc_router_password", null)
        assertNotNull(stored)
        assertNotEquals("secret-pw", stored)
        assertNotEquals(Base64.encodeToString("secret-pw".toByteArray(), Base64.NO_WRAP), stored)

        manager.clearRouterPassword()
        assertNull(manager.loadRouterPassword())
    }

    @Test
    fun clearAllRemovesStoredPassword() {
        manager.saveRouterPassword("secret-pw")
        manager.clearAll()
        assertNull(manager.loadRouterPassword())
        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        assertEquals(0, prefs.all.size)
    }

    @Test
    fun legacyKeysNeverExist() {
        manager.saveRouterPassword("secret-pw")
        val prefs = context.getSharedPreferences("secure_router_prefs", Context.MODE_PRIVATE)
        assertNull(prefs.getString("enc_username", null))
        assertNull(prefs.getString("enc_session", null))
        assertNull(prefs.getString("enc_password", null))
        assertNull(prefs.getString("router_ip", null))
    }
}
