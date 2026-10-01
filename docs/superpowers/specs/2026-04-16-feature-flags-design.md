# Feature Flags System — Design Spec

> نظام التحكم بالميزات عن بُعد من لوحة التحكم

## Overview

A remote feature flag system that allows the admin to enable, disable, or hide any app feature — per plan or per individual subscriber. The app fetches these flags at startup and every sync cycle (≤5 min), and immediately applies them to the UI.

**Three-layer priority system:**

```
Layer 1: Global defaults (all features enabled)
   ↓ overridden by
Layer 2: Plan-level config (free/pro/business)
   ↓ overridden by
Layer 3: Subscriber-level overrides (individual)
```

## Feature Registry

18 toggleable features:

| Key | Label (AR) | Default | Description |
|-----|-----------|---------|-------------|
| `barcode_scanner` | ماسح الباركود | enabled | ML Kit camera barcode scanning |
| `barcode_generator` | مولّد الباركود | enabled | Generate QR/barcodes for products |
| `support` | الدعم الفني | enabled | Support ticket screen |
| `deliveries` | التوصيل | enabled | Delivery tracking screen + FAB |
| `reports` | التقارير | enabled | Reports/analytics screen |
| `invoices` | الفواتير | enabled | Invoice print/export |
| `expenses` | المصروفات | enabled | Expenses screen + FAB |
| `recurring_expenses` | المصروفات المتكررة | enabled | Auto-generated recurring expenses |
| `cloud_sync` | المزامنة السحابية | enabled | Push/pull data to Supabase |
| `multi_user` | تعدد المستخدمين | enabled | Add team members |
| `notifications` | الإشعارات | enabled | WhatsApp/SMS/push reminders |
| `tax_system` | نظام الضرائب | enabled | Tax calculations on transactions |
| `pin_lock` | القفل بالرقم السري | enabled | PIN lock screen |
| `biometric_lock` | القفل البيومتري | enabled | Fingerprint/face unlock |
| `product_images` | صور المنتجات | enabled | Show images in product list |
| `search` | البحث | enabled | Global search screen |
| `fab_actions` | الأزرار السريعة | enabled | Floating action button |
| `themes` | تخصيص المظهر | enabled | Color scheme customization |

## Feature States

Each feature can be in one of three states:

| State | Behavior in App |
|-------|----------------|
| `enabled` | Feature works normally |
| `hidden` | Feature completely invisible (nav item, FAB action, button removed) |
| `disabled` | Feature visible but grayed out; tapping shows message: "هذه الميزة غير متاحة في خطتك الحالية" |

## Data Model (Supabase)

Uses existing `platform_settings` table with two keys:

### Row 1: `feature_flags_plans`

Stores per-plan feature configuration:

```json
{
  "free": {
    "cloud_sync": "disabled",
    "multi_user": "disabled",
    "recurring_expenses": "hidden",
    "barcode_generator": "disabled"
  },
  "pro": {},
  "business": {}
}
```

**Omitted features = `enabled`** (defaults). Only store overrides.

### Row 2: `feature_flags_overrides`

Stores per-subscriber overrides (keyed by phone):

```json
{
  "0598096294": {
    "cloud_sync": "enabled",
    "reports": "hidden"
  },
  "0599999999": {
    "support": "disabled"
  }
}
```

**Omitted features = use plan default.** Only store overrides.

### Resolution Logic

```
function resolveFeatureState(featureKey, userPhone, userPlan):
  if overrides[userPhone][featureKey] exists:
    return overrides[userPhone][featureKey]  // subscriber override wins
  if planFlags[userPlan][featureKey] exists:
    return planFlags[userPlan][featureKey]    // plan config wins
  return "enabled"                            // global default
```

## Android App Changes

### New: `FeatureFlagManager.kt`

Singleton object in `core/subscription/` package:

```
FeatureFlagManager {
  // State
  - planFlags: Map<String, Map<String, String>>    // plan → feature → state
  - overrides: Map<String, Map<String, String>>     // phone → feature → state
  - resolvedFlags: Map<String, String>              // feature → final state

  // Public API
  + fetchFlags()                    // Fetch from platform_settings
  + resolve(phone, plan)            // Apply priority logic
  + isEnabled(key): Boolean         // state == "enabled"
  + isHidden(key): Boolean          // state == "hidden"
  + isDisabled(key): Boolean        // state == "disabled"
  + getState(key): String           // "enabled" | "hidden" | "disabled"
}
```

