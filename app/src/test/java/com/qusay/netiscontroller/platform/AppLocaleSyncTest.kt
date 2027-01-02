package com.qusay.netiscontroller.platform

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

class AppLocaleSyncTest {

    private class FakePlatformLocaleController(
        override val supportsSystemPerAppSettings: Boolean = true,
        var currentTag: String? = null,
    ) : PlatformLocaleController {
        val appliedLanguages = mutableListOf<AppLanguage>()
        val syncedAppearances = mutableListOf<AppAppearance>()

        override fun currentApplicationLanguageTag(): String? = currentTag

        override fun setApplicationLanguage(language: AppLanguage) {
            appliedLanguages += language
            currentTag = language.languageTag
        }

        override fun syncNotificationChannels(appearance: AppAppearance) {
            syncedAppearances += appearance
        }
    }

    @Test
    fun `fromLanguageTag resolves plain, regional, and case-variant tags safely`() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromLanguageTag("ar"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromLanguageTag("ar-SA"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromLanguageTag("ar_EG"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("EN-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag(" en "))
        assertNull(AppLanguage.fromLanguageTag("fr"))
        assertNull(AppLanguage.fromLanguageTag(""))
        assertNull(AppLanguage.fromLanguageTag(null))
    }

    @Test
    fun `applyInAppLanguage persists preference, updates platform locale, and refreshes notification channels`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val platform = FakePlatformLocaleController(supportsSystemPerAppSettings = true)
        val sync = AppLocaleSync(prefs, platform)

        sync.applyInAppLanguage(AppLanguage.ARABIC)

        assertEquals(AppLanguage.ARABIC, prefs.settings.first().appearance.language)
        assertTrue(prefs.isSystemLocaleSynced())
        assertEquals(listOf(AppLanguage.ARABIC), platform.appliedLanguages)
        assertEquals(listOf(AppAppearance(language = AppLanguage.ARABIC)), platform.syncedAppearances)
    }

    @Test
    fun `Android 13+ migrates legacy saved language once when system per-app locale is initially empty`() = runBlocking {
        val store = InMemoryPreferencesDataStore()
        // Simulate pre-per-app-locale DataStore state from v2.1.0 (language saved, sync flag absent).
        store.edit { it[stringPreferencesKey("app_language")] = "ar" }
        val prefs = RouterPreferences(store)
        val platform = FakePlatformLocaleController(supportsSystemPerAppSettings = true, currentTag = null)
        val sync = AppLocaleSync(prefs, platform)

        sync.syncWithPlatform()

        assertEquals(AppLanguage.ARABIC, prefs.settings.first().appearance.language)
        assertTrue(prefs.isSystemLocaleSynced())
        assertEquals(listOf(AppLanguage.ARABIC), platform.appliedLanguages)
        assertEquals(listOf(AppAppearance(language = AppLanguage.ARABIC)), platform.syncedAppearances)

        // Subsequent start is idempotent and does not re-apply locale.
        sync.syncWithPlatform()
        assertEquals(listOf(AppLanguage.ARABIC), platform.appliedLanguages)
        assertEquals(2, platform.syncedAppearances.size)
    }

    @Test
    fun `Android 13+ System Settings language change updates DataStore and notification channels`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val platform = FakePlatformLocaleController(supportsSystemPerAppSettings = true)
        val sync = AppLocaleSync(prefs, platform)

        sync.applyInAppLanguage(AppLanguage.ARABIC)
        // User switches language to English from Android 13+ System Settings.
        platform.currentTag = "en-US"

        sync.syncWithPlatform()

        assertEquals(AppLanguage.ENGLISH, prefs.settings.first().appearance.language)
        assertEquals(AppLanguage.ENGLISH, platform.syncedAppearances.last().language)
        // No redundant setApplicationLanguage call when adopting system setting.
        assertEquals(listOf(AppLanguage.ARABIC), platform.appliedLanguages)
    }

    @Test
    fun `Android 13+ System Settings reset to System Default clears DataStore override`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        val platform = FakePlatformLocaleController(supportsSystemPerAppSettings = true)
        val sync = AppLocaleSync(prefs, platform)

        sync.applyInAppLanguage(AppLanguage.ARABIC)
        // User clears app language back to System Default in Android 13+ Settings.
        platform.currentTag = null

        sync.syncWithPlatform()

        assertNull(prefs.settings.first().appearance.language)
        assertNull(platform.syncedAppearances.last().language)
    }

    @Test
    fun `Android 12 and below preserves DataStore selection even before AppCompat finishes loading stored locale`() = runBlocking {
        val prefs = RouterPreferences(InMemoryPreferencesDataStore())
        prefs.setAppLanguage(AppLanguage.ARABIC)
        val platform = FakePlatformLocaleController(supportsSystemPerAppSettings = false, currentTag = null)
        val sync = AppLocaleSync(prefs, platform)

        sync.syncWithPlatform()

        assertEquals(AppLanguage.ARABIC, prefs.settings.first().appearance.language)
        assertEquals(listOf(AppLanguage.ARABIC), platform.appliedLanguages)
        assertEquals(AppLanguage.ARABIC, platform.syncedAppearances.last().language)
    }

    @Test
    fun `locale_config xml and AndroidManifest wire all supported AppLanguage tags and AppCompat autoStoreLocales`() {
        val localeDoc = parseXml(resolveMainFile("res/xml/locale_config.xml"))
        assertEquals("locale-config", localeDoc.documentElement.tagName)
        val declaredTags = childElements(localeDoc.documentElement, "locale")
            .map { it.getAttribute("android:name") }
            .toSet()
        for (language in AppLanguage.entries) {
            assertTrue(
                "locale_config.xml must declare '${language.languageTag}'",
                language.languageTag in declaredTags,
            )
        }

        val manifestDoc = parseXml(resolveMainFile("AndroidManifest.xml"))
        val application = childElements(manifestDoc.documentElement, "application").singleOrNull()
        assertNotNull(application)
        assertEquals("@xml/locale_config", application!!.getAttribute("android:localeConfig"))

        val localeService = childElements(application, "service").firstOrNull {
            it.getAttribute("android:name") == "androidx.appcompat.app.AppLocalesMetadataHolderService"
        }
        assertNotNull("Expected AppLocalesMetadataHolderService in AndroidManifest.xml", localeService)
        assertEquals("false", localeService!!.getAttribute("android:enabled"))
        assertEquals("false", localeService.getAttribute("android:exported"))

        val autoStoreMeta = childElements(localeService, "meta-data").firstOrNull {
            it.getAttribute("android:name") == "autoStoreLocales"
        }
        assertNotNull("Expected autoStoreLocales meta-data in AppLocalesMetadataHolderService", autoStoreMeta)
        assertEquals("true", autoStoreMeta!!.getAttribute("android:value"))
    }

    private fun childElements(parent: Element, tagName: String): List<Element> {
        val result = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val element = children.item(i) as? Element ?: continue
            if (element.tagName == tagName) result += element
        }
        return result
    }

    private fun resolveMainFile(relativeToMain: String): File {
        val candidates = listOf(
            File("src/main/$relativeToMain"),
            File("app/src/main/$relativeToMain"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $relativeToMain from working directory ${File(".").absolutePath}")
    }

    private fun parseXml(file: File): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder().parse(file).apply {
            documentElement.normalize()
        }
    }
}
