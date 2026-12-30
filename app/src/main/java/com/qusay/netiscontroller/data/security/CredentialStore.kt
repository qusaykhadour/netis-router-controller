package com.qusay.netiscontroller.data.security

import java.util.Base64

data class RouterCredentialTarget(val host: String, val port: Int, val wanMac: String) {
    internal fun associatedData(): ByteArray = "netis-login-v2|$host|$port|$wanMac".toByteArray(Charsets.UTF_8)
}

interface CredentialStore {
    fun saveRouterPassword(target: RouterCredentialTarget, password: String): Boolean
    fun loadRouterPassword(target: RouterCredentialTarget): String?
    fun clearRouterPassword()
}

/** The biometric vault stores only a 96-bit IV and ciphertext (including the 128-bit GCM tag). */
internal class BiometricPasswordEnvelope(val iv: ByteArray, val ciphertext: ByteArray) {
    fun encode(): String = Base64.getEncoder().encodeToString(iv + ciphertext)

    companion object {
        const val IV_BYTES = 12
        const val TAG_BITS = 128

        fun decode(value: String): BiometricPasswordEnvelope? = try {
            val bytes = Base64.getDecoder().decode(value)
            if (bytes.size <= IV_BYTES + TAG_BITS / Byte.SIZE_BITS) null
            else BiometricPasswordEnvelope(bytes.copyOfRange(0, IV_BYTES), bytes.copyOfRange(IV_BYTES, bytes.size))
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
