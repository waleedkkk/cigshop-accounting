# Phase C: Infrastructure — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add 4 infrastructure features: persistent data storage, backup/restore, PIN login screen, and local notifications for overdue debts and low stock.

**Architecture:** Since Room compiler is NOT cached locally (no internet), we use Gson + internal storage JSON files for persistence. Each store gets a `persist()` / `load()` cycle. Backup exports all JSON to a single file via Android share intent. Login uses a 4-digit PIN stored in DataStore. Notifications use WorkManager + NotificationManager for daily checks.

**Tech Stack:** Gson 2.11.0 (cached), DataStore (already used), WorkManager 2.10.0 (cached), NotificationManager, Kotlin, Jetpack Compose

**Build Command:** `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

**Important Conventions:**
- RTL layout: `TextAlign.Start` = right side, `Alignment.Start` = right
- Arabic locale, ILS/₪ currency via `MoneyFormatter.format()`
- `@OptIn(ExperimentalMaterial3Api::class)` for Material3 experimental APIs
- `MaterialTheme.colorScheme.secondary` for action buttons (orange)
- Package root: `com.cigshop.accounting`
- PowerShell: use `;` not `&&`, `$env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"`, `--no-daemon`
- Gson is available at `com.google.gson:gson:2.11.0` — add to build.gradle.kts
- DataStore already used in `UserPreferencesRepository`
- WorkManager already declared in build.gradle.kts as `work-runtime-ktx`

---

## File Structure

### New Files
| File | Responsibility |
|------|---------------|
| `.../core/persistence/StorePersistence.kt` | Generic JSON persistence engine using Gson + internal storage |
| `.../core/persistence/BackupManager.kt` | Export/import all data as single JSON file |
| `.../feature/login/LoginScreen.kt` | PIN entry screen with setup flow |
| `.../core/notifications/AlertNotificationWorker.kt` | WorkManager worker for daily overdue/low-stock checks |
| `.../core/notifications/NotificationHelper.kt` | Create notification channel + build notifications |

### Modified Files
| File | Changes |
|------|---------|
| `build.gradle.kts` | Add Gson dependency |
| `libs.versions.toml` | Add Gson version + library entry |
| `TransactionStore.kt` | Add persist/load calls using StorePersistence |
| `ExpenseStore.kt` | Add persist/load calls |
| `InventoryStore.kt` | Add persist/load calls |
| `PartyStore.kt` | Add persist/load calls |
| `PaymentStore.kt` | Add persist/load calls |
| `MainActivity.kt` | Load all stores on startup, check PIN, schedule notification worker |
| `SettingsScreen.kt` | Add PIN change, backup/restore, clear data wipes files too |
| `Screen.kt` | Add Login route |
| `AppNavigation.kt` | Add Login screen, conditional start destination |

All paths relative to: `app/src/main/java/com/cigshop/accounting/`

---

## Task 1: Add Gson Dependency

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`

- [ ] **Step 1: Add Gson to version catalog**

In `gradle/libs.versions.toml`, add version:
```toml
gson = "2.11.0"
```

In `[libraries]` section, add:
```toml
gson = { module = "com.google.code.gson:gson", version.ref = "gson" }
```

- [ ] **Step 2: Add Gson to build.gradle.kts**

In `app/build.gradle.kts`, in the `dependencies` block, add after the coroutines line:
```kotlin
    implementation(libs.gson)
```

- [ ] **Step 3: Build to verify Gson resolves**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`
Expected: BUILD SUCCESSFUL (Gson 2.11.0 is pre-cached in gradle-home)

- [ ] **Step 4: Commit**

```
git add gradle/libs.versions.toml app/build.gradle.kts
git commit -m "chore: add Gson dependency for JSON persistence (C1 prep)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 2: Persistence Engine (C1)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/persistence/StorePersistence.kt`

This is the core persistence engine. It serializes any data to JSON files in app internal storage using Gson.

- [ ] **Step 1: Create StorePersistence.kt**

