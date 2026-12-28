package com.qusay.netiscontroller.data.repository

import com.google.gson.Gson
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.domain.model.SnapshotKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class CachedValue<T>(val value: T, val updatedAt: Long)

@Singleton
class RouterSnapshotStore @Inject constructor(
    private val dao: RouterSnapshotDao,
    private val gson: Gson,
) {
    suspend fun <T> put(key: SnapshotKey, value: T, updatedAt: Long) {
        dao.put(RouterSnapshotEntity(key = key.key, payload = gson.toJson(value), updatedAt = updatedAt))
    }

    suspend fun <T> get(key: SnapshotKey, clazz: Class<T>): CachedValue<T>? {
        val entity = dao.get(key.key) ?: return null
        val value = parse(entity.payload, clazz) ?: return null
        return CachedValue(value, entity.updatedAt)
    }

    fun <T> observe(key: SnapshotKey, clazz: Class<T>): Flow<CachedValue<T>?> =
        dao.observe(key.key).map { entity ->
            if (entity == null) null else parse(entity.payload, clazz)?.let { CachedValue(it, entity.updatedAt) }
        }

    suspend fun clear() {
        dao.clear()
    }

    private fun <T> parse(payload: String, clazz: Class<T>): T? = try {
        gson.fromJson(payload, clazz)
    } catch (e: Exception) {
        null
    }
}
