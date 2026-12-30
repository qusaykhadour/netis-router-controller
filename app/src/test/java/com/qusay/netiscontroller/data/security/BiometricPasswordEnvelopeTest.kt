package com.qusay.netiscontroller.data.security

import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BiometricPasswordEnvelopeTest {
    @Test fun decodesTheProviderIvAndCiphertextSeparately() {
        val iv = ByteArray(12) { it.toByte() }
        val ciphertext = ByteArray(21) { (it + 20).toByte() }
        val decoded = checkNotNull(BiometricPasswordEnvelope.decode(Base64.getEncoder().encodeToString(iv + ciphertext)))
        assertArrayEquals(iv, decoded.iv)
        assertArrayEquals(ciphertext, decoded.ciphertext)
    }

    @Test fun rejectsCorruptAndTruncatedRecords() {
        assertNull(BiometricPasswordEnvelope.decode("not base64!"))
        assertNull(BiometricPasswordEnvelope.decode(Base64.getEncoder().encodeToString(ByteArray(28))))
    }
}
