# Phase 2A Design: Employee Attribution, Shifts & Cash Drawer Z-Report, Quick POS, and Multi-Unit Bulk/Base Conversion

**Date:** 2026-12-31
**Target Supabase Project:** `cig4` (`fazkschktvqzvcvgtmrw`) — NEVER touch `cig4abufawzy` (`bugysywwjsmamcdreswb`)
**Status:** Approved by user

## 1. Goals
1. **Employee Attribution (`created_by_uid`, `created_by_name`):** Stamp every new transaction, expense, and payment offline or online with the active employee's ID and display name. Show employee badges on transaction rows and invoices, add an employee filter on Transactions (for Manager/SuperAdmin/Accountant), and show an Employee Sales & Collections section in Reports.
2. **Shifts & Cash Drawer Z-Report (`shifts` table):** Allow opening a shift with opening cash, auto-associating transactions/expenses/payments with `shift_id`, computing expected drawer cash live without double counting, closing with actual counted cash (showing surplus/shortage), sharing Z-Reports as text/PDF, and keeping shift opening **optional by default** with a Settings toggle (`requireOpenShift`) to enforce opening a shift before any sale.
3. **Quick POS Mode (`QuickPosScreen`):** Dedicated rapid-sale screen with collapsible live barcode camera preview, quick search/chips, fast cart quantity steppers, inline unit switching (`علبة`/`كروز`), BOGO offer calculation, cash received/change calculator, customer selector defaulting to `"زبون نقدي"`, optional shift guard, and 1-tap checkout with instant invoice preview.
4. **Multi-Unit Bulk ↔ Base Conversion:** Keep stock stored internally in the **base (smallest) unit** (`علبة`/`قطعة`) for 100% compatibility with all 215 existing transactions and profit math, while adding optional `packUnitName`, `packSize`, `packPrice`, and `packBarcode` fields to `ProductItem` and `soldUnit`, `soldQty`, `unitMultiplier` to `TxLineItem`.

## 2. Database Changes

### Supabase (`public` schema — idempotent `phase2a_pos_shifts_units` migration)
- `transactions`, `expenses`, `payments`: add `created_by_uid text NOT NULL DEFAULT ''`, `created_by_name text NOT NULL DEFAULT ''`, `shift_id text DEFAULT NULL` + partial index `(owner_uid, shift_id) WHERE shift_id IS NOT NULL`.
- `products`: add `pack_unit_name text NOT NULL DEFAULT ''`, `pack_size integer NOT NULL DEFAULT 1`, `pack_price text NOT NULL DEFAULT '0'`, `pack_barcode text NOT NULL DEFAULT ''` + `CHECK (pack_size >= 1)`.
- `transaction_line_items`: add `sold_unit text NOT NULL DEFAULT ''`, `sold_qty integer NOT NULL DEFAULT 0`, `unit_multiplier integer NOT NULL DEFAULT 1` + `CHECK (unit_multiplier >= 1)`.
- New `public.shifts` table with PK `(owner_phone, id)`, RLS enabled, `anon` revoked, `shifts_owner_or_admin_all` policy (`owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin())`), composite index `(owner_uid, updated_at)`, and partial open-shift index `(owner_uid) WHERE status = 'OPEN' AND deleted_at IS NULL`.

### Room (`AppDatabase` v1 → v2 with `MIGRATION_1_2`)
- Non-destructive `MIGRATION_1_2` preserves all existing local data.
- `TransactionEntity`, `ExpenseEntity`, `PaymentEntity`: add `createdByUid`, `createdByName`, `shiftId` + `shiftId` index.
- `ProductEntity`: add `packUnitName`, `packSize`, `packPrice`, `packBarcode`.
- New `ShiftEntity` (`shifts` table) with `updatedAt`, `deletedAt`, and `status` indices + `ShiftDao`.

## 3. Non-Double-Counting Z-Report Cash Formula
When a credit/partial sale is created during shift `S` and later receives a payment via `TransactionStore.recordPayment` during the **same** shift `S`, `tx.paid` already includes that payment AND `payments` contains a record referencing `txId`. To avoid double counting:
- For each transaction in `shiftS`: `laterPaysOnSameTx = shiftPays.filter { it.txId == tx.id }.sumOf { it.amount }`; `initialPaid = (tx.paid - laterPaysOnSameTx).coerceAtLeast(ZERO)`.
- Split `initialPaid` by `tx.paymentMethod` (`isCashMethod`) into `cashSales` vs `nonCashSales` (or returns/purchases).
- Classify all `shiftPays` by `pay.method` into `cashCollections` vs `nonCashCollections` (for customer payments).
- `expectedCash = openingCash + cashSales + cashCollections + cashSupplierReturns - cashCustomerReturns - cashPurchases - cashExpenses`.

## 4. Backward Compatibility Guarantees
- All new model fields have trailing optional defaults; existing constructors/call sites continue compiling cleanly.
- Existing numeric/legacy IDs (`"1".."215"`, `"c0"`, `"s0"`, `"pay-1"`) and `transaction_line_items` IDs (`"${txId}_${productId}"` when `unitMultiplier == 1`) remain untouched.
- Selling both a carton and loose packs of the same product on the same invoice uses `"${txId}_${productId}_u${unitMultiplier}"` for the bulk line item to prevent PK collisions.
- `requireOpenShift` defaults to `false`.
