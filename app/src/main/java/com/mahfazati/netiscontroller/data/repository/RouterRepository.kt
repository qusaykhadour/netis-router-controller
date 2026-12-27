package com.mahfazati.netiscontroller.data.repository

import com.mahfazati.netiscontroller.data.api.*
import com.mahfazati.netiscontroller.data.security.SecurityManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Router Repository - Central data access layer
 * Implements the Verification Workflow:
 * 1. Execute command
 * 2. Read router state again
 * 3. Compare actual result with requested change
 * 4. Return success/failure with proof
 */
@Singleton
class RouterRepository @Inject constructor(
    private val api: NetisApiService,
    private val securityManager: SecurityManager
) {
    private var sessionCookie: String? = null

    // ===== Authentication =====
    suspend fun login(username: String, password: String, routerIp: String): Result<LoginResponse> {
        return try {
            securityManager.saveRouterIp(routerIp)
            val response = api.login(LoginRequest(username = username, password = password))
            if (response.isSuccessful && response.body()?.code == 0) {
                val body = response.body()!!
                body.token?.let { token ->
                    sessionCookie = "admin_id=$token"
                    securityManager.saveSession(sessionCookie!!)
                }
                securityManager.saveCredentials(username, password)
                Result.success(body)
            } else {
                Result.failure(Exception(response.body()?.message ?: "Login failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreSession(): Boolean {
        sessionCookie = securityManager.getSession()
        return sessionCookie != null
    }

    suspend fun logout(): Result<Unit> {
        return try {
            val cookie = sessionCookie ?: return Result.failure(Exception("No session"))
            api.logout(cookie, mapOf("method" to "logout"))
            securityManager.clearSession()
            sessionCookie = null
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun requireSession(): String {
        return sessionCookie ?: throw IllegalStateException("Not authenticated")
    }

    // ===== Router Info =====
    suspend fun getRouterInfo(): Result<RouterInfoResponse> {
        return try {
            val response = api.getRouterInfo(requireSession(), RouterInfoRequest())
            if (response.isSuccessful && response.body()?.code == 0) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("Failed to get router info"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== Connected Devices =====
    suspend fun getConnectedDevices(): Result<List<ConnectedDevice>> {
        return try {
            val response = api.getConnectedDevices(requireSession(), GetDevicesRequest())
            if (response.isSuccessful && response.body()?.code == 0) {
                val devices = response.body()?.clients ?: emptyList()
                // Filter out WAN interfaces and merge duplicates by MAC
                val filtered = devices.filter { it.mac.isNotBlank() && it.ip != "0.0.0.0" }
                val merged = filtered.groupBy { it.mac.uppercase() }
                    .map { (_, group) ->
                        group.maxByOrNull { if (it.isOnline) 1 else 0 } ?: group.first()
                    }
                Result.success(merged)
            } else {
                Result.failure(Exception("Failed to get devices"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== Device Blocking with Verification =====
    suspend fun blockDevice(macAddress: String): Result<Boolean> {
        return try {
            val cookie = requireSession()
            // 1. Execute block command
            val response = api.setMacFilter(
                cookie,
                MacFilterRequest(method = "add_mac_filter", mac = macAddress, action = "block")
            )
            if (response.isSuccessful && response.body()?.code == 0) {
                // 2. Verify by reading the filter list
                val verifyResponse = api.getMacFilterList(cookie, GetMacFilterRequest())
                val isActuallyBlocked = verifyResponse.body()?.list?.any {
                    it.mac.equals(macAddress, ignoreCase = true) && it.action == "block"
                } ?: false

                if (isActuallyBlocked) Result.success(true)
                else Result.failure(Exception("Verification failed: Router did not confirm block"))
            } else {
                Result.failure(Exception("Block command failed: ${response.body()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unblockDevice(macAddress: String): Result<Boolean> {
        return try {
            val cookie = requireSession()
            val response = api.setMacFilter(
                cookie,
                MacFilterRequest(method = "remove_mac_filter", mac = macAddress, action = "allow")
            )
            if (response.isSuccessful && response.body()?.code == 0) {
                // Verify
                val verifyResponse = api.getMacFilterList(cookie, GetMacFilterRequest())
                val isStillBlocked = verifyResponse.body()?.list?.any {
                    it.mac.equals(macAddress, ignoreCase = true) && it.action == "block"
                } ?: false

                if (!isStillBlocked) Result.success(true)
                else Result.failure(Exception("Verification failed: Device still blocked"))
            } else {
                Result.failure(Exception("Unblock failed: ${response.body()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getBlockedDevices(): Result<List<MacFilterEntry>> {
        return try {
            val response = api.getMacFilterList(requireSession(), GetMacFilterRequest())
            if (response.isSuccessful && response.body()?.code == 0) {
                val blocked = response.body()?.list?.filter { it.action == "block" } ?: emptyList()
                Result.success(blocked)
            } else {
                Result.failure(Exception("Failed to get blocked list"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== Wi-Fi Settings =====
    suspend fun getWifiSettings(): Result<List<WifiSettings>> {
        return try {
            val response = api.getWifiSettings(requireSession(), GetWifiRequest())
            if (response.isSuccessful && response.body()?.code == 0) {
                Result.success(response.body()?.wifiList ?: emptyList())
            } else {
                Result.failure(Exception("Failed to get Wi-Fi settings"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setWifiSettings(settings: WifiSettings): Result<Boolean> {
        return try {
            val cookie = requireSession()
            val response = api.setWifiSettings(
                cookie,
                SetWifiRequest(
                    band = settings.band ?: "2.4G",
                    ssid = settings.ssid,
                    password = settings.password,
                    security = settings.security,
                    channel = settings.channel,
                    hidden = settings.hidden
                )
            )
            if (response.isSuccessful && response.body()?.code == 0) {
                // Verify by reading settings again
                val verifyResponse = api.getWifiSettings(cookie, GetWifiRequest())
                val updated = verifyResponse.body()?.wifiList?.find {
                    it.band == settings.band
                }
                if (updated?.ssid == settings.ssid) Result.success(true)
                else Result.failure(Exception("Verification failed: SSID not updated"))
            } else {
                Result.failure(Exception("Failed to update Wi-Fi: ${response.body()?.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== WAN Info =====
    suspend fun getWanInfo(): Result<WanInfoResponse> {
        return try {
            val response = api.getWanInfo(requireSession(), WanInfoRequest())
            if (response.isSuccessful && response.body()?.code == 0) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("Failed to get WAN info"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ===== Router Reboot =====
    suspend fun rebootRouter(): Result<Boolean> {
        return try {
            val response = api.rebootRouter(
                requireSession(),
                mapOf("method" to "reboot")
            )
            Result.success(response.isSuccessful && response.body()?.code == 0)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
