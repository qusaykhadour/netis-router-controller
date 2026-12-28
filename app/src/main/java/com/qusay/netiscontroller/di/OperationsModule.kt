package com.qusay.netiscontroller.di

import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.data.operations.DisabledRouterWriteGate
import com.qusay.netiscontroller.data.operations.MacFilterOperationGateway
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationHistoryWriter
import com.qusay.netiscontroller.data.operations.RouterWriteGate
import com.qusay.netiscontroller.data.operations.RoomOperationHistoryWriter
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.util.Clock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OperationsModule {
    @Provides
    @Singleton
    fun provideRouterWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides
    @Singleton
    fun provideOperationHistoryWriter(dao: OperationDao, clock: Clock): OperationHistoryWriter =
        RoomOperationHistoryWriter(dao, clock)

    @Provides
    @Singleton
    fun provideOperationExecutor(
        transport: NetisCgiClient,
        api: RouterApi,
        history: OperationHistoryWriter,
        writeGate: RouterWriteGate,
    ): OperationExecutor = OperationExecutor(
        MacFilterOperationGateway(transport, api, history, writeGate),
    )
}
