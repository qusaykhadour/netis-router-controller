package com.qusay.netiscontroller.data.router

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException

/** In-memory-only cookie jar; nothing is persisted to disk. */
class InMemoryCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { newCookie ->
            this.cookies.removeAll { old ->
                old.name == newCookie.name && old.domain == newCookie.domain && old.path == newCookie.path
            }
            this.cookies.add(newCookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        cookies.filter { it.matches(url) }

    @Synchronized
    fun clear() {
        cookies.clear()
    }
}

/**
 * Low-level HTTP client for the router CGI endpoints. Enforces [StaticHostPolicy] before
 * building any request and never logs bodies or headers.
 */
class NetisCgiClient(
    private val okHttpClient: OkHttpClient,
    private val cookieJar: InMemoryCookieJar,
) : RouterWriteTransport {
    // Never forward a login body on redirect or replay login/save after a lost response.
    private val singleAttemptClient = okHttpClient.newBuilder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    private var baseUrl: HttpUrl? = null

    fun setEndpoint(host: String, port: Int = 80): Boolean {
        val normalized = StaticHostPolicy.normalizeHost(host) ?: return false
        if (!StaticHostPolicy.isAllowedHost(normalized)) return false
        if (port !in 1..65535) return false
        val url = HttpUrl.Builder()
            .scheme("http")
            .host(normalized)
            .port(port)
            .build()
        baseUrl = url
        return true
    }

    fun currentHost(): String? = baseUrl?.host

    internal fun currentEndpoint(): RouterCandidate? = baseUrl?.let { RouterCandidate(it.host, it.port) }

    fun clearCookies() = cookieJar.clear()

    override suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome = withContext(Dispatchers.IO) {
        val base = baseUrl ?: return@withContext CgiOutcome.RejectedHost("")
        if (!StaticHostPolicy.isAllowedHost(base.host)) {
            return@withContext CgiOutcome.RejectedHost(base.host)
        }
        val url = base.resolve(path) ?: return@withContext CgiOutcome.RejectedHost(base.host)
        if (url.host != base.host) return@withContext CgiOutcome.RejectedHost(url.host)

        val form = FormBody.Builder().apply { fields.forEach { (name, value) -> add(name, value) } }.build()
        val singleAttempt = url.encodedPath == NetisPaths.SKK_SET || url.encodedPath == NetisPaths.LOGIN
        val body = if (singleAttempt) object : RequestBody() {
            override fun contentType() = form.contentType()
            override fun contentLength() = form.contentLength()
            override fun writeTo(sink: BufferedSink) = form.writeTo(sink)
            override fun isOneShot() = true
        } else form
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "http://${base.host}/index.html")
            .build()

        try {
            (if (singleAttempt) singleAttemptClient else okHttpClient).newCall(request).execute().use { response ->
                CgiOutcome.Http(response.code, response.body?.string().orEmpty())
            }
        } catch (e: IOException) {
            CgiOutcome.NetworkError(e)
        }
    }
}
