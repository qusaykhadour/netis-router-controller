package com.qusay.netiscontroller.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppAppearancePreferencesTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun `language defaults to Arabic on an Arabic device and to English otherwise`() = runBlocking {
        val appearance = RouterPreferences(InMemoryPreferencesDataStore()).settings.first().appearance

        assertNull(appearance.language)
        assertEquals(AppTheme.SYSTEM, appearance.theme)
        assertEquals(AppLanguage.ARABIC, appearance.resolveLanguage("ar"))
        assertEquals(AppLanguage.ENGLISH, appearance.resolveLanguage("en"))
        assertEquals(AppLanguage.ENGLISH, appearance.resolveLanguage("fr"))
        assertEquals(AppLanguage.ENGLISH, appearance.resolveLanguage(null))
    }

    @Test
    fun `Arabic is RTL and manual English is LTR even on an Arabic device`() {
        val arabic = AppAppearance(language = AppLanguage.ARABIC).resolveLanguage("en")
        val english = AppAppearance(language = AppLanguage.ENGLISH).resolveLanguage("ar")

        assertEquals("ar", arabic.languageTag)
        assertTrue(arabic.isRtl)
        assertEquals("en", english.languageTag)
        assertFalse(english.isRtl)
    }

    @Test
    fun `only system theme follows the device dark mode`() {
        assertFalse(AppTheme.SYSTEM.usesDarkColors(systemDark = false))
        assertTrue(AppTheme.SYSTEM.usesDarkColors(systemDark = true))
        assertFalse(AppTheme.LIGHT.usesDarkColors(systemDark = true))
        assertTrue(AppTheme.DARK.usesDarkColors(systemDark = false))
    }

    @Test
    fun `appearance updates independently and emits without reopening the store`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        prefs.setRememberPassword(true)

        prefs.settings.map { it.appearance }.distinctUntilChanged().test {
            assertEquals(AppAppearance(), awaitItem())
            prefs.setAppLanguage(AppLanguage.ARABIC)
            assertEquals(AppAppearance(AppLanguage.ARABIC, AppTheme.SYSTEM), awaitItem())
            prefs.setAppTheme(AppTheme.DARK)
            assertEquals(AppAppearance(AppLanguage.ARABIC, AppTheme.DARK), awaitItem())
            prefs.setAppLanguage(AppLanguage.ENGLISH)
            assertEquals(AppAppearance(AppLanguage.ENGLISH, AppTheme.DARK), awaitItem())
            prefs.setAppTheme(AppTheme.LIGHT)
            assertEquals(AppAppearance(AppLanguage.ENGLISH, AppTheme.LIGHT), awaitItem())
            prefs.setAppTheme(AppTheme.SYSTEM)
            assertEquals(AppAppearance(AppLanguage.ENGLISH, AppTheme.SYSTEM), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(prefs.settings.first().rememberPassword)
    }

    @Test
    fun `manual selections survive closing and reopening DataStore from disk`() = runBlocking {
        // DataStore 1.0 uses File.renameTo, which cannot replace an existing file on Windows.
        // Use one write per file here; the Flow test exercises multiple writes to one store.
        val languageFile = File(temporaryFolder.root, "language.preferences_pb")
        withDiskPreferences(languageFile) { it.setAppLanguage(AppLanguage.ENGLISH) }
        withDiskPreferences(languageFile) { prefs ->
            val restored = prefs.settings.first().appearance
            assertEquals(AppLanguage.ENGLISH, restored.resolveLanguage("ar"))
        }

        val themeFile = File(temporaryFolder.root, "theme.preferences_pb")
        withDiskPreferences(themeFile) { it.setAppTheme(AppTheme.DARK) }
        withDiskPreferences(themeFile) { prefs ->
            assertEquals(AppTheme.DARK, prefs.settings.first().appearance.theme)
        }
    }

    @Test
    fun `unknown saved values fall back safely`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        store.edit { prefs ->
            prefs[stringPreferencesKey("app_language")] = "unknown-language"
            prefs[stringPreferencesKey("app_theme")] = "unknown-theme"
        }

        assertEquals(AppAppearance(), RouterPreferences(store).settings.first().appearance)
    }

    private suspend fun withDiskPreferences(file: File, block: suspend (RouterPreferences) -> Unit) {
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        try {
            block(RouterPreferences(store))
        } finally {
            job.cancelAndJoin()
        }
    }
}
