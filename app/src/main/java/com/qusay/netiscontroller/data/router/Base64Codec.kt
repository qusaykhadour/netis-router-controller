package com.qusay.netiscontroller.data.router

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

/**
 * UTF-8 Base64 codec used by the router for passwords and text fields.
 */
object Base64Codec {

    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    fun encodeUtf8(value: String): String =
        encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

    /** Returns null for null, empty or invalid Base64 / invalid UTF-8 input. */
    fun decodeUtf8(value: String?): String? {
        if (value.isNullOrEmpty()) return null
        return try {
            val bytes = decoder.decode(value)
            val utf8 = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            utf8.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: Exception) {
            null
        }
    }
}