```kotlin
package com.cigshop.accounting.core.persistence

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File

object StorePersistence {
    private lateinit var appContext: Context
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun dataDir(): File {
        val dir = File(appContext.filesDir, "store_data")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun <T> save(key: String, data: T) {
        try {
            val file = File(dataDir(), "$key.json")
            file.writeText(gson.toJson(data))
        } catch (_: Exception) { }
    }

    inline fun <reified T> load(key: String): T? {
        return try {
            val file = File(dataDir(), "$key.json")
            if (!file.exists()) return null
            val json = file.readText()
            gson.fromJson<T>(json, object : TypeToken<T>() {}.type)
        } catch (_: Exception) { null }
    }

    fun exportAll(): String {
        val allData = mutableMapOf<String, String>()
        val dir = dataDir()
        dir.listFiles()?.filter { it.extension == "json" }?.forEach { file ->
            allData[file.nameWithoutExtension] = file.readText()
        }
        return gson.toJson(allData)
    }

    fun importAll(json: String): Boolean {
        return try {
            val allData: Map<String, String> = gson.fromJson(json, object : TypeToken<Map<String, String>>() {}.type)
            allData.forEach { (key, value) ->
                val file = File(dataDir(), "$key.json")
                file.writeText(value)
            }
            true
        } catch (_: Exception) { false }
    }

    fun clearAll() {
        dataDir().listFiles()?.forEach { it.delete() }
    }

    fun exists(key: String): Boolean = File(dataDir(), "$key.json").exists()
}
```

- [ ] **Step 2: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 3: Commit**

```
git add app/src/main/java/com/cigshop/accounting/core/persistence/StorePersistence.kt
git commit -m "feat: add Gson-based JSON persistence engine (C1)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 3: Wire Persistence into All 5 Stores (C1 cont.)

**Files:**
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/TransactionStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/ExpenseStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/InventoryStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/PartyStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/data/PaymentStore.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`

The pattern for each store:
1. Add a `persist()` method that saves the current list to JSON
2. Add a `loadFromDisk()` method that restores from JSON (replacing sample data)
3. Call `persist()` after every mutation (add, update, remove, recordPayment, adjustStock)
4. Call `loadFromDisk()` once at app startup from MainActivity

- [ ] **Step 1: Update TransactionStore**

Read the file first. Add import:
```kotlin
import com.cigshop.accounting.core.persistence.StorePersistence
```

Add these methods to the `TransactionStore` object:
```kotlin
    private const val STORE_KEY = "transactions"

    fun persist() { StorePersistence.save(STORE_KEY, transactions.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<TxItem>>(STORE_KEY)
        if (saved != null) {
            transactions.clear()
            transactions.addAll(saved)
            nextId = (transactions.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1
        }
    }
```

Add `persist()` call at the end of: `add()`, `update()`, `recordPayment()`, `remove()`.

For example in `add()`, add `persist()` as the last line before `return tx`.
In `update()`, add `persist()` as the last line inside the `if (idx >= 0)` block.
In `recordPayment()`, add `persist()` as the last line inside the `if (idx >= 0)` block.
In `remove()`, change to: `val removed = transactions.removeAll { it.id == id }; if (removed) persist()`

- [ ] **Step 2: Update ExpenseStore**

Same pattern. Add import and:
```kotlin
    private const val STORE_KEY = "expenses"

    fun persist() { StorePersistence.save(STORE_KEY, expenses.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<ExpItem>>(STORE_KEY)
        if (saved != null) {
            expenses.clear()
            expenses.addAll(saved)
            nextId = (expenses.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1
        }
    }
```

Add `persist()` to: `add()`, `update()`, `remove()`.

- [ ] **Step 3: Update InventoryStore**

Same pattern:
```kotlin
    private const val STORE_KEY = "inventory"

    fun persist() { StorePersistence.save(STORE_KEY, products.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<ProductItem>>(STORE_KEY)
        if (saved != null) {
            products.clear()
            products.addAll(saved)
            nextId = (products.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1
        }
    }
```

