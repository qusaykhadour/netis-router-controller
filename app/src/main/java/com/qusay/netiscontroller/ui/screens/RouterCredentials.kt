package com.qusay.netiscontroller.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal tailrec fun Context.credentialActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.credentialActivity()
    else -> null
}

internal suspend fun getRouterPasswordCredential(activity: Activity, id: String): PasswordCredential? = try {
    val request = GetCredentialRequest(
        credentialOptions = listOf(GetPasswordOption(allowedUserIds = setOf(id), isAutoSelectAllowed = false)),
        preferImmediatelyAvailableCredentials = true,
    )
    val credential = CredentialManager.create(activity).getCredential(activity, request).credential as? PasswordCredential
    // Older providers may not honor allowedUserIds. Never fill a credential for another router.
    credential?.takeIf { it.id == id && it.password.isNotBlank() }
} catch (_: NoCredentialException) {
    null // No saved credential matches this router account; fall back to the editable field.
} catch (_: GetCredentialException) {
    null // Cancelled, not configured, or provider error: fall back to the editable field.
} catch (_: SecurityException) {
    null
}

internal suspend fun offerRouterPasswordSave(activity: Activity, id: String, password: String) {
    try {
        CredentialManager.create(activity).createCredential(activity, CreatePasswordRequest(id, password))
    } catch (_: CreateCredentialException) {
        // The provider's prompt is optional. Declining it must not affect the router session.
    } catch (_: SecurityException) {
        // Manual login still works on devices without an available provider.
    }
}

internal fun FragmentActivity.canUseBiometricVault(): Boolean = try {
    BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
} catch (_: RuntimeException) {
    false
}

internal data class VaultPromptText(val title: String, val description: String, val cancel: String)

internal suspend fun readBiometricRouterPassword(
    activity: FragmentActivity, vault: BiometricCredentialStore, id: String, text: VaultPromptText,
): String? {
    val read = withContext(Dispatchers.IO) { vault.prepareRead(id) } ?: return null
    val authorized = activity.authorizeVaultCipher(read.cipher, text) ?: return null
    return withContext(Dispatchers.IO) { vault.read(id, authorized, read.ciphertext) }
}

internal suspend fun saveVerifiedRouterPassword(
    activity: FragmentActivity, vault: BiometricCredentialStore, id: String, password: String,
    text: VaultPromptText, sessionIsCurrent: () -> Boolean,
) {
    val cipher = withContext(Dispatchers.IO) {
        if (activity.canUseBiometricVault()) vault.prepareSave(id) else null
    }
    if (!sessionIsCurrent() || !activity.canShowCredentialPrompt()) return
    if (cipher == null) {
        // Optional provider fallback when the hardware vault is unavailable. Never stack two prompts.
        offerRouterPasswordSave(activity, id, password)
        return
    }
    val authorized = activity.authorizeVaultCipher(cipher, text) ?: return
    withContext(Dispatchers.IO) {
        if (sessionIsCurrent()) vault.save(id, authorized, password)
    }
}

private fun FragmentActivity.canShowCredentialPrompt() = !isFinishing && !isDestroyed &&
    !supportFragmentManager.isStateSaved && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

private suspend fun FragmentActivity.authorizeVaultCipher(cipher: Cipher, text: VaultPromptText): Cipher? {
    if (!canShowCredentialPrompt()) return null
    return suspendCancellableCoroutine { continuation ->
        fun finish(result: Cipher?) {
            if (continuation.isActive) continuation.resume(result)
        }
        val prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                finish(result.cryptoObject?.cipher)

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finish(null)
            // A non-matching fingerprint is not terminal; Android handles retries in the same prompt.
        })
        continuation.invokeOnCancellation { runOnUiThread { prompt.cancelAuthentication() } }
        try {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(text.title)
                .setDescription(text.description)
                .setNegativeButtonText(text.cancel)
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build()
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
        } catch (_: RuntimeException) {
            finish(null)
        }
    }
}
