package com.cigshop.accounting.feature.pos

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.CheckStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.ShiftStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.UnitConversionHelper
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.printing.ThermalPrinterManager
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.feature.shifts.OpenShiftDialog
import com.cigshop.accounting.ui.barcode.InlineBarcodeCameraPreview
import com.cigshop.accounting.ui.navigation.Screen
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class PosCartEntry(
    val productId: String,
    val useBulkUnit: Boolean,
    val enteredQty: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPosScreen(
    onBack: () -> Unit,
    onNavigateToInvoice: (String) -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val openShift = ShiftStore.currentOpenShift
    val customers = PartyStore.customers
    var selectedCustomer by remember {
        mutableStateOf<Party?>(customers.find { it.name == "زبون نقدي" } ?: customers.firstOrNull())
    }
    var showCustomerMenu by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var scannerExpanded by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var showOpenShiftDialog by remember { mutableStateOf(false) }

    val cart = remember { mutableStateListOf<PosCartEntry>() }
    var paymentMethod by remember { mutableStateOf("نقدي") }
    var isCredit by remember { mutableStateOf(false) }
    var receivedCashStr by remember { mutableStateOf("") }
    var receivedCurrency by remember { mutableStateOf(MoneyFormatter.currencyCode) }
    var checkNumber by remember { mutableStateOf("") }
    var checkDueDaysStr by remember { mutableStateOf("30") }
    var lastTx by remember { mutableStateOf<TxItem?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            scannerExpanded = false
            scope.launch { snackbarHostState.showSnackbar("يجب منح إذن الكاميرا لمسح الباركود") }
        }
    }

    fun usedBaseQty(productId: String, excludeIndex: Int = -1): Int =
        cart.mapIndexedNotNull { idx, e ->
            if (idx == excludeIndex || e.productId != productId) return@mapIndexedNotNull null
            val p = InventoryStore.products.find { it.id == productId } ?: return@mapIndexedNotNull null
            if (e.useBulkUnit && p.hasBulkUnit) e.enteredQty * p.safePackSize else e.enteredQty
        }.sum()

    fun addProductToCart(product: ProductItem, useBulk: Boolean) {
        if (product.mode == "كيلو") {
            scope.launch { snackbarHostState.showSnackbar("الأصناف بالوزن (${product.name}) تُضاف من شاشة المعاملات") }
            return
        }
        val effectiveBulk = useBulk && product.hasBulkUnit
        val addBase = if (effectiveBulk) product.safePackSize else 1
        val alreadyUsed = usedBaseQty(product.id)
        if (alreadyUsed + addBase > product.stock) {
            scope.launch { snackbarHostState.showSnackbar("المخزون غير كافٍ لـ ${product.name} (المتوفر: ${product.stock})") }
            return
        }
        val idx = cart.indexOfFirst { it.productId == product.id && it.useBulkUnit == effectiveBulk }
        if (idx >= 0) {
            cart[idx] = cart[idx].copy(enteredQty = cart[idx].enteredQty + 1)
        } else {
            cart.add(0, PosCartEntry(product.id, effectiveBulk, 1))
        }
    }

    val cartLineItems = remember(cart.toList(), InventoryStore.products.size) {
        cart.mapNotNull { entry ->
            val p = InventoryStore.products.find { it.id == entry.productId } ?: return@mapNotNull null
            entry to UnitConversionHelper.buildLineItem(
                product = p,
                enteredQty = entry.enteredQty,
                useBulkUnit = entry.useBulkUnit,
                isSale = true
            )
        }
    }

    val baseCurrency = MoneyFormatter.currencyCode
    val customRates = SettingsStore.exchangeRatesMap()
    val effectiveRate = CurrencyConverter.rateToBase(receivedCurrency, baseCurrency, customRates)
    val isForeignCash = receivedCurrency != baseCurrency
    val totalAmount = cartLineItems.fold(BigDecimal.ZERO) { acc, (_, li) -> acc + li.lineTotal }
    val receivedCash = try { BigDecimal(receivedCashStr) } catch (_: Exception) { BigDecimal.ZERO }
    val receivedInBase = if (isForeignCash) CurrencyConverter.toBase(receivedCash, effectiveRate) else receivedCash
    val changeDue = if (!isCredit && paymentMethod == "نقدي" && receivedInBase > totalAmount) {
        receivedInBase - totalAmount
    } else BigDecimal.ZERO

    val availableProducts = InventoryStore.products.filter { p ->
        p.stock > 0 && p.mode != "كيلو" &&
            (searchQuery.isBlank() || p.name.contains(searchQuery, true) || p.allBarcodes.any { it.contains(searchQuery, true) })
    }

    val isCashCustomer = selectedCustomer?.name == "زبون نقدي"
    LaunchedEffect(isCashCustomer) {
        if (isCashCustomer && isCredit) isCredit = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        Column(modifier = modifier.fillMaxSize().padding(padding)) {
            // ── Top Bar ──
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                        }
                        Column(
                            modifier = Modifier.weight(1f).clickable { onNavigate(Screen.Shifts.route) }.padding(horizontal = 4.dp)
                        ) {
                            Text("⚡ البيع السريع (POS)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                if (openShift != null) "🟢 وردية: ${openShift.cashierName}" else "⏱️ بدون وردية (اضغط للفتح)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (openShift != null) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box {
                            AssistChip(
                                onClick = { showCustomerMenu = true },
                                label = { Text(selectedCustomer?.name ?: "زبون نقدي", maxLines = 1, fontSize = 11.sp) }
                            )
                            DropdownMenu(expanded = showCustomerMenu, onDismissRequest = { showCustomerMenu = false }) {
                                customers.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text(c.name) },
                                        onClick = {
                                            selectedCustomer = c
                                            showCustomerMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        if (lastTx != null) {
                            IconButton(
                                onClick = {
                                    val tx = lastTx ?: return@IconButton
                                    scope.launch {
                                        val res = ThermalPrinterManager.printInvoice(context, tx)
                                        snackbarHostState.showSnackbar(
                                            res.exceptionOrNull()?.message ?: "✅ تم إرسال الإيصال للطابعة"
                                        )
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Print,
                                    "طباعة آخر إيصال",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (!scannerExpanded && !hasCameraPermission) {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                    scannerExpanded = true
                                } else {
                                    scannerExpanded = !scannerExpanded
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.QrCodeScanner,
                                "ماسح الباركود",
                                tint = if (scannerExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Collapsible live camera scanner
                    AnimatedVisibility(visible = scannerExpanded && hasCameraPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            InlineBarcodeCameraPreview(
                                onBarcodeDetected = { code ->
                                    val match = InventoryStore.findByBarcodeWithUnit(code)
                                    if (match != null) {
                                        addProductToCart(match.first, match.second)
                                    } else {
                                        scope.launch { snackbarHostState.showSnackbar("الباركود غير مسجل: $code") }
                                    }
                                },
                                torchOn = torchOn,
                                useFrontCamera = false,
                                cooldownMs = 1100L,
                                ignoreDuplicate = false,
                                onCameraReady = { cameraRef = it },
                                modifier = Modifier.fillMaxSize()
                            )
                            FilledIconButton(
                                onClick = {
                                    torchOn = !torchOn
                                    cameraRef?.cameraControl?.enableTorch(torchOn)
                                },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (torchOn) Color(0xFFFFD700) else Color.Black.copy(alpha = 0.55f),
                                    contentColor = if (torchOn) Color.Black else Color.White
                                )
                            ) {
                                Icon(if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff, "فلاش", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // ── Search & Quick Pick Chips ──
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث باسم الصنف أو الباركود...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableProducts.take(12).forEach { prod ->
                        SuggestionChip(
                            onClick = { addProductToCart(prod, false) },
                            label = {
                                Text(
                                    "${prod.name} (${MoneyFormatter.format(prod.price)})",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            // ── Cart List ──
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (cartLineItems.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "امسح الباركود أو اضغط على منتج للإضافة السريعة",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(cartLineItems, key = { _, pair -> "${pair.first.productId}_${pair.first.useBulkUnit}" }) { index, (entry, li) ->
                        val product = InventoryStore.products.find { it.id == entry.productId } ?: return@itemsIndexed
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(product.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${MoneyFormatter.format(li.unitPrice)} / ${if (entry.useBulkUnit && product.hasBulkUnit) product.safePackUnitName else product.mode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (li.freeQty > 0) {
                                            Text("🎁 ${li.freeQty} مجاناً (-${MoneyFormatter.format(li.offerSaving)})", style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32))
                                        }
                                    }
                                    Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                    IconButton(onClick = { cart.removeAt(index) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Delete, "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (product.hasBulkUnit) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = !entry.useBulkUnit,
                                                onClick = {
                                                    if (entry.useBulkUnit) {
                                                        val existingBase = cart.indexOfFirst { it.productId == product.id && !it.useBulkUnit }
                                                        if (existingBase >= 0) {
                                                            cart[existingBase] = cart[existingBase].copy(enteredQty = cart[existingBase].enteredQty + entry.enteredQty)
                                                            cart.removeAt(index)
                                                        } else {
                                                            cart[index] = entry.copy(useBulkUnit = false)
                                                        }
                                                    }
                                                },
                                                label = { Text(product.mode, fontSize = 11.sp) },
                                                modifier = Modifier.height(30.dp)
                                            )
                                            FilterChip(
                                                selected = entry.useBulkUnit,
                                                onClick = {
                                                    if (!entry.useBulkUnit) {
                                                        val needed = entry.enteredQty * product.safePackSize
                                                        if (usedBaseQty(product.id, excludeIndex = index) + needed > product.stock) {
                                                            scope.launch { snackbarHostState.showSnackbar("المخزون لا يكفي لتحويل الكمية إلى ${product.safePackUnitName}") }
                                                        } else {
                                                            val existingBulk = cart.indexOfFirst { it.productId == product.id && it.useBulkUnit }
                                                            if (existingBulk >= 0) {
                                                                cart[existingBulk] = cart[existingBulk].copy(enteredQty = cart[existingBulk].enteredQty + entry.enteredQty)
                                                                cart.removeAt(index)
                                                            } else {
                                                                cart[index] = entry.copy(useBulkUnit = true)
                                                            }
                                                        }
                                                    }
                                                },
                                                label = { Text(product.safePackUnitName, fontSize = 11.sp) },
                                                modifier = Modifier.height(30.dp)
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.width(1.dp))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FilledTonalIconButton(
                                            onClick = {
                                                if (entry.enteredQty > 1) cart[index] = entry.copy(enteredQty = entry.enteredQty - 1)
                                                else cart.removeAt(index)
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) { Icon(Icons.Default.Remove, "إنقاص", modifier = Modifier.size(16.dp)) }
                                        Text("${entry.enteredQty}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.widthIn(min = 24.dp), textAlign = TextAlign.Center)
                                        FilledTonalIconButton(
                                            onClick = {
                                                val addBase = if (entry.useBulkUnit && product.hasBulkUnit) product.safePackSize else 1
                                                if (usedBaseQty(product.id) + addBase > product.stock) {
                                                    scope.launch { snackbarHostState.showSnackbar("وصلت للحد المتاح بالمخزون (${product.stock})") }
                                                } else {
                                                    cart[index] = entry.copy(enteredQty = entry.enteredQty + 1)
                                                }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) { Icon(Icons.Default.Add, "زيادة", modifier = Modifier.size(16.dp)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Checkout Footer ──
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("نقدي", "تحويل", "شيك").forEach { m ->
                            FilterChip(
                                selected = !isCredit && paymentMethod == m,
                                onClick = { isCredit = false; paymentMethod = m },
                                label = { Text(m, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!isCashCustomer) {
                            FilterChip(
                                selected = isCredit,
                                onClick = { isCredit = true },
                                label = { Text("آجل", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (!isCredit && paymentMethod == "نقدي") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CurrencyConverter.supportedCurrencies.forEach { info ->
                                FilterChip(
                                    selected = receivedCurrency == info.code,
                                    onClick = { receivedCurrency = info.code },
                                    label = { Text("${info.symbol} ${info.code}", fontSize = 11.sp) },
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }
                        if (isForeignCash) {
                            val reqForeign = CurrencyConverter.fromBase(totalAmount, effectiveRate)
                            Text(
                                "المطلوب بالعملة: ${MoneyFormatter.formatInCurrency(reqForeign, receivedCurrency)} (السعر: ${effectiveRate.stripTrailingZeros().toPlainString()})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = receivedCashStr,
                                    onValueChange = { receivedCashStr = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("المبلغ المستلم (${CurrencyConverter.symbolFor(receivedCurrency)})", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (isForeignCash && receivedCash > BigDecimal.ZERO) {
                                    Text(
                                        "المعادل: ${MoneyFormatter.format(receivedInBase)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("الباقي للزبون", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    MoneyFormatter.format(changeDue),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (changeDue > BigDecimal.ZERO) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (!isCredit && paymentMethod == "شيك") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = checkNumber,
                                onValueChange = { checkNumber = it },
                                label = { Text("رقم الشيك", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f)
                            )
                            OutlinedTextField(
                                value = checkDueDaysStr,
                                onValueChange = { checkDueDaysStr = it.filter { c -> c.isDigit() } },
                                label = { Text("استحقاق (أيام)", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (!CurrentUser.canAddSale) {
                                errorMessage = "ليس لديك صلاحية إضافة مبيعات"
                                return@Button
                            }
                            if (SettingsStore.requireOpenShift && ShiftStore.currentOpenShift == null) {
                                showOpenShiftDialog = true
                                return@Button
                            }
                            if (!SubscriptionManager.canAddTransaction()) {
                                errorMessage = "وصلت للحد الأقصى للمعاملات في الباقة المجانية"
                                return@Button
                            }
                            val items = cartLineItems.map { it.second }
                            if (items.isEmpty() || totalAmount <= BigDecimal.ZERO) return@Button
                            // Aggregate stock check across bulk + base rows for the same product
                            val neededByProduct = items.groupBy { it.productId }.mapValues { (_, list) -> list.sumOf { it.quantity } }
                            for ((pid, needed) in neededByProduct) {
                                val p = InventoryStore.products.find { it.id == pid } ?: continue
                                if (needed > p.stock) {
                                    errorMessage = "المنتج \"${p.name}\" — المطلوب ($needed) أكبر من المتوفر (${p.stock})"
                                    return@Button
                                }
                            }
                            try {
                                val partyName = selectedCustomer?.name ?: "زبون نقدي"
                                val useForeign = !isCredit && paymentMethod == "نقدي" && isForeignCash
                                val tx = TransactionStore.add(
                                    party = partyName,
                                    type = "بيع",
                                    subtotal = totalAmount,
                                    paid = if (isCredit) BigDecimal.ZERO else totalAmount,
                                    lineItems = items,
                                    paymentMethod = if (isCredit) "" else paymentMethod,
                                    currencyCode = if (useForeign) receivedCurrency else "",
                                    exchangeRate = if (useForeign) effectiveRate else BigDecimal.ONE,
                                    originalTotal = if (useForeign) CurrencyConverter.fromBase(totalAmount, effectiveRate) else null
                                )
                                if (!isCredit && paymentMethod == "شيك") {
                                    val cal = Calendar.getInstance()
                                    cal.add(Calendar.DAY_OF_MONTH, (checkDueDaysStr.toIntOrNull() ?: 30).coerceAtLeast(0))
                                    val checkDue = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time)
                                    CheckStore.add(
                                        direction = "INCOMING",
                                        checkNumber = checkNumber,
                                        bankName = "",
                                        partyName = partyName,
                                        amount = tx.total,
                                        dueDate = checkDue,
                                        txId = tx.id,
                                        paymentId = "tx:${tx.id}"
                                    )
                                }
                                lastTx = tx
                                AuditLogStore.log("إضافة", "بيع سريع POS", "$partyName — ${MoneyFormatter.format(tx.total)}")
                                cart.clear()
                                receivedCashStr = ""
                                checkNumber = ""
                                if (SettingsStore.autoPrintReceipt && SettingsStore.printerMac.isNotBlank()) {
                                    scope.launch {
                                        val printRes = ThermalPrinterManager.printInvoice(context, tx)
                                        if (printRes.isFailure) {
                                            snackbarHostState.showSnackbar(
                                                printRes.exceptionOrNull()?.message ?: "تعذرت الطباعة التلقائية"
                                            )
                                        }
                                    }
                                }
                                scope.launch {
                                    val res = snackbarHostState.showSnackbar(
                                        message = "✅ تم البيع (${MoneyFormatter.format(tx.total)})",
                                        actionLabel = "عرض الفاتورة",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (res == SnackbarResult.ActionPerformed) {
                                        onNavigateToInvoice(tx.id)
                                    }
                                }
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "تعذر حفظ البيع"
                            }
                        },
                        enabled = cartLineItems.isNotEmpty() && totalAmount > BigDecimal.ZERO,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Text(
                            "✓ إتمام البيع — ${MoneyFormatter.format(totalAmount)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }

    if (showOpenShiftDialog) {
        OpenShiftDialog(
            onDismiss = { showOpenShiftDialog = false },
            onConfirm = { openingCash, notes ->
                val created = ShiftStore.openShift(openingCash, notes)
                AuditLogStore.log("فتح", "وردية", "كاشير: ${created.cashierName}")
                showOpenShiftDialog = false
            }
        )
    }

    errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("تنبيه") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("حسناً") } }
        )
    }
}
