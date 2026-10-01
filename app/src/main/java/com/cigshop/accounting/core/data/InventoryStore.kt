package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import java.math.BigDecimal
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.feature.settings.SettingsStore
import java.util.concurrent.atomic.AtomicInteger

data class ProductItem(
    val id: String,
    val name: String,
    val sku: String,
    val mode: String,
    val stock: Int,
    val stockUnit: String,
    val price: BigDecimal,
    val priceUnit: String,
    val isLow: Boolean,
    val costPrice: BigDecimal? = BigDecimal.ZERO,
    val category: String? = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val offerEnabled: Boolean = false,
    val offerBuyQty: Int = 0,
    val offerGetQty: Int = 0,
    val imagePath: String = "",   // local file path
    val imageUrl: String = "",    // Supabase Storage public URL
    val extraBarcodes: List<String> = emptyList()  // up to 2 additional barcodes
){
    val safeCostPrice: BigDecimal get() = costPrice ?: BigDecimal.ZERO
    val safeCategory: String get() = category ?: ""
    val offerDescription: String get() = if (offerEnabled && offerBuyQty > 0 && offerGetQty > 0)
        "اشتر $offerBuyQty واحصل على $offerGetQty مجاناً" else ""
    val allBarcodes: List<String> get() = buildList {
        if (sku.isNotBlank()) add(sku)
        addAll(extraBarcodes.filter { it.isNotBlank() })
    }
}

object InventoryStore {
    private val nextId = AtomicInteger(20)
    private const val STORE_KEY = "inventory"
    @Deprecated("Use SettingsStore.lowStockThreshold instead")
    const val LOW_STOCK_THRESHOLD = 10

    private val threshold: Int get() = SettingsStore.lowStockThreshold

