package com.qusay.netiscontroller.data.router

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LenientJsonTest {

    @Test
    fun `parses object with trailing comma`() {
        val obj = LenientJson.parseObject("{\"a\":\"1\",}")
        assertNotNull(obj)
        assertEquals("1", obj!!["a"]!!.jsonPrimitive.content)
    }

    @Test
    fun `parses nested array with trailing commas`() {
        val arr = LenientJson.parseArray("{\"wlan\":[{\"id\":\"1\",},],}")
        assertNull(arr)
        val root = LenientJson.parseObject("{\"wlan\":[{\"id\":\"1\",},],}")
        assertNotNull(root)
        val wlan = root!!["wlan"]!!.jsonArray
        assertEquals(1, wlan.size)
        assertEquals("1", wlan[0].jsonObject["id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `keeps commas inside strings untouched`() {
        val obj = LenientJson.parseObject("{\"ssid\":\"a,}\",}")
        assertNotNull(obj)
        assertEquals("a,}", obj!!["ssid"]!!.jsonPrimitive.content)
    }

    @Test
    fun `keeps escaped quotes and braces inside strings intact`() {
        val raw = "{\"name\":\"x\\\",}\",}"
        val obj = LenientJson.parseObject(raw)
        assertNotNull(obj)
        assertEquals("x\",}", obj!!["name"]!!.jsonPrimitive.content)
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
        assertEquals("SUCCESS", arr!![0].jsonPrimitive.content)
    }

    @Test
    fun `parses plain valid json`() {
        val obj = LenientJson.parseObject("{\"ok\":true,\"n\":3}")
        assertNotNull(obj)
        assertEquals(true, obj!!["ok"]!!.jsonPrimitive.boolean)
        assertEquals(3, obj["n"]!!.jsonPrimitive.int)
    }

    @Test
    fun `parseObject and parseArray require matching root type`() {
        assertNull(LenientJson.parseObject("[\"SUCCESS\"]"))
        assertNull(LenientJson.parseArray("{\"a\":1}"))
    }
}
