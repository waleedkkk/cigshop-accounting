# Barcode + Discounts + Invoice Improvement — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add barcode scanning/generation, invoice-level discounts, buy-X-get-Y offers, and update invoices to display all new fields.

**Architecture:** Extend existing data classes (TxItem, ProductItem, TxLineItem) with new fields using Kotlin default values for backward compatibility. Add ML Kit barcode scanning in TransactionsScreen, ZXing barcode generation in InventoryScreen. Discount/offer logic lives in TransactionStore and TransactionsScreen. Invoice rendering (both Compose and PDF) updated to show discounts and offers.

**Tech Stack:** ML Kit Barcode Scanning, ZXing Core (barcode generation), Jetpack Compose, existing Gson persistence + Supabase sync.

---

## File Structure

| File | Action | Responsibility |
|------|--------|---------------|
| `gradle/libs.versions.toml` | Modify | Add mlkit-barcode, zxing-core versions |
| `app/build.gradle.kts` | Modify | Add mlkit-barcode, zxing-core dependencies |
| `app/src/main/AndroidManifest.xml` | Modify | Add CAMERA permission |
| `core/data/TransactionStore.kt` | Modify | Add discount fields to TxItem, TxLineItem; offer calculation logic |
| `core/data/InventoryStore.kt` | Modify | Add offer fields to ProductItem |
| `core/sync/SupabaseSyncService.kt` | Modify | Sync new fields for transactions, products, line items |
| `feature/transactions/TransactionsScreen.kt` | Modify | Barcode scan button, discount UI, offer auto-apply |
| `feature/inventory/InventoryScreen.kt` | Modify | Barcode display, offer configuration UI |
| `feature/invoice/InvoiceScreen.kt` | Modify | Show discount & offer lines in Compose + PDF |
| `ui/barcode/BarcodeScanner.kt` | Create | ML Kit camera barcode scanner composable |
| `ui/barcode/BarcodeGenerator.kt` | Create | ZXing barcode image generation utility |

---

### Task 1: Add Dependencies (ML Kit + ZXing)

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`

- [ ] **Step 1: Add version entries to libs.versions.toml**

Add after `biometric = "1.1.0"` line:

```toml
mlkit-barcode = "17.3.0"
zxing-core = "3.5.3"
camera-core = "1.4.1"
camera-lifecycle = "1.4.1"
camera-view = "1.4.1"
```

Add after the `biometric` library line in `[libraries]`:

```toml
mlkit-barcode = { module = "com.google.mlkit:barcode-scanning", version.ref = "mlkit-barcode" }
zxing-core = { module = "com.google.zxing:core", version.ref = "zxing-core" }
camera-core = { module = "androidx.camera:camera-core", version.ref = "camera-core" }
camera-lifecycle = { module = "androidx.camera:camera-lifecycle", version.ref = "camera-lifecycle" }
camera-view = { module = "androidx.camera:camera-view", version.ref = "camera-view" }
```

- [ ] **Step 2: Add dependencies to app/build.gradle.kts**

Add after `implementation(libs.biometric)`:

```kotlin
implementation(libs.mlkit.barcode)
implementation(libs.zxing.core)
implementation(libs.camera.core)
implementation(libs.camera.lifecycle)
implementation(libs.camera.view)
```

- [ ] **Step 3: Add CAMERA permission to AndroidManifest.xml**

Add after `<uses-permission android:name="android.permission.SEND_SMS" />`:

```xml
<uses-permission android:name="android.permission.CAMERA" />
```

- [ ] **Step 4: Sync and verify build**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml
git commit -m "build: add ML Kit barcode, ZXing, CameraX dependencies"
```

---

