package com.qusay.netiscontroller.data.security

data class RouterCredentialTarget(val host: String, val port: Int, val wanMac: String) {
    internal fun associatedData(): ByteArray = "netis-login-v2|$host|$port|$wanMac".toByteArray(Charsets.UTF_8)
}

interface CredentialStore {
    fun saveRouterPassword(target: RouterCredentialTarget, password: String): Boolean
    fun loadRouterPassword(target: RouterCredentialTarget): String?
    fun clearRouterPassword()
}
