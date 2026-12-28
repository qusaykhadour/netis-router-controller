package com.qusay.netiscontroller.data.security

interface CredentialStore {
    fun saveRouterPassword(password: String)
    fun loadRouterPassword(): String?
    fun clearRouterPassword()
}
