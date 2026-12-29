package com.qusay.netiscontroller.data.prefs

enum class AppLanguage(val languageTag: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false),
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
        language ?: AppLanguage.entries.firstOrNull { it.languageTag == systemLanguage } ?: AppLanguage.ENGLISH
}
