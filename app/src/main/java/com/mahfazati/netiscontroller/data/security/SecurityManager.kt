package com.mahfazati.netiscontroller.data.security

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
 * Security Manager - Handles encryption of sensitive data using Android Keystore
 * NEVER stores passwords or tokens in plain text
 */
@Singleton
class SecurityManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "netis_router_master_key"
        private const val PREFS_NAME = "secure_router_prefs"
        private const val KEY_USERNAME = "enc_username"
        private const val KEY_PASSWORD = "enc_password"
        private const val KEY_SESSION = "enc_session"
        private const val KEY_ROUTER_IP = "router_ip"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
    }

    private fun getOrCreateKey(): SecretKey {
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            return keyGenerator.generateKey()
        }
        return (keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
    }

    fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = iv + encrypted
        return Base64.encodeToString(combined, Base64.DEFAULT)
    }

    fun decrypt(encryptedText: String): String {
        val combined = Base64.decode(encryptedText, Base64.DEFAULT)
        val iv = combined.copyOfRange(0, 12)
        val encrypted = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    // ===== Credential Management =====
    fun saveCredentials(username: String, password: String) {
        prefs.edit()
            .putString(KEY_USERNAME, encrypt(username))
            .putString(KEY_PASSWORD, encrypt(password))
            .apply()
    }

    fun getCredentials(): Pair<String?, String?> {
        val encUser = prefs.getString(KEY_USERNAME, null)
        val encPass = prefs.getString(KEY_PASSWORD, null)
        return if (encUser != null && encPass != null) {
            Pair(decrypt(encUser), decrypt(encPass))
        } else null to null
    }

    // ===== Session Management =====
    fun saveSession(sessionCookie: String) {
        prefs.edit().putString(KEY_SESSION, encrypt(sessionCookie)).apply()
    }

    fun getSession(): String? {
        return prefs.getString(KEY_SESSION, null)?.let { decrypt(it) }
    }

    fun clearSession() {
        prefs.edit().remove(KEY_SESSION).apply()
    }

    // ===== Router IP =====
    fun saveRouterIp(ip: String) {
        prefs.edit().putString(KEY_ROUTER_IP, ip).apply()
    }

    fun getRouterIp(): String? = prefs.getString(KEY_ROUTER_IP, null)

    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
