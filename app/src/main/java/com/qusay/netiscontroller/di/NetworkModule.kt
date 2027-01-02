package com.qusay.netiscontroller.di

import android.content.Context
import com.qusay.netiscontroller.data.router.AndroidGatewayCandidateSource
import com.qusay.netiscontroller.data.router.DefaultRouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideInMemoryCookieJar(): InMemoryCookieJar = InMemoryCookieJar()

    @Provides
    @Singleton
    fun provideOkHttpClient(cookieJar: InMemoryCookieJar): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .cookieJar(cookieJar)
            .build()
    }

    @Provides
    @Singleton
    fun provideNetisCgiClient(
        okHttpClient: OkHttpClient,
        cookieJar: InMemoryCookieJar,
    ): NetisCgiClient = NetisCgiClient(okHttpClient, cookieJar)

    @Provides
    @Singleton
    fun provideRouterApi(api: NetisRouterApi): RouterApi = api

    @Provides
    @Singleton
    fun provideRouterCapabilityRegistry(
        registry: DefaultRouterCapabilityRegistry,
    ): RouterCapabilityRegistry = registry

    @Provides
    @Singleton
    fun provideGatewayCandidateSource(
        @ApplicationContext context: Context,
    ): GatewayCandidateSource = AndroidGatewayCandidateSource(context)
}
