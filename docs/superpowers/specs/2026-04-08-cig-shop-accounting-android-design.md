# Android Accounting App Design - Cigar Shop (Piece + Gram)

Date: 2026-04-08  
Status: Draft for review before implementation planning

## 1) Product Goal

Build an Android-first accounting and operations app for a cigar/tobacco shop that sells by:
- Piece units
- Gram units only (no kg or other weight units)

The app must support:
- Customers and suppliers
- Role-based permissions (Super Admin, Admin, Accountant)
- Sales and purchases with full, partial, or credit payment
- Shop expenses (electricity, salaries, transportation, others)
- Debt and overdue alerts
- Offline local storage with automatic cloud sync when internet is available
- Automatic cloud data pull on new device install/login
- Full Arabic UX with RTL layout across all screens
- Light mode and dark mode support
- ILS currency display using the shekel symbol `₪`

## 2) Key Assumptions

- Admin has full operational power except any access to Super Admin account details and edits.
- Accountant has accounting-only permissions.
- Financial records are treated as append-only for integrity; corrections happen through reversal entries, not destructive edits.
- Single business (shop) per tenant, with possible multi-device usage by same tenant.
- Default app language is Arabic with RTL direction.
- Default currency is Israeli New Shekel (`ILS`) and symbol `₪`.

## 3) Scope

### In Scope (Core v1)
- Authentication and role authorization
- Product, customer, supplier management
- Sales and purchase invoices
- Full/partial/credit payment handling
- Accounts receivable/payable tracking
- Expense tracking (electricity, salaries, transportation, others)
- Dashboard with live highlights and alert center
- Local-first persistence and cloud synchronization
- Multi-device bootstrap (new install pulls cloud data automatically)
- Arabic RTL localization and Arabic UI copy in all modules
- Dual theme support (light/dark) with persisted user preference
- Unified shekel currency formatting in all accounting outputs

### Out of Scope (Later)
- Multi-branch advanced inventory transfer
- Advanced BI forecasting models
- Tax engine for multiple tax regimes

## 4) Roles and Permissions

### Super Admin
- Full access to all modules and all user accounts
- Can create/edit/deactivate all users and roles
- Can view and edit system configuration and audit logs

### Admin
- Full access to business modules (inventory, invoices, payments, expenses, reports)
- Can manage non-Super-Admin users
- Cannot view, edit, deactivate, or reset Super Admin account/profile/credentials

### Accountant
- Access to accounting modules only:
  - Sales and purchase invoices
  - Payments and collections
  - Expenses
  - Ledger and accounting reports
  - Debt follow-up
- No access to user-role administration
- No access to security/system settings

## 5) Domain Model (High Level)

### Core Entities
- `users` (id, shop_id, role, name, phone, email, is_active, created_at)
- `customers` (id, shop_id, name, phone, address, opening_balance, status)
- `suppliers` (id, shop_id, name, phone, address, opening_balance, status)
- `products` (id, shop_id, name, sku, quantity_mode, piece_qty, gram_qty, pricing fields, min_threshold)
- `transactions` (id, shop_id, type, party_type, party_id, totals, payment_mode, paid_amount, due_amount, due_date, currency_code, status)
- `transaction_lines` (id, transaction_id, product_id, quantity_mode, qty_piece, qty_grams, unit_price, line_total)
- `payments` (id, transaction_id, direction, amount, currency_code, method, paid_at, notes)
- `expenses` (id, shop_id, category_id, amount, currency_code, payment_mode, paid_amount, due_amount, due_date, supplier_id_optional, notes, receipt_url, status)
- `expense_categories` (id, shop_id, code, name, is_system_default)
- `ledger_entries` (id, shop_id, source_type, source_id, debit_account, credit_account, amount, currency_code, posted_at)
- `alerts` (id, shop_id, alert_type, source_id, due_date, days_overdue, severity, status, last_notified_at)
- `sync_queue` (id, entity_type, entity_id, operation, local_version, queued_at, retry_count, last_error)
- `audit_logs` (id, shop_id, actor_user_id, action, target_type, target_id, created_at)
- `user_preferences` (id, user_id, language_code, layout_direction, theme_mode, number_style, currency_code, updated_at)

### Enumerations
- `role`: SUPER_ADMIN | ADMIN | ACCOUNTANT
- `transaction_type`: SALE | PURCHASE
- `party_type`: CUSTOMER | SUPPLIER
- `quantity_mode`: PIECE | GRAM
- `payment_mode`: FULL | PARTIAL | CREDIT
- `record_status`: ACTIVE | VOID | CLOSED
- `sync_state`: LOCAL_ONLY | SYNCED | CONFLICT
- `theme_mode`: LIGHT | DARK | SYSTEM

## 6) Business Rules

### Quantity and Inventory
- If `quantity_mode = GRAM`, quantity must be integer grams only.
- If `quantity_mode = PIECE`, quantity must be integer pieces only.
- UI input type and validation must switch automatically based on selected product mode.

### Payment and Due Logic (Sales/Purchases)
- Full payment:
  - `paid_amount = net_total`
  - `due_amount = 0`
  - Status = settled
- Partial payment:
  - `0 < paid_amount < net_total`
  - `due_amount = net_total - paid_amount`
  - `due_date` required
  - Status = partially settled
- Credit:
  - `paid_amount = 0` or optional upfront down payment
  - `due_amount > 0`
  - `due_date` required
  - Status = credit/open

### Expenses
- Default categories include:
  - Electricity
  - Salaries
  - Transportation
  - Other
- Expense payment supports FULL, PARTIAL, CREDIT like invoices.
- Unpaid/partially paid expenses create payable obligations and overdue alerts.

