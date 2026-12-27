package com.qusay.netiscontroller.data.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Base64CodecTest {

    @Test
    fun `encodes ascii to base64`() {
        assertEquals("RWxpYTExMA==", Base64Codec.encodeUtf8("Elia110"))
        assertEquals("Kg==", Base64Codec.encodeUtf8("*"))
        assertEquals("c2VjcmV0", Base64Codec.encodeUtf8("secret"))
    }

    @Test
    fun `decodes base64 to utf8`() {
        assertEquals("*", Base64Codec.decodeUtf8("Kg=="))
        assertEquals("SUCCESS", Base64Codec.decodeUtf8("U1VDQ0VTUw=="))
    }

    @Test
    fun `arabic text round trips`() {
        val text = "شبكة الراوتر"
        assertEquals(text, Base64Codec.decodeUtf8(Base64Codec.encodeUtf8(text)))
    }

    @Test
    fun `null empty and invalid inputs decode to null`() {
        assertNull(Base64Codec.decodeUtf8(null))
        assertNull(Base64Codec.decodeUtf8(""))
        assertNull(Base64Codec.decodeUtf8("@@@"))
        assertNull(Base64Codec.decodeUtf8("not base64!"))
    }
}
