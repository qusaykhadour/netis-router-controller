package com.qusay.netiscontroller.data.security

import com.qusay.netiscontroller.data.prefs.RouterPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {

    private data class BackupRule(val domain: String, val path: String)

    private val roomDbName = "netis_router_database"
    private val dataStoreFilePath = "datastore/${RouterPreferences.DATA_STORE_NAME}.preferences_pb"
    private val sensitiveSharedPrefs = listOf(
        "secure_router_prefs.xml",
        "biometric_router_vault.xml",
    )

    @Test
    fun `legacy full backup rules are valid XML and exclude sensitive stores, Room DB, and DataStore`() {
        val doc = parseXml(resolveMainFile("res/xml/router_backup_rules.xml"))
        val root = doc.documentElement
        assertEquals("full-backup-content", root.tagName)

        val excludes = extractExcludes(root)
        assertValidRules(excludes)
        assertRequiredExclusions("full-backup-content", excludes)
    }

    @Test
    fun `Android 12+ data extraction rules are valid XML and exclude sensitive stores in both cloud backup and device transfer`() {
        val doc = parseXml(resolveMainFile("res/xml/router_data_extraction_rules.xml"))
        val root = doc.documentElement
        assertEquals("data-extraction-rules", root.tagName)

        val cloudBackup = directChildElement(root, "cloud-backup")
        assertNotNull("Expected <cloud-backup> element in router_data_extraction_rules.xml", cloudBackup)
        val cloudExcludes = extractExcludes(cloudBackup!!)
        assertValidRules(cloudExcludes)
        assertRequiredExclusions("cloud-backup", cloudExcludes)

        val deviceTransfer = directChildElement(root, "device-transfer")
        assertNotNull("Expected <device-transfer> element in router_data_extraction_rules.xml", deviceTransfer)
        val transferExcludes = extractExcludes(deviceTransfer!!)
        assertValidRules(transferExcludes)
        assertRequiredExclusions("device-transfer", transferExcludes)
    }

    @Test
    fun `manifest wires both legacy backup rules and data extraction rules`() {
        val doc = parseXml(resolveMainFile("AndroidManifest.xml"))
        val application = directChildElement(doc.documentElement, "application")
        assertNotNull("Expected <application> element in AndroidManifest.xml", application)
        assertEquals(
            "@xml/router_backup_rules",
            application!!.getAttribute("android:fullBackupContent"),
        )
        assertEquals(
            "@xml/router_data_extraction_rules",
            application.getAttribute("android:dataExtractionRules"),
        )
    }

    private fun assertValidRules(rules: List<BackupRule>) {
        assertTrue("Expected at least one <exclude> rule", rules.isNotEmpty())
        val validDomains = setOf("root", "file", "database", "sharedpref", "external", "device_root", "device_file", "device_database", "device_sharedpref")
        for (rule in rules) {
            assertTrue("Invalid backup domain '${rule.domain}'", rule.domain in validDomains)
            assertTrue("Backup rule path must not be blank", rule.path.isNotBlank())
            assertFalse("Backup rule path must not contain '..': ${rule.path}", rule.path.contains(".."))
            assertFalse("Backup rule path must not contain '//': ${rule.path}", rule.path.contains("//"))
        }
    }

    private fun assertRequiredExclusions(section: String, excludes: List<BackupRule>) {
        for (pref in sensitiveSharedPrefs) {
            assertTrue(
                "$section must exclude sharedpref '$pref'",
                isExcluded(excludes, domain = "sharedpref", targetPath = pref),
            )
        }
        for (dbArtifact in listOf(roomDbName, "$roomDbName-wal", "$roomDbName-shm")) {
            assertTrue(
                "$section must exclude Room database file '$dbArtifact'",
                isExcluded(excludes, domain = "database", targetPath = dbArtifact),
            )
        }
        assertTrue(
            "$section must exclude DataStore file '$dataStoreFilePath'",
            isExcluded(excludes, domain = "file", targetPath = dataStoreFilePath),
        )
    }

    private fun isExcluded(excludes: List<BackupRule>, domain: String, targetPath: String): Boolean {
        val normalizedTarget = targetPath.trimStart('/').trimEnd('/')
        return excludes.any { rule ->
            if (rule.domain != domain) return@any false
            val rulePath = rule.path.trim()
            if (rulePath == "." || rulePath == "./") return@any true
            val normalizedRule = rulePath.trimStart('/').trimEnd('/')
            normalizedTarget == normalizedRule || normalizedTarget.startsWith("$normalizedRule/")
        }
    }

    private fun extractExcludes(container: Element): List<BackupRule> {
        val rules = mutableListOf<BackupRule>()
        val children = container.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            assertEquals("Only <exclude> elements are expected inside <${container.tagName}>", "exclude", node.tagName)
            rules += BackupRule(
                domain = node.getAttribute("domain"),
                path = node.getAttribute("path"),
            )
        }
        return rules
    }

    private fun directChildElement(parent: Element, tagName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == tagName) return node
        }
        return null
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
