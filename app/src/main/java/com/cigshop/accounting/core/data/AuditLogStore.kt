package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AuditEntry(
    val id: String,
    val timestamp: String,
    val userName: String,
    val userRole: String,
    val action: String,
    val target: String,
    val details: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

object AuditLogStore {
    private const val STORE_KEY = "audit_log"
    const val TABLE_NAME = "audit_log"
    val entries = mutableStateListOf<AuditEntry>()

    private fun dateFormat() = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US)

    fun loadFromDisk() {
        val loaded = if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            LocalDatabaseManager.db!!.auditLogDao().getActiveAll().map { it.toDomain() }
        } else {
            StorePersistence.load<List<AuditEntry>>(STORE_KEY).orEmpty()
        }
        entries.clear()
        entries.addAll(loaded.sortedByDescending { it.updatedAt }.take(500))
    }

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = entries.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.auditLogDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, entries.toList())
        }
    }

    private fun persistSingle(entry: AuditEntry) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.auditLogDao().upsert(entry.toEntity())
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, entry.id, "UPSERT", entry.updatedAt)
        } else {
            StorePersistence.save(STORE_KEY, entries.toList())
        }
    }

    fun mergeRemote(remote: List<AuditEntry>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<AuditEntry>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = entries.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        entries.clear()
        entries.addAll(merged.activeItems.sortedByDescending { it.updatedAt }.take(500))
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.auditLogDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.auditLogDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, entries.toList())
        }
    }

    fun log(action: String, target: String, details: String = "") {
        val now = System.currentTimeMillis()
        val entry = AuditEntry(
            id = IdGenerator.newId(),
            timestamp = dateFormat().format(Date()),
            userName = CurrentUser.user?.name ?: "مجهول",
            userRole = CurrentUser.role,
            action = action,
            target = target,
            details = details,
            updatedAt = now
        )
        entries.add(0, entry)
        while (entries.size > 500) entries.removeAt(entries.size - 1)
        persistSingle(entry)
        SupabaseSyncService.upsertAuditEntry(entry)
    }

    fun recentEntries(limit: Int = 50): List<AuditEntry> = entries.take(limit)
}
