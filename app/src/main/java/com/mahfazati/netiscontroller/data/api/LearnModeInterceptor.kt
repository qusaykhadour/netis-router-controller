package com.mahfazati.netiscontroller.data.api

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Learn Mode Interceptor - Captures HTTP traffic for router command discovery
 * 
 * IMPORTANT SECURITY RULES:
 * - NEVER log passwords, tokens, or session cookies
 * - NEVER capture unrelated external traffic (only router IPs)
 * - Only capture requests to the router's local IP
 * - Mask sensitive fields in request/response bodies
 */
@Singleton
class LearnModeInterceptor @Inject constructor() : Interceptor {

    private var isLearnModeEnabled = false
    private var routerIp: String? = null
    private val capturedRequests = mutableListOf<CapturedRequest>()

    data class CapturedRequest(
        val timestamp: Long,
        val method: String,
        val url: String,
        val requestBody: String?,
        val responseCode: Int,
        val responseBody: String?,
        val isHighlighted: Boolean // True if contains MAC/blocking params
    )

    fun enable(routerIp: String) {
        this.routerIp = routerIp
        this.isLearnModeEnabled = true
        capturedRequests.clear()
    }

    fun disable() {
        this.isLearnModeEnabled = false
    }

    fun getCapturedRequests(): List<CapturedRequest> = capturedRequests.toList()

    fun clearCapturedRequests() = capturedRequests.clear()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        if (!isLearnModeEnabled || !isRouterRequest(request)) {
            return chain.proceed(request)
        }

        val requestBody = request.body?.let { body ->
            val buffer = Buffer()
            body.writeTo(buffer)
            maskSensitiveData(buffer.readUtf8())
        }

        val response = chain.proceed(request)

        val responseBody = response.peekBody(MAX_BODY_SIZE).string()

        val isHighlighted = requestBody?.let { body ->
            body.contains("mac", ignoreCase = true) ||
            body.contains("block", ignoreCase = true) ||
            body.contains("filter", ignoreCase = true) ||
            body.contains("access_control", ignoreCase = true)
        } ?: false

        val captured = CapturedRequest(
            timestamp = System.currentTimeMillis(),
            method = request.method,
            url = request.url.toString(),
            requestBody = requestBody,
            responseCode = response.code,
            responseBody = maskSensitiveData(responseBody),
            isHighlighted = isHighlighted
        )

        capturedRequests.add(captured)
        Log.d("LearnMode", "Captured: ${captured.method} ${captured.url}")

        return response
    }

    private fun isRouterRequest(request: Request): Boolean {
        val host = request.url.host
        return routerIp?.let { host == it } ?: false
    }

    private fun maskSensitiveData(text: String): String {
        return text
            .replace(Regex("(?i)\"password\":\\s*\"[^\"]*\""), "\"password\":\"***\"")
            .replace(Regex("(?i)password=[^&\"]*"), "password=***")
            .replace(Regex("(?i)\"token\":\\s*\"[^\"]*\""), "\"token\":\"***\"")
            .replace(Regex("(?i)\"session\":\\s*\"[^\"]*\""), "\"session\":\"***\"")
    }

    companion object {
        private const val MAX_BODY_SIZE = 10_240L // 10KB max body capture
    }
}
