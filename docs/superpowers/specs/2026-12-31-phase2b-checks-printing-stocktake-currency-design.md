# Phase 2B Design: Post-Dated Checks, Bluetooth Thermal Printing, Barcode Stocktaking, and Multi-Currency

## Goals
1. **Post-Dated Checks (`checks`)**
   - Track incoming (customer) and outgoing (supplier) checks with `PENDING`, `CLEARED`, `BOUNCED`, and `CANCELLED` statuses.
   - Surface due/overdue alerts on `DashboardScreen` and `AlertNotificationWorker` using `SettingsStore.debtReminderDays`.
   - Clearing a check optionally records payments FIFO against open invoices (matching `txId` first, then oldest unpaid invoices for `partyName`, and finally a standalone `PaymentRecord` for any remainder) without double-counting when `paymentId` is already linked.
   - Provide tailored WhatsApp follow-up messages for due or bounced checks.

2. **Bluetooth ESC/POS Thermal Printing & Direct WhatsApp Sharing**
   - Pure JVM `EscPosEncoder` (`GS v 0` raster bitmap encoding in vertical slices, 58mm = `384px`, 80mm = `576px`, init, feed, partial cut).
   - Android `ReceiptBitmapRenderer` using `StaticLayout` + `TextPaint` for crisp RTL Arabic shaping on invoices, Z-Reports, and test receipts.
   - Classic Bluetooth SPP `ThermalPrinterManager` with Android 12+ `BLUETOOTH_CONNECT` handling and device-local printer MAC/name preferences.
   - `WhatsAppShareHelper` targeting `com.whatsapp` / `com.whatsapp.w4b` with graceful chooser fallback and `wa.me` links when a customer phone is recorded.

3. **Barcode Stocktaking & Damaged/Loss Tracking (`stock_adjustments`)**
   - Structured adjustments table with reason (`تلف`, `منتهي الصلاحية`, `فقدان`, `جرد`, `أخرى`), signed `quantity_delta`, `unit_cost`, `total_loss_value`, employee attribution, and `shift_id`.
   - `StocktakeScreen` with two tabs: live barcode stocktaking session (supporting base + bulk pack barcodes) and damaged/loss history.
   - Integrate `damagedLossTotal` into `ReportsCalculator.compute` (`netProfit = grossProfit - totalExpenses - damagedLossTotal`).

4. **Multi-Currency Support**
   - Keep shop books in the configured base currency (`ILS`, `USD`, `JOD`, or `EUR`).
   - Store editable exchange rates in `SettingsStore.exchangeRatesJson` (synced across tenant devices).
   - Support per-transaction, expense, payment, and check foreign currency metadata (`currency_code`, `exchange_rate`, `original_total` / `original_amount`) while preserving full backward compatibility with base-currency records.
   - Provide foreign-cash change calculation directly inside `QuickPosScreen`.

## Multi-Tenant Security & Data Integrity
- Apply migration strictly to Supabase project `cig4` (`fazkschktvqzvcvgtmrw`).
- Use composite primary key `(owner_phone, id)` consistent with existing tenant tables (`transactions`, `expenses`, `products`, `parties`, `payments`, `shifts`).
- Enable RLS, `REVOKE ALL FROM anon`, and restrict all access via `owner_uid = (select public.current_tenant_uid()) OR (select public.is_platform_admin())`.
- Store monetary values as `text` in Postgres and Room SQLite to preserve exact `BigDecimal` precision.
- Bump Room database schema from v2 to v3 via non-destructive `MIGRATION_2_3`.
- Preserve demo account `0598096294` (`215` transactions, `33` products) untouched.
