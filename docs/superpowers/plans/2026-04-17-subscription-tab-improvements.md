# Subscription Tab Improvements Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Redesign the subscription tab in SettingsScreen to show circular usage indicators, a hybrid plan comparison with Pro featured, and upgrade buttons (WhatsApp + phone).

**Architecture:** All changes are inside `SettingsScreen.kt` (subscription section, lines 826-955). A new `CircularUsageIndicator` private composable is added to the same file. Admin contact info (phone + WhatsApp) is fetched from `platform_settings` via `SubscriptionManager` and exposed as state properties.

**Tech Stack:** Kotlin, Jetpack Compose, Canvas API, SubscriptionManager (object), Supabase platform_settings table.

---

## File Map

| File | Change |
|------|--------|
| `app/.../core/subscription/SubscriptionManager.kt` | Add `adminPhone` + `adminWhatsApp` state vars; fetch from platform_settings |
| `app/.../feature/settings/SettingsScreen.kt` | Replace usage text with circles; add plan comparison + upgrade buttons; add `CircularUsageIndicator` composable |
| `admin-dashboard/src/pages/PlatformSettingsPage.jsx` (or equivalent) | Add admin contact fields UI so the admin can set phone/whatsapp |

---

## Task 1: Add admin contact to SubscriptionManager

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt`

- [ ] **Step 1: Add state vars for admin contact**

In `SubscriptionManager` object, after the existing state vars (around line 67), add:

```kotlin
var adminPhone     by mutableStateOf("")
var adminWhatsApp  by mutableStateOf("")
```

- [ ] **Step 2: Fetch admin contact in fetchPlatformLimits()**

At the end of `fetchPlatformLimits()` (after the limits fetch, around line 304), add a second fetch:

```kotlin
// Fetch admin contact info
try {
    val contactRow = SupabaseClient.selectRows(
        "platform_settings",
        mapOf("key" to "admin_contact")
    )?.firstOrNull()
    val raw = contactRow?.get("value") as? String ?: return@withContext
    val contact: Map<String, String> = gson.fromJson(raw, object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type)
    adminPhone    = contact["phone"]    ?: ""
    adminWhatsApp = contact["whatsapp"] ?: ""
    Log.d(TAG, "adminPhone=$adminPhone adminWhatsApp=$adminWhatsApp")
} catch (e: Exception) {
    Log.w(TAG, "fetchAdminContact failed: ${e.message}")
}
```

- [ ] **Step 3: Verify it compiles**

```
.\gradlew.bat :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL (or only pre-existing warnings)

- [ ] **Step 4: Commit**

```
git add app/src/main/java/com/cigshop/accounting/core/subscription/SubscriptionManager.kt
git commit -m "feat: fetch admin contact from platform_settings"
```

---

## Task 2: Add CircularUsageIndicator composable

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

Add the following private composable **before** the `SubscriptionSettingsSection` (or as a top-level private fun anywhere in the file, outside other composables):

- [ ] **Step 1: Add required imports (if not already present)**

Ensure these imports exist at the top of `SettingsScreen.kt`:
```kotlin
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
```

- [ ] **Step 2: Add the composable**

Add after the last `import` / before `object SettingsStore`:

```kotlin
@Composable
private fun CircularUsageIndicator(
    used: Int,
    total: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    val fraction = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val arcColor = when {
        fraction >= 0.9f -> Color(0xFFE53935)
        fraction >= 0.7f -> Color(0xFFFF9800)
        else             -> Color(0xFF43A047)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(64.dp)) {
                val strokePx = 8.dp.toPx()
                val diameter = size.minDimension - strokePx
                val topLeft  = Offset(strokePx / 2f, strokePx / 2f)
                val arcSize  = Size(diameter, diameter)
                // Track
                drawArc(
                    color      = Color(0xFFE0E0E0),
                    startAngle = 0f, sweepAngle = 360f,
                    useCenter  = false,
                    style      = Stroke(strokePx, cap = StrokeCap.Round),
                    topLeft    = topLeft, size = arcSize
                )
                // Progress
                if (fraction > 0f) {
                    drawArc(
                        color      = arcColor,
                        startAngle = -90f, sweepAngle = fraction * 360f,
                        useCenter  = false,
                        style      = Stroke(strokePx, cap = StrokeCap.Round),
                        topLeft    = topLeft, size = arcSize
                    )
                }
            }
            Text(
                text  = "${(fraction * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = arcColor
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text      = label,
            style     = MaterialTheme.typography.labelSmall,
            color     = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Text(
            text  = "$used / $total",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
```

- [ ] **Step 3: Verify it compiles**

```
.\gradlew.bat :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```
git add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git commit -m "feat: add CircularUsageIndicator composable"
```

---

## Task 3: Replace text usage stats with circular indicators

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt` lines ~874-902