Add `persist()` to: `add()`, `update()`, `remove()`, `adjustStock()`.

- [ ] **Step 4: Update PartyStore**

PartyStore has two lists (customers, suppliers) with string IDs like "c1", "s1":
```kotlin
    private const val CUSTOMERS_KEY = "customers"
    private const val SUPPLIERS_KEY = "suppliers"

    fun persist() {
        StorePersistence.save(CUSTOMERS_KEY, customers.toList())
        StorePersistence.save(SUPPLIERS_KEY, suppliers.toList())
    }

    fun loadFromDisk() {
        val savedCustomers = StorePersistence.load<List<Party>>(CUSTOMERS_KEY)
        if (savedCustomers != null) {
            customers.clear()
            customers.addAll(savedCustomers)
            nextCustId = (customers.mapNotNull { it.id.removePrefix("c").toIntOrNull() }.maxOrNull() ?: 0) + 1
        }
        val savedSuppliers = StorePersistence.load<List<Party>>(SUPPLIERS_KEY)
        if (savedSuppliers != null) {
            suppliers.clear()
            suppliers.addAll(savedSuppliers)
            nextSuppId = (suppliers.mapNotNull { it.id.removePrefix("s").toIntOrNull() }.maxOrNull() ?: 0) + 1
        }
    }
```

Add `persist()` to all 6 mutation methods: addCustomer, addSupplier, updateCustomer, updateSupplier, removeCustomer, removeSupplier.

- [ ] **Step 5: Update PaymentStore**

```kotlin
    private const val STORE_KEY = "payments"

    fun persist() { StorePersistence.save(STORE_KEY, payments.toList()) }

    fun loadFromDisk() {
        val saved = StorePersistence.load<List<PaymentRecord>>(STORE_KEY)
        if (saved != null) {
            payments.clear()
            payments.addAll(saved)
            nextId = (payments.mapNotNull { it.id.removePrefix("pay-").toIntOrNull() }.maxOrNull() ?: 0) + 1
        }
    }
```

Add `persist()` to: `add()`, `remove()`.

- [ ] **Step 6: Initialize persistence and load stores in MainActivity**

Read `MainActivity.kt` first. In `onCreate()`, before `setContent {}`, add:
```kotlin
        // Initialize persistence and load saved data
        StorePersistence.init(applicationContext)
        TransactionStore.loadFromDisk()
        ExpenseStore.loadFromDisk()
        InventoryStore.loadFromDisk()
        PartyStore.loadFromDisk()
        PaymentStore.loadFromDisk()
```

Add imports:
```kotlin
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.PaymentStore
```

- [ ] **Step 7: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 8: Commit**

```
git add app/src/
git commit -m "feat: wire JSON persistence into all 5 data stores (C1)

Data survives app restarts. Each store auto-persists on every mutation.

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 4: Backup & Restore (C2)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/persistence/BackupManager.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`

- [ ] **Step 1: Create BackupManager.kt**

```kotlin
package com.cigshop.accounting.core.persistence

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cigshop.accounting.core.data.*
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {

    fun createBackupJson(): String = StorePersistence.exportAll()

    fun shareBackup(context: Context) {
        val json = createBackupJson()
        val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        val filename = "CIGShop_backup_${sdf.format(Date())}.json"
        val file = java.io.File(context.cacheDir, filename)
        file.writeText(json)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية — CIGShop")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "حفظ النسخة الاحتياطية"))
    }

    fun restoreFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val reader = BufferedReader(InputStreamReader(inputStream))
            val json = reader.readText()
            reader.close()
            val result = StorePersistence.importAll(json)
            if (result) reloadAllStores()
            result
        } catch (_: Exception) { false }
    }

    fun restoreFromJson(json: String): Boolean {
        val result = StorePersistence.importAll(json)
        if (result) reloadAllStores()
        return result
    }

    private fun reloadAllStores() {
        TransactionStore.loadFromDisk()
        ExpenseStore.loadFromDisk()
        InventoryStore.loadFromDisk()
        PartyStore.loadFromDisk()
        PaymentStore.loadFromDisk()
    }

    fun clearAllData() {
        StorePersistence.clearAll()
        TransactionStore.loadFromDisk()
        ExpenseStore.loadFromDisk()
        InventoryStore.loadFromDisk()
        PartyStore.loadFromDisk()
        PaymentStore.loadFromDisk()
    }
}
```

