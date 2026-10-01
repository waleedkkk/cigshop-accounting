package com.cigshop.accounting.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.navigation.invoiceRoute
import com.cigshop.accounting.ui.navigation.partyStatementRoute

sealed class SearchResult(val type: String, val title: String, val subtitle: String) {
    class TransactionResult(val tx: TxItem) : SearchResult("معاملة", "${tx.party} — ${tx.type}", "${MoneyFormatter.format(tx.total)} • ${tx.date}")
    class ExpenseResult(val exp: ExpItem) : SearchResult("مصروف", exp.category, "${exp.notes} • ${MoneyFormatter.format(exp.amount)}")
    class ProductResult(val product: ProductItem) : SearchResult("منتج", product.name, "${product.sku} • ${product.stock} ${product.stockUnit}")
    class PartyResult(val party: Party) : SearchResult(if (party.type == PartyKind.CUSTOMER) "عميل" else "مورد", party.name, "${party.phone} • ${party.address}")
}

@Composable
fun SearchScreen(modifier: Modifier = Modifier, onNavigate: (String) -> Unit = {}) {
    var query by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf<ProductItem?>(null) }
    var selectedExpense by remember { mutableStateOf<ExpItem?>(null) }
    var deletingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var adjustingProduct by remember { mutableStateOf<ProductItem?>(null) }

    val results = remember(query) {
        if (query.length < 2) emptyList()
        else {
            val q = query.lowercase()
            val txResults = TransactionStore.transactions.filter {
                it.party.lowercase().contains(q) || it.type.contains(q)
            }.map { SearchResult.TransactionResult(it) }

            val expResults = ExpenseStore.expenses.filter {
                it.category.contains(q) || it.notes.lowercase().contains(q)
            }.map { SearchResult.ExpenseResult(it) }

            val productResults = InventoryStore.products.filter {
                it.name.lowercase().contains(q) || it.sku.lowercase().contains(q)
            }.map { SearchResult.ProductResult(it) }

            val partyResults = (PartyStore.customers + PartyStore.suppliers).filter {
                it.name.lowercase().contains(q) || it.phone.contains(q)
            }.map { SearchResult.PartyResult(it) }

            txResults + expResults + productResults + partyResults
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("بحث", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("ابحث عن عميل، منتج، معاملة...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (query.length >= 2) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("${results.size} نتيجة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (query.length < 2) {
            EmptyState(message = "اكتب حرفين على الأقل للبحث")
        } else if (results.isEmpty()) {
            EmptyState(message = "لا توجد نتائج لـ \"$query\"")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results) { result ->
                    SearchResultRow(result) {
                        when (result) {
                            is SearchResult.TransactionResult -> onNavigate(invoiceRoute(result.tx.id))
                            is SearchResult.PartyResult -> onNavigate(partyStatementRoute(result.party.name))
                            is SearchResult.ProductResult -> selectedProduct = result.product
                            is SearchResult.ExpenseResult -> selectedExpense = result.exp
                        }
                    }
                }
            }
        }
    }

    // Product detail dialog with action buttons
    selectedProduct?.let { product ->
        AlertDialog(
            onDismissRequest = { selectedProduct = null },
            title = { Text(product.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("الكود", product.sku)
                    DetailRow("سعر البيع", MoneyFormatter.format(product.price))
                    if (product.safeCostPrice > java.math.BigDecimal.ZERO) DetailRow("سعر التكلفة", MoneyFormatter.format(product.safeCostPrice))
                    DetailRow("المخزون", "${product.stock} ${product.stockUnit}")
                    if (product.safeCategory.isNotBlank()) DetailRow("التصنيف", product.safeCategory)
                    if (product.safeCostPrice > java.math.BigDecimal.ZERO) {
                        val profit = product.price - product.safeCostPrice
                        DetailRow("الربح", MoneyFormatter.format(profit))
                        DetailRow("قيمة المخزون", MoneyFormatter.format(product.safeCostPrice * java.math.BigDecimal(product.stock)))
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    // Action buttons
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (CurrentUser.canAddSale) {
                            Button(
                                onClick = { val pid = selectedProduct?.id ?: ""; selectedProduct = null; onNavigate("transactions?autoOpen=true&type=بيع&productId=$pid") },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF2E7D32))
                            ) { Text("بيع", fontSize = 12.sp) }
                        }
                        if (CurrentUser.canAddPurchase) {
                            Button(
                                onClick = { val pid = selectedProduct?.id ?: ""; selectedProduct = null; onNavigate("transactions?autoOpen=true&type=شراء&productId=$pid") },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF1565C0))
                            ) { Text("شراء", fontSize = 12.sp) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (CurrentUser.canEditData) {
                            OutlinedButton(
                                onClick = { selectedProduct = null; adjustingProduct = product },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("تعديل مخزون", fontSize = 12.sp) }
                        }
                        if (CurrentUser.canDeleteData) {
                            OutlinedButton(
                                onClick = { selectedProduct = null; deletingProduct = product },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) { Text("حذف", fontSize = 12.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedProduct = null }) { Text("إغلاق") } }
        )
    }

    // Delete product confirmation
    deletingProduct?.let { product ->
        ConfirmDeleteDialog(
            itemName = product.name,
            onConfirm = {
                InventoryStore.remove(product.id)
                deletingProduct = null
            },
            onDismiss = { deletingProduct = null }
        )
    }

    // Adjust stock dialog — same delta-based approach as InventoryScreen
    adjustingProduct?.let { product ->
        var deltaStr by remember { mutableStateOf("") }
        val isKilo = product.mode == "كيلو"
        val currentStockDisplay = if (isKilo) {
            val kg = product.stock / 1000.0
            if (kg == kg.toLong().toDouble()) "${kg.toLong()} كيلو" else "${"%.2f".format(kg)} كيلو"
        } else "${product.stock} ${product.stockUnit}"
        val delta = if (isKilo) ((deltaStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else deltaStr.toIntOrNull() ?: 0
        val newStock = (product.stock + delta).coerceAtLeast(0)
        val newStockDisplay = if (isKilo) {
            val kg = newStock / 1000.0
            if (kg == kg.toLong().toDouble()) "${kg.toLong()} كيلو" else "${"%.2f".format(kg)} كيلو"
        } else "$newStock ${product.stockUnit}"

        AlertDialog(
            onDismissRequest = { adjustingProduct = null },
            title = { Text("تعديل مخزون ${product.name}", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المخزون الحالي: $currentStockDisplay", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = deltaStr,
                        onValueChange = { input ->
                            deltaStr = if (isKilo) input.filter { c -> c.isDigit() || c == '-' || c == '+' || c == '.' }
                                        else input.filter { c -> c.isDigit() || c == '-' || c == '+' }
                        },
                        label = { Text(if (isKilo) "الكمية بالكيلو (+ إضافة / - سحب)" else "الكمية (+ إضافة / - سحب)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (isKilo) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Number)
                    )
                    Text(
                        "المخزون بعد التعديل: $newStockDisplay",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (newStock <= 0) androidx.compose.ui.graphics.Color(0xFF880000) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (delta != 0) {
                            InventoryStore.adjustStock(product.id, delta)
                            adjustingProduct = null
                        }
                    },
                    enabled = delta != 0
                ) { Text("تأكيد") }
            },
            dismissButton = { TextButton(onClick = { adjustingProduct = null }) { Text("إلغاء") } }
        )
    }

    // Expense detail dialog
    selectedExpense?.let { expense ->
        val statusLabel = when (expense.status) { "FULL" -> "مسدد"; "PARTIAL" -> "جزئي"; else -> "غير مسدد" }
        AlertDialog(
            onDismissRequest = { selectedExpense = null },
            title = { Text(expense.category, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("المبلغ", MoneyFormatter.format(expense.amount))
                    DetailRow("التاريخ", expense.date)
                    DetailRow("الحالة", statusLabel)
                    if (expense.due > java.math.BigDecimal.ZERO) DetailRow("المتبقي", MoneyFormatter.format(expense.due))
                    if (expense.notes.isNotBlank()) DetailRow("ملاحظات", expense.notes)
                    if (expense.safePaymentMethod.isNotBlank()) DetailRow("طريقة الدفع", expense.safePaymentMethod)
                    if (expense.safeDueDate.isNotBlank()) DetailRow("تاريخ الاستحقاق", expense.safeDueDate)
                }
            },
            confirmButton = { TextButton(onClick = { selectedExpense = null }) { Text("إغلاق") } }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SearchResultRow(result: SearchResult, onClick: () -> Unit) {
    val typeColor = when (result) {
        is SearchResult.TransactionResult -> MaterialTheme.colorScheme.secondary
        is SearchResult.ExpenseResult -> MaterialTheme.colorScheme.error
        is SearchResult.ProductResult -> MaterialTheme.colorScheme.primary
        is SearchResult.PartyResult -> MaterialTheme.colorScheme.tertiary
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(result.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                Text(result.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(result.type, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = typeColor,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(typeColor.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
}