- [ ] **Step 1: Replace the usage block**

Find and replace the block between `if (sub.plan == "free") {` and the upgrade CTA text (lines 874-902):

**Remove:**
```kotlin
if (sub.plan == "free") {
    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    Spacer(Modifier.height(10.dp))

    val prodCount = SubscriptionManager.productCount
    val prodLimit = SubscriptionManager.productLimit
    val txCount   = SubscriptionManager.txThisMonthCount
    val txLimit   = SubscriptionManager.txMonthlyLimit

    Text(
        "📦 المنتجات: $prodCount / $prodLimit",
        style = MaterialTheme.typography.bodySmall,
        color = if (prodCount >= prodLimit) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "💰 المعاملات هذا الشهر: $txCount / $txLimit",
        style = MaterialTheme.typography.bodySmall,
        color = if (txCount >= txLimit) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(10.dp))
    Text(
        "⬆️ للترقية تواصل مع المسؤول برقم هاتفك",
        style = MaterialTheme.typography.bodySmall,
        color = Color(0xFFE65100)
    )
}
```

**Replace with:**
```kotlin
if (sub.plan == "free") {
    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    Spacer(Modifier.height(12.dp))

    val prodCount = SubscriptionManager.productCount
    val prodLimit = SubscriptionManager.productLimit
    val txCount   = SubscriptionManager.txThisMonthCount
    val txLimit   = SubscriptionManager.txMonthlyLimit

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        CircularUsageIndicator(
            used  = prodCount,
            total = prodLimit,
            label = "📦 المنتجات"
        )
        CircularUsageIndicator(
            used  = txCount,
            total = txLimit,
            label = "💰 المعاملات"
        )
    }
    Spacer(Modifier.height(12.dp))
}
```

- [ ] **Step 2: Verify it compiles and runs correctly**

