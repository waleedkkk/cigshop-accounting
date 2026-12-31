package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.math.BigDecimal

data class Party(
    val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val type: PartyKind,
    val creditLimit: BigDecimal? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    val safeCreditLimit: BigDecimal get() = creditLimit ?: BigDecimal.ZERO
}

enum class PartyKind { CUSTOMER, SUPPLIER }

/**
 * Shared store for customers and suppliers backed by Room SQLite.
 */
object PartyStore {
    private const val CUSTOMERS_KEY = "customers"
    private const val SUPPLIERS_KEY = "suppliers"
    const val TABLE_NAME = "parties"

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = customers.toList() + suppliers.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.partyDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(CUSTOMERS_KEY, customers.toList())
            StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
        }
    }

    private fun persistSingle(party: Party, enqueue: Boolean = true) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.partyDao().upsert(party.toEntity())
            }
            if (enqueue) {
                LocalDatabaseManager.enqueueOutbox(TABLE_NAME, party.id, "UPSERT", party.updatedAt)
            }
        } else {
            StorePersistence.save(CUSTOMERS_KEY, customers.toList())
            StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.partyDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(CUSTOMERS_KEY, customers.toList())
            StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
        }
    }

    /** Ensure default cash customer always exists. */
    fun ensureCashCustomer() {
        if (customers.none { it.name == "زبون نقدي" }) {
            val cash = Party("c0", "زبون نقدي", "", "", PartyKind.CUSTOMER, updatedAt = 0L)
            customers.add(0, cash)
            persistSingle(cash, enqueue = false)
        }
    }

    /** Ensure default cash supplier always exists. */
    fun ensureCashSupplier() {
        if (suppliers.none { it.name == "مورد نقدي" }) {
            val cash = Party("s0", "مورد نقدي", "", "", PartyKind.SUPPLIER, updatedAt = 0L)
            suppliers.add(0, cash)
            persistSingle(cash, enqueue = false)
        }
    }

    fun loadFromDisk() {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            val all = LocalDatabaseManager.db!!.partyDao().getActiveAll().map { it.toDomain() }
            customers.clear()
            customers.addAll(all.filter { it.type == PartyKind.CUSTOMER })
            suppliers.clear()
            suppliers.addAll(all.filter { it.type == PartyKind.SUPPLIER })
        } else {
            val savedCustomers = StorePersistence.load<List<Party>>(CUSTOMERS_KEY)
            if (savedCustomers != null) {
                customers.clear()
                customers.addAll(savedCustomers)
            }
            val savedSuppliers = StorePersistence.load<List<Party>>(SUPPLIERS_KEY)
            if (savedSuppliers != null) {
                suppliers.clear()
                suppliers.addAll(savedSuppliers)
            }
        }
        ensureCashCustomer()
        ensureCashSupplier()
    }

    fun mergeRemote(remote: List<Party>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<Party>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = customers.toList() + suppliers.toList(),
            remote = remote,
            isFullPull = isFullPull,
            protectedIds = setOf("c0", "s0"),
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        customers.clear()
        customers.addAll(merged.activeItems.filter { it.type == PartyKind.CUSTOMER })
        suppliers.clear()
        suppliers.addAll(merged.activeItems.filter { it.type == PartyKind.SUPPLIER })
        ensureCashCustomer()
        ensureCashSupplier()

        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.partyDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.partyDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(CUSTOMERS_KEY, customers.toList())
            StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
        }
    }

    val customers = mutableStateListOf<Party>()

    val suppliers = mutableStateListOf<Party>()

    fun addCustomer(name: String, phone: String, address: String, creditLimit: BigDecimal = BigDecimal.ZERO): Party {
        val p = Party(IdGenerator.newId("c"), name, phone, address, PartyKind.CUSTOMER, creditLimit, System.currentTimeMillis())
        customers.add(p)
        persistSingle(p)
        SupabaseSyncService.upsertParty(p)
        return p
    }

    fun addSupplier(name: String, phone: String, address: String): Party {
        val p = Party(IdGenerator.newId("s"), name, phone, address, PartyKind.SUPPLIER, updatedAt = System.currentTimeMillis())
        suppliers.add(p)
        persistSingle(p)
        SupabaseSyncService.upsertParty(p)
        return p
    }

    fun updateCustomer(id: String, name: String, phone: String, address: String, creditLimit: BigDecimal = BigDecimal.ZERO) {
        val idx = customers.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldName = customers[idx].name
            val updated = customers[idx].copy(
                name = name,
                phone = phone,
                address = address,
                creditLimit = creditLimit,
                updatedAt = System.currentTimeMillis()
            )
            customers[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertParty(updated)
            if (oldName != name) {
                renamePartyInTransactions(oldName, name)
            }
        }
    }

    fun updateSupplier(id: String, name: String, phone: String, address: String) {
        val idx = suppliers.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldName = suppliers[idx].name
            val updated = suppliers[idx].copy(
                name = name,
                phone = phone,
                address = address,
                updatedAt = System.currentTimeMillis()
            )
            suppliers[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertParty(updated)
            if (oldName != name) {
                renamePartyInTransactions(oldName, name)
            }
        }
    }

    private fun renamePartyInTransactions(oldName: String, newName: String) {
        val now = System.currentTimeMillis()
        val updatedTxs = mutableListOf<TxItem>()
        val updatedPays = mutableListOf<PaymentRecord>()
        Snapshot.withMutableSnapshot {
            TransactionStore.transactions.forEachIndexed { i, tx ->
                if (tx.party == oldName) {
                    val updated = tx.copy(party = newName, updatedAt = now)
                    TransactionStore.transactions[i] = updated
                    updatedTxs.add(updated)
                }
            }
            PaymentStore.payments.forEachIndexed { i, p ->
                if (p.partyName == oldName) {
                    val updated = p.copy(partyName = newName, updatedAt = now)
                    PaymentStore.payments[i] = updated
                    updatedPays.add(updated)
                }
            }
        }
        updatedTxs.forEach { SupabaseSyncService.upsertTransaction(it) }
        updatedPays.forEach { SupabaseSyncService.upsertPayment(it) }
        if (updatedTxs.isNotEmpty()) {
            if (LocalDatabaseManager.isInitialized) {
                LocalDatabaseManager.runWriteAsync { db ->
                    db.transactionDao().upsertAll(updatedTxs.map { it.toEntity() })
                }
                updatedTxs.forEach { LocalDatabaseManager.enqueueOutbox(TransactionStore.TABLE_NAME, it.id, "UPSERT", it.updatedAt) }
            } else {
                TransactionStore.persist()
            }
        }
        if (updatedPays.isNotEmpty()) {
            if (LocalDatabaseManager.isInitialized) {
                LocalDatabaseManager.runWriteAsync { db ->
                    db.paymentDao().upsertAll(updatedPays.map { it.toEntity() })
                }
                updatedPays.forEach { LocalDatabaseManager.enqueueOutbox(PaymentStore.TABLE_NAME, it.id, "UPSERT", it.updatedAt) }
            } else {
                PaymentStore.persist()
            }
        }
    }

    fun removeCustomer(id: String): Boolean {
        if (id == "c0") return false
        val customer = customers.firstOrNull { it.id == id } ?: return false
        val hasTransactions = TransactionStore.transactions.any { it.party == customer.name }
        val hasPayments = PaymentStore.payments.any { it.partyName == customer.name }
        if (hasTransactions || hasPayments) return false
        customers.removeAll { it.id == id }
        val now = System.currentTimeMillis()
        persistSoftDelete(id, now)
        SupabaseSyncService.deleteParty(id, now)
        return true
    }

    fun removeSupplier(id: String): Boolean {
        if (id == "s0") return false
        val supplier = suppliers.firstOrNull { it.id == id } ?: return false
        val hasTransactions = TransactionStore.transactions.any { it.party == supplier.name }
        val hasPayments = PaymentStore.payments.any { it.partyName == supplier.name }
        if (hasTransactions || hasPayments) return false
        suppliers.removeAll { it.id == id }
        val now = System.currentTimeMillis()
        persistSoftDelete(id, now)
        SupabaseSyncService.deleteParty(id, now)
        return true
    }
}
