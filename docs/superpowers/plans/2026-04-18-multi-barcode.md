# Multi-Barcode Feature — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Allow each product to have up to 3 barcodes (1 primary `sku` + 2 extra) so scanning any barcode resolves to the correct product.

**Architecture:** Add `extraBarcodes: List<String>` field to `ProductItem` data class, add centralized `findByBarcode()` to `InventoryStore`, replace all 10 inline barcode lookups, update product form UI with extra barcode fields, and sync the new field to Supabase. Fully backwards compatible — no data migration needed.

**Tech Stack:** Kotlin, Jetpack Compose, Supabase (via existing `SupabaseSyncService`)

---

## File Map

| File | Action | Task(s) |
|------|--------|---------|
| `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt` | Modify: lines 11-34 (ProductItem), lines 117-135 (add), lines 137-160 (update) | Task 1 |
| `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt` | Modify: lines 1272-1274, 1276, 1348 | Task 2 |
| `app/src/main/java/com/cigshop/accounting/feature/delivery/DeliveryFormScreen.kt` | Modify: lines 592-594, 596, 617 | Task 3 |
| `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt` | Modify: lines 281-302, 305-337, 661-900 | Task 4 |
| `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt` | Modify: lines 115-135, 765-782 | Task 5 |

---

### Task 1: Add `extraBarcodes` to ProductItem + Helper Functions

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt`

- [ ] **Step 1: Add `extraBarcodes` field to ProductItem data class (line 28)**

After `val imageUrl: String = ""` (line 28), add a new field. Change:

```kotlin
    val imagePath: String = "",   // local file path
    val imageUrl: String = ""     // Supabase Storage public URL
){
```

to:

```kotlin
    val imagePath: String = "",   // local file path
    val imageUrl: String = "",    // Supabase Storage public URL
    val extraBarcodes: List<String> = emptyList()  // up to 2 additional barcodes
){
```

- [ ] **Step 2: Add `allBarcodes` computed property (after line 33)**

After the `offerDescription` property (line 33), add:

```kotlin
    val allBarcodes: List<String> get() = buildList {
        if (sku.isNotBlank()) add(sku)
        addAll(extraBarcodes.filter { it.isNotBlank() })
    }
```

- [ ] **Step 3: Add `findByBarcode()` and `isBarcodeUsed()` to InventoryStore**

After the `products` val (line 115), before `fun add(...)` (line 117), add:

```kotlin
    fun findByBarcode(barcode: String): ProductItem? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        return products.find { p ->
            p.allBarcodes.any { it.trim().trimStart('0') == normalized }
        }
    }

    fun isBarcodeUsed(barcode: String, excludeProductId: String? = null): ProductItem? {
        val normalized = barcode.trim().trimStart('0')
        if (normalized.isBlank()) return null
        return products.find { p ->
            p.id != excludeProductId &&
            p.allBarcodes.any { it.trim().trimStart('0') == normalized }
        }
    }
