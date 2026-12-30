package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.router.Base64Codec
import com.qusay.netiscontroller.data.router.LenientJson
import org.junit.Assert.*
import org.junit.Test

class PulseLiveContractTest {
    @Test fun ddnsPayloadContainsTheActualEncodedPasswordButReviewDoesNot() {
        val draft = mapOf("ddnsEnabled" to "1", "ddnsType" to "5", "ddnsUsername" to "local-test",
            "ddnsPassword" to "fixture-secret", "ddnsDomainName" to "example.test")
        assertEquals(MASKED, review(Feature.DDNS, draft).steps.single()["ddnsPassword"])
        assertEquals(Base64Codec.encodeUtf8("fixture-secret"), liveSteps(Feature.DDNS, draft, "save").single()["ddnsPassword"])
    }

    @Test fun anAbsentLogListDoesNotVerifyADelete() {
        val fields = liveSteps(Feature.LOG, emptyMap(), "del_all").single()
        fun matches(body: String) = pulseMatches(Feature.LOG, fields, LenientJson.parseObject(body)!!)
        assertFalse(matches("{}"))
        assertTrue(matches("{\"sys_log_list\":[],}"))
    }

    @Test fun missingFlagsDoNotSilentlyTurnSettingsOff() {
        assertThrows(IllegalArgumentException::class.java) {
            liveSteps(Feature.IGMP, mapOf("igmpProxyEnabled" to "1"), "save")
        }
    }
}
