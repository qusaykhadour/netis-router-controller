package com.qusay.netiscontroller.di

import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.data.operations.DisabledRouterWriteGate
import com.qusay.netiscontroller.data.operations.MacFilterOperationGateway
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationHistoryWriter
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationType
import com.qusay.netiscontroller.data.operations.QosGateway
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.CgiOutcome
import com.qusay.netiscontroller.data.router.LenientJson
import javax.inject.Provider
import com.qusay.netiscontroller.data.operations.RouterOperationGateway
import com.qusay.netiscontroller.data.operations.RouterToolsGateway
import com.qusay.netiscontroller.data.operations.RouterWriteGate
import com.qusay.netiscontroller.data.operations.RoomOperationHistoryWriter
import com.qusay.netiscontroller.data.operations.WifiOperationGateway
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.util.Clock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WifiWrites

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ToolsWrites

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class QosWrites

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NetworkWrites

@Module
@InstallIn(SingletonComponent::class)
object OperationsModule {
    @Provides
    @Singleton
    fun provideRouterWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides
    @Singleton
    @WifiWrites
    fun provideWifiWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides
    @Singleton
    @ToolsWrites
    fun provideToolsWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides @Singleton @QosWrites
    fun provideQosWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides @Singleton @NetworkWrites
    fun provideNetworkWriteGate(): RouterWriteGate = DisabledRouterWriteGate()

    @Provides
    @Singleton
    internal fun provideRouterToolsGateway(transport: NetisCgiClient, @ToolsWrites gate: RouterWriteGate) =
        RouterToolsGateway(transport, gate)

    @Provides
    @Singleton
    fun provideOperationHistoryWriter(dao: OperationDao, clock: Clock): OperationHistoryWriter =
        RoomOperationHistoryWriter(dao, clock)

    @Provides
    @Singleton
    internal fun provideOperationExecutor(
        transport: NetisCgiClient,
        api: RouterApi,
        history: OperationHistoryWriter,
        writeGate: RouterWriteGate,
        @WifiWrites wifiGate: RouterWriteGate,
        tools: RouterToolsGateway,
        @QosWrites qosGate: RouterWriteGate,
        repository: Provider<RouterRepository>,
    ): OperationExecutor {
        val qos = QosGateway(qosGate, { repository.get().qosSnapshot() }) { path, fields ->
            (transport.postForm(path, fields) as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }
                ?.body?.let(LenientJson::parseArray)?.firstOrNull()
                ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
        }
        val mac = MacFilterOperationGateway(transport, api, history, writeGate)
        val wifi = WifiOperationGateway(transport, history, wifiGate)
        return OperationExecutor(object : RouterOperationGateway {
            override suspend fun execute(request: OperationRequest) = execute(request) {}

            override suspend fun execute(request: OperationRequest, onRebootTick: (Int) -> Unit) = when (request.type) {
                OperationType.Wifi -> wifi.execute(request)
                OperationType.QosLimit -> qos.execute(request)
                OperationType.Diagnostic, OperationType.Reboot -> tools.execute(request, onRebootTick)
                else -> mac.execute(request)
            }
        })
    }
}
