package com.qusay.netiscontroller.di

import android.content.Context
import com.qusay.netiscontroller.data.api.NetisApiService
import com.qusay.netiscontroller.data.router.AndroidGatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.security.SecurityManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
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
    fun provideGatewayCandidateSource(
        @ApplicationContext context: Context,
    ): GatewayCandidateSource = AndroidGatewayCandidateSource(context)

    // Legacy providers kept until the old virtual layer is removed in task 1.7.
    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, securityManager: SecurityManager): Retrofit {
        val baseUrl = securityManager.getRouterIp()?.let {
            "http://$it/"
        } ?: "http://192.168.1.1/"

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideNetisApiService(retrofit: Retrofit): NetisApiService {
        return retrofit.create(NetisApiService::class.java)
    }
}
