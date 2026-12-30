package com.qusay.netiscontroller.data.operations

import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.router.Base64Codec

// Firmware labels, ordered GMT -12 through +12. They are not IANA names.
internal val zoneNames = listOf("Majuro", "Midway Islands", "Honolulu", "Juneau", "Los Angeles", "Salt Lake City",
    "Mexico City", "New York", "Caracas", "Bavaria", "Washington", "Ponta Delgada", "London", "Berlin", "Athens",
    "Moscow", "Abu Dhabi", "Islamabad", "Dacca", "Bangkok", "Beijing", "Tokyo", "Canberra", "Honiara", "Wellington")

private fun DraftInput.filePreview(extension: String, path: String, key: String): Fields {
    val file = text("file", 255)
    require(file.endsWith(extension, ignoreCase = true) && file.length > extension.length && '/' !in file && '\\' !in file)
    return mapOf("path" to path, key to file)
}

internal fun DraftInput.system(page: Feature): List<Fields> = when (page) {
    PASSWORD -> listOf(previewForm("passwd") {
        require(text("password", 63) == text("confirm", 63))
        put("passwd_set", "passwd_set"); put("password", secret("password", 63)); put("new_pwd_confirm", secret("confirm", 63))
    })
    WATCHDOG -> listOf(previewForm("watchdog") {
        put("watchdog_set", "save"); put("pingWdogEnable", flag("pingWdogEnable")); put("pingWdogIp", host("pingWdogIp"))
        put("pingWdogInterval", number("pingWdogInterval", 10..300).toString())
        put("pingWdogDelay", number("pingWdogDelay", 60..600).toString())
        put("pingWdogLost", number("pingWdogLost", 1..255).toString())
    })
    SCHEDULE -> listOf(previewForm("schedule") {
        if (row("scheduleList", this)) {
            if (action == "del") put("schedule_set", "del")
            val at = clock("from")
            put("comment", b64("comment", 31, true)); put("day", number("day", 1..127).toString())
            put("time", "$at-$at"); put("type", "1")
        }
    })
    TIME -> listOf(previewForm("sys_time") {
        put("time_set", "1"); put("ntpEnabled", flag("ntpEnabled"))
        if (flag("ntpEnabled") == "1") {
            val offset = requireNotNull(text("gmt").toIntOrNull()); require(offset in -12..12)
            put("ntpTimeZone", Base64Codec.encodeUtf8("${-offset} 1"))
        } else {
            val year = number("date", 1970..2037); val month = number("date2", 1..12)
            val days = when (month) { 2 -> if (year % 4 == 0) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
            put("date", year.toString()); put("date2", month.toString()); put("date3", number("date3", 1..days).toString())
            put("time", number("time", 0..23).toString()); put("time2", number("time2", 0..59).toString()); put("time3", number("time3", 0..59).toString())
        }
    })
    RESET -> listOf(previewForm("default") { put("default_get", "1") }, previewForm("default") { put("default_set", "1") })
    REBOOT -> listOf(previewForm("reboot") { put("reboot_set", "1") })
    BACKUP -> when (action) {
        "backup" -> listOf(previewForm("backup") { put("backup_get", "1") }, mapOf("SUCCESS" to "./config.dat"))
        "restore" -> listOf(filePreview(".dat", "upload_config.cgi", "recover"))
        else -> throw IllegalArgumentException()
    }
    FIRMWARE -> when (action) {
        "manual" -> listOf(filePreview(".bin", "upload_fw.cgi", "update"))
        "check", "online" -> listOf(mapOf("path" to "update.cgi", "wl_link" to "0", "update_act" to if (action == "check") "0" else "1"))
        "save" -> listOf(previewForm("update") { put("update_set", "update_set"); put("autoUpdate", choice("autoUpdate", "0", "1", "2")) })
        else -> throw IllegalArgumentException()
    }
    LOG -> listOf(previewForm("sys_log") {
        require(action == "del_all"); put("sys_log_list", "del_all"); put("syslog_set", "del_all")
    })
    DIAGNOSTIC -> listOf(previewForm("diagnostic", true) {
        require(action == "start" || action == "stop")
        put("IpAddr", requireNotNull(validDiagnosticTarget(text("IpAddr", 31))))
        put("type", choice("type", "1", "2")); put("tools_set", if (action == "start") "1" else "0")
    })
    else -> error("Not a system tool")
}
