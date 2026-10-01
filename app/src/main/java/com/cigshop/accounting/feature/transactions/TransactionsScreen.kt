package com.cigshop.accounting.feature.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import com.cigshop.accounting.ui.components.GradientHeader
import com.cigshop.accounting.ui.components.ProductImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import com.cigshop.accounting.ui.navigation.Screen
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.DateFilter
import com.cigshop.accounting.ui.components.DateFilterChips
import com.cigshop.accounting.ui.components.CustomDateHolder
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import java.math.BigDecimal

@Composable
fun TransactionsScreen(
    modifier: Modifier = Modifier,
    autoOpenAdd: Boolean = false,
    defaultType: String = "",
    preselectedProductId: String = "",
    onNavigateToInvoice: (String) -> Unit = {},
    onNavigate: (String) -> Unit = {}
) {
    var showAddDialog by remember { mutableStateOf(autoOpenAdd) }
    var initialType by remember { mutableStateOf(defaultType) }
    var initialProductId by remember { mutableStateOf(preselectedProductId) }
    var filterType by remember { mutableStateOf("الكل") }
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var deletingTx by remember { mutableStateOf<TxItem?>(null) }
    var editingTx by remember { mutableStateOf<TxItem?>(null) }
    var paymentHistoryTx by remember { mutableStateOf<TxItem?>(null) }
    var payingTx by remember { mutableStateOf<TxItem?>(null) }
    var subscriptionLimitMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var deleteFailedMessage by remember { mutableStateOf<String?>(null) }
    var displayCount by remember { mutableIntStateOf(50) }

    val txSize = TransactionStore.transactions.size
    val dateFiltered = remember(txSize, dateFilter, CustomDateHolder.selectedDate) {
        TransactionStore.filteredByDate(dateFilter)
    }
    val filtered = remember(dateFiltered, filterType) {
        when (filterType) {
            "مبيعات" -> dateFiltered.filter { it.type == "بيع" }
            "مشتريات" -> dateFiltered.filter { it.type == "شراء" }
            "مرتجعات" -> dateFiltered.filter { it.type == "مرتجع" }
            else -> dateFiltered
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        GradientHeader(contentPadding = PaddingValues(0.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                // Title row
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("المعاملات", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    // Inline daily summary
                    Text("▲ ${MoneyFormatter.format(TransactionStore.todaySales())}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                    Spacer(Modifier.width(8.dp))
                    Text("▼ ${MoneyFormatter.format(TransactionStore.todayPurchases())}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1565C0))
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { onNavigate(Screen.Search.route) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { onNavigate(Screen.Settings.route) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
                // Type filter chips
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    listOf("الكل", "مبيعات", "مشتريات", "مرتجعات").forEach { label ->
                        FilterChip(selected = filterType == label, onClick = { filterType = label }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                // Date filter chips
                DateFilterChips(selected = dateFilter, onSelect = { dateFilter = it })
                Spacer(modifier = Modifier.height(4.dp))
                if (CurrentUser.canAddSale) {
                    Button(
                        onClick = { initialType = ""; showAddDialog = true },
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) { Text("+ معاملة جديدة", fontSize = 13.sp) }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyState(
                message = "لا توجد معاملات بعد",
                actionLabel = "ابدأ ببيعة جديدة!",
                onAction = { initialType = "بيع"; showAddDialog = true }
            )
        } else {
            val paginatedTx = filtered.take(displayCount)
            val hasMore = displayCount < filtered.size
            LaunchedEffect(filterType, dateFilter) { displayCount = 50 }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(paginatedTx, key = { _, t -> t.id }) { idx, tx ->
                    TransactionRow(
                        tx,
                        onEdit = { if (CurrentUser.canEditData) editingTx = tx },
                        onDelete = { if (CurrentUser.canDeleteData) deletingTx = tx },
                        onInvoice = { onNavigateToInvoice(tx.id) },
                        onPayment = { payingTx = tx },
                        onShowHistory = { paymentHistoryTx = tx },
                        showEdit = CurrentUser.canEditData,
                        showDelete = CurrentUser.canDeleteData,
                        index = idx
                    )
                }
                if (hasMore) {
                    item {
                        LaunchedEffect(Unit) { displayCount += 50 }
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
    // Centered success overlay
    successMessage?.let { msg ->
        LaunchedEffect(msg) { kotlinx.coroutines.delay(2000); successMessage = null }
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        "تمت المعاملة بنجاح",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        msg.substringAfter("\n"),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    }

    // Subscription limit alert
    subscriptionLimitMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { subscriptionLimitMessage = null },
            title = { Text("حد الباقة المجانية") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { subscriptionLimitMessage = null }) { Text("حسناً") }
            }
        )
    }

    if (showAddDialog) {
        AddTransactionDialog(
            preselectedType = initialType,
            preselectedProductId = initialProductId,
            onDismiss = { showAddDialog = false; initialType = ""; initialProductId = "" },
            onConfirm = { party, type, total, paid, lineItems, discount, taxPercent, paymentMethod, dueDate, discountType, discountValue ->
                if (!SubscriptionManager.canAddTransaction()) {
                    subscriptionLimitMessage = "⚠️ وصلت للحد الأقصى (${SubscriptionManager.txMonthlyLimit} معاملة هذا الشهر) في الباقة المجانية. تواصل مع المسؤول للترقية."
                    showAddDialog = false
                    initialType = ""
                } else {
                    try {
                        val tx = TransactionStore.add(party, type, total, paid, lineItems, discount, taxPercent, paymentMethod, dueDate, discountType, discountValue)
                        AuditLogStore.log("إضافة", "معاملة ${tx.type}", "${tx.party} — ${MoneyFormatter.format(tx.total)}")
                        showAddDialog = false
                        initialType = ""
                        successMessage = "✅ تمت المعاملة بنجاح\n${tx.type} — ${MoneyFormatter.format(tx.total)}"
                    } catch (e: IllegalStateException) {
                        subscriptionLimitMessage = "⚠️ ${e.message}"
                    }
                }
            }
        )
    }

    deletingTx?.let { tx ->
        ConfirmDeleteDialog(
            itemName = "${tx.type} — ${tx.party}",
            onConfirm = {
                try {
                    TransactionStore.remove(tx.id)
                    AuditLogStore.log("حذف", "معاملة", "${tx.party} — ${MoneyFormatter.format(tx.total)}")
                } catch (e: Exception) {
                    deleteFailedMessage = "فشل حذف المعاملة: ${e.message}"
                }
                deletingTx = null
            },
            onDismiss = { deletingTx = null }
        )
    }

    deleteFailedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteFailedMessage = null },
            confirmButton = { TextButton(onClick = { deleteFailedMessage = null }) { Text("حسناً") } },
            title = { Text("فشل الحذف") },
            text = { Text(msg) }
        )
    }

    editingTx?.let { tx ->
        EditTransactionDialog(
            tx = tx,
            onDismiss = { editingTx = null },
            onSave = { party, type, total, paid, discount, taxPercent ->
                TransactionStore.update(tx.id, party, type, total, paid, null, discount, taxPercent)
                editingTx = null
            }
        )
    }

    paymentHistoryTx?.let { tx ->
        TxPaymentHistoryDialog(
            tx = tx,
            onDismiss = { paymentHistoryTx = null },
            onAddPayment = { paymentHistoryTx = null; payingTx = tx }
        )
    }

    payingTx?.let { tx ->
        TxAddPaymentDialog(
            tx = tx,
            onDismiss = { payingTx = null },
            onPay = { amount, method ->
                TransactionStore.recordPayment(tx.id, amount, method)
                AuditLogStore.log("دفعة", "معاملة ${tx.type}", "${tx.party} — ${MoneyFormatter.format(amount)}")
                payingTx = null
            }
        )
    }
}

@Composable
private fun TransactionRow(tx: TxItem, onEdit: () -> Unit, onDelete: () -> Unit, onInvoice: () -> Unit, onPayment: () -> Unit = {}, onShowHistory: () -> Unit = {}, showEdit: Boolean = true, showDelete: Boolean = true, index: Int = 0) {
    val accentColor = when (tx.type) {
        "بيع" -> Color(0xFF2E7D32)
        "مرتجع" -> Color(0xFFE65100)
        else -> Color(0xFF1565C0)
    }
    val statusColor = when (tx.status) {
        "FULL" -> Color(0xFF2E7D32)
        "PARTIAL" -> Color(0xFFE65100)
        else -> Color(0xFFC62828)
    }

    Card(
        modifier = Modifier.fillMaxWidth().animateListItem(index).pressEffect().clickable(onClick = onInvoice).shadow(2.dp, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accentColor, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                // Row 1: Party + Type badge + Total + Date + Actions
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx.party, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tx.type, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp), color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(accentColor).padding(horizontal = 5.dp, vertical = 1.dp))
                    Spacer(modifier = Modifier.weight(1f))
                    Text(MoneyFormatter.format(tx.total), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                }
                // Row 2: Date + Info tags
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tx.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    val partyBalance = remember(tx.party, TransactionStore.transactions.size) { TransactionStore.partyBalance(tx.party) }
                    if (partyBalance > BigDecimal.ZERO && partyBalance.compareTo(tx.due) != 0) {
                        Text("إجمالي الدين: ${MoneyFormatter.format(partyBalance)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color(0xFFD32F2F))
                    }
                    if (tx.due > BigDecimal.ZERO) {
                        Text("متبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.error)
                    }
                    if (tx.discount > BigDecimal.ZERO) {
                        Text("خصم: ${MoneyFormatter.format(tx.discount)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.secondary)
                    }
                    if (tx.tax > BigDecimal.ZERO) {
                        Text("ض: ${MoneyFormatter.format(tx.tax)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.outline)
                    }
                }
                // Row 3: Status badge + Action buttons
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tx.statusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp), color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor).padding(horizontal = 8.dp, vertical = 2.dp))
                    Spacer(modifier = Modifier.weight(1f))
                    if (tx.status != "FULL" && tx.due > BigDecimal.ZERO) {
                        TextButton(onClick = onShowHistory, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                            Text("📋", fontSize = 14.sp)
                        }
                        TextButton(onClick = onPayment, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("+ دفعة", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (showDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (showEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Edit, "تعديل", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTransactionDialog(
    preselectedType: String,
    preselectedProductId: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, String, BigDecimal, BigDecimal, List<TxLineItem>, BigDecimal, BigDecimal, String, String, String, BigDecimal) -> Unit
) {
    var txType by remember { mutableStateOf(if (preselectedType == "شراء") "شراء" else if (preselectedType == "مرتجع") "مرتجع" else "بيع") }
    val isSale = txType == "بيع"
    val isReturn = txType == "مرتجع"
    var discountStr by remember { mutableStateOf("") }
    var discountType by remember { mutableStateOf("FIXED") }
    var taxPercentStr by remember { mutableStateOf(SettingsStore.defaultTaxRate) }
    val lineItems = remember { mutableStateListOf<TxLineItem>() }
    var lineItemsBeforeScan by remember { mutableStateOf<List<TxLineItem>>(emptyList()) }
    // Payment mode: "مدفوع" | "جزئي" | "آجل"
    var paymentMode by remember { mutableStateOf("مدفوع") }
    var partialPaidStr by remember { mutableStateOf("") }
    var selectedPaymentMethod by remember { mutableStateOf("تحويل") }
    var dueDaysStr by remember { mutableStateOf(if (SettingsStore.defaultPaymentDays > 0) SettingsStore.defaultPaymentDays.toString() else "7") }

    val partyList = when (txType) {
        "بيع" -> PartyStore.customers
        "شراء" -> PartyStore.suppliers
        "مرتجع" -> PartyStore.customers + PartyStore.suppliers
        else -> PartyStore.customers
    }
    var selectedParty by remember { mutableStateOf<Party?>(partyList.find { it.name == "زبون نقدي" }) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var partySearchText by remember { mutableStateOf(selectedParty?.name ?: "") }
    var showQuickAddParty by remember { mutableStateOf(false) }
    var partyEditMode by remember { mutableStateOf(selectedParty == null) }
    var showPartyStats by remember { mutableStateOf(false) }

    var productDropdownExpanded by remember { mutableStateOf(false) }
    var productSearchText by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf<ProductItem?>(null) }
    var qtyStr by remember { mutableStateOf("") }
    var purchasePriceStr by remember { mutableStateOf("") }
    var showQuickAddProduct by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showBarcodeDisabledMsg by remember { mutableStateOf(false) }
    var scannedBarcode by remember { mutableStateOf("") }
    var outOfStockMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(txType) {
        val defaultParty = when (txType) {
            "بيع" -> PartyStore.customers.find { it.name == "زبون نقدي" }
            "شراء" -> PartyStore.suppliers.find { it.name == "مورد نقدي" }
            else -> null
        }
        selectedParty = defaultParty
        partySearchText = defaultParty?.name ?: ""
        partyEditMode = (defaultParty == null)
        showPartyStats = false
        productSearchText = ""
        purchasePriceStr = ""
        if (txType == "مرتجع") { selectedProduct = null; lineItems.clear() }
    }

    // Auto-add preselected product (from search screen)
    LaunchedEffect(preselectedProductId) {
        if (preselectedProductId.isNotBlank() && lineItems.isEmpty()) {
            val product = InventoryStore.products.find { it.id == preselectedProductId }
            if (product != null) {
                selectedProduct = product
                productSearchText = product.name
                qtyStr = if (product.mode == "كيلو") "1" else "1"
            }
        }
    }

    val computedTotal = if (lineItems.isNotEmpty()) lineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.lineTotal } else BigDecimal.ZERO
    val effectiveTotal = computedTotal

    // Credit limit warning (computed at function scope so both text and confirmButton can access)
    val creditLimitWarning: String = run {
        if (!isSale) return@run ""
        val party = selectedParty ?: return@run ""
        val limit = party.safeCreditLimit
        if (limit <= BigDecimal.ZERO) return@run ""
        if (paymentMode == "مدفوع") return@run ""
        val currentDebt = TransactionStore.partyBalance(party.name)
        val newDue = when (paymentMode) {
            "آجل" -> effectiveTotal
            "جزئي" -> {
                val pp = try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                (effectiveTotal - pp).coerceAtLeast(BigDecimal.ZERO)
            }
            else -> BigDecimal.ZERO
        }
        val totalAfter = currentDebt + newDue
        if (totalAfter > limit) {
            "⚠️ تجاوز حد الائتمان!\nالحد: ${MoneyFormatter.format(limit)} | الدين الحالي: ${MoneyFormatter.format(currentDebt)} | بعد المعاملة: ${MoneyFormatter.format(totalAfter)}"
        } else ""
    }

    // Wizard step state — 2 steps: details + payment
    var currentStep by remember { mutableIntStateOf(0) }
    val stepTitles = listOf("🏷️ التفاصيل", "💳 الدفع والتأكيد")
    val canGoNext = lineItems.isNotEmpty() && selectedParty != null

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Title
                Text(
                    "معاملة جديدة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    textAlign = TextAlign.Start
                )
                // Stepper indicator
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    stepTitles.forEachIndexed { index, title ->
                        val isActive = index == currentStep
                        val isDone = index < currentStep
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isDone -> MaterialTheme.colorScheme.secondary
                                            isActive -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                            ) {
                                Text(
                                    if (isDone) "✓" else "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isDone || isActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
                HorizontalDivider()

                // Content area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ─── Step 0: Type Selection (always) ───
                    if (currentStep == 0) {
                        Text("🏷️ نوع المعاملة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = txType == "بيع", onClick = { txType = "بيع" }, label = { Text("بيع") })
                            if (CurrentUser.canAddPurchase) {
                                FilterChip(selected = txType == "شراء", onClick = { txType = "شراء" }, label = { Text("شراء") })
                            }
                            FilterChip(selected = txType == "مرتجع", onClick = { txType = "مرتجع"; selectedProduct = null; lineItems.clear() }, label = { Text("مرتجع") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFE65100), selectedLabelColor = Color.White))
                        }
                        HorizontalDivider()
                    }

                    // ─── Party Content (always in step 0) ───
                    if (currentStep == 0) {
                        if (selectedParty != null && !partyEditMode) {
                            // Compact chip mode
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("👤", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            selectedParty?.name ?: "",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showPartyStats = !showPartyStats },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Text("📊", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(
                                    onClick = { partyEditMode = true; partySearchText = ""; showPartyStats = false },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Edit, "تغيير", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                            // Expandable stats card
                            AnimatedVisibility(visible = showPartyStats) {
                                val party = selectedParty ?: return@AnimatedVisibility
                                val statsType = when {
                                    isReturn -> if (party.type == PartyKind.CUSTOMER) "بيع" else "شراء"
                                    isSale   -> "بيع"
                                    else     -> "شراء"
                                }
                                val totalVolume = TransactionStore.transactions
                                    .filter { it.party.trim() == party.name.trim() && it.type == statsType }
                                    .fold(BigDecimal.ZERO) { acc, tx -> acc + tx.total }
                                val currentDebt = TransactionStore.partyBalance(party.name)
                                val creditLimit = party.safeCreditLimit

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                if (isReturn) "إجمالي التعاملات السابقة"
                                                else if (isSale) "إجمالي المبيعات"
                                                else "إجمالي المشتريات",
                                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(MoneyFormatter.format(totalVolume), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("الدين الحالي", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                MoneyFormatter.format(currentDebt),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (currentDebt > BigDecimal.ZERO) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        if (creditLimit > BigDecimal.ZERO) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("حد الائتمان", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(MoneyFormatter.format(creditLimit), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Full dropdown mode
                            Text("👤 ${when (txType) { "بيع" -> "اختر الزبون"; "شراء" -> "اختر المورد"; else -> "اختر الطرف" }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            BackHandler(enabled = dropdownExpanded) { dropdownExpanded = false }
                            ExposedDropdownMenuBox(expanded = dropdownExpanded, onExpandedChange = { expanded ->
                                dropdownExpanded = expanded
                                if (expanded) partySearchText = ""
                            }) {
                                OutlinedTextField(
                                    value = partySearchText,
                                    onValueChange = { typed ->
                                        partySearchText = typed
                                        dropdownExpanded = true
                                    },
                                    label = { Text(when (txType) { "بيع" -> "👤 الزبون"; "شراء" -> "👤 المورد"; else -> "👤 الطرف" }) },
                                    placeholder = { Text(selectedParty?.name ?: "") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    singleLine = true
                                )
                                val filteredParties = if (partySearchText.isBlank()) partyList else partyList.filter {
                                    it.name.contains(partySearchText, ignoreCase = true)
                                }
                                DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                                    filteredParties.forEach { party ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Text(party.name, style = MaterialTheme.typography.bodyMedium)
                                                        if (txType == "مرتجع") {
                                                            Text(
                                                                if (party.type == PartyKind.CUSTOMER) "زبون" else "مورد",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (party.type == PartyKind.CUSTOMER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                                                            )
                                                        }
                                                    }
                                                    Text(party.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            },
                                            onClick = { selectedParty = party; partySearchText = party.name; dropdownExpanded = false; partyEditMode = false; selectedProduct = null; if (isReturn) lineItems.clear(); if (party.name == "زبون نقدي" || party.name == "مورد نقدي") paymentMode = "مدفوع" }
                                        )
                                    }
                                    if (txType != "مرتجع") {
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("+ إضافة ${if (isSale) "زبون" else "مورد"} جديد", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary) },
                                            onClick = { dropdownExpanded = false; showQuickAddParty = true }
                                        )
                                    }
                                }
                            }

                            if (selectedParty == null) {
                                Text("💡 اختر ${if (isSale) "الزبون" else "المورد"} للمتابعة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    // ─── Products Content (always in step 0) ───
                    if (currentStep == 0) {
                        HorizontalDivider()
                            Text(
                                "📦 المنتجات ${if (lineItems.isNotEmpty()) "(${lineItems.size})" else "(إلزامي)"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (lineItems.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (InventoryStore.products.isNotEmpty()) {
                                val availableProducts = if (txType == "مرتجع" && selectedParty != null) {
                                    val sp = selectedParty ?: return@Column
                                    val isCustomerReturn = sp.type == PartyKind.CUSTOMER
                                    val relatedTxType = if (isCustomerReturn) "بيع" else "شراء"
                                    val purchasedProductIds = TransactionStore.transactions
                                        .filter { it.party == sp.name && it.type == relatedTxType }
                                        .flatMap { it.safeLineItems }
                                        .map { it.productId }
                                        .toSet()
                                    InventoryStore.products.filter { it.id in purchasedProductIds }
                                } else if (isSale) {
                                    InventoryStore.products.filter { it.stock > 0 }
                                } else {
                                    InventoryStore.products
                                }

                                if (txType == "مرتجع" && selectedParty != null && availableProducts.isEmpty()) {
                                    val noItemsMsg = if ((selectedParty ?: return@Column).type == PartyKind.CUSTOMER) "⚠️ لا توجد منتجات مُباعة لهذا العميل" else "⚠️ لا توجد منتجات مُشتراة من هذا المورد"
                                    Text(noItemsMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }

                                BackHandler(enabled = productDropdownExpanded) { productDropdownExpanded = false }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ExposedDropdownMenuBox(expanded = productDropdownExpanded, onExpandedChange = { productDropdownExpanded = it }, modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                            value = productSearchText,
                                            onValueChange = { typed ->
                                                productSearchText = typed
                                                productDropdownExpanded = typed.isNotBlank()
                                            },
                                            label = { Text("🔍 اختر منتج") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productDropdownExpanded) },
                                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                                            singleLine = true
                                        )
                                        val filteredProducts = availableProducts.filter {
                                            it.name.contains(productSearchText, ignoreCase = true)
                                        }
                                        DropdownMenu(expanded = productDropdownExpanded, onDismissRequest = { productDropdownExpanded = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                                            filteredProducts.forEach { product ->
                                                val returnableQty = if (txType == "مرتجع" && selectedParty != null) {
                                                    val sp = selectedParty ?: return@forEach
                                                    val isCustomerReturn = sp.type == PartyKind.CUSTOMER
                                                    val relatedTxType = if (isCustomerReturn) "بيع" else "شراء"
                                                    val totalBought = TransactionStore.transactions
                                                        .filter { it.party == sp.name && it.type == relatedTxType }
                                                        .flatMap { it.safeLineItems }
                                                        .filter { it.productId == product.id }
                                                        .sumOf { it.quantity }
                                                    val totalReturned = TransactionStore.transactions
                                                        .filter { it.party == sp.name && it.type == "مرتجع" }
                                                        .flatMap { it.safeLineItems }
                                                        .filter { it.productId == product.id }
                                                        .sumOf { it.quantity }
                                                    val netReturnable = totalBought - totalReturned
                                                    // For supplier returns, can't return more than current stock
                                                    if (!isCustomerReturn) minOf(netReturnable, product.stock) else netReturnable
                                                } else 0
                                                val stockColor = if (product.stock <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                                DropdownMenuItem(
                                                    text = {
                                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            if (SettingsStore.showProductImages) {
                                                                ProductImage(
                                                                    imagePath = product.imagePath,
                                                                    imageUrl = product.imageUrl,
                                                                    productName = product.name,
                                                                    size = 36.dp,
                                                                    shape = RoundedCornerShape(8.dp)
                                                                )
                                                            }
                                                            Text(product.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                            Column(horizontalAlignment = Alignment.End) {
                                                                Text(MoneyFormatter.format(product.price) + product.priceUnit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                                if (txType == "مرتجع") {
                                                                    Text("قابل للإرجاع: $returnableQty", style = MaterialTheme.typography.labelSmall, color = if (returnableQty <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                                                                } else {
                                                                    val stockText = if (product.mode == "كيلو") "مخزون: ${formatKiloStock(product.stock)}" else "مخزون: ${product.stock}"
                                                                    Text(stockText, style = MaterialTheme.typography.labelSmall, color = stockColor)
                                                                }
                                                                if (product.offerEnabled && product.offerBuyQty > 0) {
                                                                    Text("🎁 ${product.offerDescription}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onClick = { selectedProduct = product; productSearchText = product.name; productDropdownExpanded = false
                                                        if (txType == "مرتجع") {
                                                            // Customer return → refund at selling price; supplier return → use cost price
                                                            if (selectedParty?.type == PartyKind.CUSTOMER) purchasePriceStr = product.price.toPlainString()
                                                            else if (product.safeCostPrice > BigDecimal.ZERO) purchasePriceStr = product.safeCostPrice.toPlainString()
                                                        } else if (!isSale && product.safeCostPrice > BigDecimal.ZERO) purchasePriceStr = product.safeCostPrice.toPlainString()
                                                    },
                                                    enabled = if (txType == "مرتجع") returnableQty > 0 else (!isSale || product.stock > 0)
                                                )
                                            }
                                            if (txType != "مرتجع" && !isSale) {
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("+ إضافة منتج جديد", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary) },
                                                    onClick = { productDropdownExpanded = false; showQuickAddProduct = true }
                                                )
                                            }
                                        }
                                    }
                                    if (!FeatureFlagManager.isHidden("barcode_scanner")) {
                                        IconButton(
                                            onClick = {
                                                if (FeatureFlagManager.isEnabled("barcode_scanner")) {
                                                    lineItemsBeforeScan = lineItems.toList(); showBarcodeScanner = true
                                                } else {
                                                    showBarcodeDisabledMsg = true
                                                }
                                            },
                                            modifier = Modifier.size(48.dp),
                                            colors = IconButtonDefaults.iconButtonColors(containerColor = if (!FeatureFlagManager.isEnabled("barcode_scanner")) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.secondaryContainer)
                                        ) {
                                            Text("📷", style = MaterialTheme.typography.titleMedium,
                                                color = if (!FeatureFlagManager.isEnabled("barcode_scanner")) LocalContentColor.current.copy(alpha = 0.4f) else LocalContentColor.current)
                                        }
                                    }
                                }

                                if (selectedProduct != null) {
                                    val prod = selectedProduct ?: return@Column
                                    val sp = selectedParty
                                    val availableStock = prod.stock - lineItems.filter { it.productId == prod.id }.sumOf { it.quantity }
                                    val maxReturnQty = if (txType == "مرتجع" && sp != null) {
                                        val isCustomerReturn = sp.type == PartyKind.CUSTOMER
                                        val relatedTxType = if (isCustomerReturn) "بيع" else "شراء"
                                        val totalBought = TransactionStore.transactions
                                            .filter { it.party == sp.name && it.type == relatedTxType }
                                            .flatMap { it.safeLineItems }
                                            .filter { it.productId == prod.id }
                                            .sumOf { it.quantity }
                                        val totalReturned = TransactionStore.transactions
                                            .filter { it.party == sp.name && it.type == "مرتجع" }
                                            .flatMap { it.safeLineItems }
                                            .filter { it.productId == prod.id }
                                            .sumOf { it.quantity }
                                        val alreadyInLineItems = lineItems.filter { it.productId == prod.id }.sumOf { it.quantity }
                                        val netReturnable = (totalBought - totalReturned - alreadyInLineItems).coerceAtLeast(0)
                                        // For supplier returns, cap by current stock (can't return what was already sold)
                                        if (!isCustomerReturn) minOf(netReturnable, prod.stock) else netReturnable
                                    } else 0
                                    val isKiloProduct = prod.mode == "كيلو"
                                    val inputQtyGrams = if (isKiloProduct) {
                                        ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt()
                                    } else {
                                        qtyStr.toIntOrNull() ?: 0
                                    }
                                    val qtyExceeds = if (txType == "مرتجع") inputQtyGrams > maxReturnQty
                                        else if (isSale) inputQtyGrams > availableStock
                                        else false
                                    if (isSale && txType != "مرتجع" && availableStock <= 0) {
                                        Text("⚠️ هذا المنتج نفد من المخزون", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        val qtyLabel = if (isKiloProduct) "الكمية (كيلو)" else "الكمية (${prod.mode})"
                                        if (txType == "مرتجع") {
                                            val displayStock = if (isKiloProduct) formatKiloStock(maxReturnQty) else "$maxReturnQty ${prod.stockUnit}"
                                            Text("قابل للإرجاع: $displayStock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else if (isSale) {
                                            val displayStock = if (isKiloProduct) formatKiloStock(availableStock) else "$availableStock ${prod.stockUnit}"
                                            Text("المتوفر: $displayStock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            Text("سعر البيع الحالي: ${MoneyFormatter.format(prod.price)}${prod.priceUnit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = qtyStr,
                                                onValueChange = { if (isKiloProduct) qtyStr = it.filter { c -> c.isDigit() || c == '.' } else qtyStr = it.filter { c -> c.isDigit() } },
                                                label = { Text(qtyLabel) },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = if (isKiloProduct) KeyboardType.Decimal else KeyboardType.Number),
                                                isError = qtyExceeds,
                                                supportingText = if (qtyExceeds) {
                                                    { Text(if (txType == "مرتجع") "الكمية أكبر من القابلة للإرجاع" else "الكمية أكبر من المخزون المتوفر") }
                                                } else null
                                            )
                                            if (!isSale) {
                                                OutlinedTextField(
                                                    value = purchasePriceStr,
                                                    onValueChange = { purchasePriceStr = it.filter { c -> c.isDigit() || c == '.' } },
                                                    label = { Text(if (txType == "مرتجع" && selectedParty?.type == PartyKind.CUSTOMER) "سعر الاسترداد ال${prod.mode} (₪)" else "سعر شراء ال${prod.mode} (₪)") },
                                                    modifier = Modifier.weight(1f),
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val p = selectedProduct ?: return@Button
                                                val isKilo = p.mode == "كيلو"
                                                // For kilo: user enters in kilo (decimal), convert to grams internally
                                                val storedQty = if (isKilo) {
                                                    ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt()
                                                } else {
                                                    qtyStr.toIntOrNull() ?: 0
                                                }
                                                if (storedQty > 0) {
                                                    val unitPrice = if (isSale) p.price else {
                                                        try { BigDecimal(purchasePriceStr) } catch (_: Exception) { BigDecimal.ZERO }
                                                    }
                                                    if (unitPrice > BigDecimal.ZERO) {
                                                        var freeQty = 0
                                                        var offerSaving = BigDecimal.ZERO
                                                        if (isSale && p.offerEnabled && p.offerBuyQty > 0 && p.offerGetQty > 0) {
                                                            val groupSize = p.offerBuyQty + p.offerGetQty
                                                            val sets = storedQty / groupSize
                                                            freeQty = sets * p.offerGetQty
                                                            offerSaving = unitPrice * BigDecimal(freeQty)
                                                        }
                                                        val lineTotal = if (isKilo) {
                                                            unitPrice * BigDecimal(storedQty) / BigDecimal(1000)
                                                        } else {
                                                            unitPrice * BigDecimal(storedQty - freeQty)
                                                        }

                                                        val existingIdx = lineItems.indexOfFirst { it.productId == p.id }
                                                        if (existingIdx >= 0) {
                                                            val existing = lineItems[existingIdx]
                                                            val newQty = existing.quantity + storedQty
                                                            var newFreeQty = 0
                                                            var newOfferSaving = BigDecimal.ZERO
                                                            if (isSale && p.offerEnabled && p.offerBuyQty > 0 && p.offerGetQty > 0) {
                                                                val groupSize = p.offerBuyQty + p.offerGetQty
                                                                newFreeQty = (newQty / groupSize) * p.offerGetQty
                                                                newOfferSaving = unitPrice * BigDecimal(newFreeQty)
                                                            }
                                                            val newTotal = if (isKilo) {
                                                                unitPrice * BigDecimal(newQty) / BigDecimal(1000)
                                                            } else {
                                                                unitPrice * BigDecimal(newQty - newFreeQty)
                                                            }
                                                            lineItems[existingIdx] = existing.copy(quantity = newQty, lineTotal = newTotal, unitPrice = unitPrice, freeQty = newFreeQty, offerSaving = newOfferSaving)
                                                        } else {
                                                            lineItems.add(TxLineItem(p.id, p.name, storedQty, unitPrice, lineTotal, freeQty, offerSaving))
                                                        }
                                                        selectedProduct = null
                                                        qtyStr = ""
                                                        purchasePriceStr = ""
                                                    }
                                                }
                                            },
                                            enabled = run {
                                                val isKp = selectedProduct?.mode == "كيلو"
                                                val qtyOk = if (isKp) (qtyStr.toDoubleOrNull() ?: 0.0) > 0.0 else (qtyStr.toIntOrNull() ?: 0) > 0
                                                val inputGrams = if (isKp) ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else (qtyStr.toIntOrNull() ?: 0)
                                                qtyOk && (!isSale || inputGrams <= availableStock) && (isSale || purchasePriceStr.isNotBlank())
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                        ) { Text("➕ إضافة المنتج") }
                                    }
                                }

                                // Line items list
                                lineItems.forEachIndexed { index, li ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(li.productName, style = MaterialTheme.typography.bodySmall)
                                            val liProduct = InventoryStore.products.find { it.id == li.productId }
                                            val qtyDisplay = if (liProduct?.mode == "كيلو") formatKiloStock(li.quantity) else "${li.quantity}"
                                            Text("$qtyDisplay × ${MoneyFormatter.format(li.unitPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (li.freeQty > 0) {
                                                Text("🎁 ${li.freeQty} مجاناً (وفّرت ${MoneyFormatter.format(li.offerSaving)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                            IconButton(onClick = { lineItems.removeAt(index) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Default.Delete, "إزالة", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }

                                if (lineItems.isNotEmpty()) {
                                    Text(
                                        "الإجمالي: ${MoneyFormatter.format(computedTotal)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Start
                                    )
                                }
                            } else {
                                if (isSale) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                    ) {
                                        Text(
                                            "⚠️ لا توجد منتجات في المخزون — يجب إضافة منتجات عبر الشراء أو المخزون أولاً",
                                            modifier = Modifier.padding(12.dp),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            textAlign = TextAlign.Start
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { showQuickAddProduct = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("+ لا توجد منتجات — إضافة منتج جديد", color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }

                            if (lineItems.isEmpty()) {
                                Text("💡 يجب إضافة منتج واحد على الأقل", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }

                    // ─── Step 1: Payment + Confirm ───
                    if (currentStep == 1) {
                            // Summary card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("📋 ملخص المعاملة", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("${if (isSale) "بيع" else if (txType == "مرتجع") "مرتجع" else "شراء"} — ${selectedParty?.name ?: ""}", style = MaterialTheme.typography.bodySmall)
                                    Text("${lineItems.size} منتجات — ${MoneyFormatter.format(computedTotal)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.secondary)
                                }
                            }

                            val isCashCustomer = selectedParty?.name == "زبون نقدي" || selectedParty?.name == "مورد نقدي"
                            HorizontalDivider()
                            if (txType == "مرتجع") {
                                val isCustomerReturn = selectedParty?.type == PartyKind.CUSTOMER
                                val partyBalance = if (selectedParty != null) {
                                    TransactionStore.transactions
                                        .filter { it.party == (selectedParty ?: return@Column).name }
                                        .fold(BigDecimal.ZERO) { acc, tx ->
                                            when (tx.type) {
                                                "بيع" -> acc + tx.due
                                                "شراء" -> acc - tx.due
                                                "مرتجع" -> {
                                                    val isCustReturn = PartyStore.customers.any { it.name == tx.party }
                                                    if (isCustReturn) acc - tx.total else acc + tx.total
                                                }
                                                else -> acc
                                            }
                                        }.coerceAtLeast(BigDecimal.ZERO)
                                } else BigDecimal.ZERO
                                Text("🔄 طريقة الاسترداد", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    FilterChip(
                                        selected = paymentMode == "مدفوع",
                                        onClick = { paymentMode = "مدفوع" },
                                        label = { Text("مسترد نقداً") },
                                        modifier = Modifier.weight(1f),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                        )
                                    )
                                    if (partyBalance > BigDecimal.ZERO) {
                                        FilterChip(
                                            selected = paymentMode == "آجل",
                                            onClick = { paymentMode = "آجل"; selectedPaymentMethod = "" },
                                            label = { Text(if (isCustomerReturn) "خصم من الدين" else "خصم من حسابه") },
                                            modifier = Modifier.weight(1f),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFFE65100),
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                                if (paymentMode == "آجل" && partyBalance > BigDecimal.ZERO) {
                                    val label = if (isCustomerReturn) "دين العميل" else "رصيد المورد"
                                    Text("💡 $label الحالي: ${MoneyFormatter.format(partyBalance)} — سيتم خصم مبلغ المرتجع منه",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (paymentMode == "مدفوع") {
                                    val paymentMethods = if (SettingsStore.customPaymentMethods.isNotEmpty()) SettingsStore.customPaymentMethods else listOf("نقدي", "تحويل", "شيك")
                                    Text("🏦 طريقة الدفع:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        paymentMethods.take(4).forEach { method ->
                                            FilterChip(
                                                selected = selectedPaymentMethod == method,
                                                onClick = { selectedPaymentMethod = if (selectedPaymentMethod == method) "" else method },
                                                label = { Text(method, style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text("💳 حالة الدفع", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    val paymentModes = if (isCashCustomer) listOf("مدفوع") else listOf("مدفوع", "جزئي", "آجل")
                                    paymentModes.forEach { mode ->
                                        val selected = paymentMode == mode
                                        FilterChip(
                                            selected = selected,
                                            onClick = { paymentMode = mode; if (mode != "جزئي") partialPaidStr = ""; if (mode == "آجل") selectedPaymentMethod = "" },
                                            label = { Text(mode) },
                                            modifier = Modifier.weight(1f),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = when (mode) {
                                                    "مدفوع" -> MaterialTheme.colorScheme.secondary
                                                    "جزئي"  -> MaterialTheme.colorScheme.tertiary
                                                    else     -> MaterialTheme.colorScheme.error
                                                },
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                            )
                                        )
                                    }
                                }
                                if (paymentMode == "جزئي") {
                                    val partialAmount = try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                                    val currentTotal = lineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.lineTotal }
                                    OutlinedTextField(
                                        value = partialPaidStr,
                                        onValueChange = { partialPaidStr = it.filter { c -> c.isDigit() || c == '.' } },
                                        label = { Text("💵 المبلغ المدفوع (₪)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        isError = partialAmount > currentTotal && currentTotal > BigDecimal.ZERO
                                    )
                                    if (partialAmount > currentTotal && currentTotal > BigDecimal.ZERO) {
                                        Text("⚠️ المبلغ المدفوع أكبر من الإجمالي (${MoneyFormatter.format(currentTotal)}) — سيتم تعديله تلقائياً", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                if (paymentMode == "جزئي" || paymentMode == "آجل") {
                                    OutlinedTextField(
                                        value = dueDaysStr,
                                        onValueChange = { dueDaysStr = it.filter { c -> c.isDigit() } },
                                        label = { Text("📅 موعد الاستحقاق (بعد كم يوم)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                            }

                            if (creditLimitWarning.isNotEmpty() && txType != "مرتجع") {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                ) {
                                    Text(
                                        creditLimitWarning,
                                        modifier = Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }

                            if (txType != "مرتجع" && paymentMode != "آجل") {
                                val paymentMethods = if (SettingsStore.customPaymentMethods.isNotEmpty()) SettingsStore.customPaymentMethods else listOf("نقدي", "تحويل", "شيك")
                                Text("🏦 طريقة الدفع:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    paymentMethods.take(4).forEach { method ->
                                        FilterChip(
                                            selected = selectedPaymentMethod == method,
                                            onClick = { selectedPaymentMethod = if (selectedPaymentMethod == method) "" else method },
                                            label = { Text(method, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = discountStr,
                                    onValueChange = { discountStr = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text(if (discountType == "PERCENT") "🏷️ خصم (%)" else "🏷️ خصم (₪)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                FilterChip(
                                    selected = discountType == "PERCENT",
                                    onClick = { discountType = if (discountType == "PERCENT") "FIXED" else "PERCENT" },
                                    label = { Text(if (discountType == "PERCENT") "%" else "₪") }
                                )
                            }
                            val discountPreview = try {
                                val v = BigDecimal(discountStr)
                                if (discountType == "PERCENT") effectiveTotal * v / BigDecimal("100") else v
                            } catch (_: Exception) { BigDecimal.ZERO }
                            if (discountPreview > BigDecimal.ZERO) {
                                Text(
                                    "الخصم: ${MoneyFormatter.format(discountPreview)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.End
                                )
                            }
                            if (SettingsStore.taxEnabled && FeatureFlagManager.isEnabled("tax_system")) {
                                OutlinedTextField(value = taxPercentStr, onValueChange = { taxPercentStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("📊 ضريبة %") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            }
                        }
                    }

                // Navigation buttons
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep > 0) {
                        TextButton(onClick = { currentStep-- }) { Text("السابق ➡") }
                    } else {
                        TextButton(onClick = onDismiss) { Text("إلغاء") }
                    }

                    when (currentStep) {
                        0 -> Button(
                            onClick = { currentStep = 1 },
                            enabled = canGoNext,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) { Text("⬅ التالي") }
                        1 -> Button(
                            onClick = {
                                val discountVal = try { BigDecimal(discountStr) } catch (_: Exception) { BigDecimal.ZERO }
                                val discountAmount = if (discountType == "PERCENT") {
                                    effectiveTotal * discountVal / BigDecimal("100")
                                } else {
                                    discountVal
                                }
                                val taxPercent = try { BigDecimal(taxPercentStr) } catch (_: Exception) { BigDecimal.ZERO }
                                val afterDiscount = (effectiveTotal - discountAmount).coerceAtLeast(BigDecimal.ZERO)
                                val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount * taxPercent / BigDecimal("100") else BigDecimal.ZERO
                                val finalTotal = afterDiscount + tax
                                val paid = when (paymentMode) {
                                    "مدفوع" -> finalTotal
                                    "جزئي"  -> try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                                    else     -> BigDecimal.ZERO
                                }.min(finalTotal)
                                val name = selectedParty?.name ?: ""
                                if (name.isNotBlank() && effectiveTotal > BigDecimal.ZERO) {
                                    val dueDateStr = if (paymentMode == "جزئي" || paymentMode == "آجل") {
                                        val days = dueDaysStr.toIntOrNull() ?: if (SettingsStore.defaultPaymentDays > 0) SettingsStore.defaultPaymentDays else 7
                                        val cal = java.util.Calendar.getInstance()
                                        cal.add(java.util.Calendar.DAY_OF_MONTH, days)
                                        java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(cal.time)
                                    } else ""
                                    onConfirm(name, txType, effectiveTotal, paid, lineItems.toList(), discountAmount, taxPercent, selectedPaymentMethod, dueDateStr, discountType, discountVal)
                                }
                            },
                            enabled = selectedParty != null && lineItems.isNotEmpty() && (creditLimitWarning.isEmpty() || CurrentUser.canEditData),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) { Text("✅ حفظ") }
                    }
                }
            }
        }
    }

    if (showQuickAddParty) {
        QuickAddPartyDialog(
            isSale = isSale,
            onDismiss = { showQuickAddParty = false },
            onAdded = { newParty -> selectedParty = newParty; partyEditMode = false; showQuickAddParty = false }
        )
    }

    if (showBarcodeScanner && FeatureFlagManager.isEnabled("barcode_scanner")) {
        com.cigshop.accounting.ui.barcode.BarcodeScannerDialogFull(
            isSaleMode = isSale,
            resolveProductName = { sku -> InventoryStore.findByBarcode(sku)?.name },
            resolveProductUnit = { sku -> InventoryStore.findByBarcode(sku)?.mode },
            resolveProductPrice = { sku -> InventoryStore.findByBarcode(sku)?.price?.toPlainString() },
            onResult = { scannedSku, qty ->
                val product = InventoryStore.findByBarcode(scannedSku)
                if (product != null && isSale) {
                    // Sale mode: auto-add to line items and keep scanning
                    val unitPrice = product.price
                    val isKilo = product.mode == "كيلو"
                    // Stock validation
                    if (product.stock <= 0) {
                        outOfStockMessage = "⚠️ ${product.name}\nمنتهي المخزون"
                    } else if (unitPrice > BigDecimal.ZERO) {
                        val existingIdx = lineItems.indexOfFirst { it.productId == product.id }
                        if (existingIdx >= 0) {
                            val existing = lineItems[existingIdx]
                            val newQty = existing.quantity + qty
                            if (newQty > product.stock) {
                                outOfStockMessage = "⚠️ ${product.name}\nالمخزون المتاح: ${product.stock} فقط"
                                return@BarcodeScannerDialogFull
                            }
                            val newTotal = if (isKilo) {
                                unitPrice * BigDecimal(newQty) / BigDecimal(1000)
                            } else {
                                var freeQty = 0
                                if (product.offerEnabled && product.offerBuyQty > 0 && product.offerGetQty > 0) {
                                    val groupSize = product.offerBuyQty + product.offerGetQty
                                    freeQty = (newQty / groupSize) * product.offerGetQty
                                }
                                unitPrice * BigDecimal(newQty - freeQty)
                            }
                            var freeQty = 0
                            var offerSaving = BigDecimal.ZERO
                            if (product.offerEnabled && product.offerBuyQty > 0 && product.offerGetQty > 0) {
                                val groupSize = product.offerBuyQty + product.offerGetQty
                                freeQty = (newQty / groupSize) * product.offerGetQty
                                offerSaving = unitPrice * BigDecimal(freeQty)
                            }
                            lineItems[existingIdx] = existing.copy(quantity = newQty, lineTotal = newTotal, unitPrice = unitPrice, freeQty = freeQty, offerSaving = offerSaving)
                        } else {
                            if (qty > product.stock) {
                                outOfStockMessage = "⚠️ ${product.name}\nالمخزون المتاح: ${product.stock} فقط"
                                return@BarcodeScannerDialogFull
                            }
                            var freeQty = 0
                            var offerSaving = BigDecimal.ZERO
                            if (product.offerEnabled && product.offerBuyQty > 0 && product.offerGetQty > 0) {
                                val groupSize = product.offerBuyQty + product.offerGetQty
                                freeQty = (qty / groupSize) * product.offerGetQty
                                offerSaving = unitPrice * BigDecimal(freeQty)
                            }
                            val lineTotal = if (isKilo) {
                                unitPrice * BigDecimal(qty) / BigDecimal(1000)
                            } else {
                                unitPrice * BigDecimal(qty - freeQty)
                            }
                            lineItems.add(TxLineItem(product.id, product.name, qty, unitPrice, lineTotal, freeQty, offerSaving))
                        }
                    }
                    // Don't close dialog - keep scanning
                } else if (product != null) {
                    // Purchase mode: select product and close
                    showBarcodeScanner = false
                    selectedProduct = product
                    qtyStr = qty.toString()
                    if (product.safeCostPrice > BigDecimal.ZERO) {
                        purchasePriceStr = product.safeCostPrice.toPlainString()
                    }
                } else if (!isSale) {
                    // Product not found and it's a purchase: open add product dialog
                    showBarcodeScanner = false
                    scannedBarcode = scannedSku
                    showQuickAddProduct = true
                }
            },
            onQuantityChanged = { scannedSku, newQty ->
                val product = InventoryStore.findByBarcode(scannedSku)
                if (product != null && isSale) {
                    if (newQty > product.stock) {
                        outOfStockMessage = "⚠️ ${product.name}\nالمخزون المتاح: ${product.stock} فقط"
                        return@BarcodeScannerDialogFull
                    }
                    val idx = lineItems.indexOfFirst { it.productId == product.id }
                    if (idx >= 0) {
                        val existing = lineItems[idx]
                        val unitPrice = product.price
                        val isKilo = product.mode == "كيلو"
                        var freeQty = 0
                        var offerSaving = BigDecimal.ZERO
                        if (product.offerEnabled && product.offerBuyQty > 0 && product.offerGetQty > 0) {
                            val groupSize = product.offerBuyQty + product.offerGetQty
                            freeQty = (newQty / groupSize) * product.offerGetQty
                            offerSaving = unitPrice * BigDecimal(freeQty)
                        }
                        val lineTotal = if (isKilo) {
                            unitPrice * BigDecimal(newQty) / BigDecimal(1000)
                        } else {
                            unitPrice * BigDecimal(newQty - freeQty)
                        }
                        lineItems[idx] = existing.copy(quantity = newQty, lineTotal = lineTotal, unitPrice = unitPrice, freeQty = freeQty, offerSaving = offerSaving)
                    }
                }
            },
            onCancel = {
                lineItems.clear()
                lineItems.addAll(lineItemsBeforeScan)
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (showBarcodeDisabledMsg) {
        AlertDialog(
            onDismissRequest = { showBarcodeDisabledMsg = false },
            confirmButton = { TextButton(onClick = { showBarcodeDisabledMsg = false }) { Text("حسناً") } },
            title = { Text("🔒 ميزة معطّلة") },
            text = { Text("ماسح الباركود غير متاح في خطتك الحالية") }
        )
    }

    outOfStockMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { outOfStockMessage = null },
            title = { Text("تنبيه مخزون") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { outOfStockMessage = null }) { Text("حسناً") }
            }
        )
    }

    if (showQuickAddProduct) {
        com.cigshop.accounting.feature.inventory.ProductFormDialog(
            title = "إضافة منتج جديد",
            confirmText = "إضافة",
            initialSku = scannedBarcode,
            showQty = false,
            onDismiss = { showQuickAddProduct = false; scannedBarcode = "" },
            onConfirm = { name, sku, mode, qty, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, _, extraBarcodes ->
                val product = InventoryStore.add(name, sku, mode, if (isSale) 0 else qty, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, extraBarcodes = extraBarcodes)
                AuditLogStore.log("إضافة", "منتج", name)
                selectedProduct = product
                if (!isSale && product.safeCostPrice > BigDecimal.ZERO) purchasePriceStr = product.safeCostPrice.toPlainString()
                showQuickAddProduct = false
                scannedBarcode = ""
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTransactionDialog(
    tx: TxItem,
    onDismiss: () -> Unit,
    onSave: (String, String, BigDecimal, BigDecimal, BigDecimal, BigDecimal) -> Unit
) {
    var isSale by remember { mutableStateOf(tx.type == "بيع") }
    var totalStr by remember { mutableStateOf(tx.subtotal.toPlainString()) }
    val initialMode = when (tx.status) {
        "FULL" -> "مدفوع"
        "PARTIAL" -> "جزئي"
        else -> "آجل"
    }
    var paymentMode by remember { mutableStateOf(initialMode) }
    var partialPaidStr by remember { mutableStateOf(if (initialMode == "جزئي") tx.paid.toPlainString() else "") }
    var discountStr by remember { mutableStateOf(tx.discount.toPlainString().let { if (it == "0") "" else it }) }
    var taxPercentStr by remember {
        mutableStateOf(
            if (tx.taxPercent > BigDecimal.ZERO) tx.taxPercent.stripTrailingZeros().toPlainString()
            else if (tx.tax > BigDecimal.ZERO) {
                // fallback: back-calculate for old records without taxPercent
                val base = (tx.subtotal - tx.discount).coerceAtLeast(BigDecimal.ONE)
                tx.tax.multiply(BigDecimal("100")).divide(base, 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            } else ""
        )
    }

    val partyList = if (isSale) PartyStore.customers else PartyStore.suppliers
    var selectedParty by remember { mutableStateOf(partyList.find { it.name == tx.party }) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var editPartySearchText by remember { mutableStateOf(selectedParty?.name ?: tx.party) }

    LaunchedEffect(isSale) {
        val newList = if (isSale) PartyStore.customers else PartyStore.suppliers
        selectedParty = newList.find { it.name == tx.party }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المعاملة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏷️ النوع:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isSale) "بيع" else "شراء",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                BackHandler(enabled = dropdownExpanded) { dropdownExpanded = false }
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = editPartySearchText,
                        onValueChange = { typed ->
                            editPartySearchText = typed
                            dropdownExpanded = typed.isNotBlank()
                        },
                        label = { Text(if (isSale) "👤 الزبون" else "👤 المورد") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        singleLine = true
                    )
                    val filteredEditParties = partyList.filter {
                        it.name.contains(editPartySearchText, ignoreCase = true)
                    }
                    DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                        filteredEditParties.forEach { party ->
                            DropdownMenuItem(
                                text = { Text(party.name) },
                                onClick = { selectedParty = party; editPartySearchText = party.name; dropdownExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(value = totalStr, onValueChange = { totalStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💰 المبلغ قبل الخصم والضريبة (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

                Text("💳 حالة الدفع:", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("مدفوع", "جزئي", "آجل").forEach { mode ->
                        val selected = paymentMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { paymentMode = mode; if (mode != "جزئي") partialPaidStr = "" },
                            label = { Text(mode) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (mode) {
                                    "مدفوع" -> MaterialTheme.colorScheme.secondary
                                    "جزئي"  -> MaterialTheme.colorScheme.tertiary
                                    else     -> MaterialTheme.colorScheme.error
                                }.copy(alpha = 0.18f)
                            )
                        )
                    }
                }
                if (paymentMode == "جزئي") {
                    OutlinedTextField(value = partialPaidStr, onValueChange = { partialPaidStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("💵 المبلغ المدفوع (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }

                OutlinedTextField(value = discountStr, onValueChange = { discountStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("🏷️ خصم (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (SettingsStore.taxEnabled && FeatureFlagManager.isEnabled("tax_system")) {
                    OutlinedTextField(value = taxPercentStr, onValueChange = { taxPercentStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("📊 ضريبة %") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = try { BigDecimal(totalStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val discount = try { BigDecimal(discountStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val taxPercent = try { BigDecimal(taxPercentStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val effectiveTotal = run {
                        val afterDiscount = (total - discount).coerceAtLeast(BigDecimal.ZERO)
                        val tax = if (taxPercent > BigDecimal.ZERO) afterDiscount * taxPercent / BigDecimal("100") else BigDecimal.ZERO
                        afterDiscount + tax
                    }
                    val paid = when (paymentMode) {
                        "مدفوع" -> effectiveTotal
                        "جزئي"  -> try { BigDecimal(partialPaidStr) } catch (_: Exception) { BigDecimal.ZERO }
                        else     -> BigDecimal.ZERO
                    }
                    val name = selectedParty?.name ?: tx.party
                    if (name.isNotBlank() && total > BigDecimal.ZERO) onSave(name, if (isSale) "بيع" else "شراء", total, paid, discount, taxPercent)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun QuickAddPartyDialog(
    isSale: Boolean,
    onDismiss: () -> Unit,
    onAdded: (Party) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSale) "إضافة زبون جديد" else "إضافة مورد جديد", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = "" },
                    label = { Text("الاسم") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                OutlinedTextField(
                    value = phone, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                    label = { Text("رقم الهاتف") },
                    placeholder = { Text("0590000000") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text("العنوان (اختياري)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                )
                if (error.isNotEmpty()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        name.isBlank() -> error = "أدخل الاسم"
                        phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                        else -> {
                            val party = if (isSale) PartyStore.addCustomer(name.trim(), phone.trim(), address.trim())
                            else PartyStore.addSupplier(name.trim(), phone.trim(), address.trim())
                            AuditLogStore.log("إضافة", if (isSale) "زبون" else "مورد", name.trim())
                            onAdded(party)
                        }
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun TxPaymentHistoryDialog(tx: TxItem, onDismiss: () -> Unit, onAddPayment: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سجل الدفعات — ${tx.party}", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الإجمالي: ${MoneyFormatter.format(tx.total)}   |   المدفوع: ${MoneyFormatter.format(tx.paid)}   |   المتبقي: ${MoneyFormatter.format(tx.due)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                HorizontalDivider()
                val initialPaid = tx.paid - tx.safePaymentHistory.fold(BigDecimal.ZERO) { acc, p -> acc + p.amount }
                val hasInitial = initialPaid > BigDecimal.ZERO
                val startIndex = if (hasInitial) 2 else 1
                if (hasInitial) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("دفعة أولى (${tx.date})", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyFormatter.format(initialPaid), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF2E7D32))
                    }
                }
                tx.safePaymentHistory.forEachIndexed { i, record ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("دفعة ${i + startIndex} (${record.date})", style = MaterialTheme.typography.bodySmall)
                        Text(MoneyFormatter.format(record.amount), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF2E7D32))
                    }
                }
                if (!hasInitial && tx.safePaymentHistory.isEmpty()) {
                    Text("لا توجد دفعات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        },
        confirmButton = {
            if (tx.due > BigDecimal.ZERO) {
                Button(onClick = onAddPayment, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) { Text("+ إضافة دفعة") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
private fun TxAddPaymentDialog(tx: TxItem, onDismiss: () -> Unit, onPay: (BigDecimal, String) -> Unit) {
    var amountStr by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf("نقدي") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة دفعة", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${tx.party} — المبلغ الكلي: ${MoneyFormatter.format(tx.total)}", style = MaterialTheme.typography.bodyMedium)
                Text("المدفوع: ${MoneyFormatter.format(tx.paid)}   |   المتبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                OutlinedTextField(
                    value = amountStr, onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' }; error = "" },
                    label = { Text("مبلغ الدفعة (₪)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Text("طريقة الدفع", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStore.methods.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method) }
                        )
                    }
                }
                if (error.isNotEmpty()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = try { BigDecimal(amountStr) } catch (_: Exception) { null }
                    when {
                        amount == null || amount <= BigDecimal.ZERO -> error = "أدخل مبلغ صحيح"
                        amount > tx.due -> error = "المبلغ أكبر من المتبقي (${MoneyFormatter.format(tx.due)})"
                        else -> onPay(amount, selectedMethod)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("دفع") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private fun formatKiloStock(grams: Int): String {
    val kg = grams / 1000.0
    return if (grams % 1000 == 0) "${kg.toInt()} كيلو" else "${String.format(java.util.Locale.US, "%.2f", kg)} كيلو"
}