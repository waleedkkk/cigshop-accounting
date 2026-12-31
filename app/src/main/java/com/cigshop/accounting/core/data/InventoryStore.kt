package com.cigshop.accounting.core.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import com.cigshop.accounting.core.db.EntityMappers.toDomain
import com.cigshop.accounting.core.db.EntityMappers.toEntity
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.DeltaMergeHelper
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal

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
    val extraBarcodes: List<String> = emptyList(),  // up to 2 additional barcodes
    val deletedAt: Long? = null,
    val packUnitName: String = "",
    val packSize: Int = 1,
    val packPrice: BigDecimal? = BigDecimal.ZERO,
    val packBarcode: String = ""
) {
    val safeCostPrice: BigDecimal get() = costPrice ?: BigDecimal.ZERO
    val safeCategory: String get() = category ?: ""
    @Suppress("USELESS_ELVIS")
    val safePackUnitName: String get() = packUnitName ?: ""
    @Suppress("USELESS_ELVIS")
    val safePackBarcode: String get() = packBarcode ?: ""
    val safePackSize: Int get() = if (packSize > 0) packSize else 1
    val safePackPrice: BigDecimal get() = packPrice ?: BigDecimal.ZERO
    val hasBulkUnit: Boolean get() = safePackUnitName.isNotBlank() && safePackSize > 1
    val effectivePackPrice: BigDecimal
        get() = UnitConversionHelper.effectivePackPrice(price, safePackSize, packPrice)
    val offerDescription: String get() = if (offerEnabled && offerBuyQty > 0 && offerGetQty > 0)
        "اشتر $offerBuyQty واحصل على $offerGetQty مجاناً" else ""
    val allBarcodes: List<String> get() = buildList {
        if (sku.isNotBlank()) add(sku)
        if (safePackBarcode.isNotBlank()) add(safePackBarcode)
        addAll(extraBarcodes.filter { it.isNotBlank() })
    }
}

object InventoryStore {
    private const val STORE_KEY = "inventory"
    const val TABLE_NAME = "products"
    @Deprecated("Use SettingsStore.lowStockThreshold instead")
    const val LOW_STOCK_THRESHOLD = 10

    private val threshold: Int get() = SettingsStore.lowStockThreshold

    fun persist() {
        if (LocalDatabaseManager.isInitialized) {
            val snapshot = products.toList()
            LocalDatabaseManager.runWriteAsync { db ->
                db.productDao().upsertAll(snapshot.map { it.toEntity() })
            }
        } else {
            StorePersistence.save(STORE_KEY, products.toList())
            if (products.isNotEmpty()) {
                StorePersistence.save("${STORE_KEY}_backup", products.toList())
            }
        }
        android.util.Log.d("InventoryStore", "persist: saved ${products.size} products")
    }

