package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.SessionManager
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertTrue

/** Use the normal login path, without triggering RouterRepository.login's initial refresh. */
internal suspend fun SessionManager.loginForPolling(server: MockWebServer) {
    server.enqueue(MockResponse().setBody("""["SUCCESS"]"""))
    server.enqueue(MockResponse().setBody("""{"passwd":"1","model":"WF2409E","vender":"NETIS"}"""))
    assertTrue(login("fixture-only", remember = false) is ApiResult.Success)
}
