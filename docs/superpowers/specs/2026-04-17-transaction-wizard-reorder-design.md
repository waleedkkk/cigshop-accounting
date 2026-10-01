# Transaction Wizard Step Reorder — Design Spec

**Date:** 2026-04-17  
**Status:** Approved  

## Problem

The current transaction dialog wizard order is: Type+Party → Products → Payment.  
Users want to select products earlier in the flow since that's the primary action.

## Design

Reorder wizard steps so products come immediately after type selection, with a special case for returns.

### Step Layout by Transaction Type

**For بيع (Sale) and شراء (Purchase):**

| Step | Title | Content |
|------|-------|---------|
| 0 | النوع والمنتجات | Type selector at top + product selection below |
| 1 | الطرف | Party (customer/supplier) selection |
| 2 | الدفع والتأكيد | Payment mode, discount, tax, totals, confirm |

**For مرتجع (Return):**

| Step | Title | Content |
|------|-------|---------|
| 0 | النوع والطرف | Type selector at top + party selection (required before products) |
| 1 | المنتجات | Products filtered by selected party's purchase history |
| 2 | الدفع والتأكيد | Payment mode, discount, tax, totals, confirm |

### Behavior

- **Type selection** is always at the top of Step 0
- **Step titles** are dynamic based on `txType`:
  - Sale/Purchase: `["النوع والمنتجات", "الطرف", "الدفع والتأكيد"]`
  - Return: `["النوع والطرف", "المنتجات", "الدفع والتأكيد"]`
- **Changing type clears products** (existing `LaunchedEffect` behavior preserved)
- **Changing from sale/purchase → return:** Products cleared, party selector shown in step 0, user stays on step 0
- **Changing from return → sale/purchase:** Products selector shown in step 0, party moves to step 1
- **Validation:**
  - Step 0 (sale/purchase): At least one product line item required
  - Step 0 (return): Party must be selected
  - Step 1 (sale/purchase): Party must be selected (or optional if configured)
  - Step 1 (return): At least one product line item required
  - Step 2: Same as current (payment validation)

### Implementation Scope

- **Single file change:** `TransactionsScreen.kt` — `AddTransactionDialog` function
- Reorder content within existing step structure (no new composables needed)
- Dynamic `stepTitles` and `canGoNext` validation based on `txType`
- All existing product/party/payment UI components reused as-is

### Out of Scope

- No changes to data layer or stores
- No changes to other screens
- No new UI components