### Task 2: Extend Data Models (TxItem, ProductItem, TxLineItem)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt` (lines 18-54)
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt` (lines 9-26)

- [ ] **Step 1: Add offer fields to TxLineItem**

In `TransactionStore.kt`, replace the TxLineItem data class (lines 18-23):

```kotlin
data class TxLineItem(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: BigDecimal,
    val lineTotal: BigDecimal,
    val freeQty: Int = 0,
    val offerSaving: BigDecimal = BigDecimal.ZERO
)
```

- [ ] **Step 2: Add discount type fields to TxItem**

In `TransactionStore.kt`, replace the TxItem data class (lines 31-54):

```kotlin
data class TxItem(
    val id: String,
    val date: String,
    val party: String,
    val type: String,
    val subtotal: BigDecimal,
    val discount: BigDecimal = BigDecimal.ZERO,
    val tax: BigDecimal = BigDecimal.ZERO,
    val total: BigDecimal,
    val paid: BigDecimal,
    val due: BigDecimal,
    val status: String,
    val statusLabel: String,
    val lineItems: List<TxLineItem>? = emptyList(),
    val paymentMethod: String? = "",
    val dueDate: String? = "",
    val paymentHistory: List<TxPaymentEntry>? = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val discountType: String = "",
    val discountValue: BigDecimal = BigDecimal.ZERO
){
    val safeLineItems: List<TxLineItem> get() = lineItems ?: emptyList()
    val safePaymentMethod: String get() = paymentMethod ?: ""
    val safeDueDate: String get() = dueDate ?: ""
    val safePaymentHistory: List<TxPaymentEntry> get() = paymentHistory ?: emptyList()
}
```

- [ ] **Step 3: Add offer fields to ProductItem**

In `InventoryStore.kt`, replace the ProductItem data class (lines 9-26):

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
    val offerGetQty: Int = 0
){
    val safeCostPrice: BigDecimal get() = costPrice ?: BigDecimal.ZERO
    val safeCategory: String get() = category ?: ""
    val offerDescription: String get() = if (offerEnabled && offerBuyQty > 0 && offerGetQty > 0)
        "اشتر $offerBuyQty واحصل على $offerGetQty مجاناً" else ""
}
```

- [ ] **Step 4: Build to verify backward compatibility**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL (all new fields have defaults, existing code unchanged)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt
git commit -m "feat: extend data models with discount and offer fields"
```

---

### Task 3: Update Sync Service for New Fields

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt`

- [ ] **Step 1: Update upsertTransaction JSON to include new fields**

In `SupabaseSyncService.kt`, find `upsertTransaction` (line ~39). Replace the JSON string inside with:

```kotlin
fun upsertTransaction(tx: TxItem) = scope.launch {
    val json = """{"id":"${tx.id}","date":"${tx.date}","party":"${esc(tx.party)}","type":"${esc(tx.type)}","subtotal":${tx.subtotal},"discount":${tx.discount},"tax":${tx.tax},"total":${tx.total},"paid":${tx.paid},"due":${tx.due},"status":"${tx.status}","status_label":"${esc(tx.statusLabel)}","payment_method":"${esc(tx.safePaymentMethod)}","due_date":"${esc(tx.safeDueDate)}","updated_at":${tx.updatedAt},"discount_type":"${esc(tx.discountType)}","discount_value":${tx.discountValue}}"""
    val ok = SupabaseClient.upsertRow("transactions", json)
    if (!ok) android.util.Log.e("SyncService", "upsertTransaction FAILED for id=${tx.id}")
    tx.safeLineItems.forEach { li ->
        val liJson = """{"id":"${tx.id}_${esc(li.productId)}","tx_id":"${tx.id}","product_id":"${esc(li.productId)}","product_name":"${esc(li.productName)}","quantity":${li.quantity},"unit_price":${li.unitPrice.toPlainString()},"line_total":${li.lineTotal.toPlainString()},"free_qty":${li.freeQty},"offer_saving":${li.offerSaving.toPlainString()}}"""
        val liOk = SupabaseClient.upsertRow("transaction_line_items", liJson)
        if (!liOk) android.util.Log.e("SyncService", "upsertLineItem FAILED for tx=${tx.id}, product=${li.productId}")
    }
}
```

