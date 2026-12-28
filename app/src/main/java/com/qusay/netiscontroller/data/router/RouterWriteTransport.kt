package com.qusay.netiscontroller.data.router

/** Narrow transport boundary for verified router writes. */
interface RouterWriteTransport {
    suspend fun postForm(path: String, fields: Map<String, String>): CgiOutcome
}