    private fun persistSingle(p: ProductItem, enqueue: Boolean = true) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.productDao().upsert(p.toEntity())
            }
            if (enqueue) {
                LocalDatabaseManager.enqueueOutbox(TABLE_NAME, p.id, "UPSERT", p.updatedAt)
            }
        } else {
            StorePersistence.save(STORE_KEY, products.toList())
        }
    }

    private fun persistSoftDelete(id: String, now: Long) {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.runWriteAsync { db ->
                db.productDao().softDelete(id, now, now)
            }
            LocalDatabaseManager.enqueueOutbox(TABLE_NAME, id, "DELETE", now)
        } else {
            StorePersistence.save(STORE_KEY, products.toList())
        }
    }

    fun loadFromDisk() {
        if (LocalDatabaseManager.isInitialized) {
            LocalDatabaseManager.flushBlocking()
            val loaded = LocalDatabaseManager.db!!.productDao().getActiveAll().map { it.toDomain() }
            products.clear()
            products.addAll(loaded)
        } else {
            val saved = StorePersistence.load<List<ProductItem>>(STORE_KEY)
            if (saved != null && saved.isNotEmpty()) {
                products.clear()
                products.addAll(saved)
            } else if (saved != null && saved.isEmpty()) {
                val backup = StorePersistence.load<List<ProductItem>>("${STORE_KEY}_backup")
                if (backup != null && backup.isNotEmpty()) {
                    products.clear()
                    products.addAll(backup)
                    persist()
                }
            }
        }
        migrateKiloStockToGrams()
    }

    /** One-time migration: convert kilo product stock from kg to grams */
    private fun migrateKiloStockToGrams() {
        val migrated = StorePersistence.load<Boolean>("kilo_to_grams_migrated") ?: false
        if (migrated) return
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<ProductItem>()
        products.forEachIndexed { idx, p ->
            if (p.mode == "كيلو" && p.stock < 1000) {
                val updated = p.copy(stock = p.stock * 1000, updatedAt = now)
                products[idx] = updated
                updatedItems.add(updated)
            }
        }
        updatedItems.forEach { persistSingle(it, enqueue = true) }
        StorePersistence.save("kilo_to_grams_migrated", true)
    }

    fun mergeRemote(remote: List<ProductItem>) {
        mergeRemoteDelta(remote, isFullPull = true)
    }

    fun mergeRemoteDelta(remote: List<ProductItem>, isFullPull: Boolean) {
        val merged = DeltaMergeHelper.merge(
            local = products.toList(),
            remote = remote,
            isFullPull = isFullPull,
            idOf = { it.id },
            updatedAtOf = { it.updatedAt },
            deletedAtOf = { it.deletedAt }
        )
        products.clear()
        products.addAll(merged.activeItems)
        if (LocalDatabaseManager.isInitialized) {
            val upserts = merged.upserted
            val deletes = merged.deletedIds
            val now = System.currentTimeMillis()
            LocalDatabaseManager.runWriteAsync { db ->
                if (upserts.isNotEmpty()) db.productDao().upsertAll(upserts.map { it.toEntity() })
                deletes.forEach { id -> db.productDao().softDelete(id, now, now) }
            }
        } else {
            StorePersistence.save(STORE_KEY, products.toList())
        }
    }

    val products = mutableStateListOf<ProductItem>()

    fun findByBarcode(barcode: String): ProductItem? = findByBarcodeWithUnit(barcode)?.first

    /**
     * Resolves a barcode to (ProductItem, isBulkBarcode).
     * Checks packBarcode first so scanning a carton barcode adds a carton automatically.
     */
    fun findByBarcodeWithUnit(barcode: String): Pair<ProductItem, Boolean>? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        products.find { p ->
            p.hasBulkUnit && p.safePackBarcode.trim().trimStart('0') == normalized
        }?.let { return it to true }
        products.find { p ->
            val skuMatch = p.sku.isNotBlank() && p.sku.trim().trimStart('0') == normalized
            val extraMatch = p.extraBarcodes.any { it.isNotBlank() && it.trim().trimStart('0') == normalized }
            skuMatch || extraMatch
        }?.let { return it to false }
        return null
    }

    fun isBarcodeUsed(barcode: String, excludeProductId: String? = null): ProductItem? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        return products.find { p ->
            p.id != excludeProductId &&
            p.allBarcodes.any { it.trim().trimStart('0') == normalized }
        }
    }

    fun add(
        name: String,
        sku: String,
        mode: String,
        qty: Int,
        price: BigDecimal,
        category: String = "",
        costPrice: BigDecimal = BigDecimal.ZERO,
        offerEnabled: Boolean = false,
        offerBuyQty: Int = 0,
        offerGetQty: Int = 0,
        imagePath: String = "",
        extraBarcodes: List<String> = emptyList(),
        packUnitName: String = "",
        packSize: Int = 1,
        packPrice: BigDecimal = BigDecimal.ZERO,
        packBarcode: String = ""
    ): ProductItem {
        val safePackName = packUnitName.trim()
        val safePackSz = if (safePackName.isNotEmpty() && packSize > 1) packSize else 1
        val p = ProductItem(
            id = IdGenerator.newId(),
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
            extraBarcodes = extraBarcodes.filter { it.isNotBlank() }.take(2),
            packUnitName = if (safePackSz > 1) safePackName else "",
            packSize = safePackSz,
            packPrice = if (safePackSz > 1) packPrice else BigDecimal.ZERO,
            packBarcode = if (safePackSz > 1) packBarcode.trim() else ""
        )
        products.add(p)
        persistSingle(p)
        SupabaseSyncService.upsertProduct(p)
        return p
    }

    fun update(
        id: String,
        name: String,
        sku: String,
        mode: String,
        qty: Int,
        price: BigDecimal,
        category: String = "",
        costPrice: BigDecimal = BigDecimal.ZERO,
        offerEnabled: Boolean = false,
        offerBuyQty: Int = 0,
        offerGetQty: Int = 0,
        imagePath: String = "",
        extraBarcodes: List<String>? = null,
        packUnitName: String? = null,
        packSize: Int? = null,
        packPrice: BigDecimal? = null,
        packBarcode: String? = null
    ) {
        val idx = products.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val current = products[idx]
            val oldName = current.name
            val resolvedPackName = (packUnitName ?: current.safePackUnitName).trim()
            val resolvedPackSz = packSize ?: current.safePackSize
            val safePackSz = if (resolvedPackName.isNotEmpty() && resolvedPackSz > 1) resolvedPackSz else 1
            val updated = current.copy(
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
                extraBarcodes = (extraBarcodes ?: current.extraBarcodes).filter { it.isNotBlank() }.take(2),
                packUnitName = if (safePackSz > 1) resolvedPackName else "",
                packSize = safePackSz,
                packPrice = if (safePackSz > 1) (packPrice ?: current.safePackPrice) else BigDecimal.ZERO,
                packBarcode = if (safePackSz > 1) (packBarcode ?: current.safePackBarcode).trim() else ""
            )
            products[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertProduct(updated)
            if (oldName != name) {
                renameProductInTransactions(id, name)
            }
        }
    }

    private fun renameProductInTransactions(productId: String, newName: String) {
        val now = System.currentTimeMillis()
        val updatedTxs = mutableListOf<TxItem>()
        Snapshot.withMutableSnapshot {
            TransactionStore.transactions.forEachIndexed { i, tx ->
                val lines = tx.safeLineItems
                if (lines.any { it.productId == productId }) {
                    val updatedLines = lines.map { li ->
                        if (li.productId == productId) li.copy(productName = newName) else li
                    }
                    val updated = tx.copy(lineItems = updatedLines, updatedAt = now)
                    TransactionStore.transactions[i] = updated
                    updatedTxs.add(updated)
                }
            }
        }
        updatedTxs.forEach {
            SupabaseSyncService.upsertTransaction(it)
            if (LocalDatabaseManager.isInitialized) {
                LocalDatabaseManager.enqueueOutbox(TransactionStore.TABLE_NAME, it.id, "UPSERT", it.updatedAt)
            }
        }
        if (updatedTxs.isNotEmpty()) {
            if (LocalDatabaseManager.isInitialized) {
                LocalDatabaseManager.runWriteAsync { db ->
                    db.transactionDao().upsertAll(updatedTxs.map { it.toEntity() })
                }
            } else {
                TransactionStore.persist()
            }
        }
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
        if (removed) {
            val now = System.currentTimeMillis()
            persistSoftDelete(id, now)
            SupabaseSyncService.deleteProduct(id, now)
        }
        return removed
    }

    /** Update only the local imagePath without triggering cloud sync */
    fun updateImagePath(id: String, newPath: String) {
        val idx = products.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val updated = products[idx].copy(imagePath = newPath)
            products[idx] = updated
            persistSingle(updated, enqueue = false)
        }
    }

    fun adjustStock(productId: String, delta: Int) {
        val idx = products.indexOfFirst { it.id == productId }
        if (idx >= 0) {
            val p = products[idx]
            val newStock = (p.stock + delta).coerceAtLeast(0)
            val updated = p.copy(stock = newStock, isLow = newStock < threshold, updatedAt = System.currentTimeMillis())
            products[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertProduct(updated)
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
            val updated = p.copy(costPrice = weightedCost, updatedAt = System.currentTimeMillis())
            products[idx] = updated
            persistSingle(updated)
            SupabaseSyncService.upsertProduct(updated)
        }
    }

    fun renameCategoryInProducts(oldCategory: String, newCategory: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<ProductItem>()
        products.forEachIndexed { i, p ->
            if (p.safeCategory == oldCategory) {
                val updated = p.copy(category = newCategory, updatedAt = now)
                products[i] = updated
                updatedItems.add(updated)
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertProduct(it)
        }
    }

    fun renameUnitInProducts(oldUnit: String, newUnit: String) {
        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<ProductItem>()
        products.forEachIndexed { i, p ->
            if (p.mode == oldUnit) {
                val updated = p.copy(
                    mode = newUnit,
                    stockUnit = newUnit,
                    priceUnit = "/$newUnit",
                    updatedAt = now
                )
                products[i] = updated
                updatedItems.add(updated)
            }
        }
        updatedItems.forEach {
            persistSingle(it)
            SupabaseSyncService.upsertProduct(it)
        }
    }
}