- [ ] **Step 2: Update pushAllTransactions JSON similarly**

In `pushAllTransactions` (line ~88), update the JSON string to match the same pattern as Step 1 (add `discount_type` and `discount_value` fields).

- [ ] **Step 3: Update fetchAllTransactions to parse new fields**

In `fetchAllTransactions` (line ~227), in the `TxItem()` constructor call, add after the `updatedAt` line:

```kotlin
discountType = raw["discount_type"]?.toString() ?: "",
discountValue = safeBD(raw["discount_value"])
```

And in the TxLineItem parsing section, update:

```kotlin
val li = TxLineItem(
    productId = raw["product_id"]?.toString() ?: "",
    productName = raw["product_name"]?.toString() ?: "",
    quantity = (raw["quantity"] as? Number)?.toInt() ?: 0,
    unitPrice = safeBD(raw["unit_price"]),
    lineTotal = safeBD(raw["line_total"]),
    freeQty = (raw["free_qty"] as? Number)?.toInt() ?: 0,
    offerSaving = safeBD(raw["offer_saving"])
)
```

- [ ] **Step 4: Update upsertProduct JSON to include offer fields**

In `upsertProduct` (line ~65), update the JSON string:

```kotlin
fun upsertProduct(p: ProductItem) = scope.launch {
    val json = """{"id":"${p.id}","name":"${esc(p.name)}","sku":"${esc(p.sku)}","mode":"${esc(p.mode)}","stock":${p.stock},"stock_unit":"${esc(p.stockUnit)}","price":${p.price.toPlainString()},"price_unit":"${esc(p.priceUnit)}","is_low":${p.isLow},"cost_price":${p.safeCostPrice.toPlainString()},"category":"${esc(p.safeCategory)}","updated_at":${p.updatedAt},"offer_enabled":${p.offerEnabled},"offer_buy_qty":${p.offerBuyQty},"offer_get_qty":${p.offerGetQty}}"""
    val ok = SupabaseClient.upsertRow("products", json)
    if (!ok) android.util.Log.e("SyncService", "upsertProduct FAILED for id=${p.id}, stock=${p.stock}")
    else android.util.Log.d("SyncService", "upsertProduct OK for id=${p.id}, stock=${p.stock}")
}
```

- [ ] **Step 5: Update pushAllProducts JSON similarly**

In `pushAllProducts` (line ~73), update the JSON string to include `offer_enabled`, `offer_buy_qty`, `offer_get_qty`.

- [ ] **Step 6: Update fetchAllProducts to parse offer fields**

Find `fetchAllProducts` or the products fetch section. In the ProductItem constructor call, add:

```kotlin
offerEnabled = raw["offer_enabled"] as? Boolean ?: false,
offerBuyQty = (raw["offer_buy_qty"] as? Number)?.toInt() ?: 0,
offerGetQty = (raw["offer_get_qty"] as? Number)?.toInt() ?: 0
```

