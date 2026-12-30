package com.qusay.netiscontroller.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException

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
} catch (_: GetCredentialException) {
    null // Cancelled, not configured, or no matching account: fall back to the editable field.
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
