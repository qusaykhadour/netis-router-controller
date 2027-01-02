package com.qusay.netiscontroller.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

class RoomMigration2To3Test {

    @Test
    fun `Room schema v3 preserves every v2 table and column`() {
        val schemaV2 = loadSchema(2)["database"]!!.jsonObject
        val schemaV3 = loadSchema(3)["database"]!!.jsonObject

        fun tableColumns(database: JsonObject): Map<String, Set<String>> =
            database["entities"]!!.jsonArray.associate { entity ->
                val table = entity.jsonObject
                table["tableName"]!!.jsonPrimitive.content to
                    table["fields"]!!.jsonArray.map {
                        it.jsonObject["columnName"]!!.jsonPrimitive.content
                    }.toSet()
            }

        assertEquals(tableColumns(schemaV2), tableColumns(schemaV3))
    }

    @Test
    fun `Room schema v3 defines device_observations indices and MIGRATION_2_3 executes exact matching SQL`() {
        assertEquals(3, MIGRATION_2_3_VERSION)
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)

        val schemaV3 = loadSchema(3)
        val database = schemaV3["database"]!!.jsonObject
        assertEquals(3, database["version"]!!.jsonPrimitive.int)

        val observations = database["entities"]!!.jsonArray
            .map { it.jsonObject }
            .single { it["tableName"]!!.jsonPrimitive.content == "device_observations" }

        val indices = observations["indices"]!!.jsonArray.map { it.jsonObject }
        assertEquals(2, indices.size)

        val indexColumnsByName = indices.associate { index ->
            index["name"]!!.jsonPrimitive.content to index["columnNames"]!!.jsonArray.map { it.jsonPrimitive.content }
        }
        assertEquals(listOf("mac", "ts"), indexColumnsByName["index_device_observations_mac_ts"])
        assertEquals(listOf("ts"), indexColumnsByName["index_device_observations_ts"])

        val expectedSql = indices.map { index ->
            index["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "device_observations")
        }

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

        MIGRATION_2_3.migrate(recordingDb)

        assertEquals(expectedSql, executedSql)
    }

    @Test
    fun `Room schema v2 remains preserved alongside v3 for MigrationTestHelper`() {
        val schemaV2 = loadSchema(2)
        val database = schemaV2["database"]!!.jsonObject
        assertEquals(2, database["version"]!!.jsonPrimitive.int)

        val observations = database["entities"]!!.jsonArray
            .map { it.jsonObject }
            .single { it["tableName"]!!.jsonPrimitive.content == "device_observations" }
        assertTrue(observations["indices"]!!.jsonArray.isEmpty())
    }

    private fun loadSchema(version: Int): JsonObject {
        val relative = "schemas/com.qusay.netiscontroller.data.local.AppDatabase/$version.json"
        val file = listOf(File(relative), File("app/$relative")).firstOrNull { it.isFile }
            ?: error("Could not locate Room schema $relative from ${File(".").absolutePath}")
        return Json.parseToJsonElement(file.readText()).jsonObject
    }
}
