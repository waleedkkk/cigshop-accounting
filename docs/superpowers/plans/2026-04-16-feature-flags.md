# Feature Flags System — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Allow admin to remotely enable, disable, or hide any app feature — per plan or per individual subscriber — from the admin dashboard.

**Architecture:** Two data rows in `platform_settings` table (plan flags + subscriber overrides). Android `FeatureFlagManager` singleton fetches on startup + each sync. Admin dashboard gets a new `FeatureFlagsPage` with plan grid + subscriber override editor. Three-layer priority: global default → plan → subscriber override.

**Tech Stack:** Kotlin (Jetpack Compose), React 18, Supabase JS, existing `platform_settings` table

---

## File Map

| File | Action | Responsibility |
|------|--------|---------------|
| `app/.../core/subscription/FeatureFlagManager.kt` | Create | Singleton: fetch, resolve, query feature states |
| `app/.../ui/components/DisabledFeatureOverlay.kt` | Create | Reusable "feature unavailable" composable |
| `app/.../MainActivity.kt` | Modify | Call fetchFlags on startup |
| `app/.../core/sync/CloudSyncManager.kt` | Modify | Call fetchFlags on each sync |
| `app/.../ui/navigation/AppNavigation.kt` | Modify | Filter nav items + FAB actions by flags |
| `admin-dashboard/src/hooks/useFeatureFlags.js` | Create | Hook to read/write feature flag settings |
| `admin-dashboard/src/pages/FeatureFlagsPage.jsx` | Create | Full admin page for managing flags |
| `admin-dashboard/src/components/Sidebar.jsx` | Modify | Add nav link |
| `admin-dashboard/src/App.jsx` | Modify | Add route |

Base path for Android: `app/src/main/java/com/cigshop/accounting`

---

### Task 1: Create FeatureFlagManager.kt (Android)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/subscription/FeatureFlagManager.kt`

- [ ] **Step 1: Create FeatureFlagManager.kt**

```kotlin
package com.cigshop.accounting.core.subscription

import android.util.Log
import com.cigshop.accounting.core.network.SupabaseClient
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object FeatureFlagManager {

    private val TAG = "FeatureFlags"

    // All known feature keys
    val ALL_FEATURES = listOf(
        "barcode_scanner", "barcode_generator", "support", "deliveries",
        "reports", "invoices", "expenses", "recurring_expenses",
        "cloud_sync", "multi_user", "notifications", "tax_system",
        "pin_lock", "biometric_lock", "product_images", "search",
        "fab_actions", "themes"
    )

    // Three possible states
    const val ENABLED = "enabled"
    const val HIDDEN = "hidden"
    const val DISABLED = "disabled"

    // Raw data from server
    private var planFlags: Map<String, Map<String, String>> = emptyMap()
    private var overrides: Map<String, Map<String, String>> = emptyMap()

    // Resolved flags for current user
    private var resolved: Map<String, String> = emptyMap()

    /**
     * Fetch feature flags from platform_settings table.
     * Call after SubscriptionManager has loaded.
     */
    suspend fun fetchFlags() {
        try {
            val rows = SupabaseClient.fetchRows("platform_settings", emptyMap())
            val gson = Gson()
            val mapType = object : TypeToken<Map<String, Map<String, String>>>() {}.type

            for (row in rows) {
                val key = (row["key"] as? String) ?: continue
                val value = row["value"]
                val jsonStr = when (value) {
                    is String -> value
                    else -> gson.toJson(value)
                }
                when (key) {
                    "feature_flags_plans" -> {
                        planFlags = try { gson.fromJson(jsonStr, mapType) } catch (e: Exception) { emptyMap() }
                    }
                    "feature_flags_overrides" -> {
                        overrides = try { gson.fromJson(jsonStr, mapType) } catch (e: Exception) { emptyMap() }
                    }
                }
            }
            Log.d(TAG, "Loaded plan flags for ${planFlags.size} plans, overrides for ${overrides.size} subscribers")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch feature flags", e)
        }

        // Resolve for current user
        val phone = SubscriptionManager.current.userPhone
        val plan = SubscriptionManager.current.plan
        resolve(phone, plan)
    }

    /**
     * Resolve feature states for a specific user.
     * Priority: subscriber override > plan config > "enabled"
     */
    fun resolve(phone: String, plan: String) {
        val result = mutableMapOf<String, String>()
        val planConfig = planFlags[plan] ?: emptyMap()
        val userOverrides = overrides[phone] ?: emptyMap()

        for (feature in ALL_FEATURES) {
            result[feature] = when {
                userOverrides.containsKey(feature) -> userOverrides[feature]!!
                planConfig.containsKey(feature) -> planConfig[feature]!!
                else -> ENABLED
            }
        }
        resolved = result
        Log.d(TAG, "Resolved flags for $phone (plan=$plan): ${result.filter { it.value != ENABLED }}")
    }

    fun getState(key: String): String = resolved[key] ?: ENABLED
    fun isEnabled(key: String): Boolean = getState(key) == ENABLED
    fun isHidden(key: String): Boolean = getState(key) == HIDDEN
    fun isDisabled(key: String): Boolean = getState(key) == DISABLED
}
```