### Role Guardrails
- Any operation targeting Super Admin user profile is denied for Admin.
- Accountant cannot create/edit users or permissions.

### Localization, Theme, and Currency
- All user-facing text must be Arabic.
- All app screens and components must render in RTL direction by default.
- Light and dark themes must be supported in all screens with no broken contrast.
- Theme preference options:
  - System default
  - Light
  - Dark
- Currency standard for this app is `ILS` with shekel symbol `₪`.
- All monetary fields (invoices, expenses, reports, dashboards, alerts) must use shekel formatting consistently.

## 7) Main User Flows

### A) Create New Sale or Purchase
1. Select type: Sale or Purchase
2. Select customer/supplier
3. Add product lines (piece or gram by product mode)
4. Compute totals (subtotal, discount, tax, net)
5. Select payment mode: full/partial/credit
6. Save transaction and auto-post ledger entries
7. If due exists, create receivable/payable item and alert schedule

### B) Record Expense
1. Select category (electricity/salaries/transportation/other)
2. Enter amount, date, note, receipt image optional
3. Select payment mode
4. If due exists, create payable item and reminder schedule
5. Reflect in dashboard and expense reports immediately

### C) Debt Follow-up
1. Alert center lists:
  - Customer overdue collections
  - Supplier overdue payments
2. Quick action from alert:
  - Record payment
  - Reschedule due date
  - Contact shortcut

## 8) Dashboard (More Lively)

Use current navy-orange design language and make it more dynamic:
- Top pulse strip:
  - Today sales
  - Today collections
  - Today expenses
  - Net cash movement
- KPI cards with subtle staggered entry animation
- Weekly trend mini-chart
- Alert center priority stack:
  - Overdue customer debts
  - Overdue supplier payments
  - Low stock warnings
- Quick actions:
  - New Sale
  - New Purchase
  - Record Expense
  - Collect/Pay
- All card titles, actions, labels, and alerts are Arabic and RTL.
- Dark/light versions of the dashboard must preserve readability and visual hierarchy.

## 9) Offline-First + Cloud Sync Architecture

### Local Storage
- Android Room is the source of truth for runtime UX.
- Every create/update action is written locally first.
- Each write is queued in `sync_queue`.

### Sync Engine
- WorkManager handles background sync jobs.
- Trigger conditions:
  - Network becomes available
  - Periodic sync window
  - Manual pull-to-sync
- Sync stages:
  1. Push local pending writes
  2. Pull cloud deltas since last checkpoint
  3. Resolve conflicts
  4. Mark records synced and update checkpoint

### Conflict Policy
- Financial documents: append-only correction via reversal entries.
- Master/reference data (names/phone/notes): last-write-wins with audit trail.
- Any unresolved conflict flagged in UI for manual review.

## 10) New Device Install Behavior (Important Requirement)

When the app is installed on a second device:
1. User logs in with valid tenant account
2. App checks local database state
3. If local DB is empty:
  - Run automatic full cloud bootstrap pull
  - Build local Room DB from cloud snapshot
  - Pull cloud user preferences (theme mode, currency, language direction)
4. After bootstrap:
  - Activate normal incremental sync
5. User sees latest synchronized data automatically without manual import

This behavior also applies to any fresh install/reinstall on a new phone.

## 11) Notifications and Alerts

### Local In-App Alerts
- Due in 3 days
- Due tomorrow
- Overdue today
- Escalation at 7, 15, 30 days overdue

### Push Notifications (when enabled)
- Overdue receivable alert
- Overdue payable alert
- Daily summary reminder for open balances

## 12) Security and Compliance Baseline

- Role checks on both client and backend
- Tenant isolation by `shop_id`
- JWT-based auth and refresh
- Encrypted local DB recommended for production
- Full audit log for sensitive operations

## 13) Technical Stack Recommendation

- Android: Kotlin + Jetpack Compose + Room + WorkManager
- Backend (recommended): Supabase (Auth + Postgres + Storage + RLS)
- Optional alternative: Firebase stack

Implementation notes:
- Compose Material 3 with explicit RTL support and Arabic typography handling
- Centralized theme system for light/dark with persistent user preference
- Centralized currency formatter service fixed to `ILS` + `₪`

Supabase is preferred for SQL clarity, strong relational modeling, and row-level security.

## 14) QA and Acceptance Criteria (v1)

- User can create sale and purchase with FULL/PARTIAL/CREDIT payment modes.
- Gram products accept grams only.
- Expense module supports electricity, salaries, transportation, other.
- Overdue alerts appear correctly for customer and supplier obligations.
- Admin cannot view/edit Super Admin account details.
- Accountant cannot access user/role management.
- App works offline and preserves all writes locally.
- On reconnect, pending writes sync automatically to cloud.
- On new device install/login, app auto-pulls existing cloud data.
- All screens are Arabic-first and render correctly in RTL.
- App supports both light and dark mode consistently.
- All money values are displayed with shekel symbol `₪` and `ILS` formatting.

## 15) Delivery Phases

### Phase P0
- Auth + roles
- Products/customers/suppliers
- Sales/purchase + payment modes
- Expense module
- Debt alerts
- Offline-first sync + new-device bootstrap pull

### Phase P1
- Enhanced dashboard visuals and trend analytics
- Richer reports (expense by category, aging buckets)

### Phase P2
- Advanced forecasting and cash-flow prediction
- Multi-branch extensions

## 16) Risks and Mitigations

- Risk: Sync conflicts on concurrent edits
  - Mitigation: append-only accounting records + conflict queue UI
- Risk: Permission bypass on client
  - Mitigation: enforce role rules in backend with RLS/policies
- Risk: Poor offline recovery on low-end devices
  - Mitigation: checkpointed sync, retry policy, and DB compaction jobs
