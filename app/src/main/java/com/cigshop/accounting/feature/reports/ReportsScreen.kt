package com.cigshop.accounting.feature.reports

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
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.charts.GroupedBarChart
import com.cigshop.accounting.ui.charts.HorizontalBarChart
import com.cigshop.accounting.ui.components.CustomDateHolder
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import com.cigshop.accounting.ui.navigation.Screen
import java.math.BigDecimal

@Composable
fun ReportsScreen(modifier: Modifier = Modifier, onNavigate: (String) -> Unit = {}) {
    val context = LocalContext.current
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var showExportMenu by remember { mutableStateOf(false) }

    var expandedProfit by remember { mutableStateOf(true) }
    var expandedChart by remember { mutableStateOf(true) }
    var expandedPerformance by remember { mutableStateOf(true) }
    var expandedReceivables by remember { mutableStateOf(true) }
    var expandedExpensesCat by remember { mutableStateOf(false) }
    var expandedCustomers by remember { mutableStateOf(false) }
    var expandedEmployees by remember { mutableStateOf(true) }
    var expandedSuppliers by remember { mutableStateOf(false) }
    var expandedDebtAging by remember { mutableStateOf(false) }
    var expandedInventory by remember { mutableStateOf(true) }
    var expandedTopProducts by remember { mutableStateOf(false) }

    val customDate = CustomDateHolder.selectedDate
    val transactions = remember(dateFilter, customDate, TransactionStore.transactions.size) { TransactionStore.filteredByDate(dateFilter) }
    val expenses = remember(dateFilter, customDate, ExpenseStore.expenses.size) { ExpenseStore.filteredByDate(dateFilter) }
    val stockAdjustments = remember(dateFilter, customDate, com.cigshop.accounting.core.data.StockAdjustmentStore.adjustments.size) {
        com.cigshop.accounting.core.data.StockAdjustmentStore.filteredByDate(dateFilter)
    }

    val snapshot = remember(
        transactions,
        expenses,
        stockAdjustments,
        InventoryStore.products.size,
        PartyStore.customers.size,
        PartyStore.suppliers.size,
        SettingsStore.lowStockThreshold
    ) {
        ReportsCalculator.compute(
            transactions = transactions,
            expenses = expenses,
            products = InventoryStore.products.toList(),
            customers = PartyStore.customers.toList(),
            suppliers = PartyStore.suppliers.toList(),
            lowStockThreshold = SettingsStore.lowStockThreshold,
            stockAdjustments = stockAdjustments
        )
    }

    val dailyTotals = remember(TransactionStore.transactions.size) { TransactionStore.dailyTotalsLastNDays(7) }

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
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("التقارير", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onNavigate(Screen.SmartAnalytics.route) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("🧠 ذكي", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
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
                                    ReportsExportHelper.shareReportPdf(context, dateLabel, snapshot, InventoryStore.products.size)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("📊 تصدير Excel") },
                                onClick = {
                                    showExportMenu = false
                                    ReportsExportHelper.shareReportExcel(context, dateLabel, snapshot, InventoryStore.products.size)
                                }
                            )
                        }
                    }
                }
            }
        }

        item { DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it }) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        "💰", "صافي الربح", MoneyFormatter.format(snapshot.netProfit),
                        gradientColors = if (snapshot.netProfit >= BigDecimal.ZERO) listOf(Color(0xFF1B5E20), Color(0xFF388E3C)) else listOf(Color(0xFFB71C1C), Color(0xFFD32F2F)),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        "📈", "إجمالي المبيعات", MoneyFormatter.format(snapshot.totalSales),
                        gradientColors = listOf(Color(0xFF0D47A1), Color(0xFF1976D2)),
                        subtitle = if (snapshot.customerReturnsTotal > BigDecimal.ZERO) "بعد خصم مرتجعات ${MoneyFormatter.format(snapshot.customerReturnsTotal)}" else null,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricCard(
                        "🛒", "إجمالي المشتريات", MoneyFormatter.format(snapshot.totalPurchases),
                        gradientColors = listOf(Color(0xFF4A148C), Color(0xFF7B1FA2)),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        "💸", "إجمالي المصروفات", MoneyFormatter.format(snapshot.totalExpenses),
                        gradientColors = listOf(Color(0xFFBF360C), Color(0xFFE64A19)),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item { CollapsibleSectionHeader("📊  المبيعات مقابل المشتريات (7 أيام)", expandedChart) { expandedChart = !expandedChart } }
        item {
            AnimatedVisibility(visible = expandedChart, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (dailyTotals.any { it.second > BigDecimal.ZERO || it.third > BigDecimal.ZERO }) {
                        GroupedBarChart(entries = dailyTotals, color1 = greenColor, color2 = orangeColor, label1 = "مبيعات", label2 = "مشتريات", modifier = Modifier.fillMaxWidth())
                    } else {
                        Text("لا توجد بيانات لعرضها", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { CollapsibleSectionHeader("💰  تقرير الأرباح", expandedProfit) { expandedProfit = !expandedProfit } }
        item {
            AnimatedVisibility(visible = expandedProfit, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("إجمالي المبيعات (قبل المرتجعات)", MoneyFormatter.format(snapshot.grossSales))
                    if (snapshot.customerReturnsTotal > BigDecimal.ZERO) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("مرتجعات العملاء", "- ${MoneyFormatter.format(snapshot.customerReturnsTotal)}", valueColor = redColor)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("صافي المبيعات", MoneyFormatter.format(snapshot.totalSales), bold = true)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("إجمالي المشتريات", MoneyFormatter.format(snapshot.grossPurchases))
                    if (snapshot.supplierReturnsTotal > BigDecimal.ZERO) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("مرتجعات الموردين", "- ${MoneyFormatter.format(snapshot.supplierReturnsTotal)}", valueColor = greenColor)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("صافي المشتريات", MoneyFormatter.format(snapshot.totalPurchases), bold = true)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(snapshot.cogs)}", valueColor = redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("الربح الإجمالي", MoneyFormatter.format(snapshot.grossProfit), valueColor = if (snapshot.grossProfit >= BigDecimal.ZERO) greenColor else redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("إجمالي المصروفات", MoneyFormatter.format(snapshot.totalExpenses))
                    if (snapshot.damagedLossTotal > BigDecimal.ZERO) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportRow("التوالف وفروقات الجرد", "- ${MoneyFormatter.format(snapshot.damagedLossTotal)}", valueColor = redColor)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("صافي الربح", MoneyFormatter.format(snapshot.netProfit), valueColor = if (snapshot.netProfit >= BigDecimal.ZERO) greenColor else redColor, bold = true)
                }
            }
        }

        item { CollapsibleSectionHeader("📊  مؤشرات الأداء", expandedPerformance) { expandedPerformance = !expandedPerformance } }
        item {
            AnimatedVisibility(visible = expandedPerformance, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    PercentageIndicator("نسبة التحصيل", snapshot.collectionRate, greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PercentageIndicator("هامش الربح", snapshot.profitMargin, if (snapshot.profitMargin >= BigDecimal.ZERO) greenColor else redColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PercentageIndicator("نسبة المصروفات للمبيعات", snapshot.expenseRatio, if (snapshot.expenseRatio <= BigDecimal(30)) greenColor else orangeColor)
                }
            }
        }

        item { CollapsibleSectionHeader("💳  الذمم المالية", expandedReceivables) { expandedReceivables = !expandedReceivables } }
        item {
            AnimatedVisibility(visible = expandedReceivables, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("المحصّل من المبيعات", MoneyFormatter.format(snapshot.totalSalesPaid), valueColor = greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("ديون الزبائن (مبيعات)", MoneyFormatter.format(snapshot.totalSalesDue), valueColor = if (snapshot.totalSalesDue > BigDecimal.ZERO) redColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المدفوع للموردين", MoneyFormatter.format(snapshot.totalPurchasesPaid))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("مستحقات الموردين", MoneyFormatter.format(snapshot.totalPurchasesDue), valueColor = if (snapshot.totalPurchasesDue > BigDecimal.ZERO) orangeColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المصروفات المدفوعة", MoneyFormatter.format(snapshot.paidExpenses))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("المصروفات المستحقة", MoneyFormatter.format(snapshot.unpaidExpenses), valueColor = if (snapshot.unpaidExpenses > BigDecimal.ZERO) orangeColor else greenColor)
                }
            }
        }

        item { CollapsibleSectionHeader("📋  المصروفات حسب الفئة (${snapshot.expensesByCategory.size})", expandedExpensesCat) { expandedExpensesCat = !expandedExpensesCat } }
        item {
            AnimatedVisibility(visible = expandedExpensesCat, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (snapshot.expensesByCategory.isNotEmpty()) {
                        HorizontalBarChart(entries = snapshot.expensesByCategory.map { it.key to it.value }, barColor = orangeColor, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(4.dp))
                        snapshot.expensesByCategory.forEach { (category, total) -> ReportRow(category, MoneyFormatter.format(total)) }
                    } else {
                        Text("لا توجد مصروفات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { CollapsibleSectionHeader("👥  أعلى العملاء مبيعات (${snapshot.salesByParty.size})", expandedCustomers) { expandedCustomers = !expandedCustomers } }
        item {
            AnimatedVisibility(visible = expandedCustomers, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (snapshot.salesByParty.isNotEmpty()) {
                        snapshot.salesByParty.take(5).forEach { (party, total) -> ReportRow(party, MoneyFormatter.format(total)) }
                    } else {
                        Text("لا توجد مبيعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { CollapsibleSectionHeader("🧑‍💼  مبيعات الموظفين (${snapshot.salesByEmployee.size})", expandedEmployees) { expandedEmployees = !expandedEmployees } }
        item {
            AnimatedVisibility(visible = expandedEmployees, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (snapshot.salesByEmployee.isNotEmpty()) {
                        snapshot.salesByEmployee.forEach { emp ->
                            ReportRow(
                                "${emp.name} (${emp.txCount} فاتورة)",
                                "${MoneyFormatter.format(emp.totalSales)} | محصّل: ${MoneyFormatter.format(emp.collected)}"
                            )
                        }
                    } else {
                        Text("لا توجد مبيعات موظفين", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { CollapsibleSectionHeader("🏭  أعلى الموردين مشتريات (${snapshot.purchasesByParty.size})", expandedSuppliers) { expandedSuppliers = !expandedSuppliers } }
        item {
            AnimatedVisibility(visible = expandedSuppliers, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (snapshot.purchasesByParty.isNotEmpty()) {
                        snapshot.purchasesByParty.take(5).forEach { (party, total) -> ReportRow(party, MoneyFormatter.format(total)) }
                    } else {
                        Text("لا توجد مشتريات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { CollapsibleSectionHeader("⏳  أعمار الديون", expandedDebtAging) { expandedDebtAging = !expandedDebtAging } }
        item {
            AnimatedVisibility(visible = expandedDebtAging, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    snapshot.debtAging.forEach { (label, amount) ->
                        val color = when (label) {
                            "0-7 أيام" -> greenColor
                            "8-15 يوم" -> orangeColor
                            else -> redColor
                        }
                        ReportRow(label, MoneyFormatter.format(amount), valueColor = color)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    val totalDebts = snapshot.debtAging.fold(BigDecimal.ZERO) { a, (_, v) -> a + v }
                    ReportRow("إجمالي الديون", MoneyFormatter.format(totalDebts), bold = true, valueColor = if (totalDebts > BigDecimal.ZERO) redColor else greenColor)
                }
            }
        }

        item { CollapsibleSectionHeader("📦  ملخص المخزون", expandedInventory) { expandedInventory = !expandedInventory } }
        item {
            AnimatedVisibility(visible = expandedInventory, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    ReportRow("عدد المنتجات", "${InventoryStore.products.size}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("قيمة المخزون (بيع)", MoneyFormatter.format(snapshot.totalInventoryRetail))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(snapshot.totalInventoryValue))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("الربح المتوقع من المخزون", MoneyFormatter.format(snapshot.totalInventoryRetail - snapshot.totalInventoryValue), valueColor = greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("منتجات منخفضة المخزون", "${snapshot.lowStockCount}", valueColor = if (snapshot.lowStockCount > 0) orangeColor else greenColor)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("منتجات نفدت", "${snapshot.outOfStockCount}", valueColor = if (snapshot.outOfStockCount > 0) redColor else greenColor)
                }
            }
        }

        item { CollapsibleSectionHeader("⭐  أعلى المنتجات مخزوناً (${snapshot.topProducts.size})", expandedTopProducts) { expandedTopProducts = !expandedTopProducts } }
        item {
            AnimatedVisibility(visible = expandedTopProducts, enter = expandVertically(), exit = shrinkVertically()) {
                ReportCard {
                    if (snapshot.topProducts.isNotEmpty()) {
                        snapshot.topProducts.forEach { product -> ReportRow(product.name, "${product.stock} ${product.stockUnit}") }
                    } else {
                        Text("لا توجد منتجات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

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