### Fetch timing:
1. `MainActivity.onCreate()` — after `fetchPlatformLimits()`, call `FeatureFlagManager.fetchFlags()` then `resolve(phone, plan)`
2. `CloudSyncManager.sync()` — after subscription refresh, call `fetchFlags()` + `resolve()`

### Integration points in app:

**Navigation items (AppNavigation.kt):**
```kotlin
// Before rendering each bottom nav / drawer item:
if (FeatureFlagManager.isHidden("deliveries")) → don't show nav item
if (FeatureFlagManager.isDisabled("deliveries")) → show grayed out, onClick shows dialog
```

**FAB actions:**
```kotlin
// Filter FAB action list through FeatureFlagManager
fabActions.filter { !FeatureFlagManager.isHidden(it.featureKey) }
```

**Feature screens:**
```kotlin
// At top of each screen composable:
if (FeatureFlagManager.isHidden("reports")) return  // empty
if (FeatureFlagManager.isDisabled("reports")) {
  DisabledFeatureMessage("التقارير غير متاحة في خطتك الحالية")
  return
}
// ... normal screen content
```

**Barcode scanner:**
```kotlin
// In InventoryScreen, before showing scan button:
if (!FeatureFlagManager.isHidden("barcode_scanner")) { /* show button */ }
```

### Disabled Feature UI

A reusable composable:

```kotlin
@Composable
fun DisabledFeatureOverlay(message: String) {
  // Centered card with lock icon + message + "ترقية الخطة" button
}
```

## Admin Dashboard Changes

### New Page: `FeatureFlagsPage.jsx`

Route: `/feature-flags`
Sidebar: add to management section with icon 🎛️ and label "التحكم بالميزات"

#### Section 1: Per-Plan Configuration

A grid/table showing:
- Rows: 18 features (Arabic labels)
- Columns: 3 plans (مجانية / احترافية / أعمال)
- Each cell: dropdown with 3 options (مفعّل / معطّل / مخفي)
- Color coding: green=enabled, yellow=disabled, red=hidden

Save button updates `platform_settings` key `feature_flags_plans`.

#### Section 2: Subscriber Overrides

1. Search box: type phone number or name
2. Shows subscriber's current plan + resolved feature states
3. Toggle switches for each feature: "استخدام إعداد الخطة" (default) vs custom override
4. When custom: choose enabled/disabled/hidden
5. Save updates `platform_settings` key `feature_flags_overrides`

#### Visual Preview

Each feature row shows resolved state for selected subscriber:
- ✅ مفعّل (from: الخطة / تخصيص)
- ⚠️ معطّل (from: الخطة / تخصيص)
- 🚫 مخفي (from: الخطة / تخصيص)

### New Hook: `useFeatureFlags.js`

```javascript
function useFeatureFlags() {
  // Fetches feature_flags_plans + feature_flags_overrides from platform_settings
  // Returns: { planFlags, overrides, loading, updatePlanFlags, updateOverrides }
}
```

### Sidebar + App.jsx Changes

- Add `/feature-flags` route to App.jsx
- Add 🎛️ التحكم بالميزات to Sidebar managementItems

## Data Flow Summary

```
Admin Dashboard                    Supabase                         Android App
──────────────                    ─────────                        ───────────
FeatureFlagsPage                  platform_settings                FeatureFlagManager
  │                                    │                                │
  ├─ Save plan config ──────────► feature_flags_plans             ◄── fetchFlags()
  │                                    │                                │
  ├─ Save subscriber override ──► feature_flags_overrides         ◄── fetchFlags()
  │                                    │                                │
  │                                    └──────────────────────────► resolve(phone, plan)
  │                                                                     │
  │                                                                     ├─► isEnabled("support")
  │                                                                     ├─► isHidden("barcode")
  │                                                                     └─► isDisabled("reports")
```

## Non-Goals (Out of Scope)

- Real-time push (Supabase Realtime) for instant flag changes — polling at sync interval is sufficient
- A/B testing or percentage rollouts
- Feature usage analytics
- Per-user (team member) flags — only per-subscriber (account owner)
- Feature flag scheduling (enable at future date)
