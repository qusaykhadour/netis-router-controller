package com.qusay.netiscontroller.data.router

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Shared OkHttp factory for unit tests (no logging interceptors). */
object TestOkHttp {
    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
}
