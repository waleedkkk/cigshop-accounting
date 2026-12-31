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
import com.cigshop.accounting.core.data.CheckStore
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import androidx.compose.foundation.horizontalScroll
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


internal data class TxExtras(
    val currencyCode: String = "",
    val exchangeRate: BigDecimal = BigDecimal.ONE,
    val originalTotal: BigDecimal? = null,
    val checkNumber: String = "",
    val checkBankName: String = "",
    val checkDueDays: Int = 30
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTransactionDialog(
    preselectedType: String,
    preselectedProductId: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, String, BigDecimal, BigDecimal, List<TxLineItem>, BigDecimal, BigDecimal, String, String, String, BigDecimal, TxExtras) -> Unit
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
    val baseCurrency = MoneyFormatter.currencyCode
    var entryCurrency by remember { mutableStateOf(baseCurrency) }
    var exchangeRateStr by remember { mutableStateOf("1") }
    var checkNumber by remember { mutableStateOf("") }
    var checkBankName by remember { mutableStateOf(CheckStore.regionalBanks.firstOrNull().orEmpty()) }
    var checkDueDaysStr by remember { mutableStateOf("30") }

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
    var useBulkUnit by remember { mutableStateOf(false) }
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
                                                    onClick = { selectedProduct = product; productSearchText = product.name; productDropdownExpanded = false; useBulkUnit = false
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
                                    val effectiveBulk = useBulkUnit && prod.hasBulkUnit && txType != "مرتجع"
                                    val multiplier = if (effectiveBulk) prod.safePackSize else 1
                                    val inputQtyBase = if (isKiloProduct) {
                                        ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt()
                                    } else {
                                        (qtyStr.toIntOrNull() ?: 0) * multiplier
                                    }
                                    val qtyExceeds = if (txType == "مرتجع") inputQtyBase > maxReturnQty
                                        else if (isSale) inputQtyBase > availableStock
                                        else false
                                    if (isSale && txType != "مرتجع" && availableStock <= 0) {
                                        Text("⚠️ هذا المنتج نفد من المخزون", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        if (prod.hasBulkUnit && txType != "مرتجع") {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilterChip(
                                                    selected = !useBulkUnit,
                                                    onClick = {
                                                        useBulkUnit = false
                                                        if (!isSale && prod.safeCostPrice > BigDecimal.ZERO) purchasePriceStr = prod.safeCostPrice.toPlainString()
                                                    },
                                                    label = { Text(prod.mode, style = MaterialTheme.typography.labelSmall) }
                                                )
                                                FilterChip(
                                                    selected = useBulkUnit,
                                                    onClick = {
                                                        useBulkUnit = true
                                                        if (!isSale && prod.safeCostPrice > BigDecimal.ZERO) {
                                                            purchasePriceStr = prod.safeCostPrice.multiply(BigDecimal(prod.safePackSize)).toPlainString()
                                                        }
                                                    },
                                                    label = { Text("${prod.safePackUnitName} (${prod.safePackSize})", style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        val activeUnitLabel = if (effectiveBulk) prod.safePackUnitName else prod.mode
                                        val qtyLabel = if (isKiloProduct) "الكمية (كيلو)" else "الكمية ($activeUnitLabel)"
                                        if (txType == "مرتجع") {
                                            val displayStock = if (isKiloProduct) formatKiloStock(maxReturnQty) else "$maxReturnQty ${prod.stockUnit}"
                                            Text("قابل للإرجاع: $displayStock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else if (isSale) {
                                            val displayStock = com.cigshop.accounting.core.data.UnitConversionHelper.formatStockWithBulk(
                                                availableStock, prod.mode, prod.safePackUnitName, prod.safePackSize
                                            )
                                            Text("المتوفر: $displayStock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            val currentSellPrice = if (effectiveBulk) prod.effectivePackPrice else prod.price
                                            Text("سعر البيع الحالي: ${MoneyFormatter.format(currentSellPrice)}/$activeUnitLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                                    label = { Text(if (txType == "مرتجع" && selectedParty?.type == PartyKind.CUSTOMER) "سعر الاسترداد ال$activeUnitLabel (₪)" else "سعر شراء ال$activeUnitLabel (₪)") },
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
                                                val entered = if (isKilo) {
                                                    ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt()
                                                } else {
                                                    qtyStr.toIntOrNull() ?: 0
                                                }
                                                if (entered > 0) {
                                                    val customPrice = if (isSale) null else {
                                                        try { BigDecimal(purchasePriceStr) } catch (_: Exception) { BigDecimal.ZERO }
                                                    }
                                                    val built = com.cigshop.accounting.core.data.UnitConversionHelper.buildLineItem(
                                                        product = p,
                                                        enteredQty = entered,
                                                        useBulkUnit = effectiveBulk,
                                                        isSale = isSale,
                                                        customUnitPrice = customPrice
                                                    )
                                                    if (built.unitPrice > BigDecimal.ZERO) {
                                                        val existingIdx = lineItems.indexOfFirst {
                                                            it.productId == p.id && it.safeUnitMultiplier == built.safeUnitMultiplier
                                                        }
                                                        if (existingIdx >= 0) {
                                                            val existing = lineItems[existingIdx]
                                                            val mergedEntered = existing.soldQty.takeIf { it > 0 }?.plus(entered)
                                                                ?: (existing.quantity + built.quantity)
                                                            val mergedItem = com.cigshop.accounting.core.data.UnitConversionHelper.buildLineItem(
                                                                product = p,
                                                                enteredQty = mergedEntered,
                                                                useBulkUnit = effectiveBulk,
                                                                isSale = isSale,
                                                                customUnitPrice = customPrice
                                                            )
                                                            lineItems[existingIdx] = mergedItem
                                                        } else {
                                                            lineItems.add(built)
                                                        }
                                                        selectedProduct = null
                                                        useBulkUnit = false
                                                        qtyStr = ""
                                                        purchasePriceStr = ""
                                                    }
                                                }
                                            },
                                            enabled = run {
                                                val isKp = selectedProduct?.mode == "كيلو"
                                                val qtyOk = if (isKp) (qtyStr.toDoubleOrNull() ?: 0.0) > 0.0 else (qtyStr.toIntOrNull() ?: 0) > 0
                                                qtyOk && (!isSale || inputQtyBase <= availableStock) && (isSale || purchasePriceStr.isNotBlank())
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
                                            val qtyDisplay = com.cigshop.accounting.core.data.UnitConversionHelper.formatLineItemQty(li, liProduct)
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

                            Text("💱 عملة الفاتورة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CurrencyConverter.supportedCurrencies.forEach { info ->
                                    FilterChip(
                                        selected = entryCurrency == info.code,
                                        onClick = {
                                            entryCurrency = info.code
                                            val defaultRate = CurrencyConverter.rateToBase(info.code, baseCurrency, SettingsStore.exchangeRatesMap())
                                            exchangeRateStr = defaultRate.stripTrailingZeros().toPlainString()
                                        },
                                        label = { Text("${info.symbol} ${info.code}", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (entryCurrency != baseCurrency) {
                                val parsedPreviewRate = (try { BigDecimal(exchangeRateStr) } catch (_: Exception) { BigDecimal.ONE }).let {
                                    if (it > BigDecimal.ZERO) it else BigDecimal.ONE
                                }
                                OutlinedTextField(
                                    value = exchangeRateStr,
                                    onValueChange = { exchangeRateStr = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("سعر الصرف (1 $entryCurrency = ? ${MoneyFormatter.currencySymbol})") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                Text(
                                    "المعادل بالعملة المختارة: ${MoneyFormatter.formatInCurrency(CurrencyConverter.fromBase(computedTotal, parsedPreviewRate), entryCurrency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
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
                                if (selectedPaymentMethod == "شيك") {
                                    OutlinedTextField(
                                        value = checkNumber,
                                        onValueChange = { checkNumber = it },
                                        label = { Text("رقم الشيك") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = checkBankName,
                                            onValueChange = { checkBankName = it },
                                            label = { Text("اسم البنك") },
                                            modifier = Modifier.weight(1.3f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = checkDueDaysStr,
                                            onValueChange = { checkDueDaysStr = it.filter { c -> c.isDigit() } },
                                            label = { Text("استحقاق الشيك (أيام)") },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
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
                                    val parsedRate = (try { BigDecimal(exchangeRateStr) } catch (_: Exception) { BigDecimal.ONE }).let {
                                        if (it > BigDecimal.ZERO) it else BigDecimal.ONE
                                    }
                                    val extras = TxExtras(
                                        currencyCode = if (entryCurrency != baseCurrency) entryCurrency else "",
                                        exchangeRate = if (entryCurrency != baseCurrency) parsedRate else BigDecimal.ONE,
                                        originalTotal = if (entryCurrency != baseCurrency) CurrencyConverter.fromBase(finalTotal, parsedRate) else null,
                                        checkNumber = checkNumber,
                                        checkBankName = checkBankName,
                                        checkDueDays = checkDueDaysStr.toIntOrNull() ?: 30
                                    )
                                    onConfirm(name, txType, effectiveTotal, paid, lineItems.toList(), discountAmount, taxPercent, selectedPaymentMethod, dueDateStr, discountType, discountVal, extras)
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
            resolveProductUnit = { sku ->
                val match = InventoryStore.findByBarcodeWithUnit(sku)
                if (match?.second == true) match.first.safePackUnitName else match?.first?.mode
            },
            resolveProductPrice = { sku ->
                val match = InventoryStore.findByBarcodeWithUnit(sku)
                if (match?.second == true) match.first.effectivePackPrice.toPlainString() else match?.first?.price?.toPlainString()
            },
            onResult = { scannedSku, qty ->
                val match = InventoryStore.findByBarcodeWithUnit(scannedSku)
                val product = match?.first
                val isBulkScan = match?.second == true
                if (product != null && isSale) {
                    val mult = if (isBulkScan && product.hasBulkUnit) product.safePackSize else 1
                    val addBase = qty * mult
                    val alreadyUsed = lineItems.filter { it.productId == product.id }.sumOf { it.quantity }
                    if (product.stock <= 0) {
                        outOfStockMessage = "⚠️ ${product.name}\nمنتهي المخزون"
                    } else if (alreadyUsed + addBase > product.stock) {
                        outOfStockMessage = "⚠️ ${product.name}\nالمخزون المتاح: ${product.stock} فقط"
                    } else {
                        val existingIdx = lineItems.indexOfFirst { it.productId == product.id && it.safeUnitMultiplier == mult }
                        if (existingIdx >= 0) {
                            val existing = lineItems[existingIdx]
                            val mergedEntered = existing.soldQty.takeIf { it > 0 }?.plus(qty) ?: (existing.quantity + addBase)
                            lineItems[existingIdx] = com.cigshop.accounting.core.data.UnitConversionHelper.buildLineItem(
                                product = product,
                                enteredQty = mergedEntered,
                                useBulkUnit = isBulkScan,
                                isSale = true
                            )
                        } else {
                            lineItems.add(
                                com.cigshop.accounting.core.data.UnitConversionHelper.buildLineItem(
                                    product = product,
                                    enteredQty = qty,
                                    useBulkUnit = isBulkScan,
                                    isSale = true
                                )
                            )
                        }
                    }
                } else if (product != null) {
                    showBarcodeScanner = false
                    selectedProduct = product
                    useBulkUnit = isBulkScan
                    qtyStr = qty.toString()
                    if (product.safeCostPrice > BigDecimal.ZERO) {
                        val cost = if (isBulkScan && product.hasBulkUnit) product.safeCostPrice.multiply(BigDecimal(product.safePackSize)) else product.safeCostPrice
                        purchasePriceStr = cost.toPlainString()
                    }
                } else if (!isSale) {
                    showBarcodeScanner = false
                    scannedBarcode = scannedSku
                    showQuickAddProduct = true
                }
            },
            onQuantityChanged = { scannedSku, newQty ->
                val match = InventoryStore.findByBarcodeWithUnit(scannedSku)
                val product = match?.first
                val isBulkScan = match?.second == true
                if (product != null && isSale) {
                    val mult = if (isBulkScan && product.hasBulkUnit) product.safePackSize else 1
                    val idx = lineItems.indexOfFirst { it.productId == product.id && it.safeUnitMultiplier == mult }
                    val otherUsed = lineItems.filterIndexed { i, it -> i != idx && it.productId == product.id }.sumOf { it.quantity }
                    if (otherUsed + newQty * mult > product.stock) {
                        outOfStockMessage = "⚠️ ${product.name}\nالمخزون المتاح: ${product.stock} فقط"
                        return@BarcodeScannerDialogFull
                    }
                    if (idx >= 0) {
                        lineItems[idx] = com.cigshop.accounting.core.data.UnitConversionHelper.buildLineItem(
                            product = product,
                            enteredQty = newQty,
                            useBulkUnit = isBulkScan,
                            isSale = true
                        )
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
            onConfirm = { form ->
                val product = InventoryStore.add(
                    name = form.name,
                    sku = form.sku,
                    mode = form.unit,
                    qty = if (isSale) 0 else form.qty,
                    price = form.price,
                    category = form.category,
                    costPrice = form.costPrice,
                    offerEnabled = form.offerEnabled,
                    offerBuyQty = form.offerBuyQty,
                    offerGetQty = form.offerGetQty,
                    extraBarcodes = form.extraBarcodes,
                    packUnitName = form.packUnitName,
                    packSize = form.packSize,
                    packPrice = form.packPrice,
                    packBarcode = form.packBarcode
                )
                AuditLogStore.log("إضافة", "منتج", form.name)
                selectedProduct = product
                useBulkUnit = false
                if (!isSale && product.safeCostPrice > BigDecimal.ZERO) purchasePriceStr = product.safeCostPrice.toPlainString()
                showQuickAddProduct = false
                scannedBarcode = ""
            }
        )
    }
}

