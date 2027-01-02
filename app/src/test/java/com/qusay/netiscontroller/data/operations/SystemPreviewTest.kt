package com.qusay.netiscontroller.data.operations

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec
import org.junit.Assert.*
import org.junit.Test

class SystemPreviewTest {
    private fun bad(page: Feature, values: Fields, action: String = "save") {
        assertThrows(IllegalArgumentException::class.java) { review(page, values, action) }
    }
    @Test fun previewOnlySystemActionsCannotBuildLiveSteps() {
        for (page in listOf(RESET, REBOOT, BACKUP, WIFI_SCHEDULE)) {
            assertNull(page.readApp)
            assertFalse(page.canApply("save"))
            assertThrows(IllegalArgumentException::class.java) { liveSteps(page, emptyMap(), "save") }
        }
        assertNull(PASSWORD.readApp)
    }
    @Test fun passwordRequiresMatchAndDoesNotRetainEitherValue() {
        val text = "unit-only-input"
        val f = mapOf("password" to text, "confirm" to text)
        val p = review(PASSWORD, f)
        assertEquals("passwd_set", p.steps.single()["passwd_set"])
        assertEquals("••••", p.steps.single()["new_pwd_confirm"])
        assertFalse(p.steps.toString().contains(text)); assertFalse(p.steps.toString().contains(Base64Codec.encodeUtf8(text)))
        bad(PASSWORD, f + ("confirm" to "wrong")); bad(PASSWORD, emptyMap())
        bad(PASSWORD, f.mapValues { "x".repeat(64) })
    }
    @Test fun watchdogBoundaries() {
        val f = mapOf("pingWdogEnable" to "1", "pingWdogIp" to "host.example", "pingWdogInterval" to "10", "pingWdogDelay" to "600", "pingWdogLost" to "255")
        assertEquals("save", review(WATCHDOG, f).steps.single()["watchdog_set"])
        for (k in listOf("pingWdogInterval" to "9", "pingWdogInterval" to "301", "pingWdogDelay" to "59", "pingWdogDelay" to "601",
            "pingWdogLost" to "0", "pingWdogLost" to "256", "pingWdogIp" to "not a domain", "pingWdogIp" to "999.1.1.1")) bad(WATCHDOG, f + k)
    }
    @Test fun scheduleRepeatsMinuteAndKeepsDayOrder() {
        assertEquals(listOf(32,16,8,4,2,1,64), dayBits)
        val row = mapOf("comment" to "restart", "day" to "65", "from" to "01:04")
        val f = review(SCHEDULE, row, "add").steps.single()
        assertEquals("01:04-01:04", f["time"]); assertEquals("1", f["type"]); assertFalse("id" in f)
        assertEquals("del", review(SCHEDULE, row + ("id" to "2"), "del").steps.single()["schedule_set"])
        assertEquals("del_all", review(SCHEDULE, emptyMap(), "del_all").steps.single()["scheduleList_set"])
        bad(SCHEDULE, row + ("from" to "23:60"), "add"); bad(SCHEDULE, row + ("day" to "0"), "add")
    }
    @Test fun ntpInvertsGmtAndOmitsManualTimeAndServer() {
        assertEquals(25, zoneNames.size)
        for (gmt in -12..12) {
            val f = review(TIME, mapOf("ntpEnabled" to "1", "gmt" to "$gmt", "ntpServIp" to "server", "date" to "2000")).steps.single()
            assertEquals("${-gmt} 1", Base64Codec.decodeUtf8(f["ntpTimeZone"])); assertFalse("ntpServIp" in f || "date" in f)
        }
        bad(TIME, mapOf("ntpEnabled" to "1", "gmt" to "13"))
    }
    @Test fun manualClockChecksLeapDaysAndYearRange() {
        val t = mapOf("ntpEnabled" to "0", "date" to "2000", "date2" to "2", "date3" to "29", "time" to "23", "time2" to "59", "time3" to "0")
        assertFalse("ntpTimeZone" in review(TIME, t).steps.single())
        for (k in listOf("date" to "2001", "date" to "1968", "date" to "2040", "date2" to "13", "time" to "24", "time3" to "60")) bad(TIME, t + k)
    }
    @Test fun destructiveStepsArePreviewsNotReads() {
        assertEquals(listOf("1", "1"), review(RESET, emptyMap()).steps.mapIndexed { i, f -> f[if (i == 0) "default_get" else "default_set"] })
        assertEquals("1", review(BACKUP, emptyMap(), "backup").steps.first()["backup_get"])
        assertEquals("1", review(REBOOT, emptyMap()).steps.single()["reboot_set"])
        assertEquals("del_all", review(LOG, emptyMap(), "del_all").steps.single()["syslog_set"])
    }
    @Test fun fileTypesAreDistinctAndNoFileContentsInPreview() {
        bad(BACKUP, mapOf("file" to "bad.bin"), "restore"); bad(FIRMWARE, mapOf("file" to "bad.dat"), "manual")
        assertEquals("upload_config.cgi", review(BACKUP, mapOf("file" to "copy.dat"), "restore").steps.single()["path"])
        assertEquals("upload_fw.cgi", review(FIRMWARE, mapOf("file" to "fw.bin"), "manual").steps.single()["path"])
    }
    @Test fun updateModesAndOnlineActionsNeverMix() {
        for (mode in 0..2) {
            val f = review(FIRMWARE, mapOf("autoUpdate" to "$mode")).steps.single()
            assertEquals("$mode", f["autoUpdate"]); assertFalse("autoUrgentUpdate" in f)
        }
        bad(FIRMWARE, mapOf("autoUpdate" to "3"))
        assertEquals("0", review(FIRMWARE, emptyMap(), "check").steps.single()["update_act"])
        assertEquals("1", review(FIRMWARE, emptyMap(), "online").steps.single()["update_act"])
    }
    @Test fun diagnosticsAreShortFormStartAndStop() {
        for (type in 1..2) for (action in listOf("start", "stop")) {
            val f = review(DIAGNOSTIC, mapOf("type" to "$type", "IpAddr" to "example.org"), action).steps.single()
            assertEquals(if (action == "start") "1" else "0", f["tools_set"]); assertFalse("mode_name" in f)
        }
        bad(DIAGNOSTIC, mapOf("type" to "1", "IpAddr" to "bad input"), "start")
    }
    @Test fun rfPowerIsNotCssWidth() {
        for (n in listOf(2,50,100)) assertEquals("save", review(POWER, mapOf("rfPower" to "$n", "radio" to "0")).steps.single()["multiple_ssid_set"])
        bad(POWER, mapOf("rfPower" to "52", "radio" to "0"))
    }
    @Test fun guestOffsetAndPasswordMask() {
        val f = mapOf("radio" to "1", "ssid" to "Guests", "wlanMacAddr" to "02:00:00:00:00:01", "encrypt" to "6", "wpaPsk" to "input-test", "wlanEnabled" to "1", "broadSSID" to "0")
        val out = review(GUEST, f).steps.single()
        assertEquals("3", out["wl_idx"]); assertEquals("••••", out["wpaPsk"])
        assertFalse("wpaPsk" in review(GUEST, f + ("encrypt" to "0")).steps.single())
        bad(GUEST, f - "broadSSID")
        bad(GUEST, f + ("ssid" to "a".repeat(32))); bad(GUEST, f + ("wpaPsk" to "short"))
    }
    @Test fun wpsHasNoAppOrIndexOrPin() {
        val pin = review(WPS, emptyMap(), "pin").steps.single()
        assertEquals(mapOf("mode_name" to "skk_set", "wl_link" to "0", "wps_set" to "mkpin"), pin)
        assertEquals("1", review(WPS, mapOf("wscEnabled" to "1")).steps.single()["wscEnabled"])
        bad(WPS, emptyMap())
    }
    @Test fun extenderUsesModeRatherThanWdsAndMasksSecrets() {
        val f = mapOf("radio" to "0", "ssid" to "lab", "encrypt" to "6", "wpaPsk" to "input-test", "wpaPskType" to "2", "dhcpEnabled" to "0")
        val out = review(EXTENDER, f).steps.single()
        assertEquals("5", out["wl_idx"]); assertEquals("4", out["encrypt"]); assertEquals("••••", out["wpaPsk"])
        assertFalse("app" in out || "mode_name" in out)
    }
    @Test fun localWirelessScheduleNeverBuildsACgiForm() {
        val f = mapOf("day" to "127", "from" to "08:00", "until" to "19:00")
        assertTrue(review(WIFI_SCHEDULE, f).steps.single().keys.none { it in setOf("app", "wl_link", "mode_name", "scheduleList") })
        bad(WIFI_SCHEDULE, f + ("day" to "0"))
    }
    @Test fun upnpAndAdvancedAreTwoSeparateOperations() {
        val f = mapOf("upnpEnabled" to "1", "radio" to "0", "fragThreshold" to "2346", "rtsThreshold" to "2347", "regDomain" to "3", "preambleType" to "1")
        val steps = review(ADVANCED, f).steps
        assertEquals(listOf("upnp", "advance"), steps.map { it["app"] }); assertFalse("upnpEnabled" in steps.last())
        bad(ADVANCED, f + ("rtsThreshold" to "255")); bad(ADVANCED, f + ("regDomain" to "9"))
    }
    @Test fun logSnapshotExposesOnlyDisplayKeysAndIsNotPrintable() {
        val page = snapshot(LOG, Json.parseToJsonElement("""{"sys_log_list":[{"id":1,"msg":"unit-line","time":"10:00","other":"omit"}]}""").jsonObject)
        assertEquals("unit-line", page.rows.single()["msg"]); assertFalse("other" in page.rows.single()); assertFalse(page.toString().contains("unit-line"))
    }
}
