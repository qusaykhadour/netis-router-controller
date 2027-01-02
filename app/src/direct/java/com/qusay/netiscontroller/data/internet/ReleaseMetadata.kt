package com.qusay.netiscontroller.data.internet

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl

private val versionPattern = Regex(
    "[vV]?(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(-[0-9A-Za-z.-]+)?(?:\\+[0-9A-Za-z.-]+)?",
)
private const val REPOSITORY = "qusaykhadour/netis-router-controller"
internal const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPOSITORY/releases/latest"

internal data class PublicRelease(val tag: String, val notes: String) {
    // Construct from our fixed repository, not untrusted links in the release JSON or notes.
    val pageUrl: String get() = "https://github.com/$REPOSITORY/releases/tag".toHttpUrl()
        .newBuilder().addPathSegment(tag).build().toString()
}

private data class Version(val numbers: List<Int>, val preview: Boolean)

private fun version(text: String): Version? {
    val m = versionPattern.matchEntire(text.trim()) ?: return null
    val numbers = (1..3).map { m.groupValues[it].toIntOrNull() ?: return null }
    return Version(numbers, m.groupValues[4].isNotEmpty())
}

internal fun isNewerRelease(latest: String, installed: String): Boolean {
    val a = version(latest)?.takeUnless { it.preview } ?: return false
    val b = version(installed) ?: return false
    for (i in a.numbers.indices) {
        if (a.numbers[i] != b.numbers[i]) return a.numbers[i] > b.numbers[i]
    }
    return b.preview
}

private fun JsonObject.flag(name: String): Boolean? = (get(name) as? JsonPrimitive)
    ?.takeIf { !it.isString }?.booleanOrNull

private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)
    ?.takeIf { it.isString }?.content

internal fun parsePublicRelease(json: String): PublicRelease? = try {
    val value = Json.parseToJsonElement(json)
    (value as? JsonObject)?.let(::parseReleaseObject)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun parseReleaseObject(data: JsonObject): PublicRelease? {
    if (data.flag("draft") != false || data.flag("prerelease") != false) return null
    val tag = data.text("tag_name")?.takeIf { it == it.trim() && it.length <= 80 } ?: return null
    if (version(tag)?.preview != false) return null
    return PublicRelease(tag, data.text("body").orEmpty().trim().take(8_000))
}
