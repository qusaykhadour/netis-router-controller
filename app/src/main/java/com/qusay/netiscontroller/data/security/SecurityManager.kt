package com.qusay.netiscontroller.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Legacy non-biometric Keystore [CredentialStore] using AES-256-GCM bound to [RouterCredentialTarget]
 * via associated data. Active UI logins always pass `remember = false` and persist credentials
 * exclusively through [BiometricCredentialStore] and Android Credential Manager; this store is
 * retained so upgrades continue scrubbing legacy `secure_router_prefs` keys and clearing any
 * previously saved password on login/logout.
 */
@Singleton
class SecurityManager @Inject constructor(
    @ApplicationContext context: Context,
) : CredentialStore {

    private val keyStore by lazy { KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) } }
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        // Remove any keys from older builds.
        prefs.edit()
            .remove(LEGACY_KEY_USERNAME)
            .remove(LEGACY_KEY_PASSWORD)
            .remove(LEGACY_KEY_SESSION)
            .remove(LEGACY_KEY_ROUTER_IP)
            .apply()
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER,
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            return keyGenerator.generateKey()
        }
        return (keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
    }

    private fun encrypt(plainText: String, target: RouterCredentialTarget): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(target.associatedData())
        val iv = cipher.iv
        require(iv.size == GCM_IV_LENGTH)
        val plaintextBytes = plainText.toByteArray(Charsets.UTF_8)
        return try {
            Base64.encodeToString(iv + cipher.doFinal(plaintextBytes), Base64.NO_WRAP)
        } finally {
            plaintextBytes.fill(0)
        }
    }

    private fun decrypt(encryptedText: String, target: RouterCredentialTarget): String? {
        val combined = Base64.decode(encryptedText, Base64.NO_WRAP)
        if (combined.size <= GCM_IV_LENGTH + GCM_TAG_LENGTH / 8) return null
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val encrypted = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val key = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
        cipher.updateAAD(target.associatedData())
        val plaintextBytes = cipher.doFinal(encrypted)
        return try {
            String(plaintextBytes, Charsets.UTF_8)
        } finally {
            plaintextBytes.fill(0)
        }
    }

    override fun saveRouterPassword(target: RouterCredentialTarget, password: String): Boolean = try {
        prefs.edit().putString(KEY_ROUTER_PASSWORD, encrypt(password, target))
            .remove(LEGACY_UNBOUND_PASSWORD).commit()
    } catch (_: Exception) {
        false // Manual login still works if encryption or persistence is unavailable.
    }

    override fun loadRouterPassword(target: RouterCredentialTarget): String? {
        return try {
            val stored = prefs.getString(KEY_ROUTER_PASSWORD, null) ?: return null
            decrypt(stored, target)
        } catch (_: Exception) {
            null
        }
    }

    override fun clearRouterPassword() {
        prefs.edit().remove(KEY_ROUTER_PASSWORD).remove(LEGACY_UNBOUND_PASSWORD).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "netis_router_master_key"
        private const val PREFS_NAME = "secure_router_prefs"
        private const val KEY_ROUTER_PASSWORD = "enc_router_password_v2"
        private const val LEGACY_UNBOUND_PASSWORD = "enc_router_password"
        private const val LEGACY_KEY_USERNAME = "enc_username"
        private const val LEGACY_KEY_PASSWORD = "enc_password"
        private const val LEGACY_KEY_SESSION = "enc_session"
        private const val LEGACY_KEY_ROUTER_IP = "router_ip"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val GCM_IV_LENGTH = 12
    }
}