- [ ] **Step 2: Build Android app**

```bash
cd c:\test2\cig4 && .\gradlew assembleDebug -q 2>&1 | Select-String -Pattern "BUILD|error|FAIL"
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/subscription/FeatureFlagManager.kt
git commit -m "feat: add FeatureFlagManager for remote feature control"
```

---

### Task 2: Create DisabledFeatureOverlay composable (Android)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/components/DisabledFeatureOverlay.kt`

- [ ] **Step 1: Create DisabledFeatureOverlay.kt**

```kotlin
package com.cigshop.accounting.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DisabledFeatureOverlay(
    featureName: String,
    message: String = "هذه الميزة غير متاحة في خطتك الحالية"
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(32.dp)
                .widthIn(max = 340.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = featureName,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 18.sp
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
```

- [ ] **Step 2: Build**

```bash
cd c:\test2\cig4 && .\gradlew assembleDebug -q 2>&1 | Select-String -Pattern "BUILD|error|FAIL"
```

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/components/DisabledFeatureOverlay.kt
git commit -m "feat: add DisabledFeatureOverlay composable"
```

---

### Task 3: Integrate FeatureFlagManager into startup + sync (Android)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/sync/CloudSyncManager.kt`

- [ ] **Step 1: Add fetchFlags to MainActivity after line 78**

In `MainActivity.kt`, inside the existing `lifecycleScope.launch` block (line 77-79), add the FeatureFlagManager call after `fetchPlatformLimits()`:

Find:
```kotlin
        lifecycleScope.launch {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchPlatformLimits()
        }
```

Replace with:
```kotlin
        lifecycleScope.launch {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchPlatformLimits()
            com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()
        }
```

- [ ] **Step 2: Add fetchFlags to CloudSyncManager after subscription refresh**

In `CloudSyncManager.kt`, after line 38 where `SubscriptionManager.fetchFromCloud(op)` is called, add:

Find:
```kotlin
        if (op.isNotBlank()) {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchFromCloud(op)
        }
```

Replace with:
```kotlin
        if (op.isNotBlank()) {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchFromCloud(op)
            com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()
        }
```

- [ ] **Step 3: Build**

```bash
cd c:\test2\cig4 && .\gradlew assembleDebug -q 2>&1 | Select-String -Pattern "BUILD|error|FAIL"
```

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/MainActivity.kt app/src/main/java/com/cigshop/accounting/core/sync/CloudSyncManager.kt
git commit -m "feat: fetch feature flags on startup and each sync"
```

---

### Task 4: Apply feature flags to AppNavigation (Android)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`

This is the most complex task. Three integration points:

- [ ] **Step 1: Add import at top of AppNavigation.kt**

Add after existing imports:
```kotlin
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.ui.components.DisabledFeatureOverlay
```

- [ ] **Step 2: Map bottom nav items to feature keys**

The bottom nav items at lines 84-90 are core features (Dashboard, Transactions, Expenses, Parties, Inventory). These should NOT be hidden/disabled — they are essential. Skip this.

