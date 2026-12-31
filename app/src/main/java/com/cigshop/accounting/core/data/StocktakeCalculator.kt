package com.cigshop.accounting.core.data

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

data class StockAdjustmentItem(
    val id: String,
    val date: String,
    val productId: String,
    val productName: String,
    val reason: String = "جرد",
    val quantityDelta: Int = 0,
    val unitCost: BigDecimal = BigDecimal.ZERO,
    val totalLossValue: BigDecimal = BigDecimal.ZERO,
    val notes: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val shiftId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    @Suppress("USELESS_ELVIS")
    val safeCreatedByUid: String get() = createdByUid ?: ""
    @Suppress("USELESS_ELVIS")
    val safeCreatedByName: String get() = createdByName ?: ""
    @Suppress("USELESS_ELVIS")
    val safeUnitCost: BigDecimal get() = unitCost ?: BigDecimal.ZERO
    @Suppress("USELESS_ELVIS")
    val safeTotalLossValue: BigDecimal get() = totalLossValue ?: BigDecimal.ZERO
}

data class StocktakeLine(
    val product: ProductItem,
    val systemStock: Int,
    val countedStock: Int,
    val variance: Int,
    val financialImpact: BigDecimal
)

data class StocktakeSummary(
    val countedProducts: Int,
    val matchedCount: Int,
    val surplusCount: Int,
    val shortageCount: Int,
    val totalSurplusValue: BigDecimal,
    val totalShortageValue: BigDecimal,
    val netVarianceValue: BigDecimal
)

/**
 * Pure JVM helper for barcode stocktaking variances and damaged/loss financial valuation.
 */
object StocktakeCalculator {

    fun calculateImpact(delta: Int, unitCost: BigDecimal, isKilo: Boolean): BigDecimal {
        if (delta == 0 || unitCost <= BigDecimal.ZERO) return BigDecimal.ZERO
        val qty = BigDecimal(abs(delta))
        return if (isKilo) {
            unitCost.multiply(qty).divide(BigDecimal(1000), 2, RoundingMode.HALF_UP)
        } else {
            unitCost.multiply(qty).setScale(2, RoundingMode.HALF_UP)
        }
    }

    fun calculateLossValue(delta: Int, unitCost: BigDecimal, isKilo: Boolean): BigDecimal =
        if (delta < 0) calculateImpact(delta, unitCost, isKilo) else BigDecimal.ZERO

    fun evaluateSession(
        products: List<ProductItem>,
        countedMap: Map<String, Int>
    ): Pair<List<StocktakeLine>, StocktakeSummary> {
        val lines = mutableListOf<StocktakeLine>()
        var matched = 0
        var surplusCount = 0
        var shortageCount = 0
        var surplusValue = BigDecimal.ZERO
        var shortageValue = BigDecimal.ZERO

        for (product in products) {
            val counted = countedMap[product.id] ?: continue
            val variance = counted - product.stock
            val impact = calculateImpact(variance, product.safeCostPrice, product.mode == "كيلو")
            val signedImpact = when {
                variance > 0 -> {
                    surplusCount++
                    surplusValue += impact
                    impact
                }
                variance < 0 -> {
                    shortageCount++
                    shortageValue += impact
                    impact.negate()
                }
                else -> {
                    matched++
                    BigDecimal.ZERO
                }
            }
            lines.add(
                StocktakeLine(
                    product = product,
                    systemStock = product.stock,
                    countedStock = counted,
                    variance = variance,
                    financialImpact = signedImpact
                )
            )
        }

        val summary = StocktakeSummary(
            countedProducts = lines.size,
            matchedCount = matched,
            surplusCount = surplusCount,
            shortageCount = shortageCount,
            totalSurplusValue = surplusValue,
            totalShortageValue = shortageValue,
            netVarianceValue = surplusValue - shortageValue
        )
        return lines to summary
    }

    fun totalDamagedAndShortageLoss(adjustments: List<StockAdjustmentItem>): BigDecimal =
        adjustments
            .filter { it.deletedAt == null && it.quantityDelta < 0 }
            .fold(BigDecimal.ZERO) { acc, adj -> acc + adj.safeTotalLossValue }
}
