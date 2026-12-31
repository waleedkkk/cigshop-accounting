package com.cigshop.accounting.core.sync

import com.google.gson.JsonArray
import com.google.gson.JsonParser

data class MergeResult<T>(
    val activeItems: List<T>,
    val upserted: List<T>,
    val deletedIds: List<String>
)

object DeltaMergeHelper {
    const val DEFAULT_BATCH_SIZE = 100
    private const val RECENT_GRACE_MS = 600_000L

    fun buildBatchJsonArrays(jsonObjects: List<String>, chunkSize: Int = DEFAULT_BATCH_SIZE): List<String> {
        if (jsonObjects.isEmpty()) return emptyList()
        val size = chunkSize.coerceAtLeast(1)
        return jsonObjects.chunked(size).map { chunk ->
            val arr = JsonArray()
            chunk.forEach { raw ->
                arr.add(JsonParser.parseString(raw))
            }
            arr.toString()
        }
    }

    fun <T> merge(
        local: List<T>,
        remote: List<T>,
        isFullPull: Boolean,
        protectedIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis(),
        idOf: (T) -> String,
        updatedAtOf: (T) -> Long,
        deletedAtOf: (T) -> Long?
    ): MergeResult<T> {
        val localMap = local.associateBy(idOf).toMutableMap()
        val remoteIds = HashSet<String>(remote.size)
        val upserted = mutableListOf<T>()
        val deletedIds = mutableListOf<String>()
        val hasTombstones = remote.any { deletedAtOf(it) != null }

        for (item in remote) {
            val id = idOf(item)
            remoteIds.add(id)
            val existing = localMap[id]
            val remoteDeleted = deletedAtOf(item)
            if (remoteDeleted != null) {
                if (id !in protectedIds && (existing == null || updatedAtOf(item) >= updatedAtOf(existing))) {
                    localMap.remove(id)
                    deletedIds.add(id)
                }
            } else {
                if (existing == null || updatedAtOf(item) >= updatedAtOf(existing)) {
                    localMap[id] = item
                    upserted.add(item)
                }
            }
        }

        // Legacy fallback only when performing a full pull from a server response without tombstones
        if (isFullPull && !hasTombstones && remote.isNotEmpty()) {
            val recentThreshold = nowMillis - RECENT_GRACE_MS
            localMap.keys.toList().forEach { id ->
                if (id !in remoteIds && id !in protectedIds) {
                    val existing = localMap[id]
                    if (existing != null && updatedAtOf(existing) < recentThreshold) {
                        localMap.remove(id)
                        deletedIds.add(id)
                    }
                }
            }
        }

        return MergeResult(
            activeItems = localMap.values.toList(),
            upserted = upserted,
            deletedIds = deletedIds
        )
    }
}
