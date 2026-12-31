package com.cigshop.accounting.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.navigation.transactionsRoute
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAnalyticsScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var deadStockDays by remember { mutableIntStateOf(30) }

    val snapshot = remember(
        InventoryStore.products.size,
        TransactionStore.transactions.size,
        deadStockDays,
        SettingsStore.lowStockThreshold
    ) {
        InventoryAnalyticsCalculator.compute(
            products = InventoryStore.products.toList(),
            transactions = TransactionStore.transactions.toList(),
            windowDays = 30,
            deadStockDays = deadStockDays,
            leadTimeDays = 7,
            targetCoverDays = 14,
            lowStockThreshold = SettingsStore.lowStockThreshold
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🧠 التحليلات الذكية", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surface)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الربحية") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الراكد (${snapshot.deadStock.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("إعادة الطلب (${snapshot.reorderSuggestions.size})") })
            }

            when (selectedTab) {
                0 -> {
                    if (snapshot.profitability.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("لا توجد بيانات مبيعات لتحليل الربحية بعد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(snapshot.profitability, key = { it.productId }) { row ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(row.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                "المباع: ${row.unitsSold.stripTrailingZeros().toPlainString()} ${row.unitLabel} · الإيراد: ${MoneyFormatter.format(row.revenue)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                MoneyFormatter.format(row.grossProfit),
                                                fontWeight = FontWeight.Bold,
                                                color = if (row.grossProfit >= BigDecimal.ZERO) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                                            )
                                            Text(
                                                "هامش ${row.marginPercent.stripTrailingZeros().toPlainString()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("رأس المال المجمّد بالراكد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    MoneyFormatter.format(snapshot.totalDeadStockCapital),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFC62828)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15, 30, 60).forEach { days ->
                                    FilterChip(
                                        selected = deadStockDays == days,
                                        onClick = { deadStockDays = days },
                                        label = { Text("${days}ي", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                        if (snapshot.deadStock.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("🎉 ممتاز! لا توجد أصناف راكدة ضمن هذه الفترة", color = Color(0xFF2E7D32))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(snapshot.deadStock, key = { it.productId }) { row ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(row.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    if (row.daysSinceLastSale == null) "لم يُبع أبداً"
                                                    else "آخر بيع قبل ${row.daysSinceLastSale} يوم (${row.lastSaleDate})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFE65100)
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(MoneyFormatter.format(row.stockCostValue), fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                                Text("${row.stock} ${row.stockUnit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("التكلفة التقديرية لإعادة الطلب", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    MoneyFormatter.format(snapshot.totalReorderCost),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (snapshot.reorderSuggestions.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("✅ جميع الأصناف ضمن مستويات مخزون آمنة", color = Color(0xFF2E7D32))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(snapshot.reorderSuggestions, key = { it.productId }) { row ->
                                    val isCritical = row.urgency == "CRITICAL"
                                    val accent = if (isCritical) Color(0xFFC62828) else Color(0xFFE65100)
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(row.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                                Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                                                    Text(
                                                        if (isCritical) "عاجل" else "قريباً",
                                                        color = accent,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                "المتوفر: ${row.currentStock} ${row.stockUnit}" +
                                                    (if (row.daysOfCover != null) " · يكفي ${row.daysOfCover} يوم" else "") +
                                                    (if (row.avgDailySales > BigDecimal.ZERO) " · معدل ${row.avgDailySales.stripTrailingZeros().toPlainString()}/يوم" else ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "مقترح: ${row.suggestedQty} ${row.stockUnit} (${MoneyFormatter.format(row.estimatedCost)})",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                TextButton(
                                                    onClick = { onNavigate(transactionsRoute(autoOpen = true, type = "شراء", productId = row.productId)) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                ) {
                                                    Text("شراء الآن ←", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
