package com.qusay.netiscontroller.data.router

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Parser for the Netis CGI responses, which contain trailing commas before `}` and `]`.
 *
 * Trailing commas are removed only outside JSON strings; the cleaned text is parsed by
 * `kotlinx.serialization.json.Json`. Any parse error yields null so that HTTP 200 with HTML
 * is never treated as success.
 */
object LenientJson {

    private val parser = Json

    fun parse(raw: String): JsonElement? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val first = trimmed.first()
        if (first != '{' && first != '[') return null
        return try {
            val cleaned = stripTrailingCommas(trimmed)
            val element = parser.parseToJsonElement(cleaned)
            if (element is JsonNull) null else element
        } catch (_: Exception) {
            null
        }
    }

    fun parseObject(raw: String): JsonObject? = parse(raw) as? JsonObject

    fun parseArray(raw: String): JsonArray? = parse(raw) as? JsonArray

    private fun stripTrailingCommas(input: String): String {
        val sb = StringBuilder(input.length)
        var inString = false
        var escaped = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inString) {
                sb.append(c)
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> {
                        inString = true
                        sb.append(c)
                    }
                    ',' -> {
                        var j = i + 1
                        while (j < input.length && input[j].isWhitespace()) j++
                        val next = if (j < input.length) input[j] else '\u0000'
                        if (next != '}' && next != ']') sb.append(c)
                    }
                    else -> sb.append(c)
                }
            }
            i++
        }
        return sb.toString()
    }
}
