package com.qusay.netiscontroller.di

import com.qusay.netiscontroller.data.security.CredentialStore
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import com.qusay.netiscontroller.data.security.BiometricRouterHintStore
import com.qusay.netiscontroller.data.security.SecurityManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SecurityModule {

    @Binds
    @Singleton
    abstract fun bindCredentialStore(impl: SecurityManager): CredentialStore

    @Binds
    @Singleton
    abstract fun bindBiometricRouterHintStore(impl: BiometricCredentialStore): BiometricRouterHintStore
}
