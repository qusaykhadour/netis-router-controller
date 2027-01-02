package com.qusay.netiscontroller.data.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Separate from the legacy session-renewal store: every operation needs a strong biometric. */
internal data class BiometricRouterHint(
    val lastBiometricRouterKey: String,
    val lastRouterAddress: String,
    val lastRouterModel: String?,
)

internal interface BiometricRouterHintStore {
    fun loadLastBiometricRouter(): BiometricRouterHint?
    fun saveLastBiometricRouter(hint: BiometricRouterHint): Boolean
    fun clearLastBiometricRouter()
}

@Singleton
internal class BiometricCredentialStore @Inject constructor(@ApplicationContext context: Context) : BiometricRouterHintStore {
    private val prefs = context.applicationContext.getSharedPreferences("biometric_router_vault", Context.MODE_PRIVATE)
    private val keys get() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    class Read(val cipher: Cipher, val ciphertext: ByteArray)

    fun hasPassword(account: String): Boolean = prefs.contains(account)

    override fun loadLastBiometricRouter(): BiometricRouterHint? {
        val key = prefs.getString(LAST_ROUTER_KEY, null)?.takeIf { it.isNotBlank() } ?: return null
        val address = prefs.getString(LAST_ROUTER_ADDRESS, null)?.takeIf { it.isNotBlank() } ?: return null
        val model = prefs.getString(LAST_ROUTER_MODEL, null)?.takeIf { it.isNotBlank() }
        return BiometricRouterHint(key, address, model)
    }

    override fun saveLastBiometricRouter(hint: BiometricRouterHint): Boolean = prefs.edit()
        .putString(LAST_ROUTER_KEY, hint.lastBiometricRouterKey)
        .putString(LAST_ROUTER_ADDRESS, hint.lastRouterAddress)
        .apply {
            if (hint.lastRouterModel.isNullOrBlank()) remove(LAST_ROUTER_MODEL)
            else putString(LAST_ROUTER_MODEL, hint.lastRouterModel)
        }
        .commit()

    override fun clearLastBiometricRouter() {
        prefs.edit().remove(LAST_ROUTER_KEY).remove(LAST_ROUTER_ADDRESS).remove(LAST_ROUTER_MODEL).apply()
    }

    fun prepareRead(account: String): Read? = try {
        val stored = prefs.getString(account, null)?.let(BiometricPasswordEnvelope::decode)
        val key = keyFor(keys, account)
        if (stored == null || key == null || !isProtected(key)) {
            prefs.edit().remove(account).apply()
            null
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(BiometricPasswordEnvelope.TAG_BITS, stored.iv))
            Read(cipher, stored.ciphertext)
        }
    } catch (_: KeyPermanentlyInvalidatedException) {
        forget(account)
        null
    } catch (_: Exception) {
        null
    }

    fun prepareSave(account: String): Cipher? = try {
        val store = keys
        val key = keyFor(store, account) ?: generateKey(account)
        if (!isProtected(key)) {
            forget(account)
            null
        } else {
            try {
                encryptionCipher(key)
            } catch (_: KeyPermanentlyInvalidatedException) {
                forget(account)
                val replacement = generateKey(account)
                if (isProtected(replacement)) encryptionCipher(replacement) else {
                    forget(account)
                    null
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    /** The caller owns and wipes plaintext only after the synchronous commit returns. */
    fun save(account: String, cipher: Cipher, plaintext: ByteArray): Boolean = try {
        cipher.updateAAD(associatedData(account))
        val iv = cipher.iv
        iv.size == BiometricPasswordEnvelope.IV_BYTES && prefs.edit().putString(
            account, BiometricPasswordEnvelope(iv, cipher.doFinal(plaintext)).encode(),
        ).commit()
    } catch (_: Exception) {
        false
    }

    fun read(account: String, cipher: Cipher, ciphertext: ByteArray): String? = try {
        // AndroidKeyStore may require authorization even for updateAAD. Do not call it before the prompt.
        cipher.updateAAD(associatedData(account))
        val plaintext = cipher.doFinal(ciphertext)
        try {
            plaintext.toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
        } finally {
            plaintext.fill(0)
        }
    } catch (_: AEADBadTagException) {
        prefs.edit().remove(account).apply()
        null
    } catch (_: Exception) {
        null
    }

    fun forgetAll() {
        prefs.edit().clear().apply()
        clearLastBiometricRouter()
        try {
            val store = keys
            for (alias in store.aliases()) if (alias.startsWith(ALIAS_PREFIX)) store.deleteEntry(alias)
        } catch (_: Exception) {
            // The encrypted records were already removed. Unrelated keys are never deleted.
        }
    }

    private fun forget(account: String) {
        prefs.edit().remove(account).apply()
        try {
            keys.deleteEntry(aliasFor(account))
        } catch (_: Exception) {
            // Keystore unavailable; password entry still works.
        }
    }

    private fun keyFor(store: KeyStore, account: String): SecretKey? = store.getKey(aliasFor(account), null) as? SecretKey

    @Suppress("DEPRECATION")
    private fun generateKey(account: String): SecretKey {
        val spec = KeyGenParameterSpec.Builder(aliasFor(account), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        else spec.setUserAuthenticationValidityDurationSeconds(-1)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec.build()) }.generateKey()
    }

    @Suppress("DEPRECATION")
    private fun isProtected(key: SecretKey): Boolean {
        val info = SecretKeyFactory.getInstance(key.algorithm, PROVIDER).getKeySpec(key, KeyInfo::class.java) as KeyInfo
        return info.isInsideSecureHardware && info.isUserAuthenticationRequired &&
            info.isUserAuthenticationRequirementEnforcedBySecureHardware
    }

    private fun encryptionCipher(key: SecretKey): Cipher = Cipher.getInstance(TRANSFORMATION).apply {
        init(Cipher.ENCRYPT_MODE, key)
    }

    private fun aliasFor(account: String) = ALIAS_PREFIX + account
    private fun associatedData(account: String) = "netis-biometric-v1|$account".toByteArray(Charsets.UTF_8)

    companion object {
        private const val PROVIDER = "AndroidKeyStore"
        private const val ALIAS_PREFIX = "netis_biometric_v1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val LAST_ROUTER_KEY = "lastBiometricRouterKey"
        private const val LAST_ROUTER_ADDRESS = "lastRouterAddress"
        private const val LAST_ROUTER_MODEL = "lastRouterModel"
    }
}
