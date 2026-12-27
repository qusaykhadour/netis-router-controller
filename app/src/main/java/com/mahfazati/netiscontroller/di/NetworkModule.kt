package com.mahfazati.netiscontroller.di

import com.mahfazati.netiscontroller.data.api.LearnModeInterceptor
import com.mahfazati.netiscontroller.data.api.NetisApiService
import com.mahfazati.netiscontroller.data.security.SecurityManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideHttpLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        loggingInterceptor: HttpLoggingInterceptor,
        learnModeInterceptor: LearnModeInterceptor,
        securityManager: SecurityManager
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(learnModeInterceptor)
            .addInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                val original = chain.request()
                val session = securityManager.getSession()
                val request = if (session != null) {
                    original.newBuilder()
                        .header("Cookie", session)
                        .build()
                } else original
                chain.proceed(request)
            }
            .build()
    }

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
