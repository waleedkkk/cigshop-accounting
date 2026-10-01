package com.cigshop.accounting.feature.delivery

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.DeliveryLineItem
import com.cigshop.accounting.core.data.DeliveryStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Color
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private val StatusOptions = listOf("معلق", "تم", "ملغي")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryFormScreen(deliveryId: String?, onNavigate: (String) -> Unit) {
    val existing = deliveryId?.let { id ->
        DeliveryStore.deliveries.find { it.id == id }
    }
    val isEdit = existing != null

    var date by remember { mutableStateOf(existing?.date ?: DeliveryStore.todayStr()) }
    var partyId by remember { mutableStateOf(existing?.partyId ?: "") }
    var partyName by remember { mutableStateOf(existing?.partyName ?: "") }
    var partyPhone by remember { mutableStateOf(existing?.partyPhone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var driverName by remember { mutableStateOf(existing?.driverName ?: "") }
    var deliveryCostStr by remember {
        mutableStateOf(existing?.deliveryCost?.let { if (it.compareTo(BigDecimal.ZERO) != 0) it.toPlainString() else "" } ?: "")
    }
    var status by remember { mutableStateOf(existing?.status ?: StatusOptions[0]) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedTransactionId by remember { mutableStateOf(existing?.transactionId ?: "") }
    var lineItems by remember {
        mutableStateOf(existing?.items?.toMutableList() ?: mutableListOf<DeliveryLineItem>())
    }

    var dateError by remember { mutableStateOf(false) }
    var partyNameError by remember { mutableStateOf(false) }
    var addressError by remember { mutableStateOf(false) }

    var customerExpanded by remember { mutableStateOf(false) }
    var statusExpanded by remember { mutableStateOf(false) }
    var transactionExpanded by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showBarcodeDisabledMsg by remember { mutableStateOf(false) }

    val context = LocalContext.current

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (isEdit) "تعديل التوصيل" else "إضافة توصيل",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { onNavigate("deliveries") }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Date & Customer section
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "📋 بيانات التوصيل",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Date field
                            OutlinedTextField(
                                value = date,
                                onValueChange = {},
                                label = { Text("📅 التاريخ") },
                                modifier = Modifier.fillMaxWidth().clickable {
                                    showDatePicker(context, date) { picked -> date = picked; dateError = false }
                                },
                                enabled = false,
                                isError = dateError,
                                trailingIcon = {
                                    IconButton(onClick = {
                                        showDatePicker(context, date) { picked -> date = picked; dateError = false }
                                    }) {
                                        Icon(Icons.Default.CalendarMonth, contentDescription = "اختيار تاريخ")
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    disabledTextColor = MaterialTheme.colorScheme.onSurface,
                                    disabledBorderColor = if (dateError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                    disabledLabelColor = if (dateError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            if (dateError) {
                                Text("⚠️ التاريخ مطلوب", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            // Customer dropdown
                            BackHandler(enabled = customerExpanded) { customerExpanded = false }
                            ExposedDropdownMenuBox(
                                expanded = customerExpanded,
                                onExpandedChange = { customerExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = partyName,
                                    onValueChange = { typed ->
                                        partyName = typed
                                        partyNameError = false
                                        customerExpanded = typed.isNotBlank()
                                    },
                                    label = { Text("👤 العميل") },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    singleLine = true,
                                    isError = partyNameError,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) }
                                )
                                val filtered = PartyStore.customers.filter {
                                    it.name.contains(partyName, ignoreCase = true)
                                }
                                if (filtered.isNotEmpty()) {
                                    DropdownMenu(
                                        expanded = customerExpanded,
                                        onDismissRequest = { customerExpanded = false },
                                        modifier = Modifier.exposedDropdownSize(),
                                        properties = PopupProperties(focusable = false)
                                    ) {
                                        filtered.forEach { customer ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text("${customer.name}${if (customer.phone.isNotBlank()) " — ${customer.phone}" else ""}")
                                                },
                                                onClick = {
                                                    partyId = customer.id
                                                    partyName = customer.name
                                                    partyPhone = customer.phone
                                                    if (customer.address.isNotBlank()) address = customer.address
                                                    partyNameError = false
                                                    customerExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            if (partyNameError) {
                                Text("⚠️ اسم العميل مطلوب", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            // Phone
                            OutlinedTextField(
                                value = partyPhone,
                                onValueChange = { partyPhone = it },
                                label = { Text("📞 رقم الهاتف") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                            )

                            // Address
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it; addressError = false },
                                label = { Text("📍 العنوان") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                isError = addressError
                            )
                            if (addressError) {
                                Text("⚠️ العنوان مطلوب", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // Driver & Cost section
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "🚚 بيانات السائق والتكلفة",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            OutlinedTextField(
                                value = driverName,
                                onValueChange = { driverName = it },
                                label = { Text("🚗 اسم السائق") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = deliveryCostStr,
                                onValueChange = { deliveryCostStr = it },
                                label = { Text("💰 تكلفة التوصيل") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )

                            // Status dropdown
                            ExposedDropdownMenuBox(
                                expanded = statusExpanded,
                                onExpandedChange = { statusExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = status,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("📌 الحالة") },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) }
                                )
                                DropdownMenu(
                                    expanded = statusExpanded,
                                    onDismissRequest = { statusExpanded = false },
                                    modifier = Modifier.exposedDropdownSize(),
                                    properties = PopupProperties(focusable = false)
                                ) {
                                    StatusOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option) },
                                            onClick = {
                                                status = option
                                                statusExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("📝 ملاحظات") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 4
                            )
                        }
                    }
                }

                // Link to Transaction section
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "🔗 ربط بمعاملة",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            val transactions = TransactionStore.transactions
                            ExposedDropdownMenuBox(
                                expanded = transactionExpanded,
                                onExpandedChange = { transactionExpanded = it }
                            ) {
                                val displayText = if (selectedTransactionId.isNotBlank()) {
                                    transactions.find { it.id == selectedTransactionId }?.let {
                                        "${it.party} — ${it.total.toPlainString()}"
                                    } ?: "اختر معاملة"
                                } else "بدون ربط"

                                OutlinedTextField(
                                    value = displayText,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("المعاملة") },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = transactionExpanded) }
                                )
                                DropdownMenu(
                                    expanded = transactionExpanded,
                                    onDismissRequest = { transactionExpanded = false },
                                    modifier = Modifier.exposedDropdownSize(),
                                    properties = PopupProperties(focusable = false)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("بدون ربط") },
                                        onClick = {
                                            selectedTransactionId = ""
                                            transactionExpanded = false
                                        }
                                    )
                                    transactions.forEach { tx ->
                                        DropdownMenuItem(
                                            text = { Text("${tx.party} — ${tx.total.toPlainString()}") },
                                            onClick = {
                                                selectedTransactionId = tx.id
                                                transactionExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Products section
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "📦 المنتجات",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row {
                                    if (!FeatureFlagManager.isHidden("barcode_scanner")) {
                                        IconButton(onClick = {
                                            if (FeatureFlagManager.isEnabled("barcode_scanner")) {
                                                showBarcodeScanner = true
                                            } else {
                                                showBarcodeDisabledMsg = true
                                            }
                                        }) {
                                            Text("📷", style = MaterialTheme.typography.titleMedium,
                                                color = if (!FeatureFlagManager.isEnabled("barcode_scanner")) LocalContentColor.current.copy(alpha = 0.4f) else LocalContentColor.current)
                                        }
                                    }
                                    IconButton(onClick = {
                                        lineItems = (listOf(DeliveryLineItem(
                                            id = UUID.randomUUID().toString(),
                                            deliveryId = deliveryId ?: "",
                                            productId = "",
                                            productName = "",
                                            quantity = 1,
                                            unit = ""
                                        )) + lineItems).toMutableList()
                                    }) {
                                        Icon(Icons.Default.Add, contentDescription = "إضافة منتج", tint = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }

                            lineItems.forEachIndexed { index, item ->
                                LineItemRow(
                                    item = item,
                                    onUpdate = { updated ->
                                        lineItems = lineItems.toMutableList().also { it[index] = updated }
                                    },
                                    onRemove = {
                                        lineItems = lineItems.toMutableList().also { it.removeAt(index) }
                                    }
                                )
                                if (index < lineItems.lastIndex) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                }
                            }

                            if (lineItems.isEmpty()) {
                                Text(
                                    "لا توجد منتجات — اضغط + لإضافة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Create sale transaction button (only when there are products)
                if (lineItems.isNotEmpty()) {
                    item {
                        var showCreatedSnackbar by remember { mutableStateOf(false) }
                        var createTxError by remember { mutableStateOf<String?>(null) }
                        OutlinedButton(
                            onClick = {
                                // Validate: customer name is required
                                if (partyName.isBlank()) {
                                    partyNameError = true
                                    createTxError = "⚠️ يجب اختيار زبون أولاً"
                                    return@OutlinedButton
                                }
                                // Convert DeliveryLineItems to TxLineItems using product prices from inventory
                                val txLineItems = lineItems.mapNotNull { dli ->
                                    if (dli.productId.isBlank()) return@mapNotNull null
                                    val product = InventoryStore.products.find { it.id == dli.productId }
                                    val unitPrice = product?.price ?: BigDecimal.ZERO
                                    TxLineItem(
                                        productId = dli.productId,
                                        productName = dli.productName,
                                        quantity = dli.quantity,
                                        unitPrice = unitPrice,
                                        lineTotal = unitPrice.multiply(BigDecimal(dli.quantity))
                                    )
                                }
                                if (txLineItems.isEmpty()) {
                                    createTxError = "⚠️ لا توجد منتجات صالحة لإنشاء معاملة"
                                    return@OutlinedButton
                                }
                                val subtotal = txLineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.lineTotal }
                                if (subtotal <= BigDecimal.ZERO) {
                                    createTxError = "⚠️ إجمالي المنتجات يساوي صفر — تحقق من أسعار المنتجات"
                                    return@OutlinedButton
                                }
                                try {
                                    val tx = TransactionStore.add(
                                        party = partyName,
                                        type = "بيع",
                                        subtotal = subtotal,
                                        paid = BigDecimal.ZERO,
                                        lineItems = txLineItems
                                    )
                                    selectedTransactionId = tx.id
                                    createTxError = null
                                    showCreatedSnackbar = true
                                } catch (e: Exception) {
                                    createTxError = "⚠️ فشل إنشاء المعاملة: ${e.message}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF1B5E20))
                        ) {
                            Text(
                                "🧾 إنشاء معاملة بيع وربطها",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        if (showCreatedSnackbar) {
                            Text(
                                "✅ تم إنشاء معاملة بيع وربطها بالتوصيلة",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF2E7D32),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        if (createTxError != null) {
                            Text(
                                createTxError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC62828),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                // Save button
                item {
                    Button(
                        onClick = {
                            var hasError = false
                            if (date.isBlank()) { dateError = true; hasError = true }
                            if (partyName.isBlank()) { partyNameError = true; hasError = true }
                            if (address.isBlank()) { addressError = true; hasError = true }
                            if (hasError) return@Button

                            val cost = try { BigDecimal(deliveryCostStr) } catch (_: Exception) { BigDecimal.ZERO }
                            val txId = selectedTransactionId.ifBlank { null }

                            if (isEdit && existing != null) {
                                DeliveryStore.update(
                                    id = existing.id,
                                    date = date,
                                    partyId = partyId,
                                    partyName = partyName,
                                    partyPhone = partyPhone,
                                    address = address,
                                    driverName = driverName,
                                    deliveryCost = cost,
                                    status = status,
                                    notes = notes,
                                    transactionId = txId,
                                    items = lineItems
                                )
                            } else {
                                DeliveryStore.add(
                                    date = date,
                                    partyId = partyId,
                                    partyName = partyName,
                                    partyPhone = partyPhone,
                                    address = address,
                                    driverName = driverName,
                                    deliveryCost = cost,
                                    status = status,
                                    notes = notes,
                                    transactionId = txId,
                                    items = lineItems
                                )
                            }
                            onNavigate("deliveries")
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text(
                            if (isEdit) "حفظ التعديلات" else "حفظ التوصيل",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showBarcodeScanner && FeatureFlagManager.isEnabled("barcode_scanner")) {
        com.cigshop.accounting.ui.barcode.BarcodeScannerDialogFull(
            isSaleMode = true,
            resolveProductName = { sku -> InventoryStore.findByBarcode(sku)?.name },
            resolveProductUnit = { sku -> InventoryStore.findByBarcode(sku)?.mode },
            resolveProductPrice = { sku -> InventoryStore.findByBarcode(sku)?.price?.toPlainString() },
            onResult = { scannedSku, qty ->
                val product = InventoryStore.findByBarcode(scannedSku)
                if (product != null) {
                    val existingIdx = lineItems.indexOfFirst { it.productId == product.id }
                    if (existingIdx >= 0) {
                        val existing = lineItems[existingIdx]
                        lineItems = lineItems.toMutableList().also {
                            it[existingIdx] = existing.copy(quantity = existing.quantity + qty)
                        }
                    } else {
                        lineItems = (listOf(DeliveryLineItem(
                            id = UUID.randomUUID().toString(),
                            deliveryId = deliveryId ?: "",
                            productId = product.id,
                            productName = product.name,
                            quantity = qty,
                            unit = product.mode
                        )) + lineItems).toMutableList()
                    }
                }
            },
            onQuantityChanged = { scannedSku, newQty ->
                val product = InventoryStore.findByBarcode(scannedSku)
                if (product != null) {
                    val idx = lineItems.indexOfFirst { it.productId == product.id }
                    if (idx >= 0) {
                        lineItems = lineItems.toMutableList().also {
                            it[idx] = it[idx].copy(quantity = newQty)
                        }
                    }
                }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineItemRow(
    item: DeliveryLineItem,
    onUpdate: (DeliveryLineItem) -> Unit,
    onRemove: () -> Unit
) {
    var productExpanded by remember { mutableStateOf(false) }
    var qtyStr by remember { mutableStateOf(if (item.quantity > 0) item.quantity.toString() else "1") }

    BackHandler(enabled = productExpanded) { productExpanded = false }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Product picker
            ExposedDropdownMenuBox(
                expanded = productExpanded,
                onExpandedChange = { productExpanded = it },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = item.productName,
                    onValueChange = { typed ->
                        onUpdate(item.copy(productName = typed))
                        productExpanded = typed.isNotBlank()
                    },
                    label = { Text("المنتج") },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) }
                )
                val filteredProducts = InventoryStore.products.filter {
                    it.name.contains(item.productName, ignoreCase = true)
                }
                if (filteredProducts.isNotEmpty()) {
                    DropdownMenu(
                        expanded = productExpanded,
                        onDismissRequest = { productExpanded = false },
                        modifier = Modifier.exposedDropdownSize(),
                        properties = PopupProperties(focusable = false)
                    ) {
                        filteredProducts.forEach { product ->
                            DropdownMenuItem(
                                text = { Text(product.name) },
                                onClick = {
                                    onUpdate(item.copy(
                                        productId = product.id,
                                        productName = product.name,
                                        unit = product.mode
                                    ))
                                    productExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Delete button
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quantity
            OutlinedTextField(
                value = qtyStr,
                onValueChange = { newVal ->
                    qtyStr = newVal
                    val qty = newVal.toIntOrNull() ?: 1
                    onUpdate(item.copy(quantity = qty))
                },
                label = { Text("الكمية") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            // Unit
            OutlinedTextField(
                value = item.unit,
                onValueChange = { onUpdate(item.copy(unit = it)) },
                label = { Text("الوحدة") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
    }
}

private fun showDatePicker(
    context: android.content.Context,
    currentDate: String,
    onDatePicked: (String) -> Unit
) {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    val cal = Calendar.getInstance()
    try {
        sdf.parse(currentDate)?.let { cal.time = it }
    } catch (_: Exception) { }

    DatePickerDialog(
        context,
        { _, year, month, day ->
            cal.set(year, month, day)
            onDatePicked(sdf.format(cal.time))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}
