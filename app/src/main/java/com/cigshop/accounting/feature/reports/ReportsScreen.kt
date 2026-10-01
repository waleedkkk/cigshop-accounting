package com.cigshop.accounting.feature.reports

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.charts.GroupedBarChart
import com.cigshop.accounting.ui.charts.HorizontalBarChart
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import com.cigshop.accounting.ui.components.CustomDateHolder
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun ReportsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var showExportMenu by remember { mutableStateOf(false) }

    // ── Collapsible section states ──
    var expandedProfit by remember { mutableStateOf(true) }
    var expandedChart by remember { mutableStateOf(true) }
    var expandedPerformance by remember { mutableStateOf(true) }
    var expandedReceivables by remember { mutableStateOf(true) }
    var expandedExpensesCat by remember { mutableStateOf(false) }
    var expandedCustomers by remember { mutableStateOf(false) }
    var expandedSuppliers by remember { mutableStateOf(false) }
    var expandedDebtAging by remember { mutableStateOf(false) }
    var expandedInventory by remember { mutableStateOf(true) }
    var expandedTopProducts by remember { mutableStateOf(false) }

    // ── Memoized data computations ──
    val customDate = CustomDateHolder.selectedDate
    val transactions = remember(dateFilter, customDate, TransactionStore.transactions.size) { TransactionStore.filteredByDate(dateFilter) }
    val expenses = remember(dateFilter, customDate, ExpenseStore.expenses.size) { ExpenseStore.filteredByDate(dateFilter) }

    val salesTx = remember(transactions) { transactions.filter { it.type == "بيع" } }
    val purchasesTx = remember(transactions) { transactions.filter { it.type == "شراء" } }
    val returnsTx = remember(transactions) { transactions.filter { it.type == "مرتجع" } }
    val customerReturnsTx = remember(returnsTx) { returnsTx.filter { tx -> PartyStore.customers.any { it.name == tx.party } || salesTx.any { it.party == tx.party } } }
    val supplierReturnsTx = remember(returnsTx) { returnsTx.filter { tx -> PartyStore.suppliers.any { it.name == tx.party } && salesTx.none { it.party == tx.party } } }

    val grossSales = remember(salesTx) { salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total } }
    val customerReturnsTotal = remember(customerReturnsTx) { customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total } }
    val supplierReturnsTotal = remember(supplierReturnsTx) { supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total } }
    val totalSales = remember(grossSales, customerReturnsTotal) { (grossSales - customerReturnsTotal).coerceAtLeast(BigDecimal.ZERO) }
    val grossPurchases = remember(purchasesTx) { purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.total } }
    val totalPurchases = remember(grossPurchases, supplierReturnsTotal) { (grossPurchases - supplierReturnsTotal).coerceAtLeast(BigDecimal.ZERO) }
    val totalExpenses = remember(expenses) { expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
    val salesCogs = remember(salesTx) {
        salesTx.flatMap { it.safeLineItems }.fold(BigDecimal.ZERO) { acc, li ->
            val product = InventoryStore.products.firstOrNull { it.id == li.productId }
            val costPrice = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale
                else product?.safeCostPrice ?: BigDecimal.ZERO
            val isKilo = product?.mode == "كيلو"
            val lineCost = if (isKilo) costPrice.multiply(BigDecimal(li.quantity)).divide(BigDecimal(1000), 2, java.math.RoundingMode.HALF_UP)
                else costPrice.multiply(BigDecimal(li.quantity))
            acc + lineCost
        }
    }
    val customerReturnsCogs = remember(customerReturnsTx) {
        customerReturnsTx.flatMap { it.safeLineItems }.fold(BigDecimal.ZERO) { acc, li ->
            val product = InventoryStore.products.firstOrNull { it.id == li.productId }
            val costPrice = if (li.safeCostAtSale > BigDecimal.ZERO) li.safeCostAtSale
                else product?.safeCostPrice ?: BigDecimal.ZERO
            val isKilo = product?.mode == "كيلو"
            val lineCost = if (isKilo) costPrice.multiply(BigDecimal(li.quantity)).divide(BigDecimal(1000), 2, java.math.RoundingMode.HALF_UP)
                else costPrice.multiply(BigDecimal(li.quantity))
            acc + lineCost
        }
    }
    val cogs = remember(salesCogs, customerReturnsCogs) { salesCogs - customerReturnsCogs }
    val grossProfit = remember(totalSales, cogs) { totalSales - cogs }
    val netProfit = remember(grossProfit, totalExpenses) { grossProfit - totalExpenses }

    val customerReturnsPaid = remember(customerReturnsTx) { customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } }
    val supplierReturnsPaid = remember(supplierReturnsTx) { supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } }

    // Net paid/due: deduct returns since they reverse the original cash flow
    val totalSalesPaid = remember(salesTx, customerReturnsPaid) {
        (salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } - customerReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
    }
    val totalSalesDue = remember(salesTx, customerReturnsTx) {
        val returnsdue = customerReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        (salesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } - returnsdue).coerceAtLeast(BigDecimal.ZERO)
    }
    val totalPurchasesPaid = remember(purchasesTx, supplierReturnsPaid) {
        (purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.paid } - supplierReturnsPaid).coerceAtLeast(BigDecimal.ZERO)
    }
    val totalPurchasesDue = remember(purchasesTx, supplierReturnsTx) {
        val returnsdue = supplierReturnsTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due }
        (purchasesTx.fold(BigDecimal.ZERO) { acc, t -> acc + t.due } - returnsdue).coerceAtLeast(BigDecimal.ZERO)
    }

    val paidExpenses = remember(expenses) { expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.paid } }
    val unpaidExpenses = remember(expenses) { expenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.due } }

    val expensesByCategory = remember(expenses) {
        expenses.groupBy { it.category }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
            .entries.sortedByDescending { it.value }
    }

    val salesByParty = remember(salesTx) {
        salesTx.groupBy { it.party }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, t -> a + t.total } }
            .entries.sortedByDescending { it.value }
    }

    val purchasesByParty = remember(purchasesTx) {
        purchasesTx.groupBy { it.party }
            .mapValues { (_, v) -> v.fold(BigDecimal.ZERO) { a, t -> a + t.total } }
            .entries.sortedByDescending { it.value }
    }

    val debtAging = remember(transactions) {
        val now = System.currentTimeMillis()
        val oneDay = 24 * 60 * 60 * 1000L
        val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
        val debts = transactions.filter { it.due > BigDecimal.ZERO }
        val week = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) <= 7 * oneDay } catch (_: Exception) { false } }
        val twoWeeks = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) in (7 * oneDay + 1)..(15 * oneDay) } catch (_: Exception) { false } }
        val month = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) in (15 * oneDay + 1)..(30 * oneDay) } catch (_: Exception) { false } }
        val older = debts.filter { tx -> try { val d = sdf.parse(tx.date); d != null && (now - d.time) > 30 * oneDay } catch (_: Exception) { false } }
        listOf(
            "0-7 أيام" to week.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "8-15 يوم" to twoWeeks.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "16-30 يوم" to month.fold(BigDecimal.ZERO) { a, t -> a + t.due },
            "+30 يوم" to older.fold(BigDecimal.ZERO) { a, t -> a + t.due }
        )
    }

    val topProducts = remember(InventoryStore.products.size) { InventoryStore.products.sortedByDescending { it.stock }.take(5) }
    val totalInventoryValue = remember(InventoryStore.products.size) {
        InventoryStore.products.fold(BigDecimal.ZERO) { acc, p ->
            val qty = if (p.mode == "كيلو") BigDecimal(p.stock).divide(BigDecimal(1000), 4, RoundingMode.HALF_UP) else BigDecimal(p.stock)
            acc + p.safeCostPrice.multiply(qty)
        }
    }
    val totalInventoryRetail = remember(InventoryStore.products.size) {
        InventoryStore.products.fold(BigDecimal.ZERO) { acc, p ->
            val qty = if (p.mode == "كيلو") BigDecimal(p.stock).divide(BigDecimal(1000), 4, RoundingMode.HALF_UP) else BigDecimal(p.stock)
            acc + p.price.multiply(qty)
        }
    }
    val lowStockCount = remember(InventoryStore.products.size) { InventoryStore.lowStockProducts().size }
    val outOfStockCount = remember(InventoryStore.products.size) { InventoryStore.products.count { it.stock <= 0 } }

    val dailyTotals = remember(TransactionStore.transactions.size) { TransactionStore.dailyTotalsLastNDays(7) }

    // ── Percentage indicators ──
    val collectionRate = remember(totalSales, totalSalesPaid) {
        if (totalSales > BigDecimal.ZERO) totalSalesPaid.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP)
        else BigDecimal.ZERO
    }
    val profitMargin = remember(totalSales, netProfit) {
        if (totalSales > BigDecimal.ZERO) netProfit.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP)
        else BigDecimal.ZERO
    }
    val expenseRatio = remember(totalSales, totalExpenses) {
        if (totalSales > BigDecimal.ZERO) totalExpenses.multiply(BigDecimal(100)).divide(totalSales, 1, RoundingMode.HALF_UP)
        else BigDecimal.ZERO
    }

    val dateLabel = when (dateFilter) {
        DateFilter.ALL -> "الكل"
        DateFilter.TODAY -> "اليوم"
        DateFilter.WEEK -> "هذا الأسبوع"
        DateFilter.MONTH -> "هذا الشهر"
        DateFilter.YEAR -> "هذه السنة"
        DateFilter.CUSTOM -> "تاريخ محدد"
    }

    val greenColor = Color(0xFF2E7D32)
    val redColor = Color(0xFFC62828)
    val orangeColor = Color(0xFFE65100)

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ── Header with export button ──
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("التقارير", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${transactions.size} معاملة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Box {
                        IconButton(onClick = { showExportMenu = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Share, "تصدير", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("📄 تصدير PDF") },
                                onClick = {
                                    showExportMenu = false
                                    shareReportPdf(context, dateLabel, totalSales, totalPurchases, cogs, grossProfit, totalExpenses, netProfit,
                                        totalSalesPaid, totalSalesDue, totalPurchasesPaid, totalPurchasesDue, paidExpenses, unpaidExpenses,
                                        collectionRate, profitMargin, expensesByCategory, salesByParty, purchasesByParty,
                                        totalInventoryValue, totalInventoryRetail, lowStockCount, outOfStockCount, InventoryStore.products.size)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("📊 تصدير Excel") },
                                onClick = {
                                    showExportMenu = false
                                    shareReportExcel(context, dateLabel, totalSales, totalPurchases, cogs, grossProfit, totalExpenses, netProfit,
                                        totalSalesPaid, totalSalesDue, totalPurchasesPaid, totalPurchasesDue, paidExpenses, unpaidExpenses,
                                        collectionRate, profitMargin, expensesByCategory, salesByParty, purchasesByParty,
                                        totalInventoryValue, totalInventoryRetail, lowStockCount, outOfStockCount, InventoryStore.products.size)
                                }
                            )
                        }
                    }
                }
            }
        }

        item { DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it }) }

        // ── Gradient Summary Cards ──
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard("💰", "صافي الربح", MoneyFormatter.format(netProfit),
                        gradientColors = if (netProfit >= BigDecimal.ZERO) listOf(Color(0xFF1B5E20), Color(0xFF388E3C)) else listOf(Color(0xFFB71C1C), Color(0xFFD32F2F)),
                        modifier = Modifier.weight(1f))
                    SummaryMetricCard("📈", "إجمالي المبيعات", MoneyFormatter.format(totalSales),
                        gradientColors = listOf(Color(0xFF0D47A1), Color(0xFF1976D2)),
                        subtitle = if (customerReturnsTotal > BigDecimal.ZERO) "بعد خصم مرتجعات ${MoneyFormatter.format(customerReturnsTotal)}" else null,
                        modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard("🛒", "إجمالي المشتريات", MoneyFormatter.format(totalPurchases),
                        gradientColors = listOf(Color(0xFF4A148C), Color(0xFF7B1FA2)),
                        modifier = Modifier.weight(1f))
                    SummaryMetricCard("💸", "إجمالي المصروفات", MoneyFormatter.format(totalExpenses),
                        gradientColors = listOf(Color(0xFFBF360C), Color(0xFFE64A19)),
                        modifier = Modifier.weight(1f))
                }
            }
        }

        // ── Sales vs Purchases Chart ──
        item { CollapsibleSectionHeader("📊  المبيعات مقابل المشتريات (7 أيام)", expandedChart) { expandedChart = !expandedChart } }
        item {
            AnimatedVisibility(visible = expandedChart, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (dailyTotals.any { it.second > BigDecimal.ZERO || it.third > BigDecimal.ZERO }) {
                        GroupedBarChart(entries = dailyTotals, color1 = Color(0xFF2E7D32), color2 = Color(0xFFE65100),
                            label1 = "مبيعات", label2 = "مشتريات", modifier = Modifier.fillMaxWidth())
                    } else {
                        Text("لا توجد بيانات لعرضها", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // ── Profit Report ──
        item { CollapsibleSectionHeader("💰  تقرير الأرباح", expandedProfit) { expandedProfit = !expandedProfit } }
        item {
            AnimatedVisibility(visible = expandedProfit, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("إجمالي المبيعات (قبل المرتجعات)", MoneyFormatter.format(grossSales))
                    if (customerReturnsTotal > BigDecimal.ZERO) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("مرتجعات العملاء", "- ${MoneyFormatter.format(customerReturnsTotal)}", valueColor = redColor)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("صافي المبيعات", MoneyFormatter.format(totalSales), bold = true)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("إجمالي المشتريات", MoneyFormatter.format(grossPurchases))
                    if (supplierReturnsTotal > BigDecimal.ZERO) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("مرتجعات الموردين", "- ${MoneyFormatter.format(supplierReturnsTotal)}", valueColor = greenColor)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("صافي المشتريات", MoneyFormatter.format(totalPurchases), bold = true)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(cogs)}", valueColor = redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("الربح الإجمالي", MoneyFormatter.format(grossProfit), valueColor = if (grossProfit >= BigDecimal.ZERO) greenColor else redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("إجمالي المصروفات", MoneyFormatter.format(totalExpenses))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("صافي الربح", MoneyFormatter.format(netProfit), valueColor = if (netProfit >= BigDecimal.ZERO) greenColor else redColor, bold = true)
                }
            }
        }

        // ── Performance Indicators ──
        item { CollapsibleSectionHeader("📊  مؤشرات الأداء", expandedPerformance) { expandedPerformance = !expandedPerformance } }
        item {
            AnimatedVisibility(visible = expandedPerformance, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    PercentageIndicator("نسبة التحصيل", collectionRate, greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PercentageIndicator("هامش الربح", profitMargin, if (profitMargin >= BigDecimal.ZERO) greenColor else redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PercentageIndicator("نسبة المصروفات للمبيعات", expenseRatio, if (expenseRatio <= BigDecimal(30)) greenColor else orangeColor)
                }
            }
        }

        // ── Receivables & Payables ──
        item { CollapsibleSectionHeader("💳  الذمم المالية", expandedReceivables) { expandedReceivables = !expandedReceivables } }
        item {
            AnimatedVisibility(visible = expandedReceivables, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("المحصّل من المبيعات", MoneyFormatter.format(totalSalesPaid), valueColor = greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("ديون الزبائن (مبيعات)", MoneyFormatter.format(totalSalesDue), valueColor = if (totalSalesDue > BigDecimal.ZERO) redColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المدفوع للموردين", MoneyFormatter.format(totalPurchasesPaid))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("مستحقات الموردين", MoneyFormatter.format(totalPurchasesDue), valueColor = if (totalPurchasesDue > BigDecimal.ZERO) orangeColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المصروفات المدفوعة", MoneyFormatter.format(paidExpenses))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المصروفات المستحقة", MoneyFormatter.format(unpaidExpenses), valueColor = if (unpaidExpenses > BigDecimal.ZERO) orangeColor else greenColor)
                }
            }
        }

        // ── Expenses by Category (with chart) ──
        item { CollapsibleSectionHeader("📋  المصروفات حسب الفئة (${expensesByCategory.size})", expandedExpensesCat) { expandedExpensesCat = !expandedExpensesCat } }
        item {
            AnimatedVisibility(visible = expandedExpensesCat, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (expensesByCategory.isNotEmpty()) {
                        HorizontalBarChart(entries = expensesByCategory.map { it.key to it.value },
                            barColor = Color(0xFFE65100), modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(4.dp))
                        expensesByCategory.forEach { (category, total) ->
                            ReportRow(category, MoneyFormatter.format(total))
                        }
                    } else {
                        Text("لا توجد مصروفات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // ── Top Customers ──
        item { CollapsibleSectionHeader("👥  أعلى العملاء مبيعات (${salesByParty.size})", expandedCustomers) { expandedCustomers = !expandedCustomers } }
        item {
            AnimatedVisibility(visible = expandedCustomers, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (salesByParty.isNotEmpty()) {
                        salesByParty.take(5).forEach { (party, total) -> ReportRow(party, MoneyFormatter.format(total)) }
                    } else {
                        Text("لا توجد مبيعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // ── Top Suppliers ──
        item { CollapsibleSectionHeader("🏭  أعلى الموردين مشتريات (${purchasesByParty.size})", expandedSuppliers) { expandedSuppliers = !expandedSuppliers } }
        item {
            AnimatedVisibility(visible = expandedSuppliers, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (purchasesByParty.isNotEmpty()) {
                        purchasesByParty.take(5).forEach { (party, total) -> ReportRow(party, MoneyFormatter.format(total)) }
                    } else {
                        Text("لا توجد مشتريات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // ── Debt Aging ──
        item { CollapsibleSectionHeader("⏳  أعمار الديون", expandedDebtAging) { expandedDebtAging = !expandedDebtAging } }
        item {
            AnimatedVisibility(visible = expandedDebtAging, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    debtAging.forEach { (label, amount) ->
                        val color = when (label) {
                            "0-7 أيام" -> greenColor
                            "8-15 يوم" -> orangeColor
                            else -> redColor
                        }
                        ReportRow(label, MoneyFormatter.format(amount), valueColor = color)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    val totalDebts = debtAging.fold(BigDecimal.ZERO) { a, (_, v) -> a + v }
                    ReportRow("إجمالي الديون", MoneyFormatter.format(totalDebts), bold = true, valueColor = if (totalDebts > BigDecimal.ZERO) redColor else greenColor)
                }
            }
        }

        // ── Inventory Summary ──
        item { CollapsibleSectionHeader("📦  ملخص المخزون", expandedInventory) { expandedInventory = !expandedInventory } }
        item {
            AnimatedVisibility(visible = expandedInventory, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("عدد المنتجات", "${InventoryStore.products.size}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("قيمة المخزون (بيع)", MoneyFormatter.format(totalInventoryRetail))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(totalInventoryValue))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("الربح المتوقع من المخزون", MoneyFormatter.format(totalInventoryRetail - totalInventoryValue), valueColor = greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("منتجات منخفضة المخزون", "$lowStockCount", valueColor = if (lowStockCount > 0) orangeColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("منتجات نفدت", "$outOfStockCount", valueColor = if (outOfStockCount > 0) redColor else greenColor)
                }
            }
        }

        // ── Top Products ──
        item { CollapsibleSectionHeader("⭐  أعلى المنتجات مخزوناً (${topProducts.size})", expandedTopProducts) { expandedTopProducts = !expandedTopProducts } }
        item {
            AnimatedVisibility(visible = expandedTopProducts, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (topProducts.isNotEmpty()) {
                        topProducts.forEach { product -> ReportRow(product.name, "${product.stock} ${product.stockUnit}") }
                    } else {
                        Text("لا توجد منتجات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

// ── Composable Components ──

@Composable
private fun SummaryMetricCard(emoji: String, label: String, value: String, gradientColors: List<Color>, modifier: Modifier = Modifier, subtitle: String? = null) {
    val cardBrush = Brush.linearGradient(gradientColors)
    Box(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(cardBrush)
            .padding(14.dp)
    ) {
        Box(modifier = Modifier.size(50.dp).align(Alignment.TopStart).offset(x = (-8).dp, y = (-8).dp)
            .clip(CircleShape).background(Color.White.copy(alpha = 0.15f)))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 22.sp)
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp), color = Color.White.copy(alpha = 0.9f))
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp), color = Color.White, maxLines = 1)
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Color.White.copy(alpha = 0.7f), maxLines = 1,
                        modifier = Modifier.padding(bottom = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(text: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onBackground)
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "طي" else "توسيع",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PercentageIndicator(label: String, percentage: BigDecimal, color: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
        Text("${percentage}%", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = color)
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.15f))) {
            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(fraction = (percentage.toFloat() / 100f).coerceIn(0f, 1f))
                .clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), content = content)
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

// ── PDF Export ──

private fun shareReportPdf(
    context: Context, dateLabel: String,
    totalSales: BigDecimal, totalPurchases: BigDecimal, cogs: BigDecimal, grossProfit: BigDecimal,
    totalExpenses: BigDecimal, netProfit: BigDecimal,
    totalSalesPaid: BigDecimal, totalSalesDue: BigDecimal,
    totalPurchasesPaid: BigDecimal, totalPurchasesDue: BigDecimal,
    paidExpenses: BigDecimal, unpaidExpenses: BigDecimal,
    collectionRate: BigDecimal, profitMargin: BigDecimal,
    expensesByCategory: List<Map.Entry<String, BigDecimal>>,
    salesByParty: List<Map.Entry<String, BigDecimal>>,
    purchasesByParty: List<Map.Entry<String, BigDecimal>>,
    totalInventoryValue: BigDecimal, totalInventoryRetail: BigDecimal,
    lowStockCount: Int, outOfStockCount: Int, productCount: Int
) {
    val pageWidth = 595; val pageHeight = 842; val margin = 40f
    val document = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
    val page = document.startPage(pageInfo)
    val canvas = page.canvas

    val titlePaint = Paint().apply { textSize = 20f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }
    val subtitlePaint = Paint().apply { textSize = 13f; textAlign = Paint.Align.CENTER; isAntiAlias = true; color = 0xFF666666.toInt() }
    val headerPaint = Paint().apply { textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val bodyPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val bodyLeftPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true }
    val boldLeftPaint = Paint().apply { textSize = 13f; isFakeBoldText = true; textAlign = Paint.Align.LEFT; isAntiAlias = true }
    val linePaint = Paint().apply { strokeWidth = 1f; color = 0xFFCCCCCC.toInt() }
    val greenPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFF2E7D32.toInt() }
    val redPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFFC62828.toInt() }

    var y = margin + 30f
    val rightX = pageWidth - margin
    val leftX = margin

    fun drawRow(label: String, value: String, lPaint: Paint = bodyPaint, vPaint: Paint = bodyLeftPaint) {
        canvas.drawText(label, rightX, y, lPaint); canvas.drawText(value, leftX, y, vPaint); y += 18f
    }
    fun drawLine() { canvas.drawLine(leftX, y, rightX, y, linePaint); y += 12f }

    canvas.drawText(SettingsStore.shopName, pageWidth / 2f, y, titlePaint); y += 22f
    canvas.drawText("تقرير مالي — $dateLabel", pageWidth / 2f, y, subtitlePaint); y += 20f
    drawLine()

    canvas.drawText("تقرير الأرباح", rightX, y, headerPaint); y += 20f
    drawRow("إجمالي المبيعات", MoneyFormatter.format(totalSales))
    drawRow("إجمالي المشتريات", MoneyFormatter.format(totalPurchases))
    drawRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(cogs)}", bodyPaint, redPaint)
    drawRow("الربح الإجمالي", MoneyFormatter.format(grossProfit), bodyPaint, if (grossProfit >= BigDecimal.ZERO) greenPaint else redPaint)
    drawRow("إجمالي المصروفات", MoneyFormatter.format(totalExpenses))
    drawRow("صافي الربح", MoneyFormatter.format(netProfit), headerPaint, if (netProfit >= BigDecimal.ZERO) greenPaint else redPaint)
    drawLine()

    canvas.drawText("مؤشرات الأداء", rightX, y, headerPaint); y += 20f
    drawRow("نسبة التحصيل", "${collectionRate}%")
    drawRow("هامش الربح", "${profitMargin}%")
    drawLine()

    canvas.drawText("الذمم المالية", rightX, y, headerPaint); y += 20f
    drawRow("المحصّل من المبيعات", MoneyFormatter.format(totalSalesPaid), bodyPaint, greenPaint)
    drawRow("ديون الزبائن", MoneyFormatter.format(totalSalesDue), bodyPaint, if (totalSalesDue > BigDecimal.ZERO) redPaint else bodyLeftPaint)
    drawRow("المدفوع للموردين", MoneyFormatter.format(totalPurchasesPaid))
    drawRow("مستحقات الموردين", MoneyFormatter.format(totalPurchasesDue), bodyPaint, if (totalPurchasesDue > BigDecimal.ZERO) redPaint else bodyLeftPaint)
    drawRow("المصروفات المدفوعة", MoneyFormatter.format(paidExpenses))
    drawRow("المصروفات المستحقة", MoneyFormatter.format(unpaidExpenses), bodyPaint, if (unpaidExpenses > BigDecimal.ZERO) redPaint else bodyLeftPaint)
    drawLine()

    if (expensesByCategory.isNotEmpty()) {
        canvas.drawText("المصروفات حسب الفئة", rightX, y, headerPaint); y += 20f
        expensesByCategory.take(8).forEach { (cat, total) -> drawRow(cat, MoneyFormatter.format(total)) }
        drawLine()
    }

    if (salesByParty.isNotEmpty()) {
        canvas.drawText("أعلى العملاء مبيعات", rightX, y, headerPaint); y += 20f
        salesByParty.take(5).forEach { (party, total) -> drawRow(party, MoneyFormatter.format(total)) }
        drawLine()
    }

    if (purchasesByParty.isNotEmpty()) {
        canvas.drawText("أعلى الموردين مشتريات", rightX, y, headerPaint); y += 20f
        purchasesByParty.take(5).forEach { (party, total) -> drawRow(party, MoneyFormatter.format(total)) }
        drawLine()
    }

    canvas.drawText("ملخص المخزون", rightX, y, headerPaint); y += 20f
    drawRow("عدد المنتجات", "$productCount")
    drawRow("قيمة المخزون (بيع)", MoneyFormatter.format(totalInventoryRetail))
    drawRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(totalInventoryValue))
    drawRow("الربح المتوقع", MoneyFormatter.format(totalInventoryRetail - totalInventoryValue), bodyPaint, greenPaint)
    drawRow("منخفضة المخزون", "$lowStockCount")
    drawRow("نفدت", "$outOfStockCount")

    document.finishPage(page)

    val sdf = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US)
    val filename = "تقرير_مالي_${sdf.format(java.util.Date())}.pdf"
    val file = java.io.File(context.cacheDir, filename)
    file.outputStream().use { document.writeTo(it) }
    document.close()

    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "تقرير مالي — ${SettingsStore.shopName}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة التقرير"))
}

private fun shareReportExcel(
    context: Context, dateLabel: String,
    totalSales: BigDecimal, totalPurchases: BigDecimal, cogs: BigDecimal, grossProfit: BigDecimal,
    totalExpenses: BigDecimal, netProfit: BigDecimal,
    totalSalesPaid: BigDecimal, totalSalesDue: BigDecimal,
    totalPurchasesPaid: BigDecimal, totalPurchasesDue: BigDecimal,
    paidExpenses: BigDecimal, unpaidExpenses: BigDecimal,
    collectionRate: BigDecimal, profitMargin: BigDecimal,
    expensesByCategory: List<Map.Entry<String, BigDecimal>>,
    salesByParty: List<Map.Entry<String, BigDecimal>>,
    purchasesByParty: List<Map.Entry<String, BigDecimal>>,
    totalInventoryValue: BigDecimal, totalInventoryRetail: BigDecimal,
    lowStockCount: Int, outOfStockCount: Int, productCount: Int
) {
    try {
        val workbook = XSSFWorkbook()
        val sheet = workbook.createSheet("التقرير المالي")
        sheet.isRightToLeft = true
        var rowIdx = 0

        fun addRow(label: String, value: String) {
            val row = sheet.createRow(rowIdx++)
            row.createCell(0).setCellValue(label)
            row.createCell(1).setCellValue(value)
        }

        addRow("التقرير المالي — ${SettingsStore.shopName}", dateLabel)
        rowIdx++
        addRow("إجمالي المبيعات", MoneyFormatter.format(totalSales))
        addRow("إجمالي المشتريات", MoneyFormatter.format(totalPurchases))
        addRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(cogs)}")
        addRow("إجمالي الربح", MoneyFormatter.format(grossProfit))
        addRow("إجمالي المصروفات", MoneyFormatter.format(totalExpenses))
        addRow("صافي الربح", MoneyFormatter.format(netProfit))
        rowIdx++
        addRow("مبيعات محصّلة", MoneyFormatter.format(totalSalesPaid))
        addRow("مبيعات آجلة", MoneyFormatter.format(totalSalesDue))
        addRow("مشتريات مدفوعة", MoneyFormatter.format(totalPurchasesPaid))
        addRow("مشتريات مستحقة", MoneyFormatter.format(totalPurchasesDue))
        addRow("مصروفات مدفوعة", MoneyFormatter.format(paidExpenses))
        addRow("مصروفات مستحقة", MoneyFormatter.format(unpaidExpenses))
        rowIdx++
        addRow("نسبة التحصيل", "${collectionRate.toPlainString()}%")
        addRow("هامش الربح", "${profitMargin.toPlainString()}%")
        rowIdx++
        addRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(totalInventoryValue))
        addRow("قيمة المخزون (بيع)", MoneyFormatter.format(totalInventoryRetail))
        addRow("منتجات منخفضة المخزون", lowStockCount.toString())
        addRow("منتجات نفدت", outOfStockCount.toString())
        addRow("إجمالي المنتجات", productCount.toString())

        if (expensesByCategory.isNotEmpty()) {
            rowIdx++
            addRow("المصروفات حسب الفئة", "")
            expensesByCategory.forEach { (cat, amt) -> addRow(cat, MoneyFormatter.format(amt)) }
        }

        if (salesByParty.isNotEmpty()) {
            rowIdx++
            addRow("المبيعات حسب العميل", "")
            salesByParty.take(10).forEach { (name, amt) -> addRow(name, MoneyFormatter.format(amt)) }
        }

        if (purchasesByParty.isNotEmpty()) {
            rowIdx++
            addRow("المشتريات حسب المورد", "")
            purchasesByParty.take(10).forEach { (name, amt) -> addRow(name, MoneyFormatter.format(amt)) }
        }

        sheet.setColumnWidth(0, 8000)
        sheet.setColumnWidth(1, 5000)

        val sdf = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US)
        val filename = "تقرير_مالي_${sdf.format(java.util.Date())}.xlsx"
        val file = java.io.File(context.cacheDir, filename)
        file.outputStream().use { workbook.write(it) }
        workbook.close()

        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "تقرير مالي — ${SettingsStore.shopName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة التقرير"))
    } catch (e: Exception) {
        android.util.Log.e("ReportsScreen", "Excel export failed: ${e.message}", e)
    }
}