package com.qusay.netiscontroller.data.prefs

import java.util.Locale

enum class AppLanguage(val languageTag: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false);

    companion object {
        fun fromLanguageTag(tag: String?): AppLanguage? {
            val primary = tag
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.substringBefore('-')
                ?.substringBefore('_')
                ?.lowercase(Locale.ROOT)
                ?: return null
            return entries.firstOrNull { it.languageTag == primary }
        }
    }
}

enum class AppTheme(internal val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    fun usesDarkColors(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

data class AppAppearance(
    val language: AppLanguage? = null,
    val theme: AppTheme = AppTheme.SYSTEM,
) {
    fun resolveLanguage(systemLanguage: String?): AppLanguage =
        language ?: AppLanguage.fromLanguageTag(systemLanguage) ?: AppLanguage.ENGLISH

    internal fun resourceLocale(systemLocale: Locale?): Locale {
        val tag = resolveLanguage(systemLocale?.language).languageTag
        return systemLocale?.takeIf { it.language == tag } ?: Locale.forLanguageTag(tag)
    }
}