```
.\gradlew.bat assembleDebug
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```
git add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git commit -m "feat: circular usage indicators for products and transactions"
```

---

## Task 4: Add hybrid plan comparison section

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

Add the plan comparison block **after** the circular indicators block (after the `Spacer(12.dp)` closing the `if (sub.plan == "free")` usage block, and before the promo code block).

- [ ] **Step 1: Add imports (if not already present)**

```kotlin
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
```

- [ ] **Step 2: Add plan comparison block inside the `if (sub.plan == "free")` section, after the circles Row**

Insert after `Spacer(Modifier.height(12.dp))` (end of circles block):

```kotlin
    // ── Plan comparison (free users only) ──
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    Spacer(Modifier.height(12.dp))

    // Featured Pro card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = Color(0xFF1565C0)),
        shape    = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier              = Modifier.padding(14.dp),
            horizontalAlignment   = Alignment.CenterHorizontally
        ) {
            Text(
                "⭐ الأكثر شعبية",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "💎 احترافي",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "منتجات ومعاملات غير محدودة · مزامنة سحابية · 5 مستخدمين",
                style     = MaterialTheme.typography.bodySmall,
                color     = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center
            )
        }
    }

    Spacer(Modifier.height(8.dp))

    // Free vs Business summary
    Row(
        modifier             = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Free (current)
        Card(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape  = MaterialTheme.shapes.small
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("🆓 مجاني", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(4.dp))
                Text(
                    "30 منتج · 50 معاملة/شهر\nمستخدم واحد · بدون مزامنة",
                    style    = MaterialTheme.typography.bodySmall,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "✅ حالياً",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF43A047)
                )
            }
        }
        // Business
        Card(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFF9C27B0).copy(alpha = 0.4f), MaterialTheme.shapes.small),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E5F5)),
            shape  = MaterialTheme.shapes.small
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    "🏢 أعمال",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF6A1B9A)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "كل شيء غير محدود\nمستخدمين غير محدودين",
                    style    = MaterialTheme.typography.bodySmall,
                    color    = Color(0xFF4A148C).copy(alpha = 0.8f),
                    fontSize = 11.sp
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
```

- [ ] **Step 3: Verify it compiles**

```
.\gradlew.bat :app:compileDebugKotlin
```

- [ ] **Step 4: Commit**

```
git add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git commit -m "feat: hybrid plan comparison section in subscription tab"
```

---

## Task 5: Add upgrade buttons (WhatsApp + Phone)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

Replace the old upgrade CTA text with real buttons. The buttons use `SubscriptionManager.adminPhone` and `SubscriptionManager.adminWhatsApp` (added in Task 1). Add after the plan comparison cards (still inside `if (sub.plan == "free")`):

- [ ] **Step 1: Add import for Intent/Uri (if not already present)**

```kotlin
import android.content.Intent
import android.net.Uri
```

- [ ] **Step 2: Replace the old CTA text with upgrade buttons**

The old line was:
```kotlin
Text(
    "⬆️ للترقية تواصل مع المسؤول برقم هاتفك",
    style = MaterialTheme.typography.bodySmall,
    color = Color(0xFFE65100)
)
```
This was already removed in Task 3. Now add upgrade buttons after the plan comparison `Spacer(12.dp)`:

```kotlin
    // Upgrade buttons
    val adminPhone    = SubscriptionManager.adminPhone
    val adminWhatsApp = SubscriptionManager.adminWhatsApp
    val hasContact    = adminPhone.isNotBlank() || adminWhatsApp.isNotBlank()

    if (hasContact) {
        Text(
            "⬆️ للترقية تواصل مع المسؤول",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (adminPhone.isNotBlank()) {
                OutlinedButton(
                    onClick  = {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$adminPhone"))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("📞 تواصل")
                }
            }
            if (adminWhatsApp.isNotBlank()) {
                Button(
                    onClick  = {
                        val number = adminWhatsApp.replace(Regex("[^0-9+]"), "")
                        val msg    = Uri.encode("مرحباً، أريد الترقية من الخطة المجانية")
                        val uri    = Uri.parse("https://wa.me/$number?text=$msg")
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f),
                    colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                ) {
                    Text("💬 واتساب", color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    } else {
        // Fallback if no contact configured
        Text(
            "⬆️ للترقية تواصل مع المسؤول برقم هاتفك",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE65100)
        )
        Spacer(Modifier.height(8.dp))
    }
```

Note: `context` is already available in the composable as `val context = LocalContext.current` (used for support ticket). Verify it's in scope — if not, add `val context = LocalContext.current` near the top of the settings composable.

- [ ] **Step 3: Build and verify**

```
.\gradlew.bat assembleDebug
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```
git add app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt
git commit -m "feat: upgrade buttons (WhatsApp + phone) in subscription tab"
```

---

## Task 6: Add admin contact settings in admin dashboard

**Files:**
- Modify: `admin-dashboard/src/pages/PlatformSettingsPage.jsx` (find the platform settings page)

- [ ] **Step 1: Find where platform settings are edited**

The settings page likely uses `usePlatformSettings()` from `hooks/useSubscriptions.js`. Find the section that edits settings and locate where to add contact fields.

- [ ] **Step 2: Add admin_contact section**

In the platform settings page, add a new card/section for admin contact. Use `updateSetting('admin_contact', { phone: ..., whatsapp: ... })`:

```jsx
// Inside the platform settings component, add a new section:
const [adminPhone, setAdminPhone] = useState('')
const [adminWhatsApp, setAdminWhatsApp] = useState('')

// On load, parse existing value:
useEffect(() => {
  const contact = settings['admin_contact'] || {}
  setAdminPhone(contact.phone || '')
  setAdminWhatsApp(contact.whatsapp || '')
}, [settings])

// Save handler:
const saveContact = () => {
  updateSetting('admin_contact', { phone: adminPhone, whatsapp: adminWhatsApp })
}

// JSX (add inside the settings page):
<div className="card" style={{ marginBottom: 16 }}>
  <h3 style={{ marginBottom: 12 }}>📞 بيانات التواصل للترقية</h3>
  <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 12 }}>
    رقم الهاتف وواتساب الذي يظهر للمستخدمين عند الترقية
  </p>
  <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
    <label style={{ fontSize: 13 }}>
      📞 رقم الهاتف
      <input
        value={adminPhone}
        onChange={e => setAdminPhone(e.target.value)}
        placeholder="مثال: 0501234567"
        style={{ display: 'block', marginTop: 4, width: '100%', padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd' }}
      />
    </label>
    <label style={{ fontSize: 13 }}>
      💬 رقم واتساب (مع كود الدولة)
      <input
        value={adminWhatsApp}
        onChange={e => setAdminWhatsApp(e.target.value)}
        placeholder="مثال: 972501234567"
        style={{ display: 'block', marginTop: 4, width: '100%', padding: '6px 10px', borderRadius: 6, border: '1px solid #ddd' }}
      />
    </label>
    <button className="btn-primary" style={{ alignSelf: 'flex-end' }} onClick={saveContact}>
      حفظ
    </button>
  </div>
</div>
```

- [ ] **Step 3: Build dashboard and verify**

```
cd admin-dashboard && npm run build
```
Expected: ✔ built successfully

- [ ] **Step 4: Commit**

```
git add admin-dashboard/src/pages/PlatformSettingsPage.jsx
git commit -m "feat: admin contact settings for upgrade buttons"
```

---

## Final Build & Verification

- [ ] Full Android build: `.\gradlew.bat assembleDebug`
- [ ] Verify on device/emulator: open Settings → الاشتراك → confirm circles, comparison, buttons visible
- [ ] On paid plan: confirm comparison section and upgrade buttons are hidden
- [ ] On free plan with no admin contact configured: confirm fallback text appears
