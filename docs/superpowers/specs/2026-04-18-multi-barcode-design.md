# Multi-Barcode Feature — Design Spec

**Date:** 2026-04-18  
**Status:** Approved  
**Scope:** Allow each product to have up to 3 barcodes (1 primary + 2 extra)

---

## Problem

Products can come from different suppliers with different barcodes, or have carton/unit variants. Currently each product has a single `sku` field. If a product has multiple barcodes, the user must create duplicate products or manually remember which barcode to scan.

## Solution

Add an `extraBarcodes: List<String>` field to `ProductItem`. The existing `sku` field remains the primary barcode. Scanning any of the product's barcodes resolves to the same product.

## Constraints

- Maximum 3 barcodes total per product (1 primary `sku` + 2 in `extraBarcodes`)
- No barcode can be assigned to more than one product — duplicates are blocked with a warning
- The primary barcode (`sku`) is displayed in product lists and invoices
- Extra barcodes are for scanning/lookup only
- Backwards compatible: existing products with no extra barcodes continue to work unchanged

---

## Data Model

### ProductItem changes

```kotlin
data class ProductItem(
    // ... existing fields unchanged ...
    val sku: String,                                    // Primary barcode (unchanged)
    val extraBarcodes: List<String> = emptyList(),      // NEW: 0-2 additional barcodes
    // ... remaining fields unchanged ...
) {
    // Existing computed properties unchanged

    // NEW: All barcodes for lookup
    val allBarcodes: List<String>
        get() = buildList {
            if (sku.isNotBlank()) add(sku)
            addAll(extraBarcodes.filter { it.isNotBlank() })
        }
}
```

### InventoryStore new functions

```kotlin
// Centralized barcode lookup — replaces all inline find-by-sku logic
fun findByBarcode(barcode: String): ProductItem? {
    val normalized = barcode.trim().trimStart('0')
    if (normalized.isBlank()) return null
    return products.find { p ->
        p.allBarcodes.any { it.trim().trimStart('0') == normalized }
    }
}

// Duplicate check — used in product form validation
fun isBarcodeUsed(barcode: String, excludeProductId: String? = null): ProductItem? {
    val normalized = barcode.trim().trimStart('0')
    if (normalized.isBlank()) return null
    return products.find { p ->
        p.id != excludeProductId &&
        p.allBarcodes.any { it.trim().trimStart('0') == normalized }
    }
}
```

### InventoryStore.add() / update() changes

Both functions gain an `extraBarcodes: List<String> = emptyList()` parameter. The value is stored in the `ProductItem` and synced to Supabase.

---

## Barcode Scanning Logic

### Current state (6 inline lookups)

In `TransactionsScreen.kt`, there are 6 places that do:
```kotlin
InventoryStore.products.find { it.sku.trim().trimStart('0') == x.trim().trimStart('0') }
```

### New state

All 6 locations replaced with:
```kotlin
InventoryStore.findByBarcode(x)
```

This single function searches `sku` AND `extraBarcodes`, so scanning any barcode for a product works.

---

## Product Form UI

### ProductFormDialog changes

New parameters:
- `initialExtraBarcodes: List<String> = emptyList()`

New UI elements (below the existing SKU/barcode row):
- Extra barcode fields — each with a text input, barcode scanner button (📷), and delete button (🗑️)
- "+ إضافة باركود" button — visible when fewer than 2 extra barcodes exist
- Duplicate validation: when a barcode is entered (typed or scanned), `isBarcodeUsed()` is called. If the barcode exists on another product, show inline error with the conflicting product's name.

Layout:
```
┌─────────────────────────────────────┐
│ 🏷️ رمز المنتج (SKU)    [📷]       │  Primary barcode (unchanged)
├─────────────────────────────────────┤
│ ➕ باركود إضافي 1        [📷] [🗑️]│  Extra barcode 1
├─────────────────────────────────────┤
│ ➕ باركود إضافي 2        [📷] [🗑️]│  Extra barcode 2 (appears after first added)
├─────────────────────────────────────┤
│       [+ إضافة باركود]             │  Add button (hidden when 2 extras exist)
└─────────────────────────────────────┘
```

### onConfirm callback changes

Add `extraBarcodes: List<String>` parameter to the `onConfirm` lambda. Callers in `InventoryScreen.kt` pass it to `InventoryStore.add()` / `InventoryStore.update()`.

---

## Supabase Sync

### Serialization (productToJson)

New field in the JSON object:
```kotlin
obj.addProperty("extra_barcodes", com.google.gson.Gson().toJson(p.extraBarcodes))
```

Sent as: `"extra_barcodes": "[\"barcode1\",\"barcode2\"]"` (JSON string containing a JSON array)

### Deserialization (parseProduct)

```kotlin
val extraBarcodes: List<String> = try {
    gson.fromJson(
        json.get("extra_barcodes")?.asString ?: "[]",
        object : TypeToken<List<String>>() {}.type
    )
} catch (_: Exception) { emptyList() }
```

### Supabase table

Column `extra_barcodes` (type: `text`, nullable, default: `null`) must be added to the `products` table. No migration needed — old rows return `null` which parses to `emptyList()`.

---

## Files to Modify

| File | Changes |
|------|---------|
| `InventoryStore.kt` | Add `extraBarcodes` field to `ProductItem`, add `allBarcodes` property, add `findByBarcode()` and `isBarcodeUsed()`, update `add()` and `update()` signatures |
| `TransactionsScreen.kt` | Replace 6 inline barcode lookups with `InventoryStore.findByBarcode()` |
| `InventoryScreen.kt` | Add extra barcode fields to `ProductFormDialog`, pass `extraBarcodes` in add/edit callbacks |
| `SupabaseSyncService.kt` | Add `extra_barcodes` to `productToJson()` and product parsing |

No new files created. No database migration code needed (additive column).

---

## Edge Cases

1. **Existing products:** `extraBarcodes` defaults to `emptyList()` — no migration needed
2. **Supabase old data:** Missing `extra_barcodes` column returns null → parsed as empty list
3. **Blank barcodes:** `allBarcodes` filters out blank strings; `findByBarcode` returns null for blank input
4. **Leading zeros:** Normalized with `.trim().trimStart('0')` (existing behavior preserved)
5. **Duplicate primary + extra on same product:** Allowed (harmless, same product)
6. **User removes primary barcode but keeps extras:** Works — `findByBarcode` still finds by extras