- [ ] **Step 7: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync/SupabaseSyncService.kt
git commit -m "feat: sync discount and offer fields to Supabase"
```

---

### Task 4: Invoice-Level Discount UI in TransactionsScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Add discount type state variable**

Find the existing state variables section (near the top of the transaction dialog, around line 540-560 where `discountStr` is declared). Add a new state variable:

```kotlin
var discountType by remember { mutableStateOf("FIXED") } // "FIXED" or "PERCENT"
```

- [ ] **Step 2: Replace the discount input field with toggle + field**

Find the existing discount `OutlinedTextField` (line ~933):

```kotlin
OutlinedTextField(value = discountStr, onValueChange = { discountStr = it }, label = { Text("🏷️ خصم (₪)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
```

Replace with:

```kotlin
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    OutlinedTextField(
        value = discountStr,
        onValueChange = { discountStr = it },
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
// Show calculated discount amount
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
```

- [ ] **Step 3: Update the confirm button calculation to use discount type**

Find the confirm button onClick (line ~965). Replace the discount calculation:

```kotlin
val discountVal = try { BigDecimal(discountStr) } catch (_: Exception) { BigDecimal.ZERO }
val discountAmount = if (discountType == "PERCENT") {
    effectiveTotal * discountVal / BigDecimal("100")
} else {
    discountVal
}
val afterDiscount = (effectiveTotal - discountAmount).coerceAtLeast(BigDecimal.ZERO)
```

And update the `onConfirm` call to pass `discountAmount` (not `discountVal`) as the discount, plus pass discountType and discountVal for storage. This means the `onConfirm` lambda signature needs to include these two new values, or we store them separately.

Since `TxItem.discount` already stores the computed discount amount, and we added `discountType` and `discountValue`, update the call:

```kotlin
onConfirm(name, txType, effectiveTotal, paid, lineItems.toList(), discountAmount, taxPercent, selectedPaymentMethod, dueDateStr)
```

Note: `discountType` and `discountValue` will be set when constructing the TxItem in the parent composable.

- [ ] **Step 4: Update TransactionStore.add() to accept discountType and discountValue**

In `TransactionStore.kt`, find the `add()` function (line ~107). Add two parameters:

```kotlin
fun add(party: String, type: String, subtotal: BigDecimal, paid: BigDecimal, lineItems: List<TxLineItem> = emptyList(), discount: BigDecimal = BigDecimal.ZERO, taxPercent: BigDecimal = BigDecimal.ZERO, paymentMethod: String = "", dueDate: String = "", discountType: String = "", discountValue: BigDecimal = BigDecimal.ZERO): TxItem {
```

And in the TxItem constructor call, add the two new fields:

```kotlin
val tx = TxItem(nextId.toString(), todayStr(), party, type, subtotal, discount, tax, total, paid, due, status, statusLabel, lineItems, paymentMethod, dueDate, updatedAt = System.currentTimeMillis(), discountType = discountType, discountValue = discountValue)
```

- [ ] **Step 5: Update the call site in TransactionsScreen**

Find where `TransactionStore.add()` is called from `TransactionsScreen.kt` and pass the discountType and discountValue:

```kotlin
TransactionStore.add(
    party = name,
    type = txType,
    subtotal = effectiveTotal,
    paid = paid,
    lineItems = lineItems.toList(),
    discount = discountAmount,
    taxPercent = taxPercent,
    paymentMethod = selectedPaymentMethod,
    dueDate = dueDateStr,
    discountType = discountType,
    discountValue = discountVal
)
```

- [ ] **Step 6: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt
git commit -m "feat: add invoice-level discount with percent/fixed toggle"
```

---

### Task 5: Special Offers (Buy X Get Y) in InventoryScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt`

- [ ] **Step 1: Update ProductFormDialog to accept offer parameters**

In `InventoryScreen.kt`, find `ProductFormDialog` (line ~354). Add new parameters:

```kotlin
@Composable
private fun ProductFormDialog(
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
    showQty: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (name: String, sku: String, unit: String, qty: Int, price: BigDecimal, category: String, costPrice: BigDecimal, offerEnabled: Boolean, offerBuyQty: Int, offerGetQty: Int) -> Unit
) {
```

Add state variables inside the composable:

```kotlin
var offerEnabled by remember { mutableStateOf(initialOfferEnabled) }
var offerBuyQtyStr by remember { mutableStateOf(initialOfferBuyQty) }
var offerGetQtyStr by remember { mutableStateOf(initialOfferGetQty) }
```

- [ ] **Step 2: Add offer UI fields after the cost/sale price row**

After the profit margin display section (line ~362), add:

```kotlin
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
    }
}
```

- [ ] **Step 3: Update onConfirm call in the confirm button**

In the confirm button onClick (line ~367), update:

```kotlin
onClick = {
    val q = qty.toIntOrNull() ?: 0
    val p = try { BigDecimal(price) } catch (_: Exception) { BigDecimal.ZERO }
    val cp = try { BigDecimal(costPriceStr) } catch (_: Exception) { BigDecimal.ZERO }
    val buyQ = offerBuyQtyStr.toIntOrNull() ?: 0
    val getQ = offerGetQtyStr.toIntOrNull() ?: 0
    if (name.isNotBlank()) onConfirm(name, sku, selectedUnit, q, p, selectedCategory, cp, offerEnabled, buyQ, getQ)
}
```

- [ ] **Step 4: Update InventoryStore.add() and update() to accept offer fields**

In `InventoryStore.kt`, update the `add()` function:

```kotlin
fun add(name: String, sku: String, mode: String, stock: Int, price: BigDecimal, category: String = "", costPrice: BigDecimal = BigDecimal.ZERO, offerEnabled: Boolean = false, offerBuyQty: Int = 0, offerGetQty: Int = 0) {
    val id = (nextId++).toString()
    val threshold = SettingsStore.lowStockThreshold
    val p = ProductItem(id, name, sku, mode, stock, mode, price, mode, stock < threshold, costPrice, category, System.currentTimeMillis(), offerEnabled, offerBuyQty, offerGetQty)
    products.add(p)
    persist()
    SupabaseSyncService.upsertProduct(p)
}
```

Similarly update the `update()` function to accept and pass the new fields.

- [ ] **Step 5: Update all call sites of ProductFormDialog**

Update the add product dialog call (line ~184):

```kotlin
onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty ->
    InventoryStore.add(name, sku, mode, 0, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty)
    AuditLogStore.log("إضافة", "منتج", name)
    showAddDialog = false
}
```

Update the edit product dialog call (line ~198):

```kotlin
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
    showQty = false,
    onDismiss = { editingProduct = null },
    onConfirm = { name, sku, mode, _, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty ->
        InventoryStore.update(p.id, name, sku, mode, p.stock, price, category, costPrice, offerEnabled, offerBuyQty, offerGetQty)
        editingProduct = null
    }
)
```

- [ ] **Step 6: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt
git commit -m "feat: add buy-X-get-Y special offer configuration to products"
```

---

### Task 6: Apply Offers When Adding Line Items

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Update the "Add Product" button logic to apply offers**

Find the add line item button onClick (line ~705). Replace the logic:

```kotlin
Button(
    onClick = {
        val qty = qtyStr.toIntOrNull() ?: 0
        if (qty > 0 && selectedProduct != null) {
            val p = selectedProduct!!
            val unitPrice = if (isSale) p.price else {
                try { BigDecimal(purchasePriceStr) } catch (_: Exception) { BigDecimal.ZERO }
            }
            if (unitPrice > BigDecimal.ZERO) {
                // Calculate offer (only for sales)
                var freeQty = 0
                var offerSaving = BigDecimal.ZERO
                if (isSale && p.offerEnabled && p.offerBuyQty > 0 && p.offerGetQty > 0) {
                    val groupSize = p.offerBuyQty + p.offerGetQty
                    val sets = qty / groupSize
                    freeQty = sets * p.offerGetQty
                    offerSaving = unitPrice * BigDecimal(freeQty)
                }
                val chargedQty = qty - freeQty
                val lineTotal = unitPrice * BigDecimal(chargedQty)

                val existingIdx = lineItems.indexOfFirst { it.productId == p.id }
                if (existingIdx >= 0) {
                    val existing = lineItems[existingIdx]
                    val newQty = existing.quantity + qty
                    // Recalculate offer for total quantity
                    var newFreeQty = 0
                    var newOfferSaving = BigDecimal.ZERO
                    if (isSale && p.offerEnabled && p.offerBuyQty > 0 && p.offerGetQty > 0) {
                        val groupSize = p.offerBuyQty + p.offerGetQty
                        val sets = newQty / groupSize
                        newFreeQty = sets * p.offerGetQty
                        newOfferSaving = unitPrice * BigDecimal(newFreeQty)
                    }
                    val newChargedQty = newQty - newFreeQty
                    val newTotal = unitPrice * BigDecimal(newChargedQty)
                    lineItems[existingIdx] = existing.copy(quantity = newQty, lineTotal = newTotal, unitPrice = unitPrice, freeQty = newFreeQty, offerSaving = newOfferSaving)
                } else {
                    lineItems.add(TxLineItem(p.id, p.name, qty, unitPrice, lineTotal, freeQty, offerSaving))
                }
                selectedProduct = null
                qtyStr = ""
                purchasePriceStr = ""
            }
        }
    },
    // ... rest unchanged
```

- [ ] **Step 2: Show offer info in line items display**

Find the line items display (line ~740). Update to show offer info:

```kotlin
lineItems.forEachIndexed { index, li ->
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(li.productName, style = MaterialTheme.typography.bodySmall)
            Text("${li.quantity} × ${MoneyFormatter.format(li.unitPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
```

- [ ] **Step 3: Show offer hint in product dropdown**

In the product dropdown menu items (line ~593), after the stock display, add:

```kotlin
if (product.offerEnabled && product.offerBuyQty > 0) {
    Text("🎁 ${product.offerDescription}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
}
```

- [ ] **Step 4: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt
git commit -m "feat: auto-apply buy-X-get-Y offers when adding line items"
```

---

### Task 7: Update Invoice Display (Compose + PDF)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/invoice/InvoiceScreen.kt`

- [ ] **Step 1: Update Compose invoice line items to show offers**

In `InvoiceScreen.kt`, find the line items forEach (line ~111). Replace:

```kotlin
tx.safeLineItems.forEach { li ->
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(MoneyFormatter.format(li.lineTotal), style = MaterialTheme.typography.bodyMedium)
        Text("${li.productName} × ${li.quantity}", style = MaterialTheme.typography.bodyMedium)
    }
    if (li.freeQty > 0) {
        Text(
            "🎁 ${li.freeQty} مجاناً (وفّرت ${MoneyFormatter.format(li.offerSaving)})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.End
        )
    }
}
```

- [ ] **Step 2: Add total savings to Compose invoice**

After the totals section, before status display, add:

```kotlin
val totalSavings = tx.safeLineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.offerSaving }
if (totalSavings > BigDecimal.ZERO) {
    InvoiceRow("إجمالي التوفير من العروض", MoneyFormatter.format(totalSavings), valueColor = MaterialTheme.colorScheme.secondary)
}
```

- [ ] **Step 3: Show discount type info in Compose invoice**

Update the discount display (line ~125) to show discount type:

```kotlin
if (tx.discount > BigDecimal.ZERO) {
    val discountLabel = when (tx.discountType) {
        "PERCENT" -> "الخصم (${tx.discountValue}%)"
        else -> "الخصم"
    }
    InvoiceRow(discountLabel, "- ${MoneyFormatter.format(tx.discount)}")
}
```

- [ ] **Step 4: Update PDF line items to show offers**

In the `shareInvoicePdf` function (line ~599), after each line item draw:

```kotlin
tx.safeLineItems.forEach { li ->
    canvas.drawText(li.productName, rightX, y, bodyPaint)
    canvas.drawText("${li.quantity}", pageWidth / 2f, y, Paint().apply {
        textSize = 12f; textAlign = Paint.Align.CENTER; isAntiAlias = true
    })
    canvas.drawText(MoneyFormatter.format(li.lineTotal), leftX, y, bodyLeftPaint)
    y += 18f
    if (li.freeQty > 0) {
        val offerPaint = Paint().apply {
            textSize = 10f; textAlign = Paint.Align.RIGHT; isAntiAlias = true; color = 0xFF1565C0.toInt()
        }
        canvas.drawText("🎁 ${li.freeQty} مجاناً (وفّرت ${MoneyFormatter.format(li.offerSaving)})", rightX, y, offerPaint)
        y += 16f
    }
}
```

- [ ] **Step 5: Update PDF discount display**

In the PDF totals section (line ~628), update:

```kotlin
if (tx.discount > BigDecimal.ZERO) {
    val discountLabel = when (tx.discountType) {
        "PERCENT" -> "الخصم (${tx.discountValue}%)"
        else -> "الخصم"
    }
    drawRow(discountLabel, "- ${MoneyFormatter.format(tx.discount)}")
}
```

Add after the totals, before status:

```kotlin
val totalSavings = tx.safeLineItems.fold(BigDecimal.ZERO) { acc, li -> acc + li.offerSaving }
if (totalSavings > BigDecimal.ZERO) {
    val savingPaint = Paint().apply {
        textSize = 11f; textAlign = Paint.Align.RIGHT; isAntiAlias = true; color = 0xFF1565C0.toInt()
    }
    val savingLeftPaint = Paint().apply {
        textSize = 11f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFF1565C0.toInt()
    }
    drawRow("إجمالي التوفير من العروض", MoneyFormatter.format(totalSavings), savingPaint, savingLeftPaint)
}
```

- [ ] **Step 6: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/invoice/InvoiceScreen.kt
git commit -m "feat: show discounts and offer savings in invoice (Compose + PDF)"
```

---

### Task 8: Barcode Generator Utility

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/barcode/BarcodeGenerator.kt`

- [ ] **Step 1: Create the barcode directory**

Create directory: `app/src/main/java/com/cigshop/accounting/ui/barcode/`

- [ ] **Step 2: Create BarcodeGenerator.kt**

```kotlin
package com.cigshop.accounting.ui.barcode

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

object BarcodeGenerator {
    fun generate(content: String, width: Int = 300, height: Int = 150): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val matrix = MultiFormatWriter().encode(content, BarcodeFormat.CODE_128, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            android.util.Log.e("BarcodeGen", "Failed to generate barcode for: $content", e)
            null
        }
    }
}

@Composable
fun BarcodeImage(sku: String, modifier: Modifier = Modifier) {
    if (sku.isBlank()) return
    val bitmap = remember(sku) { BarcodeGenerator.generate(sku) }
    if (bitmap != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "باركود $sku",
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
            Text(sku, style = MaterialTheme.typography.labelSmall)
        }
    }
}
```

- [ ] **Step 3: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/barcode/BarcodeGenerator.kt
git commit -m "feat: add barcode generator utility (ZXing Code128)"
```

---

### Task 9: Barcode Display in InventoryScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`

- [ ] **Step 1: Add barcode display in ProductFormDialog**

In `InventoryScreen.kt`, find the SKU field in `ProductFormDialog` (line ~314). After the SKU + Unit selector Row, add:

```kotlin
// Barcode preview
if (sku.isNotBlank()) {
    com.cigshop.accounting.ui.barcode.BarcodeImage(
        sku = sku,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}
```

- [ ] **Step 2: Add "Generate Random SKU" button**

Add a button after the SKU field (inside the Row that contains SKU):

```kotlin
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("🏷️ رمز المنتج (SKU)", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true)
    IconButton(
        onClick = { sku = (100000..999999).random().toString() },
        modifier = Modifier.size(40.dp).align(Alignment.CenterVertically)
    ) {
        Text("🔄", style = MaterialTheme.typography.bodyLarge)
    }
}
```

Note: Move the unit selector below or keep the existing layout — adjust based on space. The simplest approach is to add the random SKU button next to the SKU field.

- [ ] **Step 3: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt
git commit -m "feat: show barcode preview and random SKU generator in product form"
```

---

### Task 10: Barcode Scanner Composable

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/barcode/BarcodeScanner.kt`

- [ ] **Step 1: Create BarcodeScanner.kt**

```kotlin
package com.cigshop.accounting.ui.barcode

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun BarcodeScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("📷 مسح الباركود")
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "إغلاق") }
            }
        },
        text = {
            if (hasCameraPermission) {
                CameraPreview(
                    onBarcodeDetected = { barcode ->
                        onResult(barcode)
                    },
                    modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text("يجب السماح بإذن الكاميرا لمسح الباركود")
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun CameraPreview(
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var detected by remember { mutableStateOf(false) }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val scanner = BarcodeScanning.getClient()
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(1280, 720))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(Executors.newSingleThreadExecutor()) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (mediaImage != null && !detected) {
                                val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                scanner.process(image)
                                    .addOnSuccessListener { barcodes ->
                                        val barcode = barcodes.firstOrNull { it.valueType == Barcode.TYPE_PRODUCT || it.rawValue != null }
                                        if (barcode?.rawValue != null && !detected) {
                                            detected = true
                                            onBarcodeDetected(barcode.rawValue!!)
                                        }
                                    }
                                    .addOnCompleteListener { imageProxy.close() }
                            } else {
                                imageProxy.close()
                            }
                        }
                    }

                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (e: Exception) {
                    android.util.Log.e("BarcodeScanner", "Camera bind failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        modifier = modifier
    )
}
```

- [ ] **Step 2: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/barcode/BarcodeScanner.kt
git commit -m "feat: add barcode scanner composable with ML Kit + CameraX"
```

---

### Task 11: Integrate Barcode Scanner in TransactionsScreen

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`

- [ ] **Step 1: Add scanner state variable**

Near the other state variables in the transaction dialog, add:

```kotlin
var showBarcodeScanner by remember { mutableStateOf(false) }
```

- [ ] **Step 2: Add scan button next to product selector**

Find the product `ExposedDropdownMenuBox` (line ~593). Wrap it in a Row with a scan button:

```kotlin
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    ExposedDropdownMenuBox(
        expanded = productDropdownExpanded,
        onExpandedChange = { productDropdownExpanded = it },
        modifier = Modifier.weight(1f)
    ) {
        // ... existing OutlinedTextField and DropdownMenu (unchanged)
    }
    IconButton(
        onClick = { showBarcodeScanner = true },
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Text("📷", style = MaterialTheme.typography.titleMedium)
    }
}
```

- [ ] **Step 3: Add scanner dialog**

After the product selector section, add:

```kotlin
if (showBarcodeScanner) {
    com.cigshop.accounting.ui.barcode.BarcodeScannerDialog(
        onResult = { scannedSku ->
            showBarcodeScanner = false
            val product = InventoryStore.products.find { it.sku == scannedSku }
            if (product != null) {
                selectedProduct = product
                qtyStr = "1"
                if (!isSale && product.safeCostPrice > BigDecimal.ZERO) {
                    purchasePriceStr = product.safeCostPrice.toPlainString()
                }
            } else {
                // Show snackbar or message that product not found
                android.widget.Toast.makeText(
                    context,
                    "منتج غير موجود برمز: $scannedSku",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        },
        onDismiss = { showBarcodeScanner = false }
    )
}
```

- [ ] **Step 4: Build to verify**

Run: `.\gradlew.bat assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt
git commit -m "feat: integrate barcode scanner in transaction product selection"
```

---

### Task 12: Final Build and APK

**Files:** None (build only)

- [ ] **Step 1: Clean and rebuild**

Run: `.\gradlew.bat clean assembleDebug --no-daemon -q`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Copy APK**

```powershell
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "CIGShop-debug.apk" -Force
```

- [ ] **Step 3: Final commit**

```bash
git add -A
git commit -m "feat: barcode scanning/generation, discounts, and special offers

- ML Kit barcode scanning in transactions
- ZXing barcode generation in inventory
- Invoice-level discount (percent/fixed)
- Buy-X-Get-Y special offers
- Updated invoice (Compose + PDF) with discount and offer display
- Supabase sync updated for all new fields"
```