    fun persist() {
        StorePersistence.save(STORE_KEY, products.toList())
        if (products.isNotEmpty()) {
            StorePersistence.save("${STORE_KEY}_backup", products.toList())
        }
        android.util.Log.d("InventoryStore", "persist: saved ${products.size} products")
    }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<ProductItem>>(STORE_KEY)
        android.util.Log.d("InventoryStore", "loadFromDisk: loaded ${saved?.size ?: "null"} products")
        if (saved != null && saved.isNotEmpty()) {
            products.clear()
            products.addAll(saved)
            nextId.set((products.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        } else if (saved != null && saved.isEmpty()) {
            // File existed but was empty — try backup
            val backup = StorePersistence.load<List<ProductItem>>("${STORE_KEY}_backup")
            if (backup != null && backup.isNotEmpty()) {
                android.util.Log.w("InventoryStore", "loadFromDisk: main empty, restoring ${backup.size} from backup")
                products.clear()
                products.addAll(backup)
                nextId.set((products.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
                persist() // re-save main file
            }
        }
        migrateKiloStockToGrams()
    }

    /** One-time migration: convert kilo product stock from kg to grams */
    private fun migrateKiloStockToGrams() {
        val migrated = StorePersistence.load<Boolean>("kilo_to_grams_migrated") ?: false
        if (migrated) return
        var changed = false
        products.forEachIndexed { idx, p ->
            if (p.mode == "كيلو" && p.stock < 1000) {
                products[idx] = p.copy(stock = p.stock * 1000, updatedAt = System.currentTimeMillis())
                changed = true
            }
        }
        if (changed) persist()
        StorePersistence.save("kilo_to_grams_migrated", true)
        android.util.Log.d("InventoryStore", "migrateKiloStockToGrams: done, changed=$changed")
    }

    /** Merge remote records using timestamp-based last-write-wins */
    fun mergeRemote(remote: List<ProductItem>) {
        val localMap = products.associateBy { it.id }.toMutableMap()
        val remoteMap = remote.associateBy { it.id }
        for ((id, remoteItem) in remoteMap) {
            val localItem = localMap[id]
            if (localItem == null || remoteItem.updatedAt >= localItem.updatedAt) {
                localMap[id] = remoteItem
            }
        }
        // Remove local records deleted on remote (zombie prevention)
        val recentThreshold = System.currentTimeMillis() - 600_000L
        localMap.keys.toList().forEach { id ->
            if (id !in remoteMap) {
                val local = localMap[id]
                if (local != null && local.updatedAt < recentThreshold) {
                    localMap.remove(id)
                }
            }
        }
        products.clear()
        products.addAll(localMap.values)
        nextId.set((products.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1)
        persist()
    }

    val products = mutableStateListOf<ProductItem>()

    fun findByBarcode(barcode: String): ProductItem? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        return products.find { p ->
            p.allBarcodes.any { it.trim().trimStart('0') == normalized }
        }
    }

    fun isBarcodeUsed(barcode: String, excludeProductId: String? = null): ProductItem? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        return products.find { p ->
            p.id != excludeProductId &&
            p.allBarcodes.any { it.trim().trimStart('0') == normalized }
        }
    }

    fun add(name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "", extraBarcodes: List<String> = emptyList()): ProductItem {
        val p = ProductItem(
            id = nextId.getAndIncrement().toString(), name = name, sku = sku, mode = mode,
            stock = qty, stockUnit = mode,
            price = price, priceUnit = "/$mode",
            isLow = qty < threshold,
            costPrice = costPrice,
            category = category,
            updatedAt = System.currentTimeMillis(),
            offerEnabled = offerEnabled,
            offerBuyQty = offerBuyQty,
            offerGetQty = offerGetQty,
            imagePath = imagePath,
            extraBarcodes = extraBarcodes.filter { it.isNotBlank() }.take(2)
        )
        products.add(p)
        persist()
        SupabaseSyncService.upsertProduct(p)
        return p
    }

    fun update(id: String, name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "", extraBarcodes: List<String>? = null) {
        val idx = products.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val oldName = products[idx].name
            products[idx] = products[idx].copy(
                name = name, sku = sku, mode = mode,
                stock = qty, stockUnit = mode,
                price = price, priceUnit = "/$mode",
                isLow = qty < threshold,
                costPrice = costPrice,
                category = category,
                updatedAt = System.currentTimeMillis(),
                offerEnabled = offerEnabled,
                offerBuyQty = offerBuyQty,
                offerGetQty = offerGetQty,
                imagePath = imagePath,
                extraBarcodes = (extraBarcodes ?: products[idx].extraBarcodes).filter { it.isNotBlank() }.take(2)
            )
            persist()
            SupabaseSyncService.upsertProduct(products[idx])
            if (oldName != name) {
                renameProductInTransactions(id, name)
            }
        }
    }

    private fun renameProductInTransactions(productId: String, newName: String) {
        val now = System.currentTimeMillis()
        var changed = false
        Snapshot.withMutableSnapshot {
            TransactionStore.transactions.forEachIndexed { i, tx ->
                val lines = tx.safeLineItems
                if (lines.any { it.productId == productId }) {
                    val updatedLines = lines.map { li ->
                        if (li.productId == productId) li.copy(productName = newName) else li
                    }
                    val updated = tx.copy(lineItems = updatedLines, updatedAt = now)
                    TransactionStore.transactions[i] = updated
                    SupabaseSyncService.upsertTransaction(updated)
                    changed = true
                }
            }
        }
        if (changed) TransactionStore.persist()
    }

    fun remove(id: String): Boolean {
        val hasTransactions = TransactionStore.transactions.any { tx ->
            tx.safeLineItems.any { it.productId == id }
        }
        if (hasTransactions) return false
        val product = products.firstOrNull { it.id == id }
        if (product != null && !product.imagePath.isNullOrBlank()) {
            try { java.io.File(product.imagePath).delete() } catch (_: Exception) {}
        }
        val removed = products.removeAll { it.id == id }
        if (removed) { persist(); SupabaseSyncService.deleteProduct(id) }
        return removed
    }

    /** Update only the local imagePath without triggering cloud sync */
    fun updateImagePath(id: String, newPath: String) {
        val idx = products.indexOfFirst { it.id == id }
        if (idx >= 0) {
            products[idx] = products[idx].copy(imagePath = newPath)
            persist()
        }
    }

    fun adjustStock(productId: String, delta: Int) {
        val idx = products.indexOfFirst { it.id == productId }
        if (idx >= 0) {
            val p = products[idx]
            val newStock = (p.stock + delta).coerceAtLeast(0)
            products[idx] = p.copy(stock = newStock, isLow = newStock < threshold, updatedAt = System.currentTimeMillis())
            persist()
            SupabaseSyncService.upsertProduct(products[idx])
        }
    }

    fun lowStockProducts(): List<ProductItem> =
        products.filter { it.isLow }

    fun updateCostPrice(productId: String, newCostPrice: BigDecimal, purchasedQty: Int = 1) {
        val idx = products.indexOfFirst { it.id == productId }
        if (idx >= 0) {
            val p = products[idx]
            val oldCost = p.safeCostPrice
            val oldStock = (p.stock - purchasedQty).coerceAtLeast(0)
            val totalQty = oldStock + purchasedQty
            val weightedCost = if (totalQty > 0) {
                (oldCost.multiply(BigDecimal(oldStock)) + newCostPrice.multiply(BigDecimal(purchasedQty)))
                    .divide(BigDecimal(totalQty), 2, java.math.RoundingMode.HALF_UP)
            } else newCostPrice
            products[idx] = products[idx].copy(costPrice = weightedCost, updatedAt = System.currentTimeMillis())
            persist()
            SupabaseSyncService.upsertProduct(products[idx])
        }
    }

    fun renameCategoryInProducts(oldCategory: String, newCategory: String) {
        val now = System.currentTimeMillis()
        var changed = false
        products.forEachIndexed { i, p ->
            if (p.safeCategory == oldCategory) {
                val updated = p.copy(category = newCategory, updatedAt = now)
                products[i] = updated
                SupabaseSyncService.upsertProduct(updated)
                changed = true
            }
        }
        if (changed) persist()
    }

    fun renameUnitInProducts(oldUnit: String, newUnit: String) {
        val now = System.currentTimeMillis()
        var changed = false
        products.forEachIndexed { i, p ->
            if (p.mode == oldUnit) {
                val updated = p.copy(
                    mode = newUnit,
                    stockUnit = newUnit,
                    priceUnit = "/$newUnit",
                    updatedAt = now
                )
                products[i] = updated
                SupabaseSyncService.upsertProduct(updated)
                changed = true
            }
        }
        if (changed) persist()
    }
}
