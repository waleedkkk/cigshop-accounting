package com.cigshop.accounting.core.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Pure JVM helper for base ↔ bulk unit conversion (e.g. علبة ↔ كروز/كرتونة),
 * kilo formatting, BOGO offer math, and collision-free line-item IDs.
 */
object UnitConversionHelper {

    fun formatKiloStock(grams: Int): String {
        val kg = grams / 1000.0
        return if (grams % 1000 == 0) {
            "${kg.toInt()} كيلو"
        } else {
            "${String.format(Locale.US, "%.2f", kg).trimEnd('0').trimEnd('.')} كيلو"
        }
    }

    fun formatStockWithBulk(
        stock: Int,
        mode: String,
        packUnitName: String,
        packSize: Int
    ): String {
        if (mode == "كيلو") return formatKiloStock(stock)
        val cleanPackName = packUnitName.trim()
        if (cleanPackName.isNotEmpty() && packSize > 1 && stock > 0) {
            val bulkCount = stock / packSize
            val remainder = stock % packSize
            return when {
                bulkCount > 0 && remainder > 0 -> "$bulkCount $cleanPackName و $remainder $mode"
                bulkCount > 0 -> "$bulkCount $cleanPackName"
                else -> "$remainder $mode"
            }
        }
        return "$stock $mode"
    }

    fun effectivePackPrice(
        unitPrice: BigDecimal,
        packSize: Int,
        packPrice: BigDecimal?
    ): BigDecimal {
        val safePack = packPrice ?: BigDecimal.ZERO
        return if (safePack > BigDecimal.ZERO) {
            safePack
        } else {
            unitPrice.multiply(BigDecimal(packSize.coerceAtLeast(1)))
        }
    }

    /**
     * Builds a [TxLineItem] for either base unit or bulk unit.
     * For kilo base products, [enteredQty] must already be in grams.
     * For bulk units, [enteredQty] is the number of bulk packs (e.g. cartons).
     */
    fun buildLineItem(
        product: ProductItem,
        enteredQty: Int,
        useBulkUnit: Boolean,
        isSale: Boolean,
        customUnitPrice: BigDecimal? = null
    ): TxLineItem {
        val safeEntered = enteredQty.coerceAtLeast(0)
        if (useBulkUnit && product.hasBulkUnit) {
            val multiplier = product.packSize
            val baseQty = safeEntered * multiplier
            val unitPrice = if (customUnitPrice != null && customUnitPrice > BigDecimal.ZERO) {
                customUnitPrice
            } else if (isSale) {
                product.effectivePackPrice
            } else {
                product.safeCostPrice.multiply(BigDecimal(multiplier))
            }
            val lineTotal = unitPrice.multiply(BigDecimal(safeEntered))
            return TxLineItem(
                productId = product.id,
                productName = product.name,
                quantity = baseQty,
                unitPrice = unitPrice,
                lineTotal = lineTotal,
                freeQty = 0,
                offerSaving = BigDecimal.ZERO,
                costAtSale = product.safeCostPrice,
                soldUnit = product.safePackUnitName,
                soldQty = safeEntered,
                unitMultiplier = multiplier
            )
        }

        val isKilo = product.mode == "كيلو"
        val unitPrice = if (customUnitPrice != null && customUnitPrice > BigDecimal.ZERO) {
            customUnitPrice
        } else if (isSale) {
            product.price
        } else {
            product.safeCostPrice
        }

        var freeQty = 0
        var offerSaving = BigDecimal.ZERO
        if (isSale && !isKilo && product.offerEnabled && product.offerBuyQty > 0 && product.offerGetQty > 0) {
            val groupSize = product.offerBuyQty + product.offerGetQty
            freeQty = (safeEntered / groupSize) * product.offerGetQty
            offerSaving = unitPrice.multiply(BigDecimal(freeQty))
        }

        val lineTotal = if (isKilo) {
            unitPrice.multiply(BigDecimal(safeEntered)).divide(BigDecimal(1000), 2, RoundingMode.HALF_UP)
        } else {
            unitPrice.multiply(BigDecimal((safeEntered - freeQty).coerceAtLeast(0)))
        }

        return TxLineItem(
            productId = product.id,
            productName = product.name,
            quantity = safeEntered,
            unitPrice = unitPrice,
            lineTotal = lineTotal,
            freeQty = freeQty,
            offerSaving = offerSaving,
            costAtSale = product.safeCostPrice,
            soldUnit = "",
            soldQty = safeEntered,
            unitMultiplier = 1
        )
    }

    /**
     * Converts a purchase line item's unit price into cost per base unit.
     */
    fun purchaseBaseCostPerUnit(li: TxLineItem): BigDecimal {
        val multiplier = li.safeUnitMultiplier
        return if (multiplier > 1) {
            li.unitPrice.divide(BigDecimal(multiplier), 2, RoundingMode.HALF_UP)
        } else {
            li.unitPrice
        }
    }

    fun formatLineItemQty(li: TxLineItem, product: ProductItem?): String {
        val multiplier = li.safeUnitMultiplier
        val soldUnit = li.safeSoldUnit
        if (multiplier > 1 && soldUnit.isNotBlank() && li.soldQty > 0) {
            val baseUnit = product?.mode.orEmpty()
            return if (baseUnit.isNotBlank()) {
                "${li.soldQty} $soldUnit (${li.quantity} $baseUnit)"
            } else {
                "${li.soldQty} $soldUnit (${li.quantity})"
            }
        }
        return if (product?.mode == "كيلو") {
            formatKiloStock(li.quantity)
        } else {
            "${li.quantity}"
        }
    }

    /**
     * Keeps legacy line-item IDs identical (`txId_productId`) while avoiding PK collisions
     * when the same invoice sells both bulk cartons and loose base units of the same product.
     */
    fun supabaseLineItemId(txId: String, li: TxLineItem): String {
        val multiplier = li.safeUnitMultiplier
        return if (multiplier > 1) "${txId}_${li.productId}_u$multiplier" else "${txId}_${li.productId}"
    }
}
