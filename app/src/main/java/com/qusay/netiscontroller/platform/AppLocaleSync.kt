package com.qusay.netiscontroller.platform

import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

interface PlatformLocaleController {
    val supportsSystemPerAppSettings: Boolean
    fun currentApplicationLanguageTag(): String?
    fun setApplicationLanguage(language: AppLanguage)
    fun syncNotificationChannels(appearance: AppAppearance)
}

@Singleton
class AppCompatLocaleController @Inject constructor(
    @ApplicationContext private val context: Context,
) : PlatformLocaleController {

    override val supportsSystemPerAppSettings: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun currentApplicationLanguageTag(): String? {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return null
        return locales[0]?.toLanguageTag()
    }

    override fun setApplicationLanguage(language: AppLanguage) {
        val current = AppLanguage.fromLanguageTag(currentApplicationLanguageTag())
        if (current != language) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language.languageTag),
            )
        }
    }

    override fun syncNotificationChannels(appearance: AppAppearance) {
        NotificationChannels.sync(context, appearance)
    }
}

@Singleton
class AppLocaleSync @Inject constructor(
    private val prefs: RouterPreferences,
    private val platform: PlatformLocaleController,
) {
    /**
     * Persists an explicit in-app language choice, updates AndroidX Per-App Language
     * (AppCompatDelegate / Android 13+ LocaleManager), and re-localizes notification channels.
     *
     * Must be invoked on the main thread.
     */
    suspend fun applyInAppLanguage(language: AppLanguage) {
        prefs.setAppLanguage(language)
        platform.setApplicationLanguage(language)
        val appearance = prefs.settings.first().appearance
        platform.syncNotificationChannels(appearance)
    }

    /**
     * Reconciles DataStore preferences and notification channels with Android's Per-App Language.
     *
     * - On Android 13+ (API 33+): system per-app settings are authoritative after one-time migration
     *   of any legacy DataStore selection from older builds.
     * - On Android 8–12 (API 26–32): DataStore remains the source of truth because there is no
     *   system per-app language screen and AppCompat loads stored locales asynchronously.
     *
     * Must be invoked on the main thread.
     */
    suspend fun syncWithPlatform() {
        val settings = prefs.settings.first()
        val savedLanguage = settings.appearance.language
        val systemLanguage = AppLanguage.fromLanguageTag(platform.currentApplicationLanguageTag())
        val migrated = prefs.isSystemLocaleSynced()

        val effectiveLanguage: AppLanguage? = if (platform.supportsSystemPerAppSettings) {
            when {
                systemLanguage != null -> {
                    if (savedLanguage != systemLanguage || !migrated) {
                        prefs.setAppLanguage(systemLanguage)
                    }
                    systemLanguage
                }
                !migrated && savedLanguage != null -> {
                    platform.setApplicationLanguage(savedLanguage)
                    prefs.markSystemLocaleSynced()
                    savedLanguage
                }
                migrated && savedLanguage != null -> {
                    prefs.clearAppLanguage()
                    null
                }
                else -> {
                    if (!migrated) prefs.markSystemLocaleSynced()
                    null
                }
            }
        } else {
            if (savedLanguage != null) {
                if (systemLanguage != savedLanguage) {
                    platform.setApplicationLanguage(savedLanguage)
                }
                if (!migrated) prefs.markSystemLocaleSynced()
            } else if (!migrated) {
                prefs.markSystemLocaleSynced()
            }
            savedLanguage
        }

        platform.syncNotificationChannels(settings.appearance.copy(language = effectiveLanguage))
    }
}
