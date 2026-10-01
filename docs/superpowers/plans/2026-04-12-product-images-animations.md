# Product Images & UI Animations — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add product images with card grid display (toggleable in settings, OFF by default) and enhance UI with animations across all screens.

**Architecture:** Product images stored locally as JPEG in app internal storage (200x200px, compressed 85%), referenced by product ID. The entire feature is gated behind `SettingsStore.showProductImages` (default: `false`). When disabled, no image picker appears in forms and inventory shows the normal list. When enabled, forms show camera/gallery picker, inventory shows card grid with images. Images are synced to **Supabase Storage** (bucket: `product-images`) at 200px size — downloaded on other devices via public URL stored in `image_url` column.

**Tech Stack:** Kotlin, Jetpack Compose, Coil (image loading), CameraX (capture), Android PhotoPicker, existing AnimationUtils

**Fixes applied (2026-04-15):**
- ✅ Feature is OFF by default — user enables via Settings toggle
- ✅ Image picker in form only appears when `showProductImages == true`
- ✅ Images resized to 200x200px before saving (small footprint)
- ✅ Old image file deleted when replacing with new image
- ✅ Images synced to **Supabase Storage** (200px upload) — `image_url` stored in DB
- ✅ `ExperimentalFoundationApi` annotation added to `ProductGridCard`

---

## File Structure

| File | Action | Responsibility |
|------|--------|---------------|
| `app/build.gradle.kts` | Modify | Add Coil dependency |
| `gradle/libs.versions.toml` | Modify | Add coil version |
| `core/data/InventoryStore.kt` | Modify | Add `imagePath` + `imageUrl` fields to ProductItem |
| `core/sync/SupabaseClient.kt` | Modify | Add file upload/download methods for Storage |
| `core/sync/SupabaseSyncService.kt` | Modify | Sync `image_url` field + upload/download images |
| `feature/settings/SettingsScreen.kt` | Modify | Add `showProductImages` toggle |
| `feature/inventory/InventoryScreen.kt` | Modify | Add image picker in form, card grid view |
| `feature/transactions/TransactionsScreen.kt` | Modify | Show product image in dropdown |
| `ui/components/AnimationUtils.kt` | Modify | Add new animation utilities |
| `ui/components/ProductImage.kt` | Create | Shared product image composable |
| `docs/supabase_migration_2026_04_16.sql` | Create | Add `image_url` column to products |

---

### Task 1: Add Coil Dependency

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`

- [ ] **Step 1: Add Coil version to libs.versions.toml**

After `camera-view = "1.4.1"` line, add:

```toml
coil = "2.6.0"
```

In `[libraries]` section, after `camera-view` line, add:

```toml
coil-compose = { module = "io.coil-kt:coil-compose", version.ref = "coil" }
```

- [ ] **Step 2: Add dependency to build.gradle.kts**

In `app/build.gradle.kts`, after `implementation(libs.camera.view)`, add:

```kotlin
implementation(libs.coil.compose)
```

- [ ] **Step 3: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts
git commit -m "build: add Coil image loading dependency"
```

---

### Task 2: Add imagePath to ProductItem + Settings Toggle

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

- [ ] **Step 1: Add imagePath to ProductItem data class**

In `InventoryStore.kt`, find the ProductItem data class (line 9). Add after `offerGetQty`:

```kotlin
data class ProductItem(
    val id: String,
    val name: String,
    val sku: String,
    val mode: String,
    val stock: Int,
    val stockUnit: String,
    val price: BigDecimal,
    val priceUnit: String,
    val isLow: Boolean,
    val costPrice: BigDecimal? = BigDecimal.ZERO,
    val category: String? = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val offerEnabled: Boolean = false,
    val offerBuyQty: Int = 0,
    val offerGetQty: Int = 0,
    val imagePath: String = "",   // local file path
    val imageUrl: String = ""     // Supabase Storage public URL
){
```

- [ ] **Step 2: Update add() to accept imagePath**

In `InventoryStore.kt`, update `add()` signature (line 87):

```kotlin
fun add(name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = ""): ProductItem {
```

And in the ProductItem constructor inside add(), add:

```kotlin
imagePath = imagePath
```

- [ ] **Step 3: Update update() to accept imagePath**

In `InventoryStore.kt`, update `update()` signature (line 107):

```kotlin
fun update(id: String, name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "") {
```

And in the `.copy()` call, add:

```kotlin
imagePath = imagePath
```

- [ ] **Step 4: Add showProductImages to SettingsStore**

In `SettingsScreen.kt`, after `var permissionOverrides` (line 87), add:

```kotlin
var showProductImages by mutableStateOf(false)   // OFF by default — user enables in Settings
```

- [ ] **Step 5: Add to toSyncMap()**

In `toSyncMap()`, after `"debtReminderDays" to debtReminderDays`, add:

```kotlin
"showProductImages" to showProductImages
```

- [ ] **Step 6: Add to loadFromSyncMap()**

In `loadFromSyncMap()`, add:

```kotlin
(map["showProductImages"] as? Boolean)?.let { showProductImages = it }
```

- [ ] **Step 7: Add to resetOnLogout()**

In `resetOnLogout()`, add:

```kotlin
showProductImages = false
```

- [ ] **Step 8: Add toggle UI in Settings Screen**

Find the inventory section in SettingsScreen (near `lowStockThreshold`). After it, add:

```kotlin
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Column {
        Text("🖼️ عرض صور المنتجات", style = MaterialTheme.typography.bodyMedium)
        Text("عرض المنتجات كبطاقات بصرية مع صور", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = SettingsStore.showProductImages, onCheckedChange = { SettingsStore.showProductImages = it; SettingsStore.syncToCloud() })
}
```

- [ ] **Step 9: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 10: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git commit -m "feat: add imagePath to ProductItem and showProductImages setting"
```

---

### Task 3: Create Shared ProductImage Composable

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/components/ProductImage.kt`

- [ ] **Step 1: Create ProductImage.kt**

```kotlin
package com.cigshop.accounting.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@Composable
fun ProductImage(
    imagePath: String,
    imageUrl: String = "",
    productName: String,
    size: Dp = 64.dp,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp)
) {
    // Prefer local file, fallback to remote URL
    val imageData: Any? = when {
        imagePath.isNotBlank() && File(imagePath).exists() -> File(imagePath)
        imageUrl.isNotBlank() -> imageUrl
        else -> null
    }
    if (imageData != null) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(imageData)
                .crossfade(true)
                .build(),
            contentDescription = productName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape)
        )
        return
    }
    // Fallback: first letter or emoji
    val initial = productName.firstOrNull()?.toString() ?: "📦"
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}
```

- [ ] **Step 2: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/components/ProductImage.kt
git commit -m "feat: add shared ProductImage composable with Coil"
```

---

### Task 4: Image Picker in Product Form + Card Grid in Inventory

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`

- [ ] **Step 1: Update ProductFormDialog to accept and manage image**

Add new parameters to ProductFormDialog:

```kotlin
initialImagePath: String = "",
```

Add state variable inside the composable:

```kotlin
var imagePath by remember { mutableStateOf(initialImagePath) }
val context = LocalContext.current
```

Add an image resize helper (top-level private function in the file):

```kotlin
private fun saveResizedImage(context: android.content.Context, uri: Uri): String? {
    return try {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val original = android.graphics.BitmapFactory.decodeStream(input)
        input.close()
        val maxDim = 200
        val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
        val w = (original.width * scale).toInt()
        val h = (original.height * scale).toInt()
        val resized = android.graphics.Bitmap.createScaledBitmap(original, w, h, true)
        val file = File(context.filesDir, "product_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { out -> resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out) }
        if (resized !== original) resized.recycle()
        original.recycle()
        file.absolutePath
    } catch (e: Exception) { null }
}

private fun deleteOldImage(oldPath: String) {
    if (oldPath.isNotBlank()) {
        try { File(oldPath).delete() } catch (_: Exception) {}
    }
}
```

Add image picker launchers:

```kotlin
val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
    uri?.let {
        val oldPath = imagePath
        val newPath = saveResizedImage(context, it)
        if (newPath != null) {
            deleteOldImage(oldPath)
            imagePath = newPath
        }
    }
}

val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
    bitmap?.let {
        val oldPath = imagePath
        val maxDim = 200
        val scale = minOf(maxDim.toFloat() / it.width, maxDim.toFloat() / it.height, 1f)
        val w = (it.width * scale).toInt()
        val h = (it.height * scale).toInt()
        val resized = android.graphics.Bitmap.createScaledBitmap(it, w, h, true)
        val file = File(context.filesDir, "product_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { out -> resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out) }
        if (resized !== it) resized.recycle()
        deleteOldImage(oldPath)
        imagePath = file.absolutePath
    }
}
```