- [ ] **Step 3: Filter FAB actions by feature flags**

At lines 220-228, after `allFabActions` is defined, modify the `visibleActions` filter to also check feature flags:

Find:
```kotlin
            val visibleActions = allFabActions.filter { it.id in fabActionIds }
```

Replace with:
```kotlin
            val fabFeatureMap = mapOf(
                "expense" to "expenses",
                "delivery" to "deliveries",
            )
            val visibleActions = allFabActions.filter { action ->
                action.id in fabActionIds &&
                !FeatureFlagManager.isHidden(fabFeatureMap[action.id] ?: "fab_actions")
            }
```

- [ ] **Step 4: Add feature flag checks to NavHost screen routes**

For each feature-gated screen in the NavHost, wrap the screen composable with a check. The implementer should read the current NavHost (lines 343-537) and add checks for these routes:

**For Screen.Reports.route (line 517):**
Find the composable block for Reports route and wrap it:
```kotlin
composable(Screen.Reports.route) {
    when {
        FeatureFlagManager.isHidden("reports") -> {}
        FeatureFlagManager.isDisabled("reports") -> DisabledFeatureOverlay("التقارير")
        else -> ReportsScreen(navController)
    }
}
```

**For Screen.Deliveries.route (line 518):**
```kotlin
composable(Screen.Deliveries.route) {
    when {
        FeatureFlagManager.isHidden("deliveries") -> {}
        FeatureFlagManager.isDisabled("deliveries") -> DisabledFeatureOverlay("التوصيلات")
        else -> DeliveriesScreen(navController)
    }
}
```

**For Screen.Support.route (line 532):**
```kotlin
composable(Screen.Support.route) {
    when {
        FeatureFlagManager.isHidden("support") -> {}
        FeatureFlagManager.isDisabled("support") -> DisabledFeatureOverlay("الدعم الفني")
        else -> SupportScreen(navController)
    }
}
```

**For Screen.Search.route (line 512):**
```kotlin
composable(Screen.Search.route) {
    when {
        FeatureFlagManager.isHidden("search") -> {}
        FeatureFlagManager.isDisabled("search") -> DisabledFeatureOverlay("البحث")
        else -> SearchScreen(navController)
    }
}
```

**For invoice route (line 478):**
```kotlin
// Inside the existing composable for invoice route:
composable("invoice?txId={txId}", ...) { backStackEntry ->
    val txId = backStackEntry.arguments?.getString("txId") ?: ""
    when {
        FeatureFlagManager.isHidden("invoices") -> {}
        FeatureFlagManager.isDisabled("invoices") -> DisabledFeatureOverlay("الفواتير")
        else -> InvoiceScreen(txId, navController)
    }
}
```

**Note:** The implementer should read the actual composable signatures from the NavHost to match parameter patterns exactly. The above is the pattern to follow — adapt parameter destructuring to match what's already there.

- [ ] **Step 5: Build**

```bash
cd c:\test2\cig4 && .\gradlew assembleDebug -q 2>&1 | Select-String -Pattern "BUILD|error|FAIL"
```

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt
git commit -m "feat: apply feature flags to navigation and FAB actions"
```

---

### Task 5: Create useFeatureFlags hook (Dashboard)

**Files:**
- Create: `admin-dashboard/src/hooks/useFeatureFlags.js`

- [ ] **Step 1: Create useFeatureFlags.js**

```javascript
import { useState, useEffect, useCallback } from 'react'
import { supabase } from '../supabaseClient'

