package com.cigshop.accounting.feature.inventory

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.StockAdjustmentStore
import com.cigshop.accounting.core.data.StocktakeCalculator
import com.cigshop.accounting.core.data.UnitConversionHelper
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.barcode.InlineBarcodeCameraPreview
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.components.GradientHeader
import kotlinx.coroutines.launch
import java.math.BigDecimal

@Composable
fun StocktakeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Stocktake, 1 = Damaged & History
    var scannerExpanded by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL | COUNTED | DIFF
    val countedMap = remember { mutableStateMapOf<String, Int>() }
    var showConfirmApply by remember { mutableStateOf(false) }
    var showLossDialog by remember { mutableStateOf(false) }

    val products = InventoryStore.products.toList()
    val sessionEval = StocktakeCalculator.evaluateSession(products, countedMap.toMap())
    val sessionLines = sessionEval.first
    val sessionSummary = sessionEval.second
    val diffLines = sessionLines.filter { it.variance != 0 }

    val filteredProducts = products.filter { p ->
        val matchesSearch = searchQuery.isBlank() ||
            p.name.contains(searchQuery, true) ||
            p.allBarcodes.any { it.contains(searchQuery, true) }
        val counted = countedMap[p.id]
        val matchesFilter = when (filterMode) {
            "COUNTED" -> counted != null
            "DIFF" -> counted != null && counted != p.stock
            else -> true
        }
        matchesSearch && matchesFilter
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        Column(modifier = modifier.fillMaxSize().padding(padding)) {
            GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "الجرد والتوالف",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start
                    )
                    if (selectedTab == 0) {
                        IconButton(onClick = {
                            if (!scannerExpanded && !hasCameraPermission) {
                                permLauncher.launch(Manifest.permission.CAMERA)
                            }
                            scannerExpanded = !scannerExpanded
                        }) {
                            Icon(
                                Icons.Default.QrCodeScanner,
                                "ماسح الباركود",
                                tint = if (scannerExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (CurrentUser.canEditData) {
                        FilledTonalButton(
                            onClick = { showLossDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تسجيل تالف", fontSize = 12.sp)
                        }
                    }
                }

                TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("📋 الجرد بالباركود", fontSize = 12.sp) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("⚠️ التوالف والسجل", fontSize = 12.sp) })
                }
            }

            if (selectedTab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = scannerExpanded && hasCameraPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            InlineBarcodeCameraPreview(
                                onBarcodeDetected = { code ->
                                    val match = InventoryStore.findByBarcodeWithUnit(code)
                                    if (match != null) {
                                        val (prod, isBulk) = match
                                        val delta = if (isBulk && prod.hasBulkUnit) prod.safePackSize else 1
                                        val nextCount = (countedMap[prod.id] ?: 0) + delta
                                        countedMap[prod.id] = nextCount
                                        val unitLabel = if (isBulk && prod.hasBulkUnit) prod.safePackUnitName else prod.mode
                                        scope.launch {
                                            snackbarHostState.showSnackbar("✓ ${prod.name}: +$delta $unitLabel (المعدود: $nextCount)")
                                        }
                                    } else {
                                        scope.launch { snackbarHostState.showSnackbar("باركود غير مسجل: $code") }
                                    }
                                },
                                torchOn = torchOn,
                                useFrontCamera = false,
                                cooldownMs = 950L,
                                ignoreDuplicate = false,
                                onCameraReady = { cameraRef = it },
                                modifier = Modifier.fillMaxSize()
                            )
                            FilledIconButton(
                                onClick = {
                                    torchOn = !torchOn
                                    cameraRef?.cameraControl?.enableTorch(torchOn)
                                },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (torchOn) Color(0xFFFFD700) else Color.Black.copy(alpha = 0.55f),
                                    contentColor = if (torchOn) Color.Black else Color.White
                                )
                            ) {
                                Icon(if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff, "فلاش", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Summary bar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StockMetricPill("معدود", "${sessionSummary.countedProducts}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        StockMetricPill("فائض", MoneyFormatter.format(sessionSummary.totalSurplusValue), Color(0xFF2E7D32), Modifier.weight(1f))
                        StockMetricPill("عجز", MoneyFormatter.format(sessionSummary.totalShortageValue), Color(0xFFC62828), Modifier.weight(1f))
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("بحث بالاسم أو الباركود...", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL" to "الكل", "COUNTED" to "تم جرده", "DIFF" to "فروقات").forEach { (k, label) ->
                            FilterChip(selected = filterMode == k, onClick = { filterMode = k }, label = { Text(label, fontSize = 11.sp) })
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { prod ->
                            val counted = countedMap[prod.id]
                            StocktakeProductRow(
                                product = prod,
                                counted = counted,
                                onCountChange = { newVal ->
                                    if (newVal == null) countedMap.remove(prod.id)
                                    else countedMap[prod.id] = newVal.coerceAtLeast(0)
                                }
                            )
                        }
                    }

                    if (CurrentUser.canEditData) {
                        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { showConfirmApply = true },
                                enabled = diffLines.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().padding(14.dp).height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("اعتماد الجرد (${diffLines.size} فروقات)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                val history = StockAdjustmentStore.adjustments.toList()
                val totalLoss = StocktakeCalculator.totalDamagedAndShortageLoss(history)
                Column(modifier = Modifier.fillMaxSize()) {
                    if (totalLoss > BigDecimal.ZERO) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("إجمالي قيمة التوالف والعجز", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                Text(MoneyFormatter.format(totalLoss), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (history.isEmpty()) {
                        EmptyState(
                            message = "لا توجد تسويات أو توالف مسجلة بعد",
                            actionLabel = if (CurrentUser.canEditData) "تسجيل أول تالف" else "",
                            onAction = { if (CurrentUser.canEditData) showLossDialog = true }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(history, key = { it.id }) { adj ->
                                AdjustmentHistoryCard(adj)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmApply) {
        AlertDialog(
            onDismissRequest = { showConfirmApply = false },
            title = { Text("اعتماد فروقات الجرد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("سيتم تحديث مخزون ${diffLines.size} منتج وتسجيل الفروقات في سجل التسويات.")
                    Text("فائض: ${MoneyFormatter.format(sessionSummary.totalSurplusValue)}", color = Color(0xFF2E7D32))
                    Text("عجز: ${MoneyFormatter.format(sessionSummary.totalShortageValue)}", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(onClick = {
                    diffLines.forEach { line ->
                        StockAdjustmentStore.recordAdjustment(
                            product = line.product,
                            delta = line.variance,
                            reason = "جرد",
                            notes = "جرد: نظام ${line.systemStock} ← فعلي ${line.countedStock}"
                        )
                    }
                    AuditLogStore.log("جرد", "المخزون", "اعتماد ${diffLines.size} فروقات — صافي: ${MoneyFormatter.format(sessionSummary.netVarianceValue)}")
                    countedMap.clear()
                    showConfirmApply = false
                    scope.launch { snackbarHostState.showSnackbar("تم اعتماد الجرد وتحديث المخزون بنجاح ✓") }
                }) { Text("تأكيد الاعتماد") }
            },
            dismissButton = { TextButton(onClick = { showConfirmApply = false }) { Text("إلغاء") } }
        )
    }

    if (showLossDialog) {
        RecordLossDialog(
            onDismiss = { showLossDialog = false },
            onConfirm = { product, qtyBase, reason, notes ->
                StockAdjustmentStore.recordAdjustment(product, -qtyBase, reason, notes)
                AuditLogStore.log(reason, "مخزون", "${product.name}: -$qtyBase ${product.mode}")
                showLossDialog = false
                scope.launch { snackbarHostState.showSnackbar("تم تسجيل $reason وتحديث المخزون") }
            }
        )
    }
}

@Composable
private fun StockMetricPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = color.copy(alpha = 0.1f)) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
        }
    }
}

@Composable
private fun StocktakeProductRow(
    product: ProductItem,
    counted: Int?,
    onCountChange: (Int?) -> Unit
) {
    val variance = counted?.let { it - product.stock }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        "المخزون بالنظام: ${UnitConversionHelper.formatStockWithBulk(product.stock, product.mode, product.safePackUnitName, product.safePackSize)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (variance != null) {
                    val vColor = when {
                        variance > 0 -> Color(0xFF2E7D32)
                        variance < 0 -> Color(0xFFC62828)
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    val vText = when {
                        variance > 0 -> "+$variance"
                        variance < 0 -> "$variance"
                        else -> "مطابق ✓"
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = vColor.copy(alpha = 0.12f)) {
                        Text(vText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = vColor)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = { onCountChange(((counted ?: product.stock) - 1).coerceAtLeast(0)) },
                    modifier = Modifier.size(32.dp)
                ) { Icon(Icons.Default.Remove, "إنقاص", modifier = Modifier.size(16.dp)) }

                OutlinedTextField(
                    value = counted?.toString() ?: "",
                    onValueChange = { s ->
                        val digits = s.filter { it.isDigit() }
                        onCountChange(digits.toIntOrNull())
                    },
                    placeholder = { Text(if (product.mode == "كيلو") "بالجرام" else "الفعلي", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(100.dp)
                )

                FilledTonalIconButton(
                    onClick = { onCountChange((counted ?: 0) + 1) },
                    modifier = Modifier.size(32.dp)
                ) { Icon(Icons.Default.Add, "زيادة", modifier = Modifier.size(16.dp)) }

                if (product.hasBulkUnit) {
                    AssistChip(
                        onClick = { onCountChange((counted ?: 0) + product.safePackSize) },
                        label = { Text("+${product.safePackSize}", fontSize = 10.sp) }
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onCountChange(product.stock) }) { Text("مطابق", fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun AdjustmentHistoryCard(adj: StockAdjustmentItem) {
    val isLoss = adj.quantityDelta < 0
    val accent = if (isLoss) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(adj.productName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.12f)) {
                    Text(adj.reason, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accent)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "الكمية: ${if (adj.quantityDelta > 0) "+" else ""}${adj.quantityDelta}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                if (adj.safeTotalLossValue > BigDecimal.ZERO) {
                    Text(
                        "خسارة: ${MoneyFormatter.format(adj.safeTotalLossValue)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Text(
                listOfNotNull(adj.date, adj.notes.takeIf { it.isNotBlank() }, adj.safeCreatedByName.takeIf { it.isNotBlank() }?.let { "👤 $it" }).joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecordLossDialog(
    onDismiss: () -> Unit,
    onConfirm: (ProductItem, Int, String, String) -> Unit
) {
    val products = InventoryStore.products.toList()
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var showMenu by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("تلف") }
    var qtyStr by remember { mutableStateOf("") }
    var useBulk by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    val prod = selectedProduct
    val isKilo = prod?.mode == "كيلو"
    val entered = if (isKilo) ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else (qtyStr.toIntOrNull() ?: 0)
    val baseQty = if (prod != null && useBulk && prod.hasBulkUnit) entered * prod.safePackSize else entered
    val estLoss = if (prod != null && baseQty > 0) {
        StocktakeCalculator.calculateLossValue(-baseQty, prod.safeCostPrice, isKilo)
    } else BigDecimal.ZERO

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل تالف / هالك") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { showMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(prod?.name ?: "اختر منتج")
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        products.forEach { p ->
                            DropdownMenuItem(text = { Text("${p.name} (${p.stock})") }, onClick = {
                                selectedProduct = p
                                useBulk = false
                                showMenu = false
                            })
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("تلف", "منتهي الصلاحية", "فقدان").forEach { r ->
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r, fontSize = 10.sp) })
                    }
                }
                if (prod != null && prod.hasBulkUnit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !useBulk, onClick = { useBulk = false }, label = { Text(prod.mode) })
                        FilterChip(selected = useBulk, onClick = { useBulk = true }, label = { Text(prod.safePackUnitName) })
                    }
                }
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = if (isKilo) it.filter { c -> c.isDigit() || c == '.' } else it.filter { c -> c.isDigit() } },
                    label = { Text(if (isKilo) "الكمية بالكيلو" else "الكمية") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (isKilo) KeyboardType.Decimal else KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (estLoss > BigDecimal.ZERO) {
                    Text("قيمة الخسارة التقديرية: ${MoneyFormatter.format(estLoss)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { if (prod != null && baseQty > 0) onConfirm(prod, baseQty, reason, notes) },
                enabled = prod != null && baseQty > 0,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("تسجيل") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