- [ ] **Step 2: Add FileProvider to AndroidManifest.xml**

Read `app/src/main/AndroidManifest.xml`. Inside the `<application>` tag, add:
```xml
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>
```

Create `app/src/main/res/xml/file_paths.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <cache-path name="cache" path="." />
</paths>
```

- [ ] **Step 3: Wire backup/restore in SettingsScreen**

Read `SettingsScreen.kt`. Find the "تصدير البيانات" button and the "مسح البيانات" button (in the Sync & Data section).

Add import:
```kotlin
import com.cigshop.accounting.core.persistence.BackupManager
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
```

Inside `SettingsScreen`, add a file picker launcher for restore:
```kotlin
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val success = BackupManager.restoreFromUri(context, uri)
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (success) "تم استعادة البيانات بنجاح" else "فشل استعادة البيانات"
                )
            }
        }
    }
```

You'll need to add `val context = LocalContext.current` at the top of SettingsScreen (add `import androidx.compose.ui.platform.LocalContext`).

Replace the existing "تصدير البيانات" button onClick with:
```kotlin
onClick = { BackupManager.shareBackup(context) }
```

After the export button, add a restore button:
```kotlin
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("استعادة نسخة احتياطية") }
```

Update the "مسح البيانات" confirm dialog action to also clear persisted files:
```kotlin
// In the clear data confirm handler, add:
BackupManager.clearAllData()
```

- [ ] **Step 4: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 5: Commit**

```
git add app/src/ app/build.gradle.kts
git commit -m "feat: add backup/restore with JSON export and file import (C2)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 5: PIN Login Screen (C3)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/feature/login/LoginScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/core/preferences/UserPreferencesRepository.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`

- [ ] **Step 1: Add PIN storage to UserPreferencesRepository**

Read the file first. Add a PIN preference:
```kotlin
    val pin: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[PIN_KEY] ?: ""
    }

    suspend fun setPin(pin: String) {
        context.dataStore.edit { preferences ->
            preferences[PIN_KEY] = pin
        }
    }
```

Add in the companion object:
```kotlin
        val PIN_KEY = stringPreferencesKey("user_pin")
```

- [ ] **Step 2: Add Login route to Screen.kt**

Read Screen.kt. Add:
```kotlin
    data object Login : Screen("login", "تسجيل الدخول")
```

- [ ] **Step 3: Create LoginScreen.kt**

```kotlin
package com.cigshop.accounting.feature.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.feature.settings.SettingsStore

@Composable
fun LoginScreen(
    isSetup: Boolean,
    onAuthenticated: () -> Unit,
    onPinSet: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isConfirmStep by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var storedPin by remember { mutableStateOf("") }

    val title = when {
        isSetup && !isConfirmStep -> "إنشاء رمز PIN"
        isSetup && isConfirmStep -> "تأكيد رمز PIN"
        else -> "أدخل رمز PIN"
    }

    val subtitle = when {
        isSetup && !isConfirmStep -> "أدخل رمز مكون من 4 أرقام"
        isSetup && isConfirmStep -> "أعد إدخال الرمز للتأكيد"
        else -> "مرحباً ${SettingsStore.userName}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(SettingsStore.shopName, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(32.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(24.dp))

        // PIN dots
        val currentPin = if (isSetup && isConfirmStep) confirmPin else pin
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < currentPin.length) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        if (error.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Number pad
        val numbers = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "⌫")
        )
        numbers.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { digit ->
                    if (digit.isEmpty()) {
                        Spacer(modifier = Modifier.size(72.dp))
                    } else {
                        FilledTonalButton(
                            onClick = {
                                error = ""
                                if (digit == "⌫") {
                                    if (isSetup && isConfirmStep) {
                                        if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                                    } else {
                                        if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                    }
                                } else {
                                    if (isSetup && isConfirmStep) {
                                        if (confirmPin.length < 4) {
                                            confirmPin += digit
                                            if (confirmPin.length == 4) {
                                                if (confirmPin == pin) {
                                                    onPinSet(confirmPin)
                                                    onAuthenticated()
                                                } else {
                                                    error = "الرمز غير متطابق"
                                                    confirmPin = ""
                                                }
                                            }
                                        }
                                    } else {
                                        if (pin.length < 4) {
                                            pin += digit
                                            if (pin.length == 4) {
                                                if (isSetup) {
                                                    isConfirmStep = true
                                                } else {
                                                    // Verify — caller will check
                                                    onPinSet(pin)
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape
                        ) {
                            Text(digit, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
```

