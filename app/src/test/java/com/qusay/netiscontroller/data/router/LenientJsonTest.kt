package com.qusay.netiscontroller.data.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LenientJsonTest {

    @Test
    fun `parses object with trailing comma`() {
        val obj = LenientJson.parseObject("{\"a\":\"1\",}")
        assertNotNull(obj)
        assertEquals("1", obj!!["a"].asString)
    }

    @Test
    fun `parses nested array with trailing commas`() {
        val arr = LenientJson.parseArray("{\"wlan\":[{\"id\":\"1\",},],}")
        assertNull(arr)
        val root = LenientJson.parseObject("{\"wlan\":[{\"id\":\"1\",},],}")
        assertNotNull(root)
        val wlan = root!!.getAsJsonArray("wlan")
        assertEquals(1, wlan.size())
        assertEquals("1", wlan[0].asJsonObject["id"].asString)
    }

    @Test
    fun `keeps commas inside strings untouched`() {
        val obj = LenientJson.parseObject("{\"ssid\":\"a,}\",}")
        assertNotNull(obj)
        assertEquals("a,}", obj!!["ssid"].asString)
    }

    @Test
    fun `keeps escaped quotes and braces inside strings intact`() {
        val raw = "{\"name\":\"x\\\",}\",}"
        val obj = LenientJson.parseObject(raw)
        assertNotNull(obj)
        assertEquals("x\",}", obj!!["name"].asString)
    }

    @Test
    fun `returns null for empty and html bodies`() {
        assertNull(LenientJson.parse(""))
        assertNull(LenientJson.parse("<html>login</html>"))
        assertNull(LenientJson.parseObject("<html>login</html>"))
        assertNull(LenientJson.parseArray("  "))
    }

    @Test
    fun `parses SUCCESS array`() {
        val arr = LenientJson.parseArray("[\"SUCCESS\"]")
        assertNotNull(arr)
        assertEquals("SUCCESS", arr!![0].asString)
    }

    @Test
    fun `parses plain valid json`() {
        val obj = LenientJson.parseObject("{\"ok\":true,\"n\":3}")
        assertNotNull(obj)
        assertEquals(true, obj!!["ok"].asBoolean)
        assertEquals(3, obj["n"].asInt)
    }

    @Test
    fun `parseObject and parseArray require matching root type`() {
        assertNull(LenientJson.parseObject("[\"SUCCESS\"]"))
        assertNull(LenientJson.parseArray("{\"a\":1}"))
    }
}
