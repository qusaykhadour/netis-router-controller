package com.qusay.netiscontroller.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

class RoomMigration1To2Test {

    @Test
    fun `v1 provenance and v1 to v2 projection expose compatible fields and explicit loss boundary`() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)

        val schemaV1 = loadSchema(1)["database"]!!.jsonObject
        val schemaV2 = loadSchema(2)["database"]!!.jsonObject
        assertEquals(1, schemaV1["version"]!!.jsonPrimitive.content.toInt())
        assertEquals(2, schemaV2["version"]!!.jsonPrimitive.content.toInt())

        val v1Tables = tables(schemaV1)
        val v2Tables = tables(schemaV2)
        assertEquals(
            setOf("devices", "usage_history", "block_history", "learn_mode_logs"),
            v1Tables.keys,
        )
        assertEquals(
            setOf(
                "router_snapshots",
                "devices",
                "device_observations",
                "usage_samples",
                "usage_buckets",
                "operation_history",
                "scheduled_unblocks",
            ),
            v2Tables.keys,
        )

        val v1DeviceFields = v1Tables.getValue("devices")
        val v2DeviceFields = v2Tables.getValue("devices")
        assertEquals(
            setOf("mac", "customName", "category", "firstSeen", "lastSeen"),
            v1DeviceFields.intersect(v2DeviceFields),
        )
        assertEquals(setOf("isBlocked"), v1DeviceFields - v2DeviceFields)

        val executedSql = recordExecutedSql()
        val deviceProjection = executedSql.single { it.startsWith("INSERT INTO `devices_new`") }
        for (field in v1DeviceFields.intersect(v2DeviceFields)) {
            assertTrue("$field must be copied by v1→v2", deviceProjection.contains("`$field`"))
        }
        for (legacyTable in setOf("usage_history", "block_history", "learn_mode_logs")) {
            assertTrue(
                "$legacyTable must have an explicit migration disposition",
                executedSql.any { it == "DROP TABLE IF EXISTS `$legacyTable`" },
            )
        }
    }

    private fun recordExecutedSql(): List<String> {
        val executedSql = mutableListOf<String>()
        val recordingDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql += args[0] as String
                null
            } else {
                error("Unexpected SupportSQLiteDatabase call: ${method.name}")
            }
        } as SupportSQLiteDatabase

        MIGRATION_1_2.migrate(recordingDb)
        return executedSql
    }

    private fun tables(database: JsonObject): Map<String, Set<String>> =
        database["entities"]!!.jsonArray.associate { entity ->
            val table = entity.jsonObject
            table["tableName"]!!.jsonPrimitive.content to
                table["fields"]!!.jsonArray.map { it.jsonObject["columnName"]!!.jsonPrimitive.content }.toSet()
        }

    private fun loadSchema(version: Int): JsonObject {
        val relative = "schemas/com.qusay.netiscontroller.data.local.AppDatabase/$version.json"
        val file = listOf(File(relative), File("app/$relative")).firstOrNull { it.isFile }
            ?: error("Could not locate Room schema $relative from ${File(".").absolutePath}")
        return Json.parseToJsonElement(file.readText()).jsonObject
    }
}
