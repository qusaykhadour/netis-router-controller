package com.qusay.netiscontroller.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val preferredHost: String? = null,
    val rememberPassword: Boolean = true,
    val newDeviceNotifications: Boolean = true,
    val billingCycleStartDay: Int = 1,
)

@Singleton
class RouterPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            AppSettings(
                preferredHost = prefs[KEY_PREFERRED_HOST],
                rememberPassword = prefs[KEY_REMEMBER_PASSWORD] ?: true,
                newDeviceNotifications = prefs[KEY_NEW_DEVICE_NOTIFICATIONS] ?: true,
                billingCycleStartDay = prefs[KEY_BILLING_CYCLE_START_DAY] ?: 1,
            )
        }

    suspend fun setPreferredHost(host: String?) {
        dataStore.edit { prefs ->
            if (host == null) prefs.remove(KEY_PREFERRED_HOST) else prefs[KEY_PREFERRED_HOST] = host
        }
    }

    suspend fun setRememberPassword(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_REMEMBER_PASSWORD] = enabled }
    }

    suspend fun setNewDeviceNotifications(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_NEW_DEVICE_NOTIFICATIONS] = enabled }
    }

    suspend fun setBillingCycleStartDay(day: Int) {
        if (day !in 1..31) return
        dataStore.edit { prefs -> prefs[KEY_BILLING_CYCLE_START_DAY] = day }
    }

    companion object {
        const val DATA_STORE_NAME = "router_prefs"
        private val KEY_PREFERRED_HOST = stringPreferencesKey("preferred_host")
        private val KEY_REMEMBER_PASSWORD = booleanPreferencesKey("remember_password")
        private val KEY_NEW_DEVICE_NOTIFICATIONS = booleanPreferencesKey("new_device_notifications")
        private val KEY_BILLING_CYCLE_START_DAY = intPreferencesKey("billing_cycle_start_day")
    }
}
