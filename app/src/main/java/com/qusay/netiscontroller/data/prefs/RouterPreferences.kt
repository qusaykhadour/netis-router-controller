package com.qusay.netiscontroller.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val preferredHost: String? = null,
    val rememberPassword: Boolean = false,
    val newDeviceNotifications: Boolean = true,
    val billingCycleStartDay: Int = 1,
    val backgroundMonitoring: Boolean = false,
    val dailyUsageLimitMiB: Int? = null,
    val appearance: AppAppearance = AppAppearance(),
)

@Singleton
class RouterPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data
        .map { prefs ->
            val language = prefs[KEY_APP_LANGUAGE]
            val theme = prefs[KEY_APP_THEME]
            AppSettings(
                preferredHost = prefs[KEY_PREFERRED_HOST],
                rememberPassword = prefs[KEY_REMEMBER_PASSWORD] ?: false,
                newDeviceNotifications = prefs[KEY_NEW_DEVICE_NOTIFICATIONS] ?: true,
                billingCycleStartDay = prefs[KEY_BILLING_CYCLE_START_DAY]?.coerceIn(1, 31) ?: 1,
                backgroundMonitoring = prefs[KEY_BACKGROUND_MONITORING] ?: false,
                dailyUsageLimitMiB = prefs[KEY_DAILY_LIMIT_MIB]?.takeIf { it > 0 },
                appearance = AppAppearance(
                    language = AppLanguage.entries.firstOrNull { it.languageTag == language },
                    theme = AppTheme.entries.firstOrNull { it.storageValue == theme } ?: AppTheme.SYSTEM,
                ),
            )
        }
        .retryWhen { error, attempt ->
            if (error !is IOException) return@retryWhen false
            // An unreadable opt-out is not a missing key. One-shot readers must refuse immediately.
            emit(AppSettings(newDeviceNotifications = false))
            // Keep live permission and scheduling observers subscribed, backing off from 1 to 32 s.
            delay(1_000L shl attempt.coerceAtMost(5).toInt())
            true
        }

    suspend fun setPreferredHost(host: String?) {
        dataStore.edit { prefs ->
            if (host == null) prefs.remove(KEY_PREFERRED_HOST) else prefs[KEY_PREFERRED_HOST] = host
        }
    }

    suspend fun setRememberPassword(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_REMEMBER_PASSWORD] = enabled }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = language.languageTag
            prefs[KEY_SYSTEM_LOCALE_SYNCED] = true
        }
    }

    internal suspend fun clearAppLanguage() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_APP_LANGUAGE)
            prefs[KEY_SYSTEM_LOCALE_SYNCED] = true
        }
    }

    internal suspend fun isSystemLocaleSynced(): Boolean =
        dataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map { prefs -> prefs[KEY_SYSTEM_LOCALE_SYNCED] ?: false }
            .first()

    internal suspend fun markSystemLocaleSynced() {
        dataStore.edit { prefs -> prefs[KEY_SYSTEM_LOCALE_SYNCED] = true }
    }

    suspend fun setAppTheme(theme: AppTheme) {
        dataStore.edit { prefs -> prefs[KEY_APP_THEME] = theme.storageValue }
    }

    suspend fun setNewDeviceNotifications(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_NEW_DEVICE_NOTIFICATIONS] = enabled }
    }

    suspend fun setBackgroundMonitoring(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_BACKGROUND_MONITORING] = enabled }
    }

    suspend fun setDailyUsageLimitMiB(limit: Int?) {
        if (limit != null && limit <= 0) return
        dataStore.edit { prefs ->
            if (limit == null) prefs.remove(KEY_DAILY_LIMIT_MIB) else prefs[KEY_DAILY_LIMIT_MIB] = limit
        }
    }

    /** Atomically allows at most one usage alert per local day and rejects stale settings. */
    internal suspend fun claimDailyUsageAlert(epochDay: Long, limit: Int): Boolean {
        var claimed = false
        dataStore.edit { prefs ->
            if (prefs[KEY_BACKGROUND_MONITORING] == true && prefs[KEY_DAILY_LIMIT_MIB] == limit &&
                prefs[KEY_LAST_USAGE_ALERT_DAY] != epochDay
            ) {
                prefs[KEY_LAST_USAGE_ALERT_DAY] = epochDay
                claimed = true
            }
        }
        return claimed
    }

    suspend fun setBillingCycleStartDay(day: Int) {
        if (day !in 1..31) return
        dataStore.edit { prefs -> prefs[KEY_BILLING_CYCLE_START_DAY] = day }
    }

    companion object {
        const val DATA_STORE_NAME = "router_prefs"
        private val KEY_PREFERRED_HOST = stringPreferencesKey("preferred_host")
        private val KEY_REMEMBER_PASSWORD = booleanPreferencesKey("remember_password")
        private val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_APP_THEME = stringPreferencesKey("app_theme")
        private val KEY_NEW_DEVICE_NOTIFICATIONS = booleanPreferencesKey("new_device_notifications")
        private val KEY_BILLING_CYCLE_START_DAY = intPreferencesKey("billing_cycle_start_day")
        private val KEY_BACKGROUND_MONITORING = booleanPreferencesKey("background_monitoring")
        private val KEY_DAILY_LIMIT_MIB = intPreferencesKey("daily_usage_limit_mib")
        private val KEY_LAST_USAGE_ALERT_DAY = longPreferencesKey("last_usage_alert_day")
        private val KEY_SYSTEM_LOCALE_SYNCED = booleanPreferencesKey("system_locale_synced")
    }
}
