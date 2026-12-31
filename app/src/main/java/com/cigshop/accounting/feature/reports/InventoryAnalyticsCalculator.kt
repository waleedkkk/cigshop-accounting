package com.cigshop.accounting.feature.reports

import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

data class ProductProfitRow(
    val productId: String,
    val productName: String,
    val unitsSold: BigDecimal,
    val unitLabel: String,
    val revenue: BigDecimal,
    val cogs: BigDecimal,
    val grossProfit: BigDecimal,
    val marginPercent: BigDecimal
)

data class DeadStockRow(
    val productId: String,
    val productName: String,
    val stock: Int,
    val stockUnit: String,
    val stockCostValue: BigDecimal,
    val daysSinceLastSale: Long?, // null = never sold
    val lastSaleDate: String
)

data class ReorderSuggestion(
    val productId: String,
    val productName: String,
    val currentStock: Int,
    val stockUnit: String,
    val avgDailySales: BigDecimal,
    val daysOfCover: Long?, // null = no sales velocity
    val suggestedQty: Int,
    val estimatedCost: BigDecimal,
    val urgency: String // "CRITICAL" | "SOON"
)

data class SmartAnalyticsSnapshot(
    val profitability: List<ProductProfitRow>,
    val deadStock: List<DeadStockRow>,
    val totalDeadStockCapital: BigDecimal,
    val reorderSuggestions: List<ReorderSuggestion>,
    val totalReorderCost: BigDecimal
)

/**
 * Pure JVM offline analytics engine for per-product profitability,
 * dead-stock capital detection, and smart reorder suggestions.
 */
object InventoryAnalyticsCalculator {
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    private fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun parseDateMillis(dateStr: String?): Long? {
        val s = dateStr?.trim().orEmpty()
        if (s.isBlank()) return null
        val patterns = listOf("dd/MM/yyyy", "yyyy-MM-dd")
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(s) ?: continue
                return startOfDay(parsed.time)
            } catch (_: Exception) {
                // try next
            }
        }
        return null
    }

    private fun lineCogs(costPerBaseUnit: BigDecimal, rawQty: Int, isKilo: Boolean): BigDecimal {
        if (costPerBaseUnit <= BigDecimal.ZERO || rawQty <= 0) return BigDecimal.ZERO
        val qtyBd = BigDecimal(rawQty)
        return if (isKilo) {
            costPerBaseUnit.multiply(qtyBd).divide(BigDecimal(1000), 2, RoundingMode.HALF_UP)
        } else {
            costPerBaseUnit.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP)
        }
    }

    fun compute(
        products: List<ProductItem>,
        transactions: List<TxItem>,
        windowDays: Int = 30,
        deadStockDays: Int = 30,
        leadTimeDays: Int = 7,
        targetCoverDays: Int = 14,
        lowStockThreshold: Int = 10,
        nowMillis: Long = System.currentTimeMillis()
    ): SmartAnalyticsSnapshot {
        val activeProducts = products.filter { it.deletedAt == null }
        val productMap = activeProducts.associateBy { it.id }
        val nowStart = startOfDay(nowMillis)
        val safeWindow = windowDays.coerceAtLeast(1)

        val soldQtyMap = mutableMapOf<String, BigDecimal>()
        val revenueMap = mutableMapOf<String, BigDecimal>()
        val cogsMap = mutableMapOf<String, BigDecimal>()
        val lastSaleMsMap = mutableMapOf<String, Long>()
        val lastSaleStrMap = mutableMapOf<String, String>()
        val windowSoldUnitsMap = mutableMapOf<String, BigDecimal>()

        for (tx in transactions) {
            if (tx.deletedAt != null || tx.type != "بيع") continue
            val txMs = parseDateMillis(tx.date)
            val daysAgo = txMs?.let { Math.round((nowStart - it).toDouble() / ONE_DAY_MS.toDouble()) }
            val inWindow = daysAgo == null || (daysAgo in 0L..safeWindow.toLong())

            for (li in tx.safeLineItems) {
                val product = productMap[li.productId]
                val isKilo = product?.mode == "كيلو"
                val unitCost = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale else product?.safeCostPrice ?: BigDecimal.ZERO
                val qtyDisplay = if (isKilo) {
                    BigDecimal(li.quantity).divide(BigDecimal(1000), 3, RoundingMode.HALF_UP)
                } else {
                    BigDecimal(li.quantity)
                }
                val itemCogs = lineCogs(unitCost, li.quantity, isKilo)

                soldQtyMap[li.productId] = (soldQtyMap[li.productId] ?: BigDecimal.ZERO) + qtyDisplay
                revenueMap[li.productId] = (revenueMap[li.productId] ?: BigDecimal.ZERO) + li.lineTotal
                cogsMap[li.productId] = (cogsMap[li.productId] ?: BigDecimal.ZERO) + itemCogs

                if (txMs != null) {
                    val prev = lastSaleMsMap[li.productId]
                    if (prev == null || txMs > prev) {
                        lastSaleMsMap[li.productId] = txMs
                        lastSaleStrMap[li.productId] = tx.date
                    }
                }
                if (inWindow) {
                    windowSoldUnitsMap[li.productId] = (windowSoldUnitsMap[li.productId] ?: BigDecimal.ZERO) + qtyDisplay
                }
            }
        }

        // 1. Profitability ranked by grossProfit descending
        val profitability = soldQtyMap.keys.map { pid ->
            val p = productMap[pid]
            val name = p?.name ?: transactions.asSequence()
                .flatMap { it.safeLineItems.asSequence() }
                .firstOrNull { it.productId == pid }?.productName ?: pid
            val rev = revenueMap[pid] ?: BigDecimal.ZERO
            val cogs = cogsMap[pid] ?: BigDecimal.ZERO
            val profit = rev - cogs
            val margin = if (rev > BigDecimal.ZERO) {
                profit.multiply(BigDecimal("100")).divide(rev, 1, RoundingMode.HALF_UP)
            } else {
                BigDecimal.ZERO
            }
            ProductProfitRow(
                productId = pid,
                productName = name,
                unitsSold = soldQtyMap[pid] ?: BigDecimal.ZERO,
                unitLabel = p?.stockUnit ?: "",
                revenue = rev,
                cogs = cogs,
                grossProfit = profit,
                marginPercent = margin
            )
        }.sortedByDescending { it.grossProfit }

        // 2. Dead stock: positive inventory with no sales in >= deadStockDays (or never sold)
        val deadStock = activeProducts.mapNotNull { p ->
            if (p.stock <= 0) return@mapNotNull null
            val lastMs = lastSaleMsMap[p.id]
            val daysSince = lastMs?.let { Math.round((nowStart - it).toDouble() / ONE_DAY_MS.toDouble()) }
            val isDead = daysSince == null || daysSince >= deadStockDays.toLong()
            if (!isDead) return@mapNotNull null
            val stockCost = if (p.mode == "كيلو") {
                p.safeCostPrice.multiply(BigDecimal(p.stock)).divide(BigDecimal(1000), 2, RoundingMode.HALF_UP)
            } else {
                p.safeCostPrice.multiply(BigDecimal(p.stock)).setScale(2, RoundingMode.HALF_UP)
            }
            DeadStockRow(
                productId = p.id,
                productName = p.name,
                stock = p.stock,
                stockUnit = p.stockUnit,
                stockCostValue = stockCost,
                daysSinceLastSale = daysSince,
                lastSaleDate = lastSaleStrMap[p.id] ?: ""
            )
        }.sortedByDescending { it.stockCostValue }

        val totalDeadCapital = deadStock.fold(BigDecimal.ZERO) { acc, r -> acc + r.stockCostValue }

        // 3. Smart reorder suggestions (skip kilo items or convert cleanly to whole units)
        val reorder = activeProducts.mapNotNull { p ->
            val soldWindow = windowSoldUnitsMap[p.id] ?: BigDecimal.ZERO
            val avgDaily = if (soldWindow > BigDecimal.ZERO) {
                soldWindow.divide(BigDecimal(safeWindow), 2, RoundingMode.HALF_UP)
            } else {
                BigDecimal.ZERO
            }
            val currentForCover = if (p.mode == "كيلو") {
                BigDecimal(p.stock).divide(BigDecimal(1000), 3, RoundingMode.HALF_UP)
            } else {
                BigDecimal(p.stock)
            }
            val daysCover = if (avgDaily > BigDecimal.ZERO) {
                currentForCover.divide(avgDaily, 1, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L)
            } else {
                null
            }
            val threshold = if (p.mode == "كيلو") lowStockThreshold * 1000 else lowStockThreshold
            val needsReorder = p.stock <= 0 || p.stock <= threshold || (daysCover != null && daysCover <= leadTimeDays.toLong())
            if (!needsReorder) return@mapNotNull null

            val targetQty = if (avgDaily > BigDecimal.ZERO) {
                val needed = avgDaily.multiply(BigDecimal(targetCoverDays)) - currentForCover
                ceil(needed.toDouble().coerceAtLeast(0.0)).toInt()
            } else {
                val baseline = if (p.mode == "كيلو") lowStockThreshold * 2 else (lowStockThreshold * 2).coerceAtLeast(10)
                val currentDisplay = if (p.mode == "كيلو") p.stock / 1000 else p.stock
                (baseline - currentDisplay).coerceAtLeast(1)
            }
            if (targetQty <= 0) return@mapNotNull null

            val estCost = p.safeCostPrice.multiply(BigDecimal(targetQty)).setScale(2, RoundingMode.HALF_UP)
            val urgency = if (p.stock <= 0 || (daysCover != null && daysCover <= 3L)) "CRITICAL" else "SOON"
            ReorderSuggestion(
                productId = p.id,
                productName = p.name,
                currentStock = p.stock,
                stockUnit = p.stockUnit,
                avgDailySales = avgDaily,
                daysOfCover = daysCover,
                suggestedQty = targetQty,
                estimatedCost = estCost,
                urgency = urgency
            )
        }.sortedWith(compareBy<ReorderSuggestion> { if (it.urgency == "CRITICAL") 0 else 1 }.thenBy { it.daysOfCover ?: Long.MAX_VALUE })

        val totalReorderCost = reorder.fold(BigDecimal.ZERO) { acc, r -> acc + r.estimatedCost }

        return SmartAnalyticsSnapshot(
            profitability = profitability,
            deadStock = deadStock,
            totalDeadStockCapital = totalDeadCapital,
            reorderSuggestions = reorder,
            totalReorderCost = totalReorderCost
        )
    }
}