const FEATURE_LIST = [
  { key: 'barcode_scanner', label: 'ماسح الباركود', icon: '📷' },
  { key: 'barcode_generator', label: 'مولّد الباركود', icon: '🏷️' },
  { key: 'support', label: 'الدعم الفني', icon: '💬' },
  { key: 'deliveries', label: 'التوصيل', icon: '🚚' },
  { key: 'reports', label: 'التقارير', icon: '📊' },
  { key: 'invoices', label: 'الفواتير', icon: '📄' },
  { key: 'expenses', label: 'المصروفات', icon: '💰' },
  { key: 'recurring_expenses', label: 'المصروفات المتكررة', icon: '🔁' },
  { key: 'cloud_sync', label: 'المزامنة السحابية', icon: '☁️' },
  { key: 'multi_user', label: 'تعدد المستخدمين', icon: '👥' },
  { key: 'notifications', label: 'الإشعارات', icon: '🔔' },
  { key: 'tax_system', label: 'نظام الضرائب', icon: '🧾' },
  { key: 'pin_lock', label: 'القفل بالرقم السري', icon: '🔐' },
  { key: 'biometric_lock', label: 'القفل البيومتري', icon: '👆' },
  { key: 'product_images', label: 'صور المنتجات', icon: '📸' },
  { key: 'search', label: 'البحث', icon: '🔍' },
  { key: 'fab_actions', label: 'الأزرار السريعة', icon: '➕' },
  { key: 'themes', label: 'تخصيص المظهر', icon: '🎨' },
]

const STATES = [
  { value: 'enabled', label: 'مفعّل', color: '#4caf50' },
  { value: 'disabled', label: 'معطّل', color: '#ff9800' },
  { value: 'hidden', label: 'مخفي', color: '#f44336' },
]

const PLANS = ['free', 'pro', 'business']
const PLAN_LABELS = { free: 'مجانية', pro: 'احترافية', business: 'أعمال' }

export { FEATURE_LIST, STATES, PLANS, PLAN_LABELS }

export function useFeatureFlags() {
  const [planFlags, setPlanFlags] = useState({})
  const [overrides, setOverrides] = useState({})
  const [loading, setLoading] = useState(true)

  const fetchAll = useCallback(async () => {
    setLoading(true)
    const { data, error } = await supabase
      .from('platform_settings')
      .select('*')
      .in('key', ['feature_flags_plans', 'feature_flags_overrides'])

    if (!error && data) {
      data.forEach(row => {
        const val = typeof row.value === 'string' ? JSON.parse(row.value) : row.value
        if (row.key === 'feature_flags_plans') setPlanFlags(val || {})
        if (row.key === 'feature_flags_overrides') setOverrides(val || {})
      })
    }
    setLoading(false)
  }, [])

  useEffect(() => { fetchAll() }, [fetchAll])

  const updatePlanFlags = async (newFlags) => {
    setPlanFlags(newFlags)
    await supabase.from('platform_settings').upsert({
      key: 'feature_flags_plans',
      value: newFlags,
      updated_at: new Date().toISOString(),
    })
  }

  const updateOverrides = async (newOverrides) => {
    setOverrides(newOverrides)
    await supabase.from('platform_settings').upsert({
      key: 'feature_flags_overrides',
      value: newOverrides,
      updated_at: new Date().toISOString(),
    })
  }

  const getPlanState = (plan, featureKey) => {
    return planFlags[plan]?.[featureKey] || 'enabled'
  }

  const getOverrideState = (phone, featureKey) => {
    return overrides[phone]?.[featureKey] || null
  }

  const getResolvedState = (phone, plan, featureKey) => {
    const override = getOverrideState(phone, featureKey)
    if (override) return { state: override, source: 'تخصيص' }
    const planState = getPlanState(plan, featureKey)
    return { state: planState, source: planState === 'enabled' ? 'افتراضي' : 'الخطة' }
  }

  return {
    planFlags, overrides, loading,
    updatePlanFlags, updateOverrides,
    getPlanState, getOverrideState, getResolvedState,
    refetch: fetchAll,
  }
}
```

- [ ] **Step 2: Build dashboard**

```bash
cd c:\test2\cig4\admin-dashboard && npm run build
```

- [ ] **Step 3: Commit**

```bash
git add admin-dashboard/src/hooks/useFeatureFlags.js
git commit -m "feat: add useFeatureFlags hook"
```

---

### Task 6: Create FeatureFlagsPage (Dashboard)

**Files:**
- Create: `admin-dashboard/src/pages/FeatureFlagsPage.jsx`

- [ ] **Step 1: Create FeatureFlagsPage.jsx**

```jsx
import { useState, useMemo } from 'react'
import { useFeatureFlags, FEATURE_LIST, STATES, PLANS, PLAN_LABELS } from '../hooks/useFeatureFlags'
import { useSubscriptions } from '../hooks/useSubscriptions'
import StatusMessage from '../components/StatusMessage'

