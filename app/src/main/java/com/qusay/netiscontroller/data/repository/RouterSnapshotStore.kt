package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.domain.model.SnapshotKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import javax.inject.Inject
import javax.inject.Singleton

data class CachedValue<T>(val value: T, val updatedAt: Long)

@Singleton
class RouterSnapshotStore @Inject constructor(
    private val dao: RouterSnapshotDao,
    private val json: Json = DefaultJson,
) {
    suspend fun <T> put(key: SnapshotKey, value: T, serializer: KSerializer<T>, updatedAt: Long) {
        dao.put(
            RouterSnapshotEntity(
                key = key.key,
                payload = json.encodeToString(serializer, value),
                updatedAt = updatedAt,
            ),
        )
    }

    suspend inline fun <reified T> put(key: SnapshotKey, value: T, updatedAt: Long) {
        put(key, value, serializer<T>(), updatedAt)
    }

    suspend fun <T> get(key: SnapshotKey, serializer: KSerializer<T>): CachedValue<T>? {
        val entity = dao.get(key.key) ?: return null
        val value = parse(entity.payload, serializer) ?: return null
        return CachedValue(value, entity.updatedAt)
    }

    suspend inline fun <reified T> get(key: SnapshotKey): CachedValue<T>? =
        get(key, serializer<T>())

    fun <T> observe(key: SnapshotKey, serializer: KSerializer<T>): Flow<CachedValue<T>?> =
        dao.observe(key.key).map { entity ->
            if (entity == null) null else parse(entity.payload, serializer)?.let { CachedValue(it, entity.updatedAt) }
        }

    inline fun <reified T> observe(key: SnapshotKey): Flow<CachedValue<T>?> =
        observe(key, serializer<T>())

    suspend fun clear() {
        dao.clear()
    }

    private fun <T> parse(payload: String, serializer: KSerializer<T>): T? = try {
        json.decodeFromString(serializer, payload)
    } catch (_: Exception) {
        null
    }

    companion object {
        @OptIn(ExperimentalSerializationApi::class)
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
