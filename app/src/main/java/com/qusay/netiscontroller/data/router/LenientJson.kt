package com.qusay.netiscontroller.data.router

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Parser for the Netis CGI responses, which contain trailing commas before `}` and `]`.
 *
 * Trailing commas are removed only outside JSON strings; the cleaned text is parsed by Gson.
 * Any parse error yields null so that HTTP 200 with HTML is never treated as success.
 */
object LenientJson {

    fun parse(raw: String): JsonElement? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val first = trimmed.first()
        if (first != '{' && first != '[') return null
        return try {
            val cleaned = stripTrailingCommas(trimmed)
            val element = JsonParser.parseString(cleaned)
            if (element == null || element.isJsonNull) null else element
        } catch (e: Exception) {
            null
        }
    }

    fun parseObject(raw: String): JsonObject? =
        parse(raw)?.takeIf { it.isJsonObject }?.asJsonObject

    fun parseArray(raw: String): JsonArray? =
        parse(raw)?.takeIf { it.isJsonArray }?.asJsonArray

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