- [ ] **Step 2: Add image section UI at top of form dialog**

After the dialog title, before the name field, add (ONLY shows when feature is enabled):

```kotlin
// Product image — only when feature enabled in settings
if (SettingsStore.showProductImages) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.cigshop.accounting.ui.components.ProductImage(
            imagePath = imagePath,
            productName = name,
            size = 80.dp
        )
        Spacer(Modifier.width(12.dp))
        Column {
            TextButton(onClick = { galleryLauncher.launch("image/*") }) { Text("📁 من المعرض") }
            TextButton(onClick = { cameraLauncher.launch(null) }) { Text("📷 الكاميرا") }
            if (imagePath.isNotBlank()) {
                TextButton(onClick = {
                    deleteOldImage(imagePath)
                    imagePath = ""
                }) { Text("🗑️ إزالة", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
```

- [ ] **Step 3: Update onConfirm lambda to include imagePath**

Update the onConfirm parameter type to accept imagePath:

```kotlin
onConfirm: (name: String, sku: String, unit: String, qty: Int, price: BigDecimal, category: String, costPrice: BigDecimal, offerEnabled: Boolean, offerBuyQty: Int, offerGetQty: Int, imagePath: String) -> Unit
```

Update the confirm button onClick to pass imagePath:

```kotlin
if (name.isNotBlank()) onConfirm(name, sku, selectedUnit, q, p, selectedCategory, cp, offerEnabled, buyQ, getQ, imagePath)
```

- [ ] **Step 4: Update add/edit dialog call sites**

Update the add dialog (line 184):

```kotlin
onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, imgPath ->
    InventoryStore.add(name, sku, mode, 0, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, imgPath)
    AuditLogStore.log("إضافة", "منتج", name)
    showAddDialog = false
}
```

Update the edit dialog (line 198) to pass `initialImagePath = p.imagePath` and update:

```kotlin
initialImagePath = p.imagePath,
onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, imgPath ->
    InventoryStore.update(p.id, name, sku, mode, p.stock, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, imgPath)
    editingProduct = null
}
```

- [ ] **Step 5: Create ProductCardGrid composable**

After the existing `ProductRow`, add:

```kotlin
@Composable
private fun ProductCardGrid(
    products: List<ProductItem>,
    onEdit: (ProductItem) -> Unit,
    onDelete: (ProductItem) -> Unit,
    onAdjust: (ProductItem) -> Unit,
    showEdit: Boolean
) {
    val columns = 2
    val chunked = products.chunked(columns)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(chunked, key = { _, row -> row.first().id }) { rowIdx, row ->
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
    val badgeText = if (isOut) "انتهى" else if (isLow) "منخفض" else "متوفر"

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
            modifier = Modifier.padding(8.dp)
        ) {
            com.cigshop.accounting.ui.components.ProductImage(
                imagePath = product.imagePath,
                productName = product.name,
                size = 80.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                product.name,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                MoneyFormatter.format(product.price),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "${product.stock} ${product.stockUnit}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 9.sp),
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accentColor)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
            if (product.offerEnabled && product.offerBuyQty > 0) {
                Text("🎁", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
```

- [ ] **Step 6: Switch between list and grid based on setting**

Replace the existing LazyColumn (line 165) with conditional rendering:

```kotlin
if (SettingsStore.showProductImages) {
    ProductCardGrid(
        products = sortedProducts,
        onEdit = { if (CurrentUser.canEditData) editingProduct = it },
        onDelete = { if (CurrentUser.canDeleteData) deletingProduct = it },
        onAdjust = { if (CurrentUser.canEditData) adjustingProduct = it },
        showEdit = CurrentUser.canEditData
    )
} else {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(sortedProducts, key = { _, p -> p.id }) { idx, product ->
            ProductRow(
                product = product,
                onEdit = { if (CurrentUser.canEditData) editingProduct = product },
                onDelete = { if (CurrentUser.canDeleteData) deletingProduct = product },
                onAdjust = { if (CurrentUser.canEditData) adjustingProduct = product },
                showEdit = CurrentUser.canEditData,
                index = idx
            )
        }
    }
}
```

- [ ] **Step 7: Add missing imports**

Add at top of InventoryScreen.kt:

```kotlin
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import java.io.File
```

