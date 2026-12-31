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
    var filterEmployee by remember { mutableStateOf("الكل") }
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var showOpenShiftDialog by remember { mutableStateOf(false) }
    var deletingTx by remember { mutableStateOf<TxItem?>(null) }
    var editingTx by remember { mutableStateOf<TxItem?>(null) }
    var paymentHistoryTx by remember { mutableStateOf<TxItem?>(null) }
    var payingTx by remember { mutableStateOf<TxItem?>(null) }
    var subscriptionLimitMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var deleteFailedMessage by remember { mutableStateOf<String?>(null) }
    var displayCount by remember { mutableIntStateOf(50) }

    val txSize = TransactionStore.transactions.size
    val employeeNames = remember(txSize) {
        TransactionStore.transactions.mapNotNull { it.safeCreatedByName.takeIf(String::isNotBlank) }.distinct().sorted()
    }
    val dateFiltered = remember(txSize, dateFilter, CustomDateHolder.selectedDate) {
        TransactionStore.filteredByDate(dateFilter)
    }
    val filtered = remember(dateFiltered, filterType, filterEmployee) {
        val byType = when (filterType) {
            "مبيعات" -> dateFiltered.filter { it.type == "بيع" }
            "مشتريات" -> dateFiltered.filter { it.type == "شراء" }
            "مرتجعات" -> dateFiltered.filter { it.type == "مرتجع" }
            else -> dateFiltered
        }
        if (filterEmployee == "الكل") byType else byType.filter { it.safeCreatedByName == filterEmployee }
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
                    TextButton(
                        onClick = { onNavigate(Screen.InvoiceScanner.route) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("🤖 مسح", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { onNavigate(Screen.Search.route) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { onNavigate(Screen.Settings.route) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
                TransactionFilters(
                    filterType = filterType,
                    onFilterTypeChange = { filterType = it },
                    dateFilter = dateFilter,
                    onDateFilterChange = { dateFilter = it }
                )
                if ((CurrentUser.isSuperAdmin || CurrentUser.isManager || CurrentUser.isAccountant) && employeeNames.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (listOf("الكل") + employeeNames.take(4)).forEach { emp ->
                            FilterChip(
                                selected = filterEmployee == emp,
                                onClick = { filterEmployee = emp },
                                label = { Text(if (emp == "الكل") "كل الموظفين" else "👤 $emp", fontSize = 10.sp, maxLines = 1) }
                            )
                        }
                    }
                }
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
            onConfirm = { party, type, total, paid, lineItems, discount, taxPercent, paymentMethod, dueDate, discountType, discountValue, extras ->
                if (type == "بيع" && SettingsStore.requireOpenShift && com.cigshop.accounting.core.data.ShiftStore.currentOpenShift == null) {
                    showOpenShiftDialog = true
                } else if (!SubscriptionManager.canAddTransaction()) {
                    subscriptionLimitMessage = "⚠️ وصلت للحد الأقصى (${SubscriptionManager.txMonthlyLimit} معاملة هذا الشهر) في الباقة المجانية. تواصل مع المسؤول للترقية."
                    showAddDialog = false
                    initialType = ""
                } else {
                    try {
                        val tx = TransactionStore.add(
                            party = party,
                            type = type,
                            subtotal = total,
                            paid = paid,
                            lineItems = lineItems,
                            discount = discount,
                            taxPercent = taxPercent,
                            paymentMethod = paymentMethod,
                            dueDate = dueDate,
                            discountType = discountType,
                            discountValue = discountValue,
                            currencyCode = extras.currencyCode,
                            exchangeRate = extras.exchangeRate,
                            originalTotal = extras.originalTotal
                        )
                        if (paymentMethod == "شيك" && type != "مرتجع" && paid > BigDecimal.ZERO) {
                            val cal = java.util.Calendar.getInstance()
                            cal.add(java.util.Calendar.DAY_OF_MONTH, extras.checkDueDays.coerceAtLeast(0))
                            val checkDue = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(cal.time)
                            com.cigshop.accounting.core.data.CheckStore.add(
                                direction = if (type == "بيع") "INCOMING" else "OUTGOING",
                                checkNumber = extras.checkNumber,
                                bankName = extras.checkBankName,
                                partyName = party,
                                amount = paid,
                                dueDate = checkDue,
                                currencyCode = extras.currencyCode,
                                exchangeRate = extras.exchangeRate,
                                originalAmount = if (extras.currencyCode.isNotBlank()) com.cigshop.accounting.core.i18n.CurrencyConverter.fromBase(paid, extras.exchangeRate) else null,
                                txId = tx.id,
                                paymentId = "tx:${tx.id}"
                            )
                        }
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

    if (showOpenShiftDialog) {
        com.cigshop.accounting.feature.shifts.OpenShiftDialog(
            onDismiss = { showOpenShiftDialog = false },
            onConfirm = { openingCash, notes ->
                val created = com.cigshop.accounting.core.data.ShiftStore.openShift(openingCash, notes)
                AuditLogStore.log("فتح", "وردية", "كاشير: ${created.cashierName}")
                showOpenShiftDialog = false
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

