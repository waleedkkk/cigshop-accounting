package com.cigshop.accounting.feature.reports

import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.StocktakeCalculator
import com.cigshop.accounting.core.data.TxItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Locale

data class EmployeeSalesSummary(
    val name: String,
    val txCount: Int,
    val totalSales: BigDecimal,
    val collected: BigDecimal
)

data class ReportsSnapshot(
    val grossSales: BigDecimal,
    val customerReturnsTotal: BigDecimal,
    val supplierReturnsTotal: BigDecimal,
    val totalSales: BigDecimal,
    val grossPurchases: BigDecimal,
    val totalPurchases: BigDecimal,
    val totalExpenses: BigDecimal,
    val cogs: BigDecimal,
    val grossProfit: BigDecimal,
    val netProfit: BigDecimal,
    val totalSalesPaid: BigDecimal,
    val totalSalesDue: BigDecimal,
    val totalPurchasesPaid: BigDecimal,
    val totalPurchasesDue: BigDecimal,
    val paidExpenses: BigDecimal,
    val unpaidExpenses: BigDecimal,
    val expensesByCategory: List<Map.Entry<String, BigDecimal>>,
    val salesByParty: List<Map.Entry<String, BigDecimal>>,
    val purchasesByParty: List<Map.Entry<String, BigDecimal>>,
    val salesByEmployee: List<EmployeeSalesSummary>,
    val debtAging: List<Pair<String, BigDecimal>>,
    val topProducts: List<ProductItem>,
    val totalInventoryValue: BigDecimal,
    val totalInventoryRetail: BigDecimal,
    val lowStockCount: Int,
    val outOfStockCount: Int,
    val collectionRate: BigDecimal,
    val profitMargin: BigDecimal,
    val expenseRatio: BigDecimal,
    val damagedLossTotal: BigDecimal = BigDecimal.ZERO
)