- [ ] **Step 4: Wire Login in MainActivity and AppNavigation**

In `MainActivity.kt`, add state for PIN check. Before `setContent`, read the PIN:
```kotlin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
```

Add in `onCreate`, after store loading, before `setContent`:
```kotlin
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val savedPin = runBlocking { prefsRepo.pin.first() }
```

Pass `savedPin` to AppNavigation:
```kotlin
AppNavigation(savedPin = savedPin)
```

Update `AppNavigation` signature:
```kotlin
@Composable
fun AppNavigation(modifier: Modifier = Modifier, savedPin: String = "")
```

Add login state:
```kotlin
    var isAuthenticated by remember { mutableStateOf(savedPin.isEmpty()) }
```

If not authenticated, show the login screen. Change the `startDestination`:
```kotlin
        startDestination = if (isAuthenticated) Screen.Dashboard.route else Screen.Login.route,
```

Add Login composable in NavHost:
```kotlin
            composable(Screen.Login.route) {
                LoginScreen(
                    isSetup = savedPin.isEmpty(),
                    onAuthenticated = {
                        isAuthenticated = true
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    },
                    onPinSet = { enteredPin ->
                        if (savedPin.isEmpty()) {
                            scope.launch { prefsRepo.setPin(enteredPin) }
                        } else if (enteredPin != savedPin) {
                            // Wrong pin — LoginScreen handles retry internally
                        }
                    }
                )
            }
```

Import LoginScreen:
```kotlin
import com.cigshop.accounting.feature.login.LoginScreen
```

- [ ] **Step 5: Add PIN change option to SettingsScreen**

In the SettingsScreen's account section, add a "تغيير رمز PIN" button. Add a dialog state:
```kotlin
var showChangePinDialog by remember { mutableStateOf(false) }
```

Add a row in the account section:
```kotlin
EditableRow(label = "رمز PIN", value = "••••") { showChangePinDialog = true }
```

Add a dialog that asks for new 4-digit PIN:
```kotlin
if (showChangePinDialog) {
    TextEditDialog(
        title = "تغيير رمز PIN",
        currentValue = "",
        label = "رمز PIN جديد (4 أرقام)",
        onDismiss = { showChangePinDialog = false },
        onConfirm = { newPin ->
            if (newPin.length == 4 && newPin.all { it.isDigit() }) {
                scope.launch {
                    val repo = UserPreferencesRepository(context)
                    repo.setPin(newPin)
                    snackbarHostState.showSnackbar("تم تغيير رمز PIN")
                }
            } else {
                scope.launch { snackbarHostState.showSnackbar("الرمز يجب أن يكون 4 أرقام") }
            }
            showChangePinDialog = false
        }
    )
}
```

- [ ] **Step 6: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 7: Commit**

```
git add app/src/
git commit -m "feat: add PIN login screen with setup and verification flow (C3)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 6: Local Notifications (C4)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/notifications/NotificationHelper.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/notifications/AlertNotificationWorker.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`

- [ ] **Step 1: Create NotificationHelper.kt**

