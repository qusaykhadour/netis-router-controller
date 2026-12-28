package com.qusay.netiscontroller.data.router

import java.io.IOException

sealed interface ApiFailure {
    data object SessionExpired : ApiFailure
    data object InvalidResponse : ApiFailure
    data object RejectedHost : ApiFailure
    data object LoginRejected : ApiFailure
    data object NotAuthenticated : ApiFailure
    data class Http(val code: Int) : ApiFailure
    data class Network(val cause: IOException? = null) : ApiFailure
}

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val failure: ApiFailure) : ApiResult<Nothing>
}

sealed interface CgiOutcome {
    data class Http(val code: Int, val body: String) : CgiOutcome
    data class NetworkError(val cause: IOException) : CgiOutcome
    data class RejectedHost(val host: String) : CgiOutcome
}

interface RouterApi {
    suspend fun login(password: String): ApiResult<Unit>
    suspend fun readBase(): ApiResult<BaseInfo>
    suspend fun readRouterState(): ApiResult<RouterState>
    suspend fun readRouterInfo(): ApiResult<RouterInfo>
    suspend fun readWlan(): ApiResult<WlanData>
    suspend fun readWanLan(): ApiResult<WanLanData>
    suspend fun readTime(): ApiResult<TimeData>
    suspend fun readFilter(): ApiResult<FilterData>
    suspend fun readQos(): ApiResult<QosData>
    suspend fun readSysLog(): ApiResult<SysLogData>
}
