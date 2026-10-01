package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import java.util.concurrent.atomic.AtomicInteger

data class Party(
    val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val type: PartyKind,
    val creditLimit: java.math.BigDecimal? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val safeCreditLimit: java.math.BigDecimal get() = creditLimit ?: java.math.BigDecimal.ZERO
}

enum class PartyKind { CUSTOMER, SUPPLIER }

/**
 * In-memory shared store for customers and suppliers.
 * Accessible from any screen without DI (P0 simplicity).
 */
object PartyStore {
    private val nextId = AtomicInteger(20)
    private const val CUSTOMERS_KEY = "customers"
    private const val SUPPLIERS_KEY = "suppliers"

    fun persist() {
        StorePersistence.save(CUSTOMERS_KEY, customers.toList())
        StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
    }

    /** Ensure default cash customer always exists. */
    fun ensureCashCustomer() {
        if (customers.none { it.name == "زبون نقدي" }) {
            customers.add(0, Party("c0", "زبون نقدي", "", "", PartyKind.CUSTOMER))
            persist()
        }
    }

    /** Ensure default cash supplier always exists. */
    fun ensureCashSupplier() {
        if (suppliers.none { it.name == "مورد نقدي" }) {
            suppliers.add(0, Party("s0", "مورد نقدي", "", "", PartyKind.SUPPLIER))
            persist()
        }
    }

    fun loadFromDisk() {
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
        ensureCashCustomer()
        ensureCashSupplier()
        val maxCust = customers.mapNotNull { it.id.removePrefix("c").toIntOrNull() }.maxOrNull() ?: 0
        val maxSupp = suppliers.mapNotNull { it.id.removePrefix("s").toIntOrNull() }.maxOrNull() ?: 0
        nextId.set(maxOf(maxCust, maxSupp, nextId.get() - 1) + 1)
    }

    /** Merge remote records using updatedAt timestamps to resolve conflicts */
    fun mergeRemote(remote: List<Party>) {
        val localCustMap = customers.associateBy { it.id }.toMutableMap()
        val localSuppMap = suppliers.associateBy { it.id }.toMutableMap()
        val remoteIds = remote.map { it.id }.toSet()
        for (item in remote) {
            val map = if (item.type == PartyKind.CUSTOMER) localCustMap else localSuppMap
            val local = map[item.id]
            if (local == null || item.updatedAt >= local.updatedAt) {
                map[item.id] = item
            }
        }
        // Remove local records deleted on remote (zombie prevention)
        val recentThreshold = System.currentTimeMillis() - 600_000L
        localCustMap.keys.toList().forEach { id ->
            if (id !in remoteIds && id != "c0") { // never delete cash customer
                val local = localCustMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localCustMap.remove(id)
                }
            }
        }
        localSuppMap.keys.toList().forEach { id ->
            if (id !in remoteIds) {
                val local = localSuppMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localSuppMap.remove(id)
                }
            }
        }
        customers.clear()
        customers.addAll(localCustMap.values)
        suppliers.clear()
        suppliers.addAll(localSuppMap.values)
        // Ensure cash customer/supplier exists
        ensureCashCustomer()
        ensureCashSupplier()
        val maxCust = customers.mapNotNull { it.id.removePrefix("c").toIntOrNull() }.maxOrNull() ?: 0
        val maxSupp = suppliers.mapNotNull { it.id.removePrefix("s").toIntOrNull() }.maxOrNull() ?: 0
        nextId.set(maxOf(maxCust, maxSupp, nextId.get() - 1) + 1)
        persist()
    }

    val customers = mutableStateListOf<Party>()

    val suppliers = mutableStateListOf<Party>()

    fun addCustomer(name: String, phone: String, address: String, creditLimit: java.math.BigDecimal = java.math.BigDecimal.ZERO): Party {
        val p = Party("c${nextId.getAndIncrement()}", name, phone, address, PartyKind.CUSTOMER, creditLimit)
        customers.add(p)
        persist()
        SupabaseSyncService.upsertParty(p)
        return p
    }

    fun addSupplier(name: String, phone: String, address: String): Party {
        val p = Party("s${nextId.getAndIncrement()}", name, phone, address, PartyKind.SUPPLIER)
        suppliers.add(p)
        persist()
        SupabaseSyncService.upsertParty(p)
        return p
    }

    fun updateCustomer(id: String, name: String, phone: String, address: String, creditLimit: java.math.BigDecimal = java.math.BigDecimal.ZERO) {
        val idx = customers.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldName = customers[idx].name
            customers[idx] = customers[idx].copy(name = name, phone = phone, address = address, creditLimit = creditLimit, updatedAt = System.currentTimeMillis())
            persist()
            SupabaseSyncService.upsertParty(customers[idx])
            if (oldName != name) {
                renamePartyInTransactions(oldName, name)
            }
        }
    }

    fun updateSupplier(id: String, name: String, phone: String, address: String) {
        val idx = suppliers.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldName = suppliers[idx].name
            suppliers[idx] = suppliers[idx].copy(name = name, phone = phone, address = address, updatedAt = System.currentTimeMillis())
            persist()
            SupabaseSyncService.upsertParty(suppliers[idx])
            if (oldName != name) {
                renamePartyInTransactions(oldName, name)
            }
        }
    }

    private fun renamePartyInTransactions(oldName: String, newName: String) {
        val now = System.currentTimeMillis()
        Snapshot.withMutableSnapshot {
            TransactionStore.transactions.forEachIndexed { i, tx ->
                if (tx.party == oldName) {
                    val updated = tx.copy(party = newName, updatedAt = now)
                    TransactionStore.transactions[i] = updated
                    SupabaseSyncService.upsertTransaction(updated)
                }
            }
            PaymentStore.payments.forEachIndexed { i, p ->
                if (p.partyName == oldName) {
                    val updated = p.copy(partyName = newName, updatedAt = now)
                    PaymentStore.payments[i] = updated
                    SupabaseSyncService.upsertPayment(updated)
                }
            }
        }
        TransactionStore.persist()
        PaymentStore.persist()
    }

    fun removeCustomer(id: String): Boolean {
        if (id == "c0") return false
        val customer = customers.firstOrNull { it.id == id } ?: return false
        val hasTransactions = TransactionStore.transactions.any { it.party == customer.name }
        val hasPayments = PaymentStore.payments.any { it.partyName == customer.name }
        if (hasTransactions || hasPayments) return false
        customers.removeAll { it.id == id }
        persist()
        SupabaseSyncService.deleteParty(id)
        return true
    }

    fun removeSupplier(id: String): Boolean {
        val supplier = suppliers.firstOrNull { it.id == id } ?: return false
        val hasTransactions = TransactionStore.transactions.any { it.party == supplier.name }
        val hasPayments = PaymentStore.payments.any { it.partyName == supplier.name }
        if (hasTransactions || hasPayments) return false
        suppliers.removeAll { it.id == id }
        persist()
        SupabaseSyncService.deleteParty(id)
        return true
    }
}
