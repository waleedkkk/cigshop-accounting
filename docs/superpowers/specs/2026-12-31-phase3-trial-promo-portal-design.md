# Phase 3 Design: Automated 14-Day Pro Trial, Promo Code Redemption, Plan Caps & Merchant Web Portal

## Goals
1. **Automated 14-Day Pro Trial**
   - Update `supabase/functions/auth-register/index.ts` to grant every newly registered shop owner a 14-day Pro trial: `plan = 'pro'`, `status = 'active'`, `payment_method = 'trial'`, `start_date = today (yyyy-MM-dd)`, `end_date = today + 14 days (yyyy-MM-dd)`, `notes = 'فترة تجريبية مجانية (14 يوماً)'`.
   - When any `pro` or `business` subscription passes its `end_date`, the pure JVM `SubscriptionCalculator` reports `isExpired = true`, `effectivePlan = "free"`, and `daysRemaining = 0` without locking the merchant out of their existing data.

2. **Server-Side Promo Code Redemption (`redeem-promo-code` Edge Function)**
   - Extend `public.promo_codes` with:
     - `grant_plan text` (`NULL` | `'pro'` | `'business'` — when non-null, redeeming upgrades/extends the tenant's subscription immediately).
     - `duration_days integer not null default 30` (used when `grant_plan` is set).
   - Add `public.promo_redemptions` table (`promo_code_id`, `owner_uid`, `owner_phone`, `code`, `granted_plan`, `duration_days`, `redeemed_at`) with composite uniqueness `(promo_code_id, owner_uid)` so each shop can redeem a given promo code once. RLS enabled, `REVOKE ALL FROM anon`, owner read / admin read only (mutations happen exclusively via service role in the Edge Function).
   - Deploy `supabase/functions/redeem-promo-code/index.ts` (`verify_jwt: true`) which:
     - Authenticates the caller via Supabase JWT (`owner_uid` / `tenant_uid` / `owner_phone` from `app_metadata` — rejects non-owner staff from altering the shop subscription).
     - Validates code existence, `is_active = true`, `valid_until`, `used_count < max_uses`, and no prior redemption for this shop.
     - Atomically increments `used_count`, logs a row in `promo_redemptions`, and if `grant_plan` is set, upgrades/extends the shop's subscription row (`end_date` extends from max of `today` or current active `end_date`).
     - If `grant_plan` is null, returns `{ valid: true, mode: "discount", discount_percent, applicable_plans }`.
   - Update `admin-dashboard/src/pages/PromoCodesPage.jsx` so admins can create both **discount codes** and **direct upgrade/extension codes** (`grant_plan` + `duration_days`).

3. **Enforced Plan Caps (`SubscriptionCalculator` + `SubscriptionManager`)**
   - Pure JVM `SubscriptionCalculator` supporting both `dd/MM/yyyy` and `yyyy-MM-dd` date formats (fixing the existing ISO date parsing bug on `cig4`).
   - Enforce dynamic limits from `platform_settings` (`limits`) across `free`, `pro`, and `business` (`-1` = unlimited).
   - Add `isTrial`, `daysRemaining`, `effectivePlan`, `canAddProduct`, `canAddTransaction`, `canAddUser`, `canSync`, `productLimit`, `txMonthlyLimit`, `userLimit` with full backward compatibility.
   - Surface trial/expiry countdown, usage bars (products, monthly transactions, users), and direct promo redemption button inside `SettingsScreen.kt` (plus an optional compact trial banner on `DashboardScreen.kt` when `daysRemaining <= 5` or expired).

4. **Merchant Web Portal (`/portal`)**
   - Built directly inside `admin-dashboard/` as a dedicated route tree (`/portal/login`, `/portal`, `/portal/transactions`, `/portal/inventory`, `/portal/parties`, `/portal/checks`, `/portal/shifts`, `/portal/subscription`) so it deploys in the same Vite bundle with zero extra infrastructure.
   - Merchants sign in with phone + password via the existing `auth-login` Edge Function (setting a real Supabase Auth session with tenant JWT claims, so all reads are strictly isolated by existing `cig4` RLS policies).
   - Includes a clean RTL portal layout, KPI dashboard, transactions list with printable invoice modal, inventory + stock adjustments view, customer/supplier debts, checks portfolio, shifts Z-Reports, and subscription/promo redemption page.

## Multi-Tenant Security & Data Integrity
- Apply migration strictly to Supabase project `cig4` (`fazkschktvqzvcvgtmrw`).
- Never touch `cig4abufawzy` (`bugysywwjsmamcdreswb`).
- Preserve `0598096294` test shop data (`215` transactions, `33` products) untouched.
- Never hardcode Supabase URLs or keys in source files.
