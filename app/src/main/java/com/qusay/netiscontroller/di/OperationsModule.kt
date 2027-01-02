package com.qusay.netiscontroller.di

import com.qusay.netiscontroller.data.local.OperationDao
import com.qusay.netiscontroller.data.operations.MacFilterOperationGateway
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationHistoryWriter
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationFailure
import com.qusay.netiscontroller.data.operations.OperationResult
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
import com.qusay.netiscontroller.data.router.RouterCapabilityProfile
import com.qusay.netiscontroller.data.router.RouterCapabilityRegistry
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.util.Clock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.JsonPrimitive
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
    private fun authenticated(
        session: SessionManager,
        capability: (RouterCapabilityProfile) -> Boolean,
    ): RouterWriteGate = object : RouterWriteGate {
        override val enabled get() = session.canWrite(capability)
    }

    @Provides
    @Singleton
    fun provideRouterWriteGate(session: SessionManager): RouterWriteGate =
        authenticated(session) { it.supportsMacFilterWrite }

    @Provides
    @Singleton
    @WifiWrites
    fun provideWifiWriteGate(session: SessionManager): RouterWriteGate =
        authenticated(session) { it.supportsWifiWrite }

    @Provides
    @Singleton
    @ToolsWrites
    fun provideToolsWriteGate(session: SessionManager): RouterWriteGate =
        authenticated(session) { it.supportsToolsWrite }

    @Provides @Singleton @QosWrites
    fun provideQosWriteGate(session: SessionManager): RouterWriteGate =
        authenticated(session) { it.supportsQosWrite }

    @Provides @Singleton @NetworkWrites
    fun provideNetworkWriteGate(session: SessionManager): RouterWriteGate =
        authenticated(session) { it.supportsNetworkWrite }

    @Provides
    @Singleton
    internal fun provideRouterToolsGateway(
        transport: NetisCgiClient,
        @ToolsWrites gate: RouterWriteGate,
        session: SessionManager,
        workGate: com.qusay.netiscontroller.platform.LiveWorkGate,
    ) = RouterToolsGateway(transport, gate, workGate) { session.activeCapabilities.rebootSeconds }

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
        session: SessionManager,
        capabilities: RouterCapabilityRegistry,
        repository: Provider<RouterRepository>,
    ): OperationExecutor {
        val qos = QosGateway(qosGate, { repository.get().qosSnapshot(allowReauthentication = false) }) { path, fields ->
            (transport.postForm(path, fields) as? CgiOutcome.Http)?.takeIf { it.code in 200..299 }
                ?.body?.let(LenientJson::parseArray)?.firstOrNull()
                ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        }
        val mac = MacFilterOperationGateway(transport, api, history, writeGate)
        val wifi = WifiOperationGateway(transport, history, wifiGate, capabilities = capabilities)
        return OperationExecutor(object : RouterOperationGateway {
            override suspend fun execute(request: OperationRequest) = execute(request) {}

            override suspend fun execute(request: OperationRequest, onRebootTick: (Int) -> Unit): OperationResult {
                val capability: (RouterCapabilityProfile) -> Boolean = when (request.type) {
                    OperationType.Wifi -> { profile -> profile.supportsWifiWrite }
                    OperationType.QosLimit -> { profile -> profile.supportsQosWrite }
                    OperationType.Diagnostic, OperationType.Reboot -> { profile -> profile.supportsToolsWrite }
                    OperationType.BlockMac, OperationType.UnblockMac -> { profile -> profile.supportsMacFilterWrite }
                }
                return session.withVerifiedWriteSession(
                    expected = session.authState.value as? AuthState.LoggedIn,
                    capability = capability,
                ) {
                    when (request.type) {
                        OperationType.Wifi -> wifi.execute(request)
                        OperationType.QosLimit -> qos.execute(request)
                        OperationType.Diagnostic, OperationType.Reboot -> tools.execute(request, onRebootTick)
                        OperationType.BlockMac -> {
                            val target = request.targetMac
                            val localIps = session.managingIpv4Addresses()
                            val fresh = (api.readRouterState() as? com.qusay.netiscontroller.data.router.ApiResult.Success)?.value
                            val own = fresh?.arpList?.filter { it.ip in localIps }?.map { it.mac }?.distinct()?.singleOrNull()
                            if (target == null || own == null || own.replace('-', ':').equals(target, true)) {
                                OperationResult.Failure(OperationFailure.Rejected())
                            } else mac.execute(request)
                        }
                        OperationType.UnblockMac -> mac.execute(request)
                    }
                } ?: OperationResult.Failure(OperationFailure.NotEnabled)
            }
        })
    }
}