- [ ] **Step 8: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 9: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt
git commit -m "feat: add product images with camera/gallery picker and card grid view"
```

---

### Task 5: Show Product Image in Transaction Dropdown

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Update product dropdown to show image**

In `TransactionsScreen.kt`, find the DropdownMenuItem text content (around line 629). Update the Row inside `text = { ... }`:

```kotlin
text = {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (SettingsStore.showProductImages) {
            com.cigshop.accounting.ui.components.ProductImage(
                imagePath = product.imagePath,
                productName = product.name,
                size = 36.dp,
                shape = RoundedCornerShape(8.dp)
            )
        }
        Text(product.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(MoneyFormatter.format(product.price) + product.priceUnit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (txType == "مرتجع") {
                Text("قابل للإرجاع: $returnableQty", style = MaterialTheme.typography.labelSmall, color = if (returnableQty <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("مخزون: ${product.stock}", style = MaterialTheme.typography.labelSmall, color = stockColor)
            }
            if (product.offerEnabled && product.offerBuyQty > 0) {
                Text("🎁 ${product.offerDescription}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
},
```

- [ ] **Step 2: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt
git commit -m "feat: show product image in transaction product dropdown"
```

---

### Task 6: Enhanced Animations

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/ui/components/AnimationUtils.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/parties/PartiesScreen.kt`

- [ ] **Step 1: Add new animation utilities**

In `AnimationUtils.kt`, add after the existing `pressEffect()` function:

```kotlin
/**
 * Fade-in animation for content appearing.
 */
@Composable
fun Modifier.fadeIn(durationMs: Int = 400): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "fadeIn"
    )
    return this.graphicsLayer { this.alpha = alpha }
}

/**
 * Scale-in animation for elements appearing with a pop effect.
 */
@Composable
fun Modifier.scaleIn(durationMs: Int = 350): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.8f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scaleIn"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "scaleInAlpha"
    )
    return this.graphicsLayer {
        scaleX = scale; scaleY = scale; this.alpha = alpha
    }
}

/**
 * Slide-in from end (RTL-friendly — slides from left).
 */
@Composable
fun Modifier.slideInFromEnd(index: Int = 0): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val translationX by animateFloatAsState(
        targetValue = if (visible) 0f else -100f,
        animationSpec = tween(
            durationMillis = 350,
            delayMillis = index.coerceAtMost(5) * 50,
            easing = FastOutSlowInEasing
        ),
        label = "slideX"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = 350,
            delayMillis = index.coerceAtMost(5) * 50,
            easing = FastOutSlowInEasing
        ),
        label = "slideXAlpha"
    )
    return this.graphicsLayer { this.translationX = translationX; this.alpha = alpha }
}
```

- [ ] **Step 2: Add animations to ExpensesScreen**

In `ExpensesScreen.kt`, check if `animateListItem` and `pressEffect` are already imported and used. If not, add imports:

```kotlin
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
```

Apply to expense list items (the Card composable for each expense):

```kotlin
.animateListItem(index)
.pressEffect()
```

- [ ] **Step 3: Add animations to PartiesScreen**

In `PartiesScreen.kt`, add imports and apply `animateListItem` + `pressEffect` to party list items.

```kotlin
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
```

Apply to each party Card:

```kotlin
.animateListItem(index)
.pressEffect()
```

- [ ] **Step 4: Add scaleIn to FAB buttons**

In screens that have FloatingActionButton (InventoryScreen, TransactionsScreen, ExpensesScreen), add:

```kotlin
import com.cigshop.accounting.ui.components.scaleIn
```

Apply to the FAB:

```kotlin
FloatingActionButton(
    onClick = { ... },
    modifier = Modifier.scaleIn()
) { ... }
```

- [ ] **Step 5: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/components/AnimationUtils.kt app/src/main/java/com/cigshop/accounting/feature/
git commit -m "feat: enhance UI animations across all screens"
```

---

