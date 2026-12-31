package com.cigshop.accounting.core.data

import java.math.BigDecimal

data class ShiftItem(
    val id: String,
    val cashierUid: String = "",
    val cashierName: String = "",
    val openedAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null,
    val openingCash: BigDecimal = BigDecimal.ZERO,
    val expectedCash: BigDecimal = BigDecimal.ZERO,
    val closingCash: BigDecimal? = null,
    val cashDifference: BigDecimal? = null,
    val totalSales: BigDecimal = BigDecimal.ZERO,
    val cashSales: BigDecimal = BigDecimal.ZERO,
    val nonCashSales: BigDecimal = BigDecimal.ZERO,
    val creditSales: BigDecimal = BigDecimal.ZERO,
    val totalReturns: BigDecimal = BigDecimal.ZERO,
    val totalExpenses: BigDecimal = BigDecimal.ZERO,
    val totalCollections: BigDecimal = BigDecimal.ZERO,
    val txCount: Int = 0,
    val status: String = "OPEN", // "OPEN" | "CLOSED"
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    val isOpen: Boolean get() = status == "OPEN" && deletedAt == null
}

data class ShiftSummary(
    val openingCash: BigDecimal,
    val totalSales: BigDecimal,
    val cashSales: BigDecimal,
    val nonCashSales: BigDecimal,
    val creditSales: BigDecimal,
    val cashCollections: BigDecimal,
    val nonCashCollections: BigDecimal,
    val cashCustomerReturns: BigDecimal,
    val cashSupplierReturns: BigDecimal,
    val totalReturns: BigDecimal,
    val cashPurchases: BigDecimal,
    val cashExpenses: BigDecimal,
    val totalExpenses: BigDecimal,
    val expectedCash: BigDecimal,
    val txCount: Int
)

/**
 * Pure JVM Z-Report calculator for a shift cash drawer.
 * Avoids double-counting payments collected during the same shift as their parent transaction.
 */
object ShiftCalculator {

    fun isCashMethod(method: String?): Boolean {
        val m = method?.trim().orEmpty()
        return m.isEmpty() || m == "نقدي" || m.equals("cash", ignoreCase = true)
    }

    fun compute(
        shift: ShiftItem,
        transactions: List<TxItem>,
        expenses: List<ExpItem>,
        payments: List<PaymentRecord>,
        customerNames: Set<String>,
        supplierNames: Set<String>
    ): ShiftSummary {
        val shiftTxs = transactions.filter { it.shiftId == shift.id && it.deletedAt == null }
        val shiftExps = expenses.filter { it.shiftId == shift.id && it.deletedAt == null }
        val shiftPays = payments.filter { it.shiftId == shift.id && it.deletedAt == null }

        val paysByTxId = shiftPays
            .filter { !it.txId.isNullOrBlank() }
            .groupBy { it.txId!! }
        val txTypeById = transactions.associate { it.id to it.type }

        var totalSales = BigDecimal.ZERO
        var cashSales = BigDecimal.ZERO
        var nonCashSales = BigDecimal.ZERO
        var creditSales = BigDecimal.ZERO
        var cashCustomerReturns = BigDecimal.ZERO
        var cashSupplierReturns = BigDecimal.ZERO
        var totalReturns = BigDecimal.ZERO
        var cashPurchases = BigDecimal.ZERO

        for (tx in shiftTxs) {
            val sameShiftLaterPaid = paysByTxId[tx.id]
                ?.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
                ?: BigDecimal.ZERO
            val initialPaid = (tx.paid - sameShiftLaterPaid).coerceAtLeast(BigDecimal.ZERO)
            val isCash = isCashMethod(tx.safePaymentMethod)

            when (tx.type) {
                "بيع" -> {
                    totalSales += tx.total
                    creditSales += tx.due
                    if (isCash) cashSales += initialPaid else nonCashSales += initialPaid
                }
                "شراء" -> {
                    if (isCash) cashPurchases += initialPaid
                }
                "مرتجع" -> {
                    totalReturns += tx.total
                    val isSupplier = tx.party in supplierNames && tx.party !in customerNames
                    if (isCash) {
                        if (isSupplier) cashSupplierReturns += initialPaid
                        else cashCustomerReturns += initialPaid
                    }
                }
            }
        }

        var cashCollections = BigDecimal.ZERO
        var nonCashCollections = BigDecimal.ZERO
        var cashSupplierPayments = BigDecimal.ZERO

        for (pay in shiftPays) {
            val linkedType = pay.txId?.let { txTypeById[it] }
            val isSupplierPay = when {
                linkedType == "شراء" -> true
                linkedType == "بيع" -> false
                else -> pay.partyName in supplierNames && pay.partyName !in customerNames
            }
            if (isSupplierPay) {
                if (isCashMethod(pay.method)) cashSupplierPayments += pay.amount
            } else {
                if (isCashMethod(pay.method)) cashCollections += pay.amount
                else nonCashCollections += pay.amount
            }
        }

        val totalExpenses = shiftExps.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
        val cashExpenses = shiftExps
            .filter { isCashMethod(it.safePaymentMethod) }
            .fold(BigDecimal.ZERO) { acc, e -> acc + e.paid }

        val expectedCash = shift.openingCash +
            cashSales +
            cashCollections +
            cashSupplierReturns -
            cashCustomerReturns -
            cashPurchases -
            cashSupplierPayments -
            cashExpenses

        return ShiftSummary(
            openingCash = shift.openingCash,
            totalSales = totalSales,
            cashSales = cashSales,
            nonCashSales = nonCashSales,
            creditSales = creditSales,
            cashCollections = cashCollections,
            nonCashCollections = nonCashCollections,
            cashCustomerReturns = cashCustomerReturns,
            cashSupplierReturns = cashSupplierReturns,
            totalReturns = totalReturns,
            cashPurchases = cashPurchases + cashSupplierPayments,
            cashExpenses = cashExpenses,
            totalExpenses = totalExpenses,
            expectedCash = expectedCash,
            txCount = shiftTxs.size
        )
    }
}
