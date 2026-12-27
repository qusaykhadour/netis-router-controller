package com.mahfazati.netiscontroller.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Netis Router API Service
 * Based on reverse engineering of Netis WF2409E firmware V4.0.1.4296
 * 
 * Key endpoints:
 * - /cgi-bin-igd/netcore_set.cgi : For setting configuration (POST)
 * - /cgi-bin-igd/netcore_get.cgi : For reading configuration (POST)
 * 
 * Authentication: Session-based with token in header
 * Note: Some firmware versions use form-encoded parameters like mac1, mac2 instead of arrays
 */
interface NetisApiService {

    // ===== Authentication =====
    @POST("cgi-bin-igd/netcore_set.cgi")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("cgi-bin-igd/netcore_set.cgi")
    suspend fun logout(
        @Header("Cookie") sessionCookie: String,
        @Body request: Map<String, String>
    ): Response<ApiResponse>

    // ===== Router Information =====
    @POST("cgi-bin-igd/netcore_get.cgi")
    suspend fun getRouterInfo(
        @Header("Cookie") sessionCookie: String,
        @Body request: RouterInfoRequest
    ): Response<RouterInfoResponse>

    // ===== Connected Devices =====
    @POST("cgi-bin-igd/netcore_get.cgi")
    suspend fun getConnectedDevices(
        @Header("Cookie") sessionCookie: String,
        @Body request: GetDevicesRequest
    ): Response<DevicesResponse>

    // ===== MAC Filtering / Blocking =====
    @POST("cgi-bin-igd/netcore_set.cgi")
    suspend fun setMacFilter(
        @Header("Cookie") sessionCookie: String,
        @Body request: MacFilterRequest
    ): Response<ApiResponse>

    @POST("cgi-bin-igd/netcore_get.cgi")
    suspend fun getMacFilterList(
        @Header("Cookie") sessionCookie: String,
        @Body request: GetMacFilterRequest
    ): Response<MacFilterResponse>

    // ===== Wi-Fi Settings =====
    @POST("cgi-bin-igd/netcore_get.cgi")
    suspend fun getWifiSettings(
        @Header("Cookie") sessionCookie: String,
        @Body request: GetWifiRequest
    ): Response<WifiResponse>

    @POST("cgi-bin-igd/netcore_set.cgi")
    suspend fun setWifiSettings(
        @Header("Cookie") sessionCookie: String,
        @Body request: SetWifiRequest
    ): Response<ApiResponse>

    // ===== WAN / Traffic =====
    @POST("cgi-bin-igd/netcore_get.cgi")
    suspend fun getWanInfo(
        @Header("Cookie") sessionCookie: String,
        @Body request: WanInfoRequest
    ): Response<WanInfoResponse>

    // ===== Router Reboot =====
    @POST("cgi-bin-igd/netcore_set.cgi")
    suspend fun rebootRouter(
        @Header("Cookie") sessionCookie: String,
        @Body request: Map<String, String>
    ): Response<ApiResponse>
}