object ReportsCalculator {
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    fun compute(
        transactions: List<TxItem>,
        expenses: List<ExpItem>,
        products: List<ProductItem>,
        customers: List<Party>,
        suppliers: List<Party>,
        lowStockThreshold: Int = 10,
        nowMillis: Long = System.currentTimeMillis(),
        stockAdjustments: List<StockAdjustmentItem> = emptyList()
    ): ReportsSnapshot {
        val salesTx = transactions.filter { it.type == "بيع" }
        val purchasesTx = transactions.filter { it.type == "شراء" }
        val returnsTx = transactions.filter { it.type == "مرتجع" }
        val customerNames = customers.map { it.name }.toSet()
        val supplierNames = suppliers.map { it.name }.toSet()
        val saleParties = salesTx.map { it.party }.toSet()

        val customerReturnsTx = returnsTx.filter { tx -> tx.party in customerNames || tx.party in saleParties }
        val supplierReturnsTx = returnsTx.filter { tx -> tx.party in supplierNames && tx.party !in saleParties }

        val grossSales = salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val customerReturnsTotal = customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val supplierReturnsTotal = supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val totalSales = (grossSales - customerReturnsTotal).coerceAtLeast(BigDecimal.ZERO)
        val grossPurchases = purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total }
        val totalPurchases = (grossPurchases - supplierReturnsTotal).coerceAtLeast(BigDecimal.ZERO)
        val totalExpenses = expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }

        val productsById = products.associateBy { it.id }

        fun calcCogs(txs: List<TxItem>): BigDecimal =
            txs.flatMap { it.safeLineItems }.fold(BigDecimal.ZERO) { acc, li ->
                val product = productsById[li.productId]
                val costPrice = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale
                else product?.safeCostPrice ?: BigDecimal.ZERO
                val isKilo = product?.mode == "كيلو"
                val lineCost = if (isKilo) {
                    costPrice.multiply(BigDecimal(li.quantity)).divide(BigDecimal(1000), 2, RoundingMode.HALF_UP)
                } else {
                    costPrice.multiply(BigDecimal(li.quantity))
                }
                acc + lineCost
            }

        val cogs = calcCogs(salesTx) - calcCogs(customerReturnsTx)
        val damagedLossTotal = StocktakeCalculator.totalDamagedAndShortageLoss(stockAdjustments)
        val grossProfit = totalSales - cogs
        val netProfit = grossProfit - totalExpenses - damagedLossTotal

        val customerReturnsPaid = customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
        val supplierReturnsPaid = supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }

        val totalSalesPaid = (salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } - customerReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
        val totalSalesDue = (salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } - customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }).coerceAtLeast(BigDecimal.ZERO)
        val totalPurchasesPaid = (purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } - supplierReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
        val totalPurchasesDue = (purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } - supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }).coerceAtLeast(BigDecimal.ZERO)

        val paidExpenses = expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.paid }
        val unpaidExpenses = expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.due }

        val expensesByCategory = expenses.groupBy { it.category }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
            .entries.sortedByDescending { it.value }

        val salesByParty = salesTx.groupBy { it.party }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, t -> a + t.total } }
            .entries.sortedByDescending { it.value }

        val purchasesByParty = purchasesTx.groupBy { it.party }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, t -> a + t.total } }
            .entries.sortedByDescending { it.value }

        val salesByEmployee = salesTx
            .groupBy { it.safeCreatedByName.ifBlank { "غير محدد" } }
            .map { (name, txs) ->
                EmployeeSalesSummary(
                    name = name,
                    txCount = txs.size,
                    totalSales = txs.fold(BigDecimal.ZERO) { acc, t -> acc + t.total },
                    collected = txs.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid }
                )
            }
            .sortedByDescending { it.totalSales }

        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val debts = transactions.filter { it.due > BigDecimal.ZERO }
        fun ageDays(tx: TxItem): Long? = try {
            sdf.parse(tx.date)?.let { nowMillis - it.time }
        } catch (_: Exception) { null }

        val week = debts.filter { ageDays(it)?.let { d -> d <= 7 * ONE_DAY_MS } == true }
        val twoWeeks = debts.filter { ageDays(it)?.let { d -> d in (7 * ONE_DAY_MS + 1)..(15 * ONE_DAY_MS) } == true }
        val month = debts.filter { ageDays(it)?.let { d -> d in (15 * ONE_DAY_MS + 1)..(30 * ONE_DAY_MS) } == true }
        val older = debts.filter { ageDays(it)?.let { d -> d > 30 * ONE_DAY_MS } == true }
        val debtAging = listOf(
            "0-7 أيام" to week.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "8-15 يوم" to twoWeeks.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "16-30 يوم" to month.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "+30 يوم" to older.fold(BigDecimal.ZERO) { a, t -> a + t.due }
        )

        val topProducts = products.sortedByDescending { it.stock }.take(5)
        val totalInventoryValue = products.fold(BigDecimal.ZERO) { acc, p ->
            val qty = if (p.mode == "كيلو") BigDecimal(p.stock).divide(BigDecimal(1000), 4, RoundingMode.HALF_UP) else BigDecimal(p.stock)
            acc + p.safeCostPrice.multiply(qty)
        }
        val totalInventoryRetail = products.fold(BigDecimal.ZERO) { acc, p ->
            val qty = if (p.mode == "كيلو") BigDecimal(p.stock).divide(BigDecimal(1000), 4, RoundingMode.HALF_UP) else BigDecimal(p.stock)
            acc + p.price.multiply(qty)
        }
        val lowStockCount = products.count { it.isLow || it.stock < lowStockThreshold }
        val outOfStockCount = products.count { it.stock <= 0 }

        val collectionRate = if (totalSales > BigDecimal.ZERO) totalSalesPaid.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP) else BigDecimal.ZERO
        val profitMargin = if (totalSales > BigDecimal.ZERO) netProfit.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP) else BigDecimal.ZERO
        val expenseRatio = if (totalSales > BigDecimal.ZERO) totalExpenses.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP) else BigDecimal.ZERO

        return ReportsSnapshot(
            grossSales = grossSales,
            customerReturnsTotal = customerReturnsTotal,
            supplierReturnsTotal = supplierReturnsTotal,
            totalSales = totalSales,
            grossPurchases = grossPurchases,
            totalPurchases = totalPurchases,
            totalExpenses = totalExpenses,
            cogs = cogs,
            grossProfit = grossProfit,
            netProfit = netProfit,
            totalSalesPaid = totalSalesPaid,
            totalSalesDue = totalSalesDue,
            totalPurchasesPaid = totalPurchasesPaid,
            totalPurchasesDue = totalPurchasesDue,
            paidExpenses = paidExpenses,
            unpaidExpenses = unpaidExpenses,
            expensesByCategory = expensesByCategory,
            salesByParty = salesByParty,
            purchasesByParty = purchasesByParty,
            salesByEmployee = salesByEmployee,
            debtAging = debtAging,
            topProducts = topProducts,
            totalInventoryValue = totalInventoryValue,
            totalInventoryRetail = totalInventoryRetail,
            lowStockCount = lowStockCount,
            outOfStockCount = outOfStockCount,
            collectionRate = collectionRate,
            profitMargin = profitMargin,
            expenseRatio = expenseRatio,
            damagedLossTotal = damagedLossTotal
        )
    }
}