```

- [ ] **Step 4: Add `extraBarcodes` parameter to `add()` function**

Change line 117:

```kotlin
    fun add(name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = ""): ProductItem {
```

to:

```kotlin
    fun add(name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "", extraBarcodes: List<String> = emptyList()): ProductItem {
```

And add `extraBarcodes` to the `ProductItem(...)` constructor call. Change line 129:

```kotlin
            imagePath = imagePath
```

to:

```kotlin
            imagePath = imagePath,
            extraBarcodes = extraBarcodes.filter { it.isNotBlank() }.take(2)
```

- [ ] **Step 5: Add `extraBarcodes` parameter to `update()` function**

Change line 137:

```kotlin
    fun update(id: String, name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "") {
```

to:

```kotlin
    fun update(id: String, name: String, sku: String, mode: String, qty: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0, imagePath: String = "", extraBarcodes: List<String> = emptyList()) {
```

And add `extraBarcodes` in the `.copy(...)` call. Change line 152:

```kotlin
                imagePath = imagePath
```

to:

```kotlin
                imagePath = imagePath,
                extraBarcodes = extraBarcodes.filter { it.isNotBlank() }.take(2)
```

- [ ] **Step 6: Build and verify**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet 2>&1 | Select-Object -Last 5`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt
git commit -m "feat: add extraBarcodes field and findByBarcode() to InventoryStore

ProductItem now supports up to 3 barcodes (1 primary sku + 2 extra).
Added findByBarcode() for centralized lookup and isBarcodeUsed() for
duplicate detection. add() and update() accept extraBarcodes parameter.

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 2: Replace Barcode Lookups in TransactionsScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

There are 5 inline barcode lookups that need to use `InventoryStore.findByBarcode()`:

- [ ] **Step 1: Replace resolveProductName lambda (line 1272)**

Change:

```kotlin
            resolveProductName = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.name },
```

to:

```kotlin
            resolveProductName = { sku -> InventoryStore.findByBarcode(sku)?.name },
```

- [ ] **Step 2: Replace resolveProductUnit lambda (line 1273)**

Change:

```kotlin
            resolveProductUnit = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.mode },
```

to:

```kotlin
            resolveProductUnit = { sku -> InventoryStore.findByBarcode(sku)?.mode },
```

- [ ] **Step 3: Replace resolveProductPrice lambda (line 1274)**

Change:

```kotlin
            resolveProductPrice = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.price?.toPlainString() },
```

to:

```kotlin
            resolveProductPrice = { sku -> InventoryStore.findByBarcode(sku)?.price?.toPlainString() },
```

- [ ] **Step 4: Replace onResult product lookup (line 1276)**

Change:

```kotlin
                val product = InventoryStore.products.find { it.sku.trim().trimStart('0') == scannedSku.trim().trimStart('0') }
```

to:

```kotlin
                val product = InventoryStore.findByBarcode(scannedSku)
```

- [ ] **Step 5: Replace onQuantityChanged product lookup (line 1348)**

Change:

```kotlin
                val product = InventoryStore.products.find { it.sku.trim().trimStart('0') == scannedSku.trim().trimStart('0') }
```

to:

```kotlin
                val product = InventoryStore.findByBarcode(scannedSku)
```

- [ ] **Step 6: Build and verify**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet 2>&1 | Select-Object -Last 5`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt
git commit -m "refactor: use findByBarcode() in TransactionsScreen (5 lookups)

Replace 5 inline sku.trim().trimStart('0') lookups with centralized
InventoryStore.findByBarcode() which searches all barcodes per product.

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 3: Replace Barcode Lookups in DeliveryFormScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/delivery/DeliveryFormScreen.kt`

There are 5 inline barcode lookups identical to TransactionsScreen:

- [ ] **Step 1: Replace resolveProductName lambda (line 592)**

Change:

```kotlin
            resolveProductName = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.name },
```

to:

```kotlin
            resolveProductName = { sku -> InventoryStore.findByBarcode(sku)?.name },
```

- [ ] **Step 2: Replace resolveProductUnit lambda (line 593)**

Change:

```kotlin
            resolveProductUnit = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.mode },
```

to:

```kotlin
            resolveProductUnit = { sku -> InventoryStore.findByBarcode(sku)?.mode },
```

- [ ] **Step 3: Replace resolveProductPrice lambda (line 594)**

Change:

```kotlin
            resolveProductPrice = { sku -> InventoryStore.products.find { it.sku.trim().trimStart('0') == sku.trim().trimStart('0') }?.price?.toPlainString() },
```

to:

```kotlin
            resolveProductPrice = { sku -> InventoryStore.findByBarcode(sku)?.price?.toPlainString() },
```

- [ ] **Step 4: Replace onResult product lookup (line 596)**

Change:

```kotlin
                val product = InventoryStore.products.find { it.sku.trim().trimStart('0') == scannedSku.trim().trimStart('0') }
```

to:

```kotlin
                val product = InventoryStore.findByBarcode(scannedSku)
```

- [ ] **Step 5: Replace onQuantityChanged product lookup (line 617)**

Change:

```kotlin
                val product = InventoryStore.products.find { it.sku.trim().trimStart('0') == scannedSku.trim().trimStart('0') }
```

to:

```kotlin
                val product = InventoryStore.findByBarcode(scannedSku)
```

- [ ] **Step 6: Build and verify**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet 2>&1 | Select-Object -Last 5`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/delivery/DeliveryFormScreen.kt
git commit -m "refactor: use findByBarcode() in DeliveryFormScreen (5 lookups)

Replace 5 inline sku.trim().trimStart('0') lookups with centralized
InventoryStore.findByBarcode() which searches all barcodes per product.

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 4: Add Extra Barcode Fields to ProductFormDialog

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`

- [ ] **Step 1: Add `initialExtraBarcodes` parameter to ProductFormDialog**

In the `ProductFormDialog` function signature (line 661-681), add parameters after `initialImagePath`:

Change:

```kotlin
    initialImagePath: String = "",
    imagePath: String = "",
```

to:

```kotlin
    initialExtraBarcodes: List<String> = emptyList(),
    editingProductId: String? = null,
    initialImagePath: String = "",
    imagePath: String = "",
```

And update the `onConfirm` lambda signature to include `extraBarcodes`:

Change:

```kotlin
    onConfirm: (name: String, sku: String, unit: String, qty: Int, price: BigDecimal, category: String, costPrice: BigDecimal, offerEnabled: Boolean, offerBuyQty: Int, offerGetQty: Int, imagePath: String) -> Unit
```

to:

```kotlin
    onConfirm: (name: String, sku: String, unit: String, qty: Int, price: BigDecimal, category: String, costPrice: BigDecimal, offerEnabled: Boolean, offerBuyQty: Int, offerGetQty: Int, imagePath: String, extraBarcodes: List<String>) -> Unit
```

- [ ] **Step 2: Add state variables for extra barcodes**

After `var showBarcodeDisabledMsg by remember { mutableStateOf(false) }` (line 694), add:

```kotlin
    val extraBarcodesList = remember { mutableStateListOf<String>().apply { addAll(initialExtraBarcodes.take(2)) } }
    var showExtraBarcodeScanner by remember { mutableIntStateOf(-1) } // -1 = hidden, 0+ = index
    var barcodeConflictMsg by remember { mutableStateOf("") }
```

- [ ] **Step 3: Add extra barcode UI after the primary barcode row**

After the barcode disabled message dialog (line 787), before the unit selector `Row` (line 788), add the extra barcode UI block:

```kotlin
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
```

- [ ] **Step 4: Add required imports for mutableStateListOf and mutableIntStateOf**

At the top of the file, ensure these imports exist (add if missing):

```kotlin
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
```

(`mutableStateListOf` is likely already imported — check before adding.)

- [ ] **Step 5: Update onConfirm call to pass extraBarcodes**

In the confirm button's onClick (line 900), change:

```kotlin
                    if (name.isNotBlank()) onConfirm(name, sku, selectedUnit, q, p, selectedCategory, cp, validOffer, buyQ, getQ, imagePath)
```

to:

```kotlin
                    if (name.isNotBlank()) onConfirm(name, sku, selectedUnit, q, p, selectedCategory, cp, validOffer, buyQ, getQ, imagePath, extraBarcodesList.filter { it.isNotBlank() })
```

- [ ] **Step 6: Update the Add dialog caller (lines 297-301)**

Change:

```kotlin
            onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, _ ->
                InventoryStore.add(name, sku, mode, 0, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, dialogImagePath)
```

to:

```kotlin
            onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, _, extraBarcodes ->
                InventoryStore.add(name, sku, mode, 0, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, dialogImagePath, extraBarcodes)
```

- [ ] **Step 7: Update the Edit dialog caller (lines 333-334)**

First add `initialExtraBarcodes` and `editingProductId` to the ProductFormDialog call. After `initialImagePath = p.imagePath ?: ""` (line 319), add:

```kotlin
            initialExtraBarcodes = p.extraBarcodes,
            editingProductId = p.id,
```

Then change the onConfirm lambda:

```kotlin
            onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, _ ->
                InventoryStore.update(p.id, name, sku, mode, p.stock, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, dialogImagePath)
```

to:

```kotlin
            onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, _, extraBarcodes ->
                InventoryStore.update(p.id, name, sku, mode, p.stock, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty, dialogImagePath, extraBarcodes)
```

- [ ] **Step 8: Build and verify**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet 2>&1 | Select-Object -Last 5`
Expected: BUILD SUCCESSFUL

- [ ] **Step 9: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt
git commit -m "feat: add extra barcode fields to product form (max 2 additional)

ProductFormDialog now supports adding/editing up to 2 extra barcodes.
Each field has a scanner button and delete button. Duplicate barcodes
across products are blocked with a warning message.

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 5: Update Supabase Sync

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt`

- [ ] **Step 1: Add `extra_barcodes` to productToJson (line 132)**

After `obj.addProperty("image_url", p.imageUrl)` (line 132), before `obj.addProperty("owner_phone", ownerPhone)` (line 133), add:

```kotlin
        obj.addProperty("extra_barcodes", com.google.gson.Gson().toJson(p.extraBarcodes))
```

- [ ] **Step 2: Add `extraBarcodes` to fetchAllProducts parsing (line 781)**

After `imageUrl = raw["image_url"]?.toString() ?: ""` (line 781), before the closing `)` (line 782), add the `extraBarcodes` field:

Change:

```kotlin
                        imageUrl = raw["image_url"]?.toString() ?: ""
                    )
```

to:

```kotlin
                        imageUrl = raw["image_url"]?.toString() ?: "",
                        extraBarcodes = try {
                            com.google.gson.Gson().fromJson(
                                raw["extra_barcodes"]?.toString() ?: "[]",
                                object : com.google.gson.reflect.TypeToken<List<String>>() {}.type
                            )
                        } catch (_: Exception) { emptyList() }
                    )
```

- [ ] **Step 3: Build and verify**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet 2>&1 | Select-Object -Last 5`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt
git commit -m "feat: sync extraBarcodes field to Supabase

productToJson sends extra_barcodes as JSON string array.
fetchAllProducts parses extra_barcodes from Supabase response.
Missing field gracefully defaults to emptyList().

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 6: Final Build Verification

- [ ] **Step 1: Full clean build**

Run: `cd c:\test2\cig4 && .\gradlew assembleDebug --quiet`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Verify git log**

Run: `cd c:\test2\cig4 && git --no-pager log --oneline -7`
Expected: 5 new commits (Tasks 1-5) + previous HEAD

- [ ] **Step 3: Verify no remaining inline lookups**

Run: `cd c:\test2\cig4 && grep -rn "it.sku.trim().trimStart" app/src/main/java/`
Expected: No matches (all replaced with `findByBarcode()`)