const stateColors = { enabled: '#e8f5e9', disabled: '#fff3e0', hidden: '#fce4ec' }
const stateTextColors = { enabled: '#2e7d32', disabled: '#e65100', hidden: '#c62828' }
const stateLabels = { enabled: 'مفعّل', disabled: 'معطّل', hidden: 'مخفي' }
const stateIcons = { enabled: '✅', disabled: '⚠️', hidden: '🚫' }

export default function FeatureFlagsPage() {
  const { planFlags, overrides, loading, updatePlanFlags, updateOverrides, getResolvedState } = useFeatureFlags()
  const { subscriptions } = useSubscriptions()
  const [msg, setMsg] = useState(null)
  const [saving, setSaving] = useState(false)
  const [selectedPhone, setSelectedPhone] = useState('')
  const [searchSub, setSearchSub] = useState('')

  // === PLAN GRID ===
  const handlePlanChange = async (plan, featureKey, newState) => {
    setSaving(true)
    const updated = { ...planFlags }
    if (!updated[plan]) updated[plan] = {}
    if (newState === 'enabled') {
      delete updated[plan][featureKey]
      if (Object.keys(updated[plan]).length === 0) delete updated[plan]
    } else {
      updated[plan][featureKey] = newState
    }
    await updatePlanFlags(updated)
    setMsg({ type: 'success', text: 'تم حفظ إعدادات الخطة' })
    setSaving(false)
  }

  // === SUBSCRIBER OVERRIDES ===
  const selectedSub = useMemo(() => {
    if (!selectedPhone) return null
    return subscriptions.find(s => s.user_phone === selectedPhone)
  }, [selectedPhone, subscriptions])

  const filteredSubs = useMemo(() => {
    if (!searchSub) return subscriptions.slice(0, 10)
    return subscriptions.filter(s =>
      s.user_phone?.includes(searchSub) || s.user_name?.includes(searchSub)
    ).slice(0, 10)
  }, [searchSub, subscriptions])

  const handleOverrideChange = async (phone, featureKey, newState) => {
    setSaving(true)
    const updated = { ...overrides }
    if (!updated[phone]) updated[phone] = {}
    if (newState === null) {
      delete updated[phone][featureKey]
      if (Object.keys(updated[phone]).length === 0) delete updated[phone]
    } else {
      updated[phone][featureKey] = newState
    }
    await updateOverrides(updated)
    setMsg({ type: 'success', text: `تم حفظ تخصيص ${phone}` })
    setSaving(false)
  }

  if (loading) return <p style={{ textAlign: 'center', padding: 60 }}>جاري التحميل...</p>

  return (
    <div>
      <h1 style={{ fontSize: 24, marginBottom: 24 }}>🎛️ التحكم بالميزات</h1>
      {msg && <StatusMessage type={msg.type} message={msg.text} onDismiss={() => setMsg(null)} />}

      {/* === القسم 1: إعدادات الخطط === */}
      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ fontSize: 18, marginBottom: 16 }}>📋 إعدادات حسب الخطة</h2>
        <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 16 }}>
          حدد حالة كل ميزة لكل خطة. الميزات المفعّلة تعمل بشكل طبيعي، المعطّلة تظهر مع رسالة، والمخفية تختفي تماماً.
        </p>
        <div style={{ overflowX: 'auto' }}>
          <table>
            <thead>
              <tr>
                <th style={{ minWidth: 180 }}>الميزة</th>
                {PLANS.map(p => <th key={p} style={{ textAlign: 'center', minWidth: 130 }}>{PLAN_LABELS[p]}</th>)}
              </tr>
            </thead>
            <tbody>
              {FEATURE_LIST.map(f => (
                <tr key={f.key}>
                  <td>
                    <span style={{ marginLeft: 6 }}>{f.icon}</span>
                    {f.label}
                  </td>
                  {PLANS.map(plan => {
                    const current = planFlags[plan]?.[f.key] || 'enabled'
                    return (
                      <td key={plan} style={{ textAlign: 'center' }}>
                        <select
                          value={current}
                          onChange={e => handlePlanChange(plan, f.key, e.target.value)}
                          disabled={saving}
                          style={{
                            padding: '4px 8px', borderRadius: 6, fontSize: 12, fontWeight: 600,
                            background: stateColors[current], color: stateTextColors[current],
                            border: '1px solid ' + stateTextColors[current] + '40',
                            cursor: 'pointer',
                          }}
                        >
                          {STATES.map(s => <option key={s.value} value={s.value}>{s.label}</option>)}
                        </select>
                      </td>
                    )
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* === القسم 2: تخصيص مشترك === */}
      <div className="card">
        <h2 style={{ fontSize: 18, marginBottom: 16 }}>👤 تخصيص مشترك معيّن</h2>
        <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 16 }}>
          اختر مشترك لتخصيص ميزاته بشكل فردي. التخصيص يتغلب على إعداد الخطة.
        </p>

        <div style={{ display: 'flex', gap: 12, marginBottom: 16, flexWrap: 'wrap' }}>
          <input
            type="text"
            placeholder="بحث بالهاتف أو الاسم..."
            value={searchSub}
            onChange={e => setSearchSub(e.target.value)}
            style={{ maxWidth: 280 }}
          />
        </div>

        {/* قائمة المشتركين */}
        {!selectedPhone && (
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 16 }}>
            {filteredSubs.map(s => (
              <button
                key={s.user_phone}
                className="btn-outline"
                style={{ fontSize: 12, padding: '6px 12px' }}
                onClick={() => { setSelectedPhone(s.user_phone); setSearchSub('') }}
              >
                {s.user_name || s.user_phone} — {PLAN_LABELS[s.plan] || s.plan}
              </button>
            ))}
          </div>
        )}

        {/* تفاصيل المشترك المحدد */}
        {selectedPhone && selectedSub && (
          <div>
            <div style={{
              display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16,
              padding: '12px 16px', background: '#f0f4ff', borderRadius: 10,
            }}>
              <div style={{ flex: 1 }}>
                <strong>{selectedSub.user_name || 'بدون اسم'}</strong>
                <span style={{ marginRight: 8, fontSize: 12, color: 'var(--text-secondary)', fontFamily: 'monospace' }}>
                  {selectedSub.user_phone}
                </span>
                <span style={{
                  padding: '2px 8px', borderRadius: 4, fontSize: 11, fontWeight: 600,
                  background: '#fff3e0', color: '#e65100', marginRight: 8,
                }}>
                  {PLAN_LABELS[selectedSub.plan] || selectedSub.plan}
                </span>
              </div>
              <button className="btn-outline" style={{ fontSize: 12 }} onClick={() => setSelectedPhone('')}>
                ✕ إلغاء
              </button>
            </div>

            <table>
              <thead>
                <tr>
                  <th style={{ minWidth: 180 }}>الميزة</th>
                  <th style={{ textAlign: 'center' }}>إعداد الخطة</th>
                  <th style={{ textAlign: 'center' }}>تخصيص</th>
                  <th style={{ textAlign: 'center' }}>النتيجة</th>
                </tr>
              </thead>
              <tbody>
                {FEATURE_LIST.map(f => {
                  const resolved = getResolvedState(selectedPhone, selectedSub.plan, f.key)
                  const override = overrides[selectedPhone]?.[f.key] || null
                  const planState = planFlags[selectedSub.plan]?.[f.key] || 'enabled'

                  return (
                    <tr key={f.key}>
                      <td><span style={{ marginLeft: 6 }}>{f.icon}</span> {f.label}</td>
                      <td style={{ textAlign: 'center' }}>
                        <span style={{
                          padding: '3px 8px', borderRadius: 4, fontSize: 11,
                          background: stateColors[planState], color: stateTextColors[planState],
                        }}>
                          {stateLabels[planState]}
                        </span>
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <select
                          value={override || ''}
                          onChange={e => handleOverrideChange(
                            selectedPhone, f.key,
                            e.target.value === '' ? null : e.target.value
                          )}
                          disabled={saving}
                          style={{
                            padding: '4px 8px', borderRadius: 6, fontSize: 12,
                            border: '1px solid var(--border)', cursor: 'pointer',
                            background: override ? stateColors[override] : 'white',
                            color: override ? stateTextColors[override] : 'var(--text-secondary)',
                            fontWeight: override ? 600 : 400,
                          }}
                        >
                          <option value="">إعداد الخطة</option>
                          {STATES.map(s => <option key={s.value} value={s.value}>{s.label}</option>)}
                        </select>
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <span style={{
                          padding: '3px 10px', borderRadius: 4, fontSize: 12, fontWeight: 600,
                          background: stateColors[resolved.state], color: stateTextColors[resolved.state],
                        }}>
                          {stateIcons[resolved.state]} {stateLabels[resolved.state]}
                        </span>
                        <span style={{ fontSize: 10, color: 'var(--text-secondary)', marginRight: 4 }}>
                          ({resolved.source})
                        </span>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
```

- [ ] **Step 2: Build dashboard**

```bash
cd c:\test2\cig4\admin-dashboard && npm run build
```

Note: Will fail until route is added in Task 7. Create file first, then proceed to Task 7.

- [ ] **Step 3: Commit (only if build passes, otherwise combine with Task 7)**

```bash
git add admin-dashboard/src/pages/FeatureFlagsPage.jsx
git commit -m "feat: add FeatureFlagsPage for remote feature control"
```

---

### Task 7: Add route + sidebar link (Dashboard)

**Files:**
- Modify: `admin-dashboard/src/App.jsx`
- Modify: `admin-dashboard/src/components/Sidebar.jsx`

- [ ] **Step 1: Add import and route in App.jsx**

Add import after existing page imports:
```javascript
import FeatureFlagsPage from './pages/FeatureFlagsPage'
```

Add route inside `<Routes>`:
```jsx
<Route path="/feature-flags" element={<FeatureFlagsPage />} />
```

- [ ] **Step 2: Add sidebar link in Sidebar.jsx**

In the `managementItems` array, add before the settings entry:
```javascript
  { to: '/feature-flags', label: 'التحكم بالميزات', icon: '🎛️' },
```

- [ ] **Step 3: Build dashboard**

```bash
cd c:\test2\cig4\admin-dashboard && npm run build
```

Expected: Success

- [ ] **Step 4: Commit**

```bash
git add admin-dashboard/src/App.jsx admin-dashboard/src/components/Sidebar.jsx admin-dashboard/src/pages/FeatureFlagsPage.jsx
git commit -m "feat: add feature flags page with plan grid and subscriber overrides"
```

---

### Task 8: Initialize default feature flags in Supabase

**Manual step** — Run these SQL queries in Supabase dashboard to create initial data:

- [ ] **Step 1: Insert plan defaults**

```sql
INSERT INTO platform_settings (key, value, updated_at)
VALUES (
  'feature_flags_plans',
  '{"free":{"cloud_sync":"disabled","multi_user":"disabled","recurring_expenses":"hidden","barcode_generator":"disabled"},"pro":{},"business":{}}',
  NOW()
)
ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_at = NOW();
```

- [ ] **Step 2: Insert empty overrides**

```sql
INSERT INTO platform_settings (key, value, updated_at)
VALUES ('feature_flags_overrides', '{}', NOW())
ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_at = NOW();
```

---

### Task 9: Build Android APK + Final verification

- [ ] **Step 1: Build Android APK**

```bash
cd c:\test2\cig4 && .\gradlew assembleDebug -q
```

- [ ] **Step 2: Copy APK**

```bash
Copy-Item app\build\outputs\apk\debug\app-debug.apk CIGShop-debug.apk -Force
```

- [ ] **Step 3: Build dashboard**

```bash
cd c:\test2\cig4\admin-dashboard && npm run build
```

- [ ] **Step 4: Final commit**

```bash
git add -A && git commit -m "feat: complete feature flags system (admin + Android)"
```
