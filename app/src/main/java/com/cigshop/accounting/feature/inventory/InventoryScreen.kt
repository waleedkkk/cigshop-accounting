package com.cigshop.accounting.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.cigshop.accounting.ui.components.GradientHeader
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.StockAdjustmentStore
import com.cigshop.accounting.core.data.StocktakeCalculator
import java.math.RoundingMode
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.ui.components.ConfirmDeleteDialog
import com.cigshop.accounting.ui.components.EmptyState
import com.cigshop.accounting.ui.navigation.Screen
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import java.math.BigDecimal
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import java.io.File
import com.cigshop.accounting.ui.components.ProductImage
import androidx.core.content.FileProvider

@Composable
fun InventoryScreen(modifier: Modifier = Modifier, autoOpenAdd: Boolean = false, onNavigate: (String) -> Unit = {}) {
    var showAddDialog by remember { mutableStateOf(autoOpenAdd) }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var deletingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var deleteFailedMessage by remember { mutableStateOf<String?>(null) }
    var subscriptionLimitMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("name") }
    var adjustingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var displayCount by remember { mutableIntStateOf(50) }

    // Image picker state — lives at screen level to survive dialog recomposition
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember { com.cigshop.accounting.core.preferences.UserPreferencesRepository(context) }
    var dialogImagePath by remember { mutableStateOf("") }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            val oldPath = dialogImagePath
            val newPath = saveResizedImage(context, it)
            if (newPath != null) {
                deleteOldImage(oldPath)
                dialogImagePath = newPath
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && cameraUri != null) {
            val oldPath = dialogImagePath
            val newPath = saveResizedImage(context, cameraUri!!)
            if (newPath != null) {
                deleteOldImage(oldPath)
                dialogImagePath = newPath
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
    ) {
        GradientHeader(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "المخزون",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                Text("${InventoryStore.products.size} منتجات", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!FeatureFlagManager.isHidden("product_images")) {
                    var showDisabledMsg by remember { mutableStateOf(false) }
                    IconButton(onClick = {
                        if (FeatureFlagManager.isEnabled("product_images")) {
                            val newVal = !SettingsStore.showProductImages
                            SettingsStore.showProductImages = newVal
                            scope.launch { prefsRepo.setShowProductImages(newVal) }
                            SettingsStore.syncToCloud()
                        } else {
                            showDisabledMsg = true
                        }
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (SettingsStore.showProductImages && FeatureFlagManager.isEnabled("product_images")) Icons.Default.BrokenImage else Icons.Default.Image,
                            contentDescription = "صور المنتجات",
                            modifier = Modifier.size(20.dp),
                            tint = if (!FeatureFlagManager.isEnabled("product_images")) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                   else if (SettingsStore.showProductImages) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showDisabledMsg) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showDisabledMsg = false },
                            confirmButton = { TextButton(onClick = { showDisabledMsg = false }) { Text("حسناً") } },
                            title = { Text("🔒 ميزة معطّلة") },
                            text = { Text("صور المنتجات غير متاحة في خطتك الحالية") }
                        )
                    }
                }
                IconButton(onClick = { onNavigate(Screen.Search.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "بحث", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onNavigate(Screen.Settings.route) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث بالاسم أو الرمز...", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
            // Sort chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val sortOptions = listOf(
                    "name" to "الاسم",
                    "lowStock" to "أقل مخزون",
                    "highValue" to "أعلى قيمة",
                    "category" to "التصنيف"
                )
                sortOptions.forEach { (key, label) ->
                    FilterChip(
                        selected = sortMode == key,
                        onClick = { sortMode = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            if (CurrentUser.canEditData) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (!SubscriptionManager.canAddProduct()) {
                                subscriptionLimitMessage = "⚠️ وصلت للحد الأقصى (${SubscriptionManager.productLimit} منتج) في الباقة المجانية. تواصل مع المسؤول للترقية."
                            } else {
                                showAddDialog = true
                            }
                        },
                        modifier = Modifier.weight(1.2f).height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text("+ إضافة منتج", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Stocktake.route) },
                        modifier = Modifier.weight(1f).height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text("📋 جرد وتوالف", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        val filteredProducts = InventoryStore.products.filter {
            searchQuery.isBlank() || it.name.contains(searchQuery, true) || it.sku.contains(searchQuery, true)
        }
        val sortedProducts = when (sortMode) {
            "lowStock" -> filteredProducts.sortedBy { it.stock }
            "highValue" -> filteredProducts.sortedByDescending { it.price * it.stock.toBigDecimal() }
            "category" -> filteredProducts.sortedBy { it.safeCategory }
            else -> filteredProducts.sortedBy { it.name }
        }

        LaunchedEffect(searchQuery, sortMode) { displayCount = 50 }

        if (InventoryStore.products.isEmpty()) {
            EmptyState(
                message = "المخزون فارغ",
                actionLabel = if (CurrentUser.canEditData) "أضف أول منتج" else "",
                onAction = {
                    if (CurrentUser.canEditData) {
                        if (!SubscriptionManager.canAddProduct()) {
                            subscriptionLimitMessage = "⚠️ وصلت للحد الأقصى (${SubscriptionManager.productLimit} منتج) في الباقة المجانية."
                        } else {
                            showAddDialog = true
                        }
                    }
                }
            )
        } else if (sortedProducts.isEmpty()) {
            EmptyState(
                message = "لا توجد نتائج للبحث",
                actionLabel = "",
                onAction = {}
            )
        } else {
            if (SettingsStore.showProductImages) {
                ProductCardGrid(
                    products = sortedProducts,
                    onEdit = { if (CurrentUser.canEditData) editingProduct = it },
                    onDelete = { if (CurrentUser.canDeleteData) deletingProduct = it },
                    onAdjust = { if (CurrentUser.canEditData) adjustingProduct = it },
                    showEdit = CurrentUser.canEditData
                )
            } else {
                val paginatedProducts = sortedProducts.take(displayCount)
                val hasMore = displayCount < sortedProducts.size

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(paginatedProducts, key = { _, p -> p.id }) { idx, product ->
                        ProductRow(
                            product = product,
                            onEdit = { if (CurrentUser.canEditData) editingProduct = product },
                            onDelete = { if (CurrentUser.canDeleteData) deletingProduct = product },
                            onAdjust = { if (CurrentUser.canEditData) adjustingProduct = product },
                            showEdit = CurrentUser.canEditData,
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
        LaunchedEffect(Unit) { dialogImagePath = "" }
        ProductFormDialog(
            title = "إضافة منتج جديد",
            confirmText = "إضافة",
            showQty = false,
            imagePath = dialogImagePath,
            onImageGallery = { galleryLauncher.launch("image/*") },
            onImageCamera = {
                try {
                    val tmpFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmpFile)
                    cameraUri = uri
                    cameraLauncher.launch(uri)
                } catch (_: Exception) {}
            },
            onImageRemove = { deleteOldImage(dialogImagePath); dialogImagePath = "" },
            onDismiss = { showAddDialog = false },
            onConfirm = { form ->
                InventoryStore.add(
                    name = form.name,
                    sku = form.sku,
                    mode = form.unit,
                    qty = 0,
                    price = form.price,
                    category = form.category,
                    costPrice = form.costPrice,
                    offerEnabled = form.offerEnabled,
                    offerBuyQty = form.offerBuyQty,
                    offerGetQty = form.offerGetQty,
                    imagePath = dialogImagePath,
                    extraBarcodes = form.extraBarcodes,
                    packUnitName = form.packUnitName,
                    packSize = form.packSize,
                    packPrice = form.packPrice,
                    packBarcode = form.packBarcode
                )
                AuditLogStore.log("إضافة", "منتج", form.name)
                showAddDialog = false
            }
        )
    }

    editingProduct?.let { p ->
        LaunchedEffect(p.id) { dialogImagePath = p.imagePath ?: "" }
        ProductFormDialog(
            title = "تعديل المنتج",
            confirmText = "حفظ التعديلات",
            initialName = p.name,
            initialSku = p.sku,
            initialUnit = p.mode,
            initialPrice = p.price.toPlainString(),
            initialCostPrice = p.safeCostPrice.toPlainString().let { if (it == "0") "" else it },
            initialCategory = p.safeCategory,
            initialOfferEnabled = p.offerEnabled,
            initialOfferBuyQty = if (p.offerBuyQty > 0) p.offerBuyQty.toString() else "",
            initialOfferGetQty = if (p.offerGetQty > 0) p.offerGetQty.toString() else "",
            initialImagePath = p.imagePath ?: "",
            initialExtraBarcodes = p.extraBarcodes,
            initialPackUnitName = p.safePackUnitName,
            initialPackSize = if (p.safePackSize > 1) p.safePackSize.toString() else "",
            initialPackPrice = if (p.safePackPrice > BigDecimal.ZERO) p.safePackPrice.toPlainString() else "",
            initialPackBarcode = p.safePackBarcode,
            editingProductId = p.id,
            imagePath = dialogImagePath,
            onImageGallery = { galleryLauncher.launch("image/*") },
            onImageCamera = {
                try {
                    val tmpFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmpFile)
                    cameraUri = uri
                    cameraLauncher.launch(uri)
                } catch (_: Exception) {}
            },
            onImageRemove = { deleteOldImage(dialogImagePath); dialogImagePath = "" },
            showQty = false,
            onDismiss = { editingProduct = null },
            onConfirm = { form ->
                InventoryStore.update(
                    id = p.id,
                    name = form.name,
                    sku = form.sku,
                    mode = form.unit,
                    qty = p.stock,
                    price = form.price,
                    category = form.category,
                    costPrice = form.costPrice,
                    offerEnabled = form.offerEnabled,
                    offerBuyQty = form.offerBuyQty,
                    offerGetQty = form.offerGetQty,
                    imagePath = dialogImagePath,
                    extraBarcodes = form.extraBarcodes,
                    packUnitName = form.packUnitName,
                    packSize = form.packSize,
                    packPrice = form.packPrice,
                    packBarcode = form.packBarcode
                )
                editingProduct = null
            }
        )
    }

    deletingProduct?.let { p ->
        ConfirmDeleteDialog(
            itemName = p.name,
            onConfirm = {
                val removed = InventoryStore.remove(p.id)
                if (removed) {
                    AuditLogStore.log("حذف", "منتج", p.name)
                } else {
                    deleteFailedMessage = "لا يمكن حذف \"${p.name}\" لوجود معاملات مرتبطة"
                }
                deletingProduct = null
            },
            onDismiss = { deletingProduct = null }
        )
    }

    deleteFailedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteFailedMessage = null },
            confirmButton = { TextButton(onClick = { deleteFailedMessage = null }) { Text("حسناً") } },
            title = { Text("تعذر الحذف") },
            text = { Text(msg) }
        )
    }

    adjustingProduct?.let { p ->
        StockAdjustmentDialog(
            product = p,
            onDismiss = { adjustingProduct = null },
            onAdjust = { delta, reason ->
                StockAdjustmentStore.recordAdjustment(p, delta, reason)
                AuditLogStore.log("تعديل مخزون", "منتج", "${p.name}: ${if (delta >= 0) "+$delta" else "$delta"} ($reason)")
                adjustingProduct = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProductRow(
    product: ProductItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAdjust: () -> Unit = {},
    showEdit: Boolean = true,
    index: Int = 0
) {
    val isOut = product.stock <= 0
    val isLow = !isOut && product.isLow
    val accentColor = if (isOut) Color(0xFF880000) else if (isLow) Color(0xFFC62828) else Color(0xFF2E7D32)
    val badgeText = if (isOut) "انتهى" else if (isLow) "منخفض" else null

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateListItem(index)
            .pressEffect()
            .shadow(2.dp, RoundedCornerShape(12.dp))
            .let { if (showEdit) it.combinedClickable(onClick = onEdit, onLongClick = onAdjust) else it },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Colored accent strip
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accentColor, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Row 1: Name + sell price
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        product.name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "بيع: " + MoneyFormatter.format(product.price) + product.priceUnit,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Row 2: Stock + cost + margin + badge
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    // Stock info
                    val weightUnits = listOf("جرام", "كيلو", "وزن")
                    val stockIcon = if (product.mode in weightUnits) "⚖️" else "📦"
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val stockDisplay = com.cigshop.accounting.core.data.UnitConversionHelper.formatStockWithBulk(
                            product.stock, product.mode, product.safePackUnitName, product.safePackSize
                        )
                        Text(
                            "$stockIcon $stockDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (product.hasBulkUnit) {
                            Text(
                                "${product.safePackUnitName}: ${MoneyFormatter.format(product.effectivePackPrice)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (product.safeCostPrice > BigDecimal.ZERO) {
                            val margin = product.price - product.safeCostPrice
                            Text(
                                "ربح: ${MoneyFormatter.format(margin)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF2E7D32)
                            )
                        }
                    }
                    // Badge + actions
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (badgeText != null) {
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accentColor)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (showEdit) {
                            IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = onAdjust, modifier = Modifier.size(28.dp)) {
                                Text("⚖️", style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp))
                            }
                            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Row 3 (optional): Cost price details
                if (product.safeCostPrice > BigDecimal.ZERO) {
                    val stockValue = if (product.mode == "كيلو") {
                        product.price * BigDecimal(product.stock) / BigDecimal(1000)
                    } else {
                        product.price.multiply(BigDecimal(product.stock))
                    }
                    Text(
                        "شراء: ${MoneyFormatter.format(product.safeCostPrice)}${product.priceUnit} · قيمة المخزون: ${MoneyFormatter.format(stockValue)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductCardGrid(
    products: List<ProductItem>,
    onEdit: (ProductItem) -> Unit,
    onDelete: (ProductItem) -> Unit,
    onAdjust: (ProductItem) -> Unit,
    showEdit: Boolean
) {
    val columns = 3
    val chunked = products.chunked(columns)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(chunked, key = { rowIdx, row -> "${rowIdx}_${row.firstOrNull()?.id ?: "empty"}" }) { rowIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { colIdx, product ->
                    val idx = rowIdx * columns + colIdx
                    ProductGridCard(
                        product = product,
                        onEdit = { onEdit(product) },
                        onDelete = { onDelete(product) },
                        onAdjust = { onAdjust(product) },
                        showEdit = showEdit,
                        index = idx,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (row.size < columns) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProductGridCard(
    product: ProductItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAdjust: () -> Unit = {},
    showEdit: Boolean = true,
    index: Int = 0,
    modifier: Modifier = Modifier
) {
    val isOut = product.stock <= 0
    val isLow = !isOut && product.isLow
    val accentColor = if (isOut) Color(0xFF880000) else if (isLow) Color(0xFFC62828) else Color(0xFF2E7D32)
    val badgeText = if (isOut) "انتهى" else if (isLow) "منخفض" else null

    Card(
        modifier = modifier
            .animateListItem(index)
            .pressEffect()
            .shadow(2.dp, RoundedCornerShape(12.dp))
            .let { if (showEdit) it.combinedClickable(onClick = onEdit, onLongClick = onAdjust) else it },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(6.dp)
        ) {
            ProductImage(
                imagePath = product.imagePath,
                imageUrl = product.imageUrl,
                productName = product.name,
                size = 80.dp
            )
            Spacer(Modifier.height(4.dp))
            // Name + badge row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (badgeText != null) {
                    Text(
                        badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 8.sp),
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accentColor)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    product.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (product.offerEnabled && product.offerBuyQty > 0) {
                    Text(" 🎁", style = MaterialTheme.typography.labelSmall)
                }
            }
            // Price + quantity row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    com.cigshop.accounting.core.data.UnitConversionHelper.formatStockWithBulk(
                        product.stock, product.mode, product.safePackUnitName, product.safePackSize
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    MoneyFormatter.format(product.price),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun formatKiloStock(grams: Int): String {
    val kg = grams / 1000.0
    return if (grams % 1000 == 0) "${kg.toInt()} كيلو" else "${String.format(java.util.Locale.US, "%.2f", kg)} كيلو"
}

private fun saveResizedImage(context: android.content.Context, uri: Uri): String? {
    return try {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val original = android.graphics.BitmapFactory.decodeStream(input)
        input.close()
        if (original == null) return null
        val maxDim = 160
        val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
        val w = (original.width * scale).toInt()
        val h = (original.height * scale).toInt()
        val resized = android.graphics.Bitmap.createScaledBitmap(original, w, h, true)
        try {
            val file = File(context.filesDir, "product_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { out -> resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out) }
            file.absolutePath
        } finally {
            if (resized !== original) resized.recycle()
            original.recycle()
        }
    } catch (e: Exception) { null }
}

private fun deleteOldImage(oldPath: String) {
    if (oldPath.isNotBlank()) {
        try { File(oldPath).delete() } catch (_: Exception) {}
    }
}

internal data class ProductFormData(
    val name: String,
    val sku: String,
    val unit: String,
    val qty: Int,
    val price: BigDecimal,
    val category: String,
    val costPrice: BigDecimal,
    val offerEnabled: Boolean,
    val offerBuyQty: Int,
    val offerGetQty: Int,
    val imagePath: String,
    val extraBarcodes: List<String>,
    val packUnitName: String = "",
    val packSize: Int = 1,
    val packPrice: BigDecimal = BigDecimal.ZERO,
    val packBarcode: String = ""
)

@Composable
internal fun ProductFormDialog(
    title: String,
    confirmText: String,
    initialName: String = "",
    initialSku: String = "",
    initialUnit: String = "قطعة",
    initialQty: String = "",
    initialPrice: String = "",
    initialCostPrice: String = "",
    initialCategory: String = "",
    initialOfferEnabled: Boolean = false,
    initialOfferBuyQty: String = "",
    initialOfferGetQty: String = "",
    initialExtraBarcodes: List<String> = emptyList(),
    initialPackUnitName: String = "",
    initialPackSize: String = "",
    initialPackPrice: String = "",
    initialPackBarcode: String = "",
    editingProductId: String? = null,
    initialImagePath: String = "",
    imagePath: String = "",
    onImageGallery: () -> Unit = {},
    onImageCamera: () -> Unit = {},
    onImageRemove: () -> Unit = {},
    showQty: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (ProductFormData) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var sku by remember { mutableStateOf(initialSku) }
    var selectedUnit by remember { mutableStateOf(initialUnit) }
    var qty by remember { mutableStateOf(initialQty) }
    var price by remember { mutableStateOf(initialPrice) }
    var costPriceStr by remember { mutableStateOf(initialCostPrice) }
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var offerEnabled by remember { mutableStateOf(initialOfferEnabled) }
    var offerBuyQtyStr by remember { mutableStateOf(initialOfferBuyQty) }
    var offerGetQtyStr by remember { mutableStateOf(initialOfferGetQty) }
    var bulkEnabled by remember { mutableStateOf(initialPackUnitName.isNotBlank() && (initialPackSize.toIntOrNull() ?: 1) > 1) }
    var packUnitName by remember { mutableStateOf(initialPackUnitName.ifBlank { "كروز" }) }
    var packSizeStr by remember { mutableStateOf(initialPackSize.ifBlank { "10" }) }
    var packPriceStr by remember { mutableStateOf(initialPackPrice) }
    var packBarcode by remember { mutableStateOf(initialPackBarcode) }
    var showPackBarcodeScanner by remember { mutableStateOf(false) }
    var packBarcodeConflictMsg by remember { mutableStateOf("") }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showBarcodeDisabledMsg by remember { mutableStateOf(false) }
    val extraBarcodesList = remember { mutableStateListOf<String>().apply { addAll(initialExtraBarcodes.take(2)) } }
    var showExtraBarcodeScanner by remember { mutableIntStateOf(-1) }
    var barcodeConflictMsg by remember { mutableStateOf("") }
    var isLookingUp by remember { mutableStateOf(false) }
    val lookupScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (SettingsStore.showProductImages) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProductImage(
                            imagePath = imagePath,
                            productName = name,
                            size = 80.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            TextButton(onClick = onImageGallery) { Text("📁 من المعرض") }
                            TextButton(onClick = onImageCamera) { Text("📷 الكاميرا") }
                            if (imagePath.isNotBlank()) {
                                TextButton(onClick = onImageRemove) { Text("🗑️ إزالة", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("📦 اسم المنتج") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    trailingIcon = if (isLookingUp) {{ CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }} else null
                )
                // Category selector
                val productCategories = SettingsStore.customProductCategories
                if (productCategories.isNotEmpty()) {
                    Text("📊 التصنيف:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    val chunked = productCategories.chunked(3)
                    chunked.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) "" else cat },
                                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                // SKU + Unit selector side by side
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("🏷️ رمز المنتج (SKU)", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true)
                    if (!FeatureFlagManager.isHidden("barcode_scanner")) {
                        IconButton(
                            onClick = {
                                if (FeatureFlagManager.isEnabled("barcode_scanner")) {
                                    showBarcodeScanner = true
                                } else {
                                    showBarcodeDisabledMsg = true
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Text("📷", style = MaterialTheme.typography.bodyLarge,
                                color = if (!FeatureFlagManager.isEnabled("barcode_scanner")) LocalContentColor.current.copy(alpha = 0.4f) else LocalContentColor.current)
                        }
                    }
                }
                if (FeatureFlagManager.isEnabled("barcode_generator") && sku.isNotBlank()) {
                    com.cigshop.accounting.ui.barcode.BarcodeImage(
                        sku = sku,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
                // Barcode scanner dialog
                if (showBarcodeScanner && FeatureFlagManager.isEnabled("barcode_scanner")) {
                    com.cigshop.accounting.ui.barcode.BarcodeScannerDialog(
                        onResult = { scannedSku ->
                            sku = scannedSku
                            showBarcodeScanner = false
                            if (name.isBlank() && SettingsStore.autoLookupBarcode) {
                                isLookingUp = true
                                lookupScope.launch {
                                    val result = com.cigshop.accounting.ui.barcode.BarcodeLookupService.lookup(scannedSku)
                                    if (result?.name != null && name.isBlank()) {
                                        name = result.name
                                    }
                                    isLookingUp = false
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
                // Extra barcodes
                extraBarcodesList.forEachIndexed { index, extraBarcode ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = extraBarcode,
                            onValueChange = { newVal ->
                                extraBarcodesList[index] = newVal
                                barcodeConflictMsg = ""
                                if (newVal.isNotBlank()) {
                                    val conflict = InventoryStore.isBarcodeUsed(newVal, editingProductId)
                                    if (conflict != null) {
                                        barcodeConflictMsg = "⚠️ الباركود مستخدم في: ${conflict.name}"
                                    }
                                }
                            },
                            label = { Text("باركود إضافي ${index + 1}", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            isError = barcodeConflictMsg.isNotEmpty() && extraBarcode.isNotBlank() &&
                                InventoryStore.isBarcodeUsed(extraBarcode, editingProductId) != null
                        )
                        if (!FeatureFlagManager.isHidden("barcode_scanner")) {
                            IconButton(
                                onClick = {
                                    if (FeatureFlagManager.isEnabled("barcode_scanner")) {
                                        showExtraBarcodeScanner = index
                                    } else {
                                        showBarcodeDisabledMsg = true
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Text("📷", style = MaterialTheme.typography.bodySmall,
                                    color = if (!FeatureFlagManager.isEnabled("barcode_scanner")) LocalContentColor.current.copy(alpha = 0.4f) else LocalContentColor.current)
                            }
                        }
                        IconButton(
                            onClick = { extraBarcodesList.removeAt(index); barcodeConflictMsg = "" },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("🗑️", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (barcodeConflictMsg.isNotEmpty()) {
                    Text(barcodeConflictMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
                if (extraBarcodesList.size < 2) {
                    TextButton(
                        onClick = { extraBarcodesList.add("") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ إضافة باركود", style = MaterialTheme.typography.labelMedium)
                    }
                }
                // Extra barcode scanner dialog
                if (showExtraBarcodeScanner >= 0 && FeatureFlagManager.isEnabled("barcode_scanner")) {
                    com.cigshop.accounting.ui.barcode.BarcodeScannerDialog(
                        onResult = { scannedSku ->
                            val idx = showExtraBarcodeScanner
                            if (idx in extraBarcodesList.indices) {
                                val conflict = InventoryStore.isBarcodeUsed(scannedSku, editingProductId)
                                if (conflict != null) {
                                    barcodeConflictMsg = "⚠️ الباركود مستخدم في: ${conflict.name}"
                                } else {
                                    extraBarcodesList[idx] = scannedSku
                                    barcodeConflictMsg = ""
                                }
                            }
                            showExtraBarcodeScanner = -1
                        },
                        onDismiss = { showExtraBarcodeScanner = -1 }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("📐 وحدة القياس:", style = MaterialTheme.typography.bodyMedium)
                        val units = SettingsStore.productUnits
                        val chunkedUnits = units.chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            chunkedUnits.forEach { row ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { unit ->
                                        FilterChip(
                                            selected = selectedUnit == unit,
                                            onClick = { selectedUnit = unit },
                                            label = { Text(unit, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                if (showQty) {
                    val isKiloUnit = selectedUnit == "كيلو"
                    OutlinedTextField(value = qty, onValueChange = { qty = if (isKiloUnit) it.filter { c -> c.isDigit() || c == '.' } else it.filter { c -> c.isDigit() } }, label = { Text("الكمية ($selectedUnit)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = if (isKiloUnit) KeyboardType.Decimal else KeyboardType.Number))
                } else {
                    Text("💡 المخزون يُضاف تلقائياً عبر معاملات الشراء", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Cost price + Sale price side by side
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = costPriceStr, onValueChange = { costPriceStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("سعر شراء ال$selectedUnit (₪)", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("سعر بيع ال$selectedUnit (₪)", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                // Auto-calculated profit margin
                val costPrice = try { BigDecimal(costPriceStr) } catch (_: Exception) { BigDecimal.ZERO }
                val salePrice = try { BigDecimal(price) } catch (_: Exception) { BigDecimal.ZERO }
                val profitMargin = if (costPrice > BigDecimal.ZERO && salePrice > BigDecimal.ZERO)
                    (salePrice - costPrice).multiply(BigDecimal(100)).divide(costPrice, 1, RoundingMode.HALF_UP)
                else null
                if (profitMargin != null) {
                    val marginColor = if (profitMargin > BigDecimal.ZERO) Color(0xFF2E7D32) else Color(0xFFC62828)
                    Text(
                        "📊 هامش الربح: ${profitMargin}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = marginColor
                    )
                }
                // Bulk / Carton unit section
                if (selectedUnit != "كيلو") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📦 وحدة جملة (كروز / كرتونة)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = bulkEnabled, onCheckedChange = { bulkEnabled = it })
                    }
                    if (bulkEnabled) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("كروز", "كرتون", "باكيت").forEach { preset ->
                                FilterChip(
                                    selected = packUnitName == preset,
                                    onClick = { packUnitName = preset },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = packUnitName,
                                onValueChange = { packUnitName = it },
                                label = { Text("اسم وحدة الجملة", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = packSizeStr,
                                onValueChange = { packSizeStr = it.filter { c -> c.isDigit() } },
                                label = { Text("عدد ال$selectedUnit بالداخل", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        val autoPackSize = (packSizeStr.toIntOrNull() ?: 1).coerceAtLeast(1)
                        val autoPackPricePreview = salePrice.multiply(BigDecimal(autoPackSize))
                        OutlinedTextField(
                            value = packPriceStr,
                            onValueChange = { packPriceStr = it.filter { c -> c.isDigit() || c == '.' } },
                            label = {
                                Text(
                                    "سعر بيع ال$packUnitName (اختياري — تلقائي: ${MoneyFormatter.format(autoPackPricePreview)})",
                                    fontSize = 10.sp
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = packBarcode,
                                onValueChange = { newVal ->
                                    packBarcode = newVal
                                    packBarcodeConflictMsg = if (newVal.isNotBlank()) {
                                        val c = InventoryStore.isBarcodeUsed(newVal, editingProductId)
                                        if (c != null) "⚠️ باركود الجملة مستخدم في: ${c.name}" else ""
                                    } else ""
                                },
                                label = { Text("باركود ال$packUnitName (اختياري)", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                isError = packBarcodeConflictMsg.isNotEmpty()
                            )
                            if (!FeatureFlagManager.isHidden("barcode_scanner")) {
                                IconButton(
                                    onClick = {
                                        if (FeatureFlagManager.isEnabled("barcode_scanner")) showPackBarcodeScanner = true
                                        else showBarcodeDisabledMsg = true
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) { Text("📷") }
                            }
                        }
                        if (packBarcodeConflictMsg.isNotEmpty()) {
                            Text(packBarcodeConflictMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }
                        if (showPackBarcodeScanner && FeatureFlagManager.isEnabled("barcode_scanner")) {
                            com.cigshop.accounting.ui.barcode.BarcodeScannerDialog(
                                onResult = { scanned ->
                                    val c = InventoryStore.isBarcodeUsed(scanned, editingProductId)
                                    if (c != null) packBarcodeConflictMsg = "⚠️ باركود الجملة مستخدم في: ${c.name}"
                                    else {
                                        packBarcode = scanned
                                        packBarcodeConflictMsg = ""
                                    }
                                    showPackBarcodeScanner = false
                                },
                                onDismiss = { showPackBarcodeScanner = false }
                            )
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🎁 عرض خاص", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = offerEnabled, onCheckedChange = { offerEnabled = it })
                }
                if (offerEnabled) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("اشتر", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = offerBuyQtyStr,
                            onValueChange = { offerBuyQtyStr = it.filter { c -> c.isDigit() } },
                            modifier = Modifier.width(60.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("واحصل على", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = offerGetQtyStr,
                            onValueChange = { offerGetQtyStr = it.filter { c -> c.isDigit() } },
                            modifier = Modifier.width(60.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("مجاناً", style = MaterialTheme.typography.bodySmall)
                    }
                    val buyQ = offerBuyQtyStr.toIntOrNull() ?: 0
                    val getQ = offerGetQtyStr.toIntOrNull() ?: 0
                    if (buyQ > 0 && getQ > 0) {
                        Text(
                            "🎁 اشتر $buyQ واحصل على $getQ مجاناً",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        val sp = try { BigDecimal(price) } catch (_: Exception) { BigDecimal.ZERO }
                        val cp = try { BigDecimal(costPriceStr) } catch (_: Exception) { BigDecimal.ZERO }
                        if (cp > BigDecimal.ZERO && sp > BigDecimal.ZERO) {
                            val totalCost = cp * BigDecimal(buyQ + getQ)
                            val revenue = sp * BigDecimal(buyQ)
                            val profitLoss = revenue - totalCost
                            val plColor = if (profitLoss >= BigDecimal.ZERO) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            val plIcon = if (profitLoss >= BigDecimal.ZERO) "✅" else "⚠️"
                            val plText = if (profitLoss >= BigDecimal.ZERO)
                                "$plIcon ربح العرض: ${MoneyFormatter.format(profitLoss)} (تكلفة ${MoneyFormatter.format(totalCost)} ← إيراد ${MoneyFormatter.format(revenue)})"
                            else
                                "$plIcon تنبيه: خسارة ${MoneyFormatter.format(profitLoss.abs())} في هذا العرض (تكلفة ${MoneyFormatter.format(totalCost)} ← إيراد ${MoneyFormatter.format(revenue)})"
                            Text(plText, style = MaterialTheme.typography.bodySmall, color = plColor)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val q = if (selectedUnit == "كيلو") ((qty.toDoubleOrNull() ?: 0.0) * 1000).toInt() else qty.toIntOrNull() ?: 0
                    val p = try { BigDecimal(price) } catch (_: Exception) { BigDecimal.ZERO }
                    val cp = try { BigDecimal(costPriceStr) } catch (_: Exception) { BigDecimal.ZERO }
                    val buyQ = offerBuyQtyStr.toIntOrNull() ?: 0
                    val getQ = offerGetQtyStr.toIntOrNull() ?: 0
                    val validOffer = offerEnabled && buyQ > 0 && getQ > 0
                    val validBulk = bulkEnabled && selectedUnit != "كيلو" && packUnitName.isNotBlank() && (packSizeStr.toIntOrNull() ?: 1) > 1
                    val pSize = if (validBulk) (packSizeStr.toIntOrNull() ?: 1) else 1
                    val pPrice = if (validBulk) try { BigDecimal(packPriceStr) } catch (_: Exception) { BigDecimal.ZERO } else BigDecimal.ZERO
                    if (name.isNotBlank() && p > BigDecimal.ZERO && cp > BigDecimal.ZERO) {
                        onConfirm(
                            ProductFormData(
                                name = name,
                                sku = sku,
                                unit = selectedUnit,
                                qty = q,
                                price = p,
                                category = selectedCategory,
                                costPrice = cp,
                                offerEnabled = validOffer,
                                offerBuyQty = buyQ,
                                offerGetQty = getQ,
                                imagePath = imagePath,
                                extraBarcodes = extraBarcodesList.filter { it.isNotBlank() },
                                packUnitName = if (validBulk) packUnitName.trim() else "",
                                packSize = pSize,
                                packPrice = pPrice,
                                packBarcode = if (validBulk) packBarcode.trim() else ""
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && price.isNotBlank() && costPriceStr.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun StockAdjustmentDialog(
    product: ProductItem,
    onDismiss: () -> Unit,
    onAdjust: (Int, String) -> Unit
) {
    var deltaStr by remember { mutableStateOf("") }
    var selectedReason by remember { mutableStateOf("جرد") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المخزون", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val isKilo = product.mode == "كيلو"
                Text(
                    product.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                val currentStockDisplay = if (isKilo) formatKiloStock(product.stock) else "${product.stock} ${product.stockUnit}"
                Text(
                    "المخزون الحالي: $currentStockDisplay",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = deltaStr,
                    onValueChange = { input ->
                        deltaStr = if (isKilo) input.filter { c -> c.isDigit() || c == '-' || c == '+' || c == '.' } else input.filter { c -> c.isDigit() || c == '-' || c == '+' }
                    },
                    label = { Text(if (isKilo) "الكمية بالكيلو (+ إضافة / - سحب)" else "الكمية (+ إضافة / - سحب)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (isKilo) KeyboardType.Decimal else KeyboardType.Number)
                )
                val delta = if (isKilo) ((deltaStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else deltaStr.toIntOrNull() ?: 0
                val newStock = (product.stock + delta).coerceAtLeast(0)
                val newStockDisplay = if (isKilo) formatKiloStock(newStock) else "$newStock ${product.stockUnit}"
                Text(
                    "المخزون بعد التعديل: $newStockDisplay",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (newStock <= 0) Color(0xFF880000) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                val impact = StocktakeCalculator.calculateImpact(delta, product.safeCostPrice, isKilo)
                if (delta < 0 && impact > BigDecimal.ZERO) {
                    Text(
                        "قيمة الخسارة التقديرية: ${MoneyFormatter.format(impact)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text("السبب:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockAdjustmentStore.reasons.forEach { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            label = { Text(reason, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val isK = product.mode == "كيلو"
                    val delta = if (isK) ((deltaStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else deltaStr.toIntOrNull() ?: 0
                    if (delta != 0) onAdjust(delta, selectedReason)
                },
                enabled = run {
                    val isK = product.mode == "كيلو"
                    val d = if (isK) ((deltaStr.toDoubleOrNull() ?: 0.0) * 1000).toInt() else deltaStr.toIntOrNull() ?: 0
                    d != 0
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تأكيد") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
