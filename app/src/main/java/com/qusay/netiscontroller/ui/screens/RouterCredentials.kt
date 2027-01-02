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
import com.qusay.netiscontroller.data.security.BiometricRouterHint
import com.qusay.netiscontroller.ui.RouterPasswordSave
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

private suspend fun offerRouterPasswordSave(activity: Activity, id: String, password: String) {
    try {
        CredentialManager.create(activity).createCredential(activity, CreatePasswordRequest(id, password))
    } catch (_: CreateCredentialException) {
        // The provider's prompt is optional. Declining it must not affect the router session.
    } catch (_: SecurityException) {
        // Manual login still works on devices without an available provider.
    }
}

internal fun FragmentActivity.canUseBiometricVault(): Boolean = try {
    // Some older Android versions cannot classify the sensor. The key and CryptoObject
    // still require a successful strong biometric for every operation.
    when (BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS, BiometricManager.BIOMETRIC_STATUS_UNKNOWN -> true
        else -> false
    }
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

internal enum class PasswordSaveResult { SAVED, FAILED, VAULT_UNAVAILABLE, DISMISSED }

internal suspend fun saveVerifiedRouterPassword(
    activity: FragmentActivity, request: RouterPasswordSave, text: VaultPromptText,
    useProvider: Boolean, sessionIsCurrent: () -> Boolean,
): PasswordSaveResult {
    if (!sessionIsCurrent()) return PasswordSaveResult.DISMISSED
    if (useProvider) {
        // Provider handoff is a separate, explicit choice, never a biometric cancellation fallback.
        activity.awaitPromptWindow()
        if (!sessionIsCurrent() || !activity.canShowCredentialPrompt()) return PasswordSaveResult.DISMISSED
        val password = request.consume { it.toString(Charsets.UTF_8) } ?: return PasswordSaveResult.DISMISSED
        offerRouterPasswordSave(activity, request.id, password)
        return PasswordSaveResult.DISMISSED
    }
    val vault = BiometricCredentialStore(activity)
    val cipher = withContext(Dispatchers.IO) { vault.prepareSave(request.id) }
        ?: return PasswordSaveResult.VAULT_UNAVAILABLE
    activity.awaitPromptWindow()
    if (!sessionIsCurrent()) return PasswordSaveResult.DISMISSED
    val authorized = activity.authorizeVaultCipher(cipher, text) ?: return PasswordSaveResult.DISMISSED
    return withContext(Dispatchers.IO) {
        if (!sessionIsCurrent()) return@withContext PasswordSaveResult.DISMISSED
        val saved = request.consume { vault.save(request.id, authorized, it) }
        if (saved == true) {
            vault.saveLastBiometricRouter(
                BiometricRouterHint(
                    lastBiometricRouterKey = request.id,
                    lastRouterAddress = request.session.host,
                    lastRouterModel = request.session.router.model,
                ),
            )
        }
        if (saved == true) PasswordSaveResult.SAVED else PasswordSaveResult.FAILED
    }
}

private suspend fun FragmentActivity.awaitPromptWindow() {
    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) || it == Lifecycle.State.DESTROYED }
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