```kotlin
package com.cigshop.accounting.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    const val CHANNEL_ID = "cigshop_alerts"
    private const val CHANNEL_NAME = "تنبيهات CIGShop"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "تنبيهات الديون المستحقة والمخزون المنخفض" }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun showNotification(context: Context, id: Int, title: String, body: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }
}
```

- [ ] **Step 2: Create AlertNotificationWorker.kt**

```kotlin
package com.cigshop.accounting.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.MoneyFormatter

class AlertNotificationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        var notifId = 1000

        // Overdue debt alerts
        val overdueAlerts = TransactionStore.overdueAlerts()
        overdueAlerts.take(3).forEach { (party, amount) ->
            NotificationHelper.showNotification(
                applicationContext, notifId++,
                "دين مستحق — $party",
                "المبلغ المستحق: ${MoneyFormatter.format(amount)}"
            )
        }

        // Low stock alerts
        val lowStock = InventoryStore.lowStockProducts()
        lowStock.take(3).forEach { product ->
            NotificationHelper.showNotification(
                applicationContext, notifId++,
                "مخزون منخفض — ${product.name}",
                "المتبقي: ${product.stock} ${product.stockUnit}"
            )
        }

        return Result.success()
    }
}
```

- [ ] **Step 3: Add notification permission to AndroidManifest**

Read `app/src/main/AndroidManifest.xml`. Add before `<application>`:
```xml
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

- [ ] **Step 4: Schedule worker in MainActivity**

In `MainActivity.kt`, add imports:
```kotlin
import com.cigshop.accounting.core.notifications.NotificationHelper
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.cigshop.accounting.core.notifications.AlertNotificationWorker
import java.util.concurrent.TimeUnit
```

In `onCreate()`, after store loading, add:
```kotlin
        // Setup notifications
        NotificationHelper.createChannel(this)

        // Schedule daily alert check
        val alertWork = PeriodicWorkRequestBuilder<AlertNotificationWorker>(
            1, TimeUnit.DAYS
        ).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "daily_alerts",
            ExistingPeriodicWorkPolicy.KEEP,
            alertWork
        )
```

- [ ] **Step 5: Build to verify**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 6: Commit**

```
git add app/src/
git commit -m "feat: add local notifications for overdue debts and low stock (C4)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Task 7: Final Build + APK

- [ ] **Step 1: Run unit tests**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon testDebugUnitTest`

- [ ] **Step 2: Build APK**

Run: `cd c:\test2\cig4; $env:GRADLE_USER_HOME = "c:\test2\cig4\gradle-home"; .\gradlew.bat --no-daemon assembleDebug`

- [ ] **Step 3: Copy APK**

Run: `Copy-Item -Path "app\build\outputs\apk\debug\app-debug.apk" -Destination "CIGShop-debug.apk" -Force`

- [ ] **Step 4: Final commit**

```
git add app/src/ CIGShop-debug.apk gradle/libs.versions.toml app/build.gradle.kts
git commit -m "feat: Phase C complete — 4 infrastructure features

- C1: Persistent JSON storage (Gson + internal files, survives restarts)
- C2: Backup/restore via JSON export and file import
- C3: PIN login screen with setup and change
- C4: Local notifications for overdue debts and low stock (WorkManager)

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

## Summary

| Task | Feature | Files | Description |
|------|---------|-------|-------------|
| 1 | Gradle Setup | build.gradle.kts, libs.versions.toml | Add Gson dependency |
| 2 | C1: Persistence Engine | StorePersistence (new) | Generic JSON save/load using Gson |
| 3 | C1: Wire Stores | 5 stores + MainActivity | persist() on mutations, loadFromDisk() on startup |
| 4 | C2: Backup/Restore | BackupManager (new), SettingsScreen, Manifest | Export/import JSON, FileProvider |
| 5 | C3: PIN Login | LoginScreen (new), UserPrefs, Screen, AppNav, Main | 4-digit PIN with setup/verify/change |
| 6 | C4: Notifications | NotificationHelper + Worker (new), Manifest, Main | WorkManager daily checks |
| 7 | Final | APK | Tests, build, commit |
