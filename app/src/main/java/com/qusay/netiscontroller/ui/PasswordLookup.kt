package com.qusay.netiscontroller.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Main-thread admission survives recreation. Only the screen owns the actual provider call. */
class PasswordLookup internal constructor(private val allowed: () -> Boolean) {
    internal var busy by mutableStateOf(false)
        private set

    // Display hint only. Never retain a password, provider, Activity or authorization here.
    private var indicatedAccount: String? = null
    private var returningFromPreview = false

    internal fun onPreviewEntry() { returningFromPreview = true }

    internal fun vaultHint(account: String?, probe: (String) -> Boolean): Boolean {
        if (!allowed()) return false
        val available = account != null && if (returningFromPreview) {
            account == indicatedAccount
        } else {
            probe(account)
        }
        returningFromPreview = false
        indicatedAccount = account.takeIf { available }
        return available
    }

    internal fun launch(scope: CoroutineScope, lookup: suspend CoroutineScope.() -> Unit) {
        if (busy || !scope.isActive || !allowed()) return
        // Acquire synchronously, including the finally block if the screen is disposed immediately.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ensureActive()
            busy = true
            try {
                lookup()
            } finally {
                busy = false
            }
        }
    }
}
