# Phase 0 & Phase 1 Foundation Design

- **Date:** 2026-12-31
- **Scope:** Security cleanup, server-verified admin password reset, Room (SQLite) migration, UUID IDs, soft-delete tombstones, outbox-backed batch/delta sync, `shop_settings` table, and screen refactoring.
- **Track:** Track A (Room SQLite before Phase 2A/2B operational features).
- **Target Supabase Project:** `cig4` (`fazkschktvqzvcvgtmrw`). Unrelated project `cig4abufawzy` is strictly untouched.

## Intent & Goals
Establish a conflict-free, multi-device, offline-first foundation so multiple shop owners and employees can record sales, inventory changes, expenses, payments, and deliveries concurrently without ID collisions, zombie deletions, lost settings, or full-JSON file rewrites.

## Non-Goals
- Operational features (Shifts/Z-Report, Quick POS, multi-unit Carton/Pack, Checks, thermal printing, multi-currency) — deferred to Phase 2A/2B.
- SaaS trial/promo Edge Functions & Merchant Web Portal — deferred to Phase 3.
- AI OCR & profitability/dead-stock analytics — deferred to Phase 4.

## Key Approaches Considered
- **Track A (Chosen):** Migrate to Room + UUID + Soft Delete + Outbox + Batch/Delta Sync first, then build Phase 2 features directly on SQLite. Zero double-migration rework.
- **Track B (Rejected):** Keep JSON file persistence while building Phase 2 features, then migrate more tables to Room later. Higher rework cost.

## Architecture Summary
### Phase 0
- Sanitize leaked legacy keys from planning docs (`2026-04-21-seed-engine.md`, `2026-04-15-admin-dashboard.md`).
- Remove 4 dead 0-byte files (`InvoiceStore.kt`, `CreateInvoiceScreen.kt`, `InvoicePdfHelper.kt`, `InvoicesScreen.kt`).
- Add `admin-reset-password` Edge Function (`verify_jwt: true`, enforces `public.admin_users` membership, updates `auth.users` password + stores `v3` PBKDF2 hash in `public.users`). Wire `admin-dashboard/src/pages/UsersPage.jsx` to invoke it.

### Phase 1
- **Supabase Migration (`cig4`):**
  - Add `deleted_at bigint DEFAULT NULL` and index `(owner_uid, updated_at)` on all 9 operational shop tables (`transactions`, `transaction_line_items`, `expenses`, `products`, `parties`, `payments`, `deliveries`, `delivery_line_items`, `audit_log`).
  - Create `public.shop_settings` (`owner_uid PK`, `owner_phone`, `data jsonb`, `updated_at`) protected by `current_tenant_uid()` RLS; zero `anon` access.
- **Room `2.7.1` + KSP `2.1.20-2.0.1` (`core/db/`):**
  - 9 flat entities with primitive columns (`BigDecimal` stored as plain string, nested lists as JSON string via `EntityMappers.kt`).
  - `sync_outbox` tracks dirty/deleted records (`tableName:recordId` composite key).
  - `sync_metadata` tracks per-table `lastPulledAt` and `initial_push` cursors.
  - `LegacyJsonToRoomMigrator` runs once inside a Room transaction on startup (`room_v1_migrated` flag) without deleting legacy JSON files.
  - `auth_session` and `user_accounts` remain in Keystore-encrypted `StorePersistence`.
- **Strangler Store Facade:** All 7 stores (`TransactionStore`, `ExpenseStore`, `InventoryStore`, `PartyStore`, `PaymentStore`, `DeliveryStore`, `AuditLogStore`) keep their existing Compose `mutableStateListOf` APIs for zero breakage across screens while persisting incrementally to Room + `sync_outbox`.
- **UUIDs & Soft Deletes:** `IdGenerator.newId(prefix)` generates UUIDs for all new rows while legacy numeric IDs (`"1".."215"`, `"c0"`, `"s0"`, `"pay-1"`) remain valid. Deletions stamp `deleted_at` and enqueue `"DELETE"` tombstones instead of hard-deleting on Supabase.
- **Batch & Delta Sync:** `SupabaseClient.upsertRowsBatch` sends chunks of 100 rows per HTTP POST. `fetchRowsSince` filters `updated_at=gt.<cursor>`. `SettingsStore` syncs through `public.shop_settings`.
- **Screen Refactoring:** Extract `ReportsCalculator.kt` and `ReportsExportHelper.kt` from `ReportsScreen.kt`, and extract dialogs from `SettingsScreen.kt` into `SettingsDialogs.kt`.
