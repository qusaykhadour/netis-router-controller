package com.qusay.netiscontroller.data.router

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class RouterCandidate(val host: String, val port: Int = 80)

fun interface GatewayCandidateSource {
    fun candidates(): List<RouterCandidate>
}

/** Collects gateway addresses from active networks locally (no network calls). */
@Singleton
class AndroidGatewayCandidateSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : GatewayCandidateSource {

    override fun candidates(): List<RouterCandidate> {
        val result = LinkedHashSet<RouterCandidate>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            val networks: List<Network> = try {
                cm.allNetworks.sortedByDescending { priority(cm.getNetworkCapabilities(it)) }
            } catch (e: Exception) {
                emptyList()
            }
            for (network in networks) {
                val linkProperties = try {
                    cm.getLinkProperties(network)
                } catch (e: Exception) {
                    null
                } ?: continue
                for (route in linkProperties.routes) {
                    val gateway = route.gateway ?: continue
                    val host = gateway.hostAddress?.substringBefore('%') ?: continue
                    if (host == "0.0.0.0" || host == "::") continue
                    addIfAllowed(result, host)
                }
            }
        }
        result.add(RouterCandidate("192.168.1.1", 80))
        return result.toList()
    }

    private fun addIfAllowed(target: MutableSet<RouterCandidate>, rawHost: String) {
        val normalized = StaticHostPolicy.normalizeHost(rawHost) ?: return
        if (StaticHostPolicy.isAllowedHost(normalized)) {
            target.add(RouterCandidate(normalized, 80))
        }
    }

    private fun priority(capabilities: NetworkCapabilities?): Int {
        if (capabilities == null) return 0
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 3
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> 1
            else -> 0
        }
    }
}

data class DiscoveredRouter(val candidate: RouterCandidate, val base: BaseInfo)

@Singleton
class GatewayDiscovery @Inject constructor(
    private val candidates: GatewayCandidateSource,
    private val client: NetisCgiClient,
    private val api: RouterApi,
    private val prefs: RouterPreferences,
    private val capabilities: RouterCapabilityRegistry = RouterCapabilityRegistry.Default,
) {
    suspend fun discover(manualHost: String? = null): ApiResult<DiscoveredRouter> {
        val targets = LinkedHashSet<RouterCandidate>()
        if (manualHost != null) {
            val normalized = StaticHostPolicy.normalizeHost(manualHost)
            if (normalized == null || !StaticHostPolicy.isAllowedHost(normalized)) {
                return ApiResult.Failure(ApiFailure.RejectedHost)
            }
            targets.add(RouterCandidate(normalized, 80))
        } else {
            prefs.settings.first().preferredHost?.let { saved ->
                val normalized = StaticHostPolicy.normalizeHost(saved)
                if (normalized != null && StaticHostPolicy.isAllowedHost(normalized)) {
                    targets.add(RouterCandidate(normalized, 80))
                }
            }
            candidates.candidates().forEach { candidate ->
                val normalized = StaticHostPolicy.normalizeHost(candidate.host) ?: return@forEach
                if (StaticHostPolicy.isAllowedHost(normalized)) {
                    targets.add(RouterCandidate(normalized, candidate.port))
                }
            }
        }
        if (targets.isEmpty()) return ApiResult.Failure(ApiFailure.RejectedHost)

        client.clearCookies()
        var lastFailure: ApiFailure = ApiFailure.InvalidResponse
        for (candidate in targets) {
            currentCoroutineContext().ensureActive()
            if (!client.setEndpoint(candidate.host, candidate.port)) {
                lastFailure = ApiFailure.RejectedHost
                continue
            }
            val result = api.readBase()
            currentCoroutineContext().ensureActive() // A cancelled adapter may still deliver its last result.
            when (result) {
                is ApiResult.Success -> {
                    val identity = result.value.identity
                    if (capabilities.isRecognizedModel(identity)) {
                        prefs.setPreferredHost(candidate.host)
                        return ApiResult.Success(DiscoveredRouter(candidate, result.value))
                    }
                    lastFailure = ApiFailure.InvalidResponse
                }
                is ApiResult.Failure -> lastFailure = result.failure
            }
        }
        return ApiResult.Failure(lastFailure)
    }
}
