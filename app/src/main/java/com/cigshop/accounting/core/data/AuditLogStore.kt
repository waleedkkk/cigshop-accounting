package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import java.util.concurrent.atomic.AtomicInteger

data class AuditEntry(
    val id: String,
    val timestamp: String,
    val userName: String,
    val userRole: String,
    val action: String,
    val target: String,
    val details: String
)

object AuditLogStore {
    private const val STORE_KEY = "audit_log"
    private val nextId = AtomicInteger(1)
    val entries = mutableStateListOf<AuditEntry>()

    private fun dateFormat() = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US)

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<AuditEntry>>(STORE_KEY)
        if (saved != null) {
            entries.clear()
            entries.addAll(saved)
            nextId.set((entries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        }
    }

    fun persist() { StorePersistence.save(STORE_KEY, entries.toList()) }

    fun mergeRemote(remote: List<AuditEntry>) {
        val localMap = entries.associateBy { it.id }.toMutableMap()
        for (item in remote) {
            if (item.id !in localMap) {
                localMap[item.id] = item
            }
        }
        entries.clear()
        entries.addAll(localMap.values.sortedByDescending { it.timestamp })
        // Keep max 500 entries
        while (entries.size > 500) entries.removeAt(entries.size - 1)
        nextId.set((entries.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        persist()
    }

    fun log(action: String, target: String, details: String = "") {
        val entry = AuditEntry(
            id = nextId.getAndIncrement().toString(),
            timestamp = dateFormat().format(Date()),
            userName = CurrentUser.user?.name ?: "مجهول",
            userRole = CurrentUser.role,
            action = action,
            target = target,
            details = details
        )
        entries.add(0, entry)
        // Keep max 500 entries
        while (entries.size > 500) entries.removeAt(entries.size - 1)
        persist()
        SupabaseSyncService.upsertAuditEntry(entry)
    }

    fun recentEntries(limit: Int = 50): List<AuditEntry> = entries.take(limit)
}