### Task 7: Supabase Storage Image Sync + Migration + Final Build

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseClient.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt`
- Create: `docs/supabase_migration_2026_04_16.sql`

> **Design:** Images are uploaded to Supabase Storage bucket `product-images` as `{productId}.jpg` (200x200px). The public URL is stored in `image_url` column on `products` table. On fetch, the URL is saved to `imageUrl` field. Coil loads from local path first, then remote URL.

- [ ] **Step 1: Add Storage methods to SupabaseClient**

In `SupabaseClient.kt`, add these methods:

```kotlin
/** Upload a file to Supabase Storage bucket */
fun uploadFile(bucket: String, path: String, fileBytes: ByteArray, contentType: String = "image/jpeg"): String? {
    if (!isNetworkAvailable()) return null
    return try {
        val url = URL("$baseUrl/storage/v1/object/$bucket/$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("x-upsert", "true")
            doOutput = true
            connectTimeout = 15000
            readTimeout = 30000
        }
        conn.outputStream.use { it.write(fileBytes) }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) {
            // Return public URL
            "$baseUrl/storage/v1/object/public/$bucket/$path"
        } else {
            android.util.Log.e("SupabaseClient", "uploadFile HTTP $code for $path")
            null
        }
    } catch (e: Exception) {
        android.util.Log.e("SupabaseClient", "uploadFile exception", e)
        null
    }
}

/** Delete a file from Supabase Storage bucket */
fun deleteFile(bucket: String, path: String): Boolean {
    if (!isNetworkAvailable()) return false
    return try {
        val url = URL("$baseUrl/storage/v1/object/$bucket/$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $apiKey")
            connectTimeout = 10000
            readTimeout = 10000
        }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    } catch (e: Exception) { false }
}
```

- [ ] **Step 2: Add image upload/sync to SupabaseSyncService**

In `SupabaseSyncService.kt`, add:

```kotlin
/** Upload product image to Storage and return public URL */
suspend fun uploadProductImage(productId: String, localPath: String): String? {
    if (localPath.isBlank()) return null
    val file = java.io.File(localPath)
    if (!file.exists()) return null
    return try {
        val bytes = file.readBytes()
        SupabaseClient.uploadFile("product-images", "$productId.jpg", bytes)
    } catch (e: Exception) {
        android.util.Log.e("SyncService", "uploadProductImage failed for $productId", e)
        null
    }
}
```

- [ ] **Step 3: Update productToJson to include image_url**

In `productToJson()`, add after `offer_get_qty`:

```kotlin
obj.addProperty("image_url", p.imageUrl)
```

- [ ] **Step 4: Update fetchAllProducts to parse image_url**

In the ProductItem constructor call inside `fetchAllProducts()`, add:

```kotlin
imageUrl = raw["image_url"]?.toString() ?: ""
```

- [ ] **Step 5: Update upsertProduct to upload image**

In `upsertProduct()`, after the row upsert succeeds, add:

```kotlin
if (p.imagePath.isNotBlank()) {
    val url = uploadProductImage(p.id, p.imagePath)
    if (url != null && url != p.imageUrl) {
        // Update the image_url in the products row
        val patch = JsonObject()
        patch.addProperty("id", p.id)
        patch.addProperty("image_url", url)
        SupabaseClient.upsertRow("products", patch.toString())
    }
}
```

- [ ] **Step 6: Create Supabase migration**

Create `docs/supabase_migration_2026_04_16.sql`:

```sql
-- ╔══════════════════════════════════════════════════════════════╗
-- ║  CIGShop - Migration: Add image_url to products             ║
-- ║  Run this in Supabase SQL Editor                              ║
-- ║  Date: 2026-04-16                                             ║
-- ╚══════════════════════════════════════════════════════════════╝

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS image_url TEXT NOT NULL DEFAULT '';

-- IMPORTANT: Also create a Storage bucket called "product-images"
-- in Supabase Dashboard → Storage → New Bucket:
--   Name: product-images
--   Public: Yes (for direct URL access via Coil)
--   File size limit: 100KB
--   Allowed MIME types: image/jpeg
```

- [ ] **Step 7: Clean build**

Run: `.\gradlew.bat clean assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 8: Copy APK**

```powershell
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "CIGShop-debug.apk" -Force
```

- [ ] **Step 9: Final commit**

```bash
git add -A
git commit -m "feat: product images with card grid + Supabase Storage sync + animations

- Product images from camera/gallery (200x200px, 85% JPEG)
- Feature is OFF by default — enable in Settings
- Image picker only appears when feature is enabled
- Old images auto-deleted when replaced
- Images synced to Supabase Storage bucket (product-images)
- image_url stored in products table for cross-device access
- Card grid view toggle in settings
- Product image in transaction dropdown (when enabled)
- New animations: fadeIn, scaleIn, slideInFromEnd
- Animations applied to expenses, parties, FABs"
```
