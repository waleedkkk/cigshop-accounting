# P0 Phase 2: Domain Logic, Data Layer & Navy-Orange Theme

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete the P0 Android foundation — custom Navy-Orange theme, money formatting, all domain services (payments, expenses, permissions, alerts), Room data layer with 14 entities, sync infrastructure, and navigation scaffolding.

**Architecture:** Single-module Kotlin + Jetpack Compose app. Domain services are pure Kotlin objects (no framework dependency). Room is the local source of truth with typed entities, DAOs, and BigDecimal converters. WorkManager stubs handle sync. Navigation Compose manages screen routing with a bottom navigation bar. All UI is Arabic RTL with ILS (₪) currency.

**Tech Stack:** Kotlin 2.1.20, Jetpack Compose 1.6.8, Material3 1.2.1, Room 2.6.1, KSP 2.1.20-1.0.29, Coroutines 1.9.0, Navigation Compose 2.8.5, WorkManager 2.10.0, DataStore 1.1.1, JUnit 4.13.2.

---

## Prerequisite

Tasks 1–2 from the original P0 plan are already complete:
- ✅ BuildConfig defaults (ar, RTL, ILS, ₪)
- ✅ ThemeMode enum + AppTheme + UserPreferencesRepository + DataStore persistence

Current branch: `codex/p0-arabic-rtl-shekel`

---

## File Structure Map

**Create:**
- `gradle/libs.versions.toml`
- `app/src/main/java/com/cigshop/accounting/ui/theme/Color.kt`
- `app/src/main/java/com/cigshop/accounting/ui/theme/Type.kt`
- `app/src/main/java/com/cigshop/accounting/core/i18n/MoneyFormatter.kt`
- `app/src/main/java/com/cigshop/accounting/core/model/Enums.kt`
- `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentResult.kt`
- `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentCalculator.kt`
- `app/src/main/java/com/cigshop/accounting/domain/expenses/ExpenseCategorySeeder.kt`
- `app/src/main/java/com/cigshop/accounting/core/security/PermissionPolicy.kt`
- `app/src/main/java/com/cigshop/accounting/domain/alerts/OverdueAlertService.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/CustomerEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SupplierEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ProductEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionLineEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/PaymentEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseCategoryEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/LedgerEntryEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AlertEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SyncQueueEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AuditLogEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserPreferenceEntity.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/converter/Converters.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ProductDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/CustomerDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SupplierDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/TransactionDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ExpenseDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/AlertDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SyncQueueDao.kt`
- `app/src/main/java/com/cigshop/accounting/core/local/db/AppDatabase.kt`
- `app/src/main/java/com/cigshop/accounting/core/sync/SyncQueueRepository.kt`
- `app/src/main/java/com/cigshop/accounting/core/sync/BootstrapCloudPullUseCase.kt`
- `app/src/main/java/com/cigshop/accounting/core/sync/SyncWorker.kt`
- `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`
- `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`
- `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`
- `app/src/test/java/com/cigshop/accounting/i18n/MoneyFormatterTest.kt`
- `app/src/test/java/com/cigshop/accounting/model/DomainEnumsTest.kt`
- `app/src/test/java/com/cigshop/accounting/payments/PaymentCalculatorTest.kt`
- `app/src/test/java/com/cigshop/accounting/expenses/ExpenseCategorySeederTest.kt`
- `app/src/test/java/com/cigshop/accounting/security/PermissionPolicyTest.kt`
- `app/src/test/java/com/cigshop/accounting/alerts/OverdueAlertServiceTest.kt`
- `app/src/test/java/com/cigshop/accounting/db/EntityConstructionTest.kt`
- `app/src/test/java/com/cigshop/accounting/db/ConvertersTest.kt`
- `app/src/test/java/com/cigshop/accounting/sync/SyncQueueRepositoryTest.kt`
- `app/src/test/java/com/cigshop/accounting/sync/BootstrapCloudPullUseCaseTest.kt`

**Modify:**
- `settings.gradle.kts` — rename root project from `cig3` to `cigshop-accounting`
- `build.gradle.kts` (root) — add KSP plugin declaration
- `app/build.gradle.kts` — add KSP, Room, Coroutines, Navigation, WorkManager dependencies
- `app/src/main/java/com/cigshop/accounting/ui/theme/AppTheme.kt` — use custom colors and typography
- `app/src/main/java/com/cigshop/accounting/MainActivity.kt` — add navigation host
- `app/src/main/AndroidManifest.xml` — add activity declaration and permissions

---

### Task 1: Gradle Version Catalog + Core Dependencies

**Files:**
- Create: `gradle/libs.versions.toml`
- Modify: `settings.gradle.kts`
- Modify: `build.gradle.kts` (root)
- Modify: `app/build.gradle.kts`

- [ ] **Step 1: Create the version catalog**

Create `gradle/libs.versions.toml`:

```toml
[versions]
agp = "8.11.0"
kotlin = "2.1.20"
ksp = "2.1.20-1.0.29"
compose-ui = "1.6.8"
material3 = "1.2.1"
activity-compose = "1.9.0"
datastore = "1.1.1"
room = "2.6.1"
coroutines = "1.9.0"
lifecycle = "2.8.7"
navigation = "2.8.5"
work = "2.10.0"
core-ktx = "1.15.0"
junit = "4.13.2"

[libraries]
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "core-ktx" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activity-compose" }
compose-ui = { module = "androidx.compose.ui:ui", version.ref = "compose-ui" }
compose-runtime = { module = "androidx.compose.runtime:runtime", version.ref = "compose-ui" }
compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview", version.ref = "compose-ui" }
material3 = { module = "androidx.compose.material3:material3", version.ref = "material3" }
datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigation" }
work-runtime-ktx = { module = "androidx.work:work-runtime-ktx", version.ref = "work" }
junit = { module = "junit:junit", version.ref = "junit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

- [ ] **Step 2: Fix project name in settings.gradle.kts**

Replace the entire `settings.gradle.kts` content with:

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "cigshop-accounting"
include(":app")
```

- [ ] **Step 3: Update root build.gradle.kts with version catalog**

Replace the entire `build.gradle.kts` content with:

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
```

- [ ] **Step 4: Update app/build.gradle.kts with all dependencies**

Replace the entire `app/build.gradle.kts` content with:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.cigshop.accounting"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cigshop.accounting"
        minSdk = 24
        targetSdk = 35

        buildConfigField("String", "DEFAULT_LANGUAGE", "\"ar\"")
        buildConfigField("String", "DEFAULT_LAYOUT_DIRECTION", "\"RTL\"")
        buildConfigField("String", "DEFAULT_CURRENCY_CODE", "\"ILS\"")
        buildConfigField("String", "DEFAULT_CURRENCY_SYMBOL", "\"₪\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.material3)
    implementation(libs.datastore.preferences)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.work.runtime.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
```

- [ ] **Step 5: Run Gradle sync to verify**

Run: `.\gradlew.bat --no-daemon dependencies --configuration debugCompileClasspath 2>&1 | Select-Object -Last 5`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 6: Commit**

```bash
git add gradle/libs.versions.toml settings.gradle.kts build.gradle.kts app/build.gradle.kts
git commit -m "chore: add version catalog and core dependencies (room, coroutines, nav, work)"
```

---

### Task 2: Navy-Orange Custom Material3 Theme

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/theme/Color.kt`
- Create: `app/src/main/java/com/cigshop/accounting/ui/theme/Type.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/ui/theme/AppTheme.kt`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/cigshop/accounting/theme/ColorTokensTest.kt`:

```kotlin
package com.cigshop.accounting.theme

import com.cigshop.accounting.ui.theme.NavyOrangeLightColors
import com.cigshop.accounting.ui.theme.NavyOrangeDarkColors
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ColorTokensTest {
    @Test
    fun `light color scheme is defined with navy primary`() {
        val colors = NavyOrangeLightColors
        assertNotNull(colors)
        // Navy primary: 0xFF000613
        assertNotEquals(0, colors.primary.value)
    }

    @Test
    fun `dark color scheme is defined`() {
        val colors = NavyOrangeDarkColors
        assertNotNull(colors)
        assertNotEquals(NavyOrangeLightColors.surface, colors.surface)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ColorTokensTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — `NavyOrangeLightColors` unresolved.

- [ ] **Step 3: Create Color.kt with Navy-Orange design tokens**

Create `app/src/main/java/com/cigshop/accounting/ui/theme/Color.kt`:

```kotlin
package com.cigshop.accounting.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Navy-Orange Design System: "The Precision Monolith"
// Source: merchant_vault/DESIGN.md

// Primary (The Anchor) — Navy
private val Navy = Color(0xFF000613)
private val DeepNavy = Color(0xFF001F3F)
private val LightNavy = Color(0xFFAAC7FF)
private val PaleNavy = Color(0xFFD6E3FF)

// Secondary (The Pulse) — Orange
private val DarkOrange = Color(0xFFA04100)
private val BrightOrange = Color(0xFFFF7A2E)
private val LightOrange = Color(0xFFFFB68C)
private val PaleOrange = Color(0xFFFFDBC9)

// Surface Neutrals
private val Surface = Color(0xFFFAF9FC)
private val SurfaceContainerLow = Color(0xFFF4F3F6)
private val SurfaceContainerHigh = Color(0xFFE3E2E5)
private val SurfaceWhite = Color(0xFFFFFFFF)

// Error
private val ErrorRed = Color(0xFFBA1A1A)
private val ErrorContainerLight = Color(0xFFFFDAD6)
private val OnErrorContainerDark = Color(0xFF410002)

// Dark surfaces
private val DarkSurface = Color(0xFF111318)
private val DarkSurfaceContainer = Color(0xFF1D1F24)
private val DarkSurfaceContainerHigh = Color(0xFF282A2F)

val NavyOrangeLightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = DeepNavy,
    onPrimaryContainer = PaleNavy,
    secondary = DarkOrange,
    onSecondary = Color.White,
    secondaryContainer = BrightOrange,
    onSecondaryContainer = Color(0xFF3A1500),
    surface = Surface,
    onSurface = Navy,
    surfaceVariant = SurfaceContainerLow,
    onSurfaceVariant = Color(0xFF44474E),
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainerLow,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerLowest = SurfaceWhite,
    background = Surface,
    onBackground = Navy,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerDark,
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
)

val NavyOrangeDarkColors = darkColorScheme(
    primary = LightNavy,
    onPrimary = Color(0xFF002F65),
    primaryContainer = DeepNavy,
    onPrimaryContainer = PaleNavy,
    secondary = LightOrange,
    onSecondary = Color(0xFF562000),
    secondaryContainer = Color(0xFF7A3100),
    onSecondaryContainer = PaleOrange,
    surface = DarkSurface,
    onSurface = SurfaceContainerHigh,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLow = Color(0xFF161820),
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerLowest = Color(0xFF0C0E13),
    background = DarkSurface,
    onBackground = SurfaceContainerHigh,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = ErrorContainerLight,
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
)
```

- [ ] **Step 4: Create Type.kt with typography scales**

Create `app/src/main/java/com/cigshop/accounting/ui/theme/Type.kt`:

```kotlin
package com.cigshop.accounting.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Typography scales from DESIGN.md
// Font: Plus Jakarta Sans (add .ttf files to res/font/ when available)
// Fallback: system default sans-serif
val AppTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.5).sp, // -2% tightening per DESIGN.md
    ),
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.25).sp,
    ),
    displaySmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp, // 1.75rem per DESIGN.md
        lineHeight = 36.sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp, // 0.875rem per DESIGN.md
        lineHeight = 21.sp, // 1.5× line height per DESIGN.md
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, // SemiBold per DESIGN.md for numeric labels
        fontSize = 12.sp, // 0.75rem
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)
```

- [ ] **Step 5: Update AppTheme.kt to use custom colors and typography**

Replace the entire `app/src/main/java/com/cigshop/accounting/ui/theme/AppTheme.kt` with:

```kotlin
package com.cigshop.accounting.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun AppTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDarkTheme) NavyOrangeDarkColors else NavyOrangeLightColors,
        typography = AppTypography,
        content = content
    )
}
```

- [ ] **Step 6: Run tests to verify**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ColorTokensTest" --tests "*ThemeModeTest" 2>&1 | Select-Object -Last 10`
Expected: PASS (both tests).

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/theme/Color.kt app/src/main/java/com/cigshop/accounting/ui/theme/Type.kt app/src/main/java/com/cigshop/accounting/ui/theme/AppTheme.kt app/src/test/java/com/cigshop/accounting/theme/ColorTokensTest.kt
git commit -m "feat: implement navy-orange custom material3 theme with design system tokens"
```

---

### Task 3: Central Money Formatter for ILS and Shekel Symbol

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/i18n/MoneyFormatter.kt`
- Test: `app/src/test/java/com/cigshop/accounting/i18n/MoneyFormatterTest.kt`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/cigshop/accounting/i18n/MoneyFormatterTest.kt`:

```kotlin
package com.cigshop.accounting.i18n

import com.cigshop.accounting.core.i18n.MoneyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class MoneyFormatterTest {
    @Test
    fun `currency code is ILS`() {
        assertEquals("ILS", MoneyFormatter.currencyCode)
    }

    @Test
    fun `format includes shekel symbol`() {
        val result = MoneyFormatter.format(BigDecimal("1250.50"))
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }

    @Test
    fun `format shows two decimal places`() {
        val result = MoneyFormatter.format(BigDecimal("100"))
        assertTrue("Expected .00 in '$result'", result.contains("100.00") || result.contains("100,00"))
    }

    @Test
    fun `format zero amount`() {
        val result = MoneyFormatter.format(BigDecimal.ZERO)
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }

    @Test
    fun `format large amount with grouping`() {
        val result = MoneyFormatter.format(BigDecimal("1000000.99"))
        assertTrue("Expected ₪ in '$result'", result.contains("₪"))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "*MoneyFormatterTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — `MoneyFormatter` unresolved.

- [ ] **Step 3: Write minimal implementation**

Create `app/src/main/java/com/cigshop/accounting/core/i18n/MoneyFormatter.kt`:

```kotlin
package com.cigshop.accounting.core.i18n

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object MoneyFormatter {
    const val currencyCode = "ILS"
    const val currencySymbol = "₪"

    private val symbols = DecimalFormatSymbols(Locale("he", "IL")).apply {
        currencySymbol = "₪"
    }

    private val formatter = DecimalFormat("₪ #,##0.00", symbols)

    fun format(amount: BigDecimal): String = formatter.format(amount)
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `.\gradlew.bat testDebugUnitTest --tests "*MoneyFormatterTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/i18n/MoneyFormatter.kt app/src/test/java/com/cigshop/accounting/i18n/MoneyFormatterTest.kt
git commit -m "feat: add centralized ils shekel money formatter"
```

---

### Task 4: Domain Enums + PaymentCalculator

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/model/Enums.kt`
- Create: `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentResult.kt`
- Create: `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentCalculator.kt`
- Test: `app/src/test/java/com/cigshop/accounting/model/DomainEnumsTest.kt`
- Test: `app/src/test/java/com/cigshop/accounting/payments/PaymentCalculatorTest.kt`

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/java/com/cigshop/accounting/model/DomainEnumsTest.kt`:

```kotlin
package com.cigshop.accounting.model

import com.cigshop.accounting.core.model.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainEnumsTest {
    @Test
    fun `role enum has super admin, admin, accountant`() {
        assertArrayEquals(
            arrayOf("SUPER_ADMIN", "ADMIN", "ACCOUNTANT"),
            Role.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `transaction type has sale and purchase`() {
        assertEquals(2, TransactionType.entries.size)
        assertEquals("SALE", TransactionType.SALE.name)
        assertEquals("PURCHASE", TransactionType.PURCHASE.name)
    }

    @Test
    fun `party type has customer and supplier`() {
        assertEquals(2, PartyType.entries.size)
    }

    @Test
    fun `quantity mode has piece and gram only`() {
        assertArrayEquals(
            arrayOf("PIECE", "GRAM"),
            QuantityMode.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `payment mode has full, partial, credit`() {
        assertArrayEquals(
            arrayOf("FULL", "PARTIAL", "CREDIT"),
            PaymentMode.entries.map { it.name }.toTypedArray()
        )
    }

    @Test
    fun `record status has active, void, closed`() {
        assertEquals(3, RecordStatus.entries.size)
    }

    @Test
    fun `sync state has local_only, synced, conflict`() {
        assertEquals(3, SyncState.entries.size)
    }
}
```

Create `app/src/test/java/com/cigshop/accounting/payments/PaymentCalculatorTest.kt`:

```kotlin
package com.cigshop.accounting.payments

import com.cigshop.accounting.core.model.PaymentMode
import com.cigshop.accounting.domain.payments.PaymentCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class PaymentCalculatorTest {
    @Test
    fun `full payment sets due to zero`() {
        val result = PaymentCalculator.calculate(
            netTotal = BigDecimal("500.00"),
            mode = PaymentMode.FULL,
            paidAmount = BigDecimal("500.00")
        )
        assertEquals(BigDecimal.ZERO, result.dueAmount)
        assertEquals(BigDecimal("500.00"), result.paidAmount)
        assertEquals(true, result.isSettled)
    }

    @Test
    fun `partial payment generates due amount`() {
        val result = PaymentCalculator.calculate(
            netTotal = BigDecimal("100.00"),
            mode = PaymentMode.PARTIAL,
            paidAmount = BigDecimal("40.00")
        )
        assertEquals(BigDecimal("60.00"), result.dueAmount)
        assertEquals(BigDecimal("40.00"), result.paidAmount)
        assertEquals(false, result.isSettled)
    }

    @Test
    fun `credit payment with zero paid`() {
        val result = PaymentCalculator.calculate(
            netTotal = BigDecimal("200.00"),
            mode = PaymentMode.CREDIT,
            paidAmount = BigDecimal.ZERO
        )
        assertEquals(BigDecimal("200.00"), result.dueAmount)
        assertEquals(BigDecimal.ZERO, result.paidAmount)
        assertEquals(false, result.isSettled)
    }

    @Test
    fun `credit payment with optional down payment`() {
        val result = PaymentCalculator.calculate(
            netTotal = BigDecimal("300.00"),
            mode = PaymentMode.CREDIT,
            paidAmount = BigDecimal("50.00")
        )
        assertEquals(BigDecimal("250.00"), result.dueAmount)
        assertEquals(BigDecimal("50.00"), result.paidAmount)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "*DomainEnumsTest" --tests "*PaymentCalculatorTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Write minimal implementation**

Create `app/src/main/java/com/cigshop/accounting/core/model/Enums.kt`:

```kotlin
package com.cigshop.accounting.core.model

enum class Role { SUPER_ADMIN, ADMIN, ACCOUNTANT }
enum class TransactionType { SALE, PURCHASE }
enum class PartyType { CUSTOMER, SUPPLIER }
enum class QuantityMode { PIECE, GRAM }
enum class PaymentMode { FULL, PARTIAL, CREDIT }
enum class RecordStatus { ACTIVE, VOID, CLOSED }
enum class SyncState { LOCAL_ONLY, SYNCED, CONFLICT }
```

Create `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentResult.kt`:

```kotlin
package com.cigshop.accounting.domain.payments

import java.math.BigDecimal

data class PaymentResult(
    val paidAmount: BigDecimal,
    val dueAmount: BigDecimal,
    val isSettled: Boolean
)
```

Create `app/src/main/java/com/cigshop/accounting/domain/payments/PaymentCalculator.kt`:

```kotlin
package com.cigshop.accounting.domain.payments

import com.cigshop.accounting.core.model.PaymentMode
import java.math.BigDecimal

object PaymentCalculator {
    fun calculate(
        netTotal: BigDecimal,
        mode: PaymentMode,
        paidAmount: BigDecimal
    ): PaymentResult {
        val effectivePaid = when (mode) {
            PaymentMode.FULL -> netTotal
            PaymentMode.PARTIAL, PaymentMode.CREDIT -> paidAmount
        }
        val due = netTotal.subtract(effectivePaid)
        return PaymentResult(
            paidAmount = effectivePaid,
            dueAmount = due,
            isSettled = due.compareTo(BigDecimal.ZERO) == 0
        )
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "*DomainEnumsTest" --tests "*PaymentCalculatorTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/model/Enums.kt app/src/main/java/com/cigshop/accounting/domain/payments app/src/test/java/com/cigshop/accounting/model/DomainEnumsTest.kt app/src/test/java/com/cigshop/accounting/payments/PaymentCalculatorTest.kt
git commit -m "feat: add domain enums and payment calculator with full partial credit modes"
```

---

### Task 5: ExpenseCategorySeeder + PermissionPolicy + OverdueAlertService

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/domain/expenses/ExpenseCategorySeeder.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/security/PermissionPolicy.kt`
- Create: `app/src/main/java/com/cigshop/accounting/domain/alerts/OverdueAlertService.kt`
- Test: `app/src/test/java/com/cigshop/accounting/expenses/ExpenseCategorySeederTest.kt`
- Test: `app/src/test/java/com/cigshop/accounting/security/PermissionPolicyTest.kt`
- Test: `app/src/test/java/com/cigshop/accounting/alerts/OverdueAlertServiceTest.kt`

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/java/com/cigshop/accounting/expenses/ExpenseCategorySeederTest.kt`:

```kotlin
package com.cigshop.accounting.expenses

import com.cigshop.accounting.domain.expenses.ExpenseCategorySeeder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseCategorySeederTest {
    @Test
    fun `includes required shop categories`() {
        val names = ExpenseCategorySeeder.defaultCategories().map { it.name }
        assertEquals(listOf("Electricity", "Salaries", "Transportation", "Other"), names)
    }

    @Test
    fun `all categories are system defaults`() {
        assertTrue(ExpenseCategorySeeder.defaultCategories().all { it.isSystemDefault })
    }

    @Test
    fun `each category has a unique code`() {
        val codes = ExpenseCategorySeeder.defaultCategories().map { it.code }
        assertEquals(codes.size, codes.toSet().size)
    }
}
```

Create `app/src/test/java/com/cigshop/accounting/security/PermissionPolicyTest.kt`:

```kotlin
package com.cigshop.accounting.security

import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {
    @Test
    fun `super admin can access any user profile`() {
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.SUPER_ADMIN))
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.ADMIN))
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.ACCOUNTANT))
    }

    @Test
    fun `admin cannot access super admin profile`() {
        assertFalse(PermissionPolicy.canAccessUserProfile(Role.ADMIN, Role.SUPER_ADMIN))
    }

    @Test
    fun `admin can access admin and accountant profiles`() {
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.ADMIN, Role.ADMIN))
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.ADMIN, Role.ACCOUNTANT))
    }

    @Test
    fun `accountant cannot manage users`() {
        assertFalse(PermissionPolicy.canManageUsers(Role.ACCOUNTANT))
    }

    @Test
    fun `admin can manage non-super-admin users`() {
        assertTrue(PermissionPolicy.canManageUsers(Role.ADMIN))
    }

    @Test
    fun `accountant cannot access system settings`() {
        assertFalse(PermissionPolicy.canAccessSystemSettings(Role.ACCOUNTANT))
    }
}
```

Create `app/src/test/java/com/cigshop/accounting/alerts/OverdueAlertServiceTest.kt`:

```kotlin
package com.cigshop.accounting.alerts

import com.cigshop.accounting.domain.alerts.AlertSeverity
import com.cigshop.accounting.domain.alerts.OverdueAlertService
import org.junit.Assert.assertEquals
import org.junit.Test

class OverdueAlertServiceTest {
    @Test
    fun `escalation days are 3, 7, 15, 30`() {
        assertEquals(listOf(3, 7, 15, 30), OverdueAlertService.escalationDays())
    }

    @Test
    fun `severity for 1 day overdue is LOW`() {
        assertEquals(AlertSeverity.LOW, OverdueAlertService.severityForDaysOverdue(1))
    }

    @Test
    fun `severity for 7 days overdue is MEDIUM`() {
        assertEquals(AlertSeverity.MEDIUM, OverdueAlertService.severityForDaysOverdue(7))
    }

    @Test
    fun `severity for 15 days overdue is HIGH`() {
        assertEquals(AlertSeverity.HIGH, OverdueAlertService.severityForDaysOverdue(15))
    }

    @Test
    fun `severity for 30 or more days overdue is CRITICAL`() {
        assertEquals(AlertSeverity.CRITICAL, OverdueAlertService.severityForDaysOverdue(30))
        assertEquals(AlertSeverity.CRITICAL, OverdueAlertService.severityForDaysOverdue(45))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ExpenseCategorySeederTest" --tests "*PermissionPolicyTest" --tests "*OverdueAlertServiceTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — all three classes unresolved.

- [ ] **Step 3: Write minimal implementation**

Create `app/src/main/java/com/cigshop/accounting/domain/expenses/ExpenseCategorySeeder.kt`:

```kotlin
package com.cigshop.accounting.domain.expenses

data class DefaultCategory(
    val code: String,
    val name: String,
    val isSystemDefault: Boolean = true
)

object ExpenseCategorySeeder {
    fun defaultCategories(): List<DefaultCategory> = listOf(
        DefaultCategory(code = "ELECTRICITY", name = "Electricity"),
        DefaultCategory(code = "SALARIES", name = "Salaries"),
        DefaultCategory(code = "TRANSPORTATION", name = "Transportation"),
        DefaultCategory(code = "OTHER", name = "Other"),
    )
}
```

Create `app/src/main/java/com/cigshop/accounting/core/security/PermissionPolicy.kt`:

```kotlin
package com.cigshop.accounting.core.security

import com.cigshop.accounting.core.model.Role

object PermissionPolicy {
    fun canAccessUserProfile(actor: Role, target: Role): Boolean = when {
        actor == Role.SUPER_ADMIN -> true
        actor == Role.ADMIN && target == Role.SUPER_ADMIN -> false
        actor == Role.ADMIN -> true
        else -> false
    }

    fun canManageUsers(actor: Role): Boolean = when (actor) {
        Role.SUPER_ADMIN, Role.ADMIN -> true
        Role.ACCOUNTANT -> false
    }

    fun canAccessSystemSettings(actor: Role): Boolean = when (actor) {
        Role.SUPER_ADMIN -> true
        Role.ADMIN, Role.ACCOUNTANT -> false
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/domain/alerts/OverdueAlertService.kt`:

```kotlin
package com.cigshop.accounting.domain.alerts

enum class AlertSeverity { LOW, MEDIUM, HIGH, CRITICAL }

object OverdueAlertService {
    fun escalationDays(): List<Int> = listOf(3, 7, 15, 30)

    fun severityForDaysOverdue(days: Int): AlertSeverity = when {
        days >= 30 -> AlertSeverity.CRITICAL
        days >= 15 -> AlertSeverity.HIGH
        days >= 7 -> AlertSeverity.MEDIUM
        else -> AlertSeverity.LOW
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ExpenseCategorySeederTest" --tests "*PermissionPolicyTest" --tests "*OverdueAlertServiceTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/domain/expenses app/src/main/java/com/cigshop/accounting/core/security app/src/main/java/com/cigshop/accounting/domain/alerts app/src/test/java/com/cigshop/accounting/expenses app/src/test/java/com/cigshop/accounting/security app/src/test/java/com/cigshop/accounting/alerts
git commit -m "feat: add expense categories, role permission policy, and overdue alert service"
```

---

### Task 6: Room Entities (All 14 Entities)

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/CustomerEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SupplierEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ProductEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionLineEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/PaymentEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseCategoryEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/LedgerEntryEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AlertEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SyncQueueEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AuditLogEntity.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserPreferenceEntity.kt`
- Test: `app/src/test/java/com/cigshop/accounting/db/EntityConstructionTest.kt`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/cigshop/accounting/db/EntityConstructionTest.kt`:

```kotlin
package com.cigshop.accounting.db

import com.cigshop.accounting.core.local.db.entity.*
import com.cigshop.accounting.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class EntityConstructionTest {
    @Test
    fun `product entity with gram mode uses grams only`() {
        val p = ProductEntity(
            id = "p1", shopId = "s1", name = "تبغ", sku = "TBG-001",
            quantityMode = QuantityMode.GRAM, pieceQty = 0, gramQty = 450,
            unitPrice = BigDecimal("12.50"), minThreshold = 100
        )
        assertEquals(QuantityMode.GRAM, p.quantityMode)
        assertEquals(450, p.gramQty)
        assertEquals(0, p.pieceQty)
    }

    @Test
    fun `product entity with piece mode uses pieces only`() {
        val p = ProductEntity(
            id = "p2", shopId = "s1", name = "سيجار", sku = "CIG-001",
            quantityMode = QuantityMode.PIECE, pieceQty = 25, gramQty = 0,
            unitPrice = BigDecimal("45.00"), minThreshold = 5
        )
        assertEquals(QuantityMode.PIECE, p.quantityMode)
        assertEquals(25, p.pieceQty)
    }

    @Test
    fun `customer entity has opening balance`() {
        val c = CustomerEntity(
            id = "c1", shopId = "s1", name = "أحمد", phone = "050-1234567",
            address = "تل أبيب", openingBalance = BigDecimal("150.00"),
            status = RecordStatus.ACTIVE
        )
        assertEquals(BigDecimal("150.00"), c.openingBalance)
        assertEquals(RecordStatus.ACTIVE, c.status)
    }

    @Test
    fun `transaction entity carries payment mode and currency`() {
        val t = TransactionEntity(
            id = "tx1", shopId = "s1", type = TransactionType.SALE,
            partyType = PartyType.CUSTOMER, partyId = "c1",
            subtotal = BigDecimal("200.00"), discount = BigDecimal.ZERO,
            tax = BigDecimal.ZERO, netTotal = BigDecimal("200.00"),
            paymentMode = PaymentMode.PARTIAL,
            paidAmount = BigDecimal("100.00"), dueAmount = BigDecimal("100.00"),
            dueDate = 1712620800000L, currencyCode = "ILS",
            status = RecordStatus.ACTIVE, createdAt = System.currentTimeMillis()
        )
        assertEquals(PaymentMode.PARTIAL, t.paymentMode)
        assertEquals("ILS", t.currencyCode)
        assertEquals(BigDecimal("100.00"), t.dueAmount)
    }

    @Test
    fun `expense entity with category and payment`() {
        val e = ExpenseEntity(
            id = "e1", shopId = "s1", categoryId = "cat-elec",
            amount = BigDecimal("350.00"), currencyCode = "ILS",
            paymentMode = PaymentMode.FULL,
            paidAmount = BigDecimal("350.00"), dueAmount = BigDecimal.ZERO,
            dueDate = null, supplierId = null, notes = "فاتورة كهرباء",
            receiptUrl = null, status = RecordStatus.ACTIVE,
            createdAt = System.currentTimeMillis()
        )
        assertEquals("cat-elec", e.categoryId)
        assertEquals(PaymentMode.FULL, e.paymentMode)
    }

    @Test
    fun `sync queue entity tracks pending operations`() {
        val sq = SyncQueueEntity(
            id = "sq1", entityType = "TRANSACTION", entityId = "tx1",
            operation = "UPSERT", localVersion = 1,
            queuedAt = System.currentTimeMillis(), retryCount = 0, lastError = null
        )
        assertEquals("UPSERT", sq.operation)
        assertEquals(0, sq.retryCount)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "*EntityConstructionTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — entity classes unresolved.

- [ ] **Step 3: Create all entity files**

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.Role

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val role: Role,
    val name: String,
    val phone: String,
    val email: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/CustomerEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.RecordStatus
import java.math.BigDecimal

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val name: String,
    val phone: String,
    val address: String,
    @ColumnInfo(name = "opening_balance") val openingBalance: BigDecimal,
    val status: RecordStatus = RecordStatus.ACTIVE
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SupplierEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.RecordStatus
import java.math.BigDecimal

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val name: String,
    val phone: String,
    val address: String,
    @ColumnInfo(name = "opening_balance") val openingBalance: BigDecimal,
    val status: RecordStatus = RecordStatus.ACTIVE
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ProductEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.QuantityMode
import java.math.BigDecimal

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val name: String,
    val sku: String,
    @ColumnInfo(name = "quantity_mode") val quantityMode: QuantityMode,
    @ColumnInfo(name = "piece_qty") val pieceQty: Int = 0,
    @ColumnInfo(name = "gram_qty") val gramQty: Int = 0,
    @ColumnInfo(name = "unit_price") val unitPrice: BigDecimal,
    @ColumnInfo(name = "min_threshold") val minThreshold: Int = 0
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.*
import java.math.BigDecimal

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val type: TransactionType,
    @ColumnInfo(name = "party_type") val partyType: PartyType,
    @ColumnInfo(name = "party_id") val partyId: String,
    val subtotal: BigDecimal,
    val discount: BigDecimal,
    val tax: BigDecimal,
    @ColumnInfo(name = "net_total") val netTotal: BigDecimal,
    @ColumnInfo(name = "payment_mode") val paymentMode: PaymentMode,
    @ColumnInfo(name = "paid_amount") val paidAmount: BigDecimal,
    @ColumnInfo(name = "due_amount") val dueAmount: BigDecimal,
    @ColumnInfo(name = "due_date") val dueDate: Long? = null,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "ILS",
    val status: RecordStatus = RecordStatus.ACTIVE,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/TransactionLineEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.QuantityMode
import java.math.BigDecimal

@Entity(
    tableName = "transaction_lines",
    foreignKeys = [ForeignKey(
        entity = TransactionEntity::class,
        parentColumns = ["id"],
        childColumns = ["transaction_id"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class TransactionLineEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "transaction_id", index = true) val transactionId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "quantity_mode") val quantityMode: QuantityMode,
    @ColumnInfo(name = "qty_piece") val qtyPiece: Int = 0,
    @ColumnInfo(name = "qty_grams") val qtyGrams: Int = 0,
    @ColumnInfo(name = "unit_price") val unitPrice: BigDecimal,
    @ColumnInfo(name = "line_total") val lineTotal: BigDecimal
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/PaymentEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    val direction: String,
    val amount: BigDecimal,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "ILS",
    val method: String,
    @ColumnInfo(name = "paid_at") val paidAt: Long = System.currentTimeMillis(),
    val notes: String? = null
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cigshop.accounting.core.model.PaymentMode
import com.cigshop.accounting.core.model.RecordStatus
import java.math.BigDecimal

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val amount: BigDecimal,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "ILS",
    @ColumnInfo(name = "payment_mode") val paymentMode: PaymentMode,
    @ColumnInfo(name = "paid_amount") val paidAmount: BigDecimal,
    @ColumnInfo(name = "due_amount") val dueAmount: BigDecimal,
    @ColumnInfo(name = "due_date") val dueDate: Long? = null,
    @ColumnInfo(name = "supplier_id") val supplierId: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "receipt_url") val receiptUrl: String? = null,
    val status: RecordStatus = RecordStatus.ACTIVE,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/ExpenseCategoryEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "expense_categories")
data class ExpenseCategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    val code: String,
    val name: String,
    @ColumnInfo(name = "is_system_default") val isSystemDefault: Boolean = false
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/LedgerEntryEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal

@Entity(tableName = "ledger_entries")
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    @ColumnInfo(name = "source_type") val sourceType: String,
    @ColumnInfo(name = "source_id") val sourceId: String,
    @ColumnInfo(name = "debit_account") val debitAccount: String,
    @ColumnInfo(name = "credit_account") val creditAccount: String,
    val amount: BigDecimal,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "ILS",
    @ColumnInfo(name = "posted_at") val postedAt: Long = System.currentTimeMillis()
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AlertEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    @ColumnInfo(name = "alert_type") val alertType: String,
    @ColumnInfo(name = "source_id") val sourceId: String,
    @ColumnInfo(name = "due_date") val dueDate: Long,
    @ColumnInfo(name = "days_overdue") val daysOverdue: Int = 0,
    val severity: String,
    val status: String = "ACTIVE",
    @ColumnInfo(name = "last_notified_at") val lastNotifiedAt: Long? = null
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/SyncQueueEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: String,
    @ColumnInfo(name = "local_version") val localVersion: Int = 1,
    @ColumnInfo(name = "queued_at") val queuedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/AuditLogEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shop_id") val shopId: String,
    @ColumnInfo(name = "actor_user_id") val actorUserId: String,
    val action: String,
    @ColumnInfo(name = "target_type") val targetType: String,
    @ColumnInfo(name = "target_id") val targetId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/entity/UserPreferenceEntity.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "language_code") val languageCode: String = "ar",
    @ColumnInfo(name = "layout_direction") val layoutDirection: String = "RTL",
    @ColumnInfo(name = "theme_mode") val themeMode: String = "SYSTEM",
    @ColumnInfo(name = "number_style") val numberStyle: String = "WESTERN",
    @ColumnInfo(name = "currency_code") val currencyCode: String = "ILS",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
```

- [ ] **Step 4: Run test to verify it passes**

Run: `.\gradlew.bat testDebugUnitTest --tests "*EntityConstructionTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/local/db/entity app/src/test/java/com/cigshop/accounting/db/EntityConstructionTest.kt
git commit -m "feat: add room entities for all 14 domain objects"
```

---

### Task 7: Type Converters + DAOs + AppDatabase

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/converter/Converters.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ProductDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/CustomerDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SupplierDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/TransactionDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ExpenseDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/AlertDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SyncQueueDao.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/local/db/AppDatabase.kt`
- Test: `app/src/test/java/com/cigshop/accounting/db/ConvertersTest.kt`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/cigshop/accounting/db/ConvertersTest.kt`:

```kotlin
package com.cigshop.accounting.db

import com.cigshop.accounting.core.local.db.converter.Converters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun `BigDecimal round trip`() {
        val original = BigDecimal("1234.56")
        val stored = converters.fromBigDecimal(original)
        val restored = converters.toBigDecimal(stored)
        assertEquals(0, original.compareTo(restored))
    }

    @Test
    fun `null BigDecimal round trip`() {
        assertNull(converters.fromBigDecimal(null))
        assertNull(converters.toBigDecimal(null))
    }

    @Test
    fun `BigDecimal preserves decimal precision`() {
        val original = BigDecimal("0.10")
        val stored = converters.fromBigDecimal(original)
        val restored = converters.toBigDecimal(stored)
        assertEquals("0.10", restored?.toPlainString())
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ConvertersTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — `Converters` unresolved.

- [ ] **Step 3: Create converters, DAOs, and database**

Create `app/src/main/java/com/cigshop/accounting/core/local/db/converter/Converters.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.converter

import androidx.room.TypeConverter
import com.cigshop.accounting.core.model.*
import java.math.BigDecimal

class Converters {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? = value?.let { BigDecimal(it) }

    @TypeConverter
    fun fromRole(value: Role): String = value.name

    @TypeConverter
    fun toRole(value: String): Role = Role.valueOf(value)

    @TypeConverter
    fun fromQuantityMode(value: QuantityMode): String = value.name

    @TypeConverter
    fun toQuantityMode(value: String): QuantityMode = QuantityMode.valueOf(value)

    @TypeConverter
    fun fromPaymentMode(value: PaymentMode): String = value.name

    @TypeConverter
    fun toPaymentMode(value: String): PaymentMode = PaymentMode.valueOf(value)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromPartyType(value: PartyType): String = value.name

    @TypeConverter
    fun toPartyType(value: String): PartyType = PartyType.valueOf(value)

    @TypeConverter
    fun fromRecordStatus(value: RecordStatus): String = value.name

    @TypeConverter
    fun toRecordStatus(value: String): RecordStatus = RecordStatus.valueOf(value)

    @TypeConverter
    fun fromSyncState(value: SyncState): String = value.name

    @TypeConverter
    fun toSyncState(value: String): SyncState = SyncState.valueOf(value)
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ProductDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.ProductEntity
import com.cigshop.accounting.core.model.QuantityMode
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(products: List<ProductEntity>)

    @Query("SELECT * FROM products WHERE shop_id = :shopId ORDER BY name")
    fun getAllByShop(shopId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE shop_id = :shopId AND quantity_mode = :mode")
    fun getByQuantityMode(shopId: String, mode: QuantityMode): Flow<List<ProductEntity>>

    @Delete
    suspend fun delete(product: ProductEntity)
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/CustomerDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.CustomerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: CustomerEntity)

    @Query("SELECT * FROM customers WHERE shop_id = :shopId ORDER BY name")
    fun getAllByShop(shopId: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE shop_id = :shopId AND status = 'ACTIVE'")
    fun getActiveByShop(shopId: String): Flow<List<CustomerEntity>>

    @Delete
    suspend fun delete(customer: CustomerEntity)
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SupplierDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SupplierDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(supplier: SupplierEntity)

    @Query("SELECT * FROM suppliers WHERE shop_id = :shopId ORDER BY name")
    fun getAllByShop(shopId: String): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id")
    suspend fun getById(id: String): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE shop_id = :shopId AND status = 'ACTIVE'")
    fun getActiveByShop(shopId: String): Flow<List<SupplierEntity>>

    @Delete
    suspend fun delete(supplier: SupplierEntity)
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/TransactionDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.TransactionEntity
import com.cigshop.accounting.core.local.db.entity.TransactionLineEntity
import com.cigshop.accounting.core.local.db.entity.PaymentEntity
import com.cigshop.accounting.core.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLines(lines: List<TransactionLineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity)

    @Query("SELECT * FROM transactions WHERE shop_id = :shopId ORDER BY created_at DESC")
    fun getAllByShop(shopId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE shop_id = :shopId AND type = :type ORDER BY created_at DESC")
    fun getByType(shopId: String, type: TransactionType): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transaction_lines WHERE transaction_id = :transactionId")
    suspend fun getLinesForTransaction(transactionId: String): List<TransactionLineEntity>

    @Query("SELECT * FROM transactions WHERE shop_id = :shopId AND due_amount > 0 AND status = 'ACTIVE'")
    fun getWithOutstandingDues(shopId: String): Flow<List<TransactionEntity>>
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/ExpenseDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.ExpenseEntity
import com.cigshop.accounting.core.local.db.entity.ExpenseCategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: ExpenseCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<ExpenseCategoryEntity>)

    @Query("SELECT * FROM expenses WHERE shop_id = :shopId ORDER BY created_at DESC")
    fun getAllByShop(shopId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE shop_id = :shopId AND category_id = :categoryId ORDER BY created_at DESC")
    fun getByCategory(shopId: String, categoryId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expense_categories WHERE shop_id = :shopId ORDER BY name")
    fun getCategoriesByShop(shopId: String): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expenses WHERE shop_id = :shopId AND due_amount > 0 AND status = 'ACTIVE'")
    fun getWithOutstandingDues(shopId: String): Flow<List<ExpenseEntity>>
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/AlertDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.AlertEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlertDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alert: AlertEntity)

    @Query("SELECT * FROM alerts WHERE shop_id = :shopId AND status = 'ACTIVE' ORDER BY days_overdue DESC")
    fun getActiveByShop(shopId: String): Flow<List<AlertEntity>>

    @Query("UPDATE alerts SET status = 'DISMISSED' WHERE id = :id")
    suspend fun dismiss(id: String)
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/dao/SyncQueueDao.kt`:

```kotlin
package com.cigshop.accounting.core.local.db.dao

import androidx.room.*
import com.cigshop.accounting.core.local.db.entity.SyncQueueEntity

@Dao
interface SyncQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: SyncQueueEntity)

    @Query("SELECT * FROM sync_queue ORDER BY queued_at ASC")
    suspend fun getPending(): List<SyncQueueEntity>

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun remove(id: String)

    @Query("UPDATE sync_queue SET retry_count = retry_count + 1, last_error = :error WHERE id = :id")
    suspend fun markRetry(id: String, error: String)

    @Query("SELECT COUNT(*) FROM sync_queue")
    suspend fun pendingCount(): Int
}
```

Create `app/src/main/java/com/cigshop/accounting/core/local/db/AppDatabase.kt`:

```kotlin
package com.cigshop.accounting.core.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.cigshop.accounting.core.local.db.converter.Converters
import com.cigshop.accounting.core.local.db.dao.*
import com.cigshop.accounting.core.local.db.entity.*

@Database(
    entities = [
        UserEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        ProductEntity::class,
        TransactionEntity::class,
        TransactionLineEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        ExpenseCategoryEntity::class,
        LedgerEntryEntity::class,
        AlertEntity::class,
        SyncQueueEntity::class,
        AuditLogEntity::class,
        UserPreferenceEntity::class,
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun customerDao(): CustomerDao
    abstract fun supplierDao(): SupplierDao
    abstract fun transactionDao(): TransactionDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun alertDao(): AlertDao
    abstract fun syncQueueDao(): SyncQueueDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cigshop_accounting.db"
                ).build().also { INSTANCE = it }
            }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "*ConvertersTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/local/db app/src/test/java/com/cigshop/accounting/db/ConvertersTest.kt
git commit -m "feat: add type converters, daos, and app database for all entities"
```

---

### Task 8: Sync Infrastructure

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/core/sync/SyncQueueRepository.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/sync/BootstrapCloudPullUseCase.kt`
- Create: `app/src/main/java/com/cigshop/accounting/core/sync/SyncWorker.kt`
- Test: `app/src/test/java/com/cigshop/accounting/sync/SyncQueueRepositoryTest.kt`
- Test: `app/src/test/java/com/cigshop/accounting/sync/BootstrapCloudPullUseCaseTest.kt`

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/java/com/cigshop/accounting/sync/SyncQueueRepositoryTest.kt`:

```kotlin
package com.cigshop.accounting.sync

import com.cigshop.accounting.core.sync.InMemorySyncQueue
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncQueueRepositoryTest {
    @Test
    fun `enqueue adds pending record`() {
        val queue = InMemorySyncQueue()
        queue.enqueue("TRANSACTION", "tx1", "UPSERT")
        assertEquals(1, queue.pending().size)
    }

    @Test
    fun `remove clears specific entry`() {
        val queue = InMemorySyncQueue()
        queue.enqueue("TRANSACTION", "tx1", "UPSERT")
        queue.enqueue("EXPENSE", "e1", "UPSERT")
        queue.remove("tx1")
        assertEquals(1, queue.pending().size)
        assertEquals("e1", queue.pending().first().entityId)
    }

    @Test
    fun `empty queue returns no pending`() {
        val queue = InMemorySyncQueue()
        assertEquals(0, queue.pending().size)
    }
}
```

Create `app/src/test/java/com/cigshop/accounting/sync/BootstrapCloudPullUseCaseTest.kt`:

```kotlin
package com.cigshop.accounting.sync

import com.cigshop.accounting.core.sync.BootstrapCloudPullUseCase
import com.cigshop.accounting.core.sync.BootstrapLocal
import com.cigshop.accounting.core.sync.BootstrapRemote
import org.junit.Assert.assertEquals
import org.junit.Test

class BootstrapCloudPullUseCaseTest {
    @Test
    fun `pulls cloud data when local is empty`() {
        val local = FakeLocal(empty = true)
        val remote = FakeRemote(recordCount = 5)
        BootstrapCloudPullUseCase(local, remote).execute()
        assertEquals(5, local.insertedCount)
    }

    @Test
    fun `skips pull when local has data`() {
        val local = FakeLocal(empty = false)
        val remote = FakeRemote(recordCount = 5)
        BootstrapCloudPullUseCase(local, remote).execute()
        assertEquals(0, local.insertedCount)
    }

    private class FakeLocal(private val empty: Boolean) : BootstrapLocal {
        var insertedCount = 0
        override fun isEmpty(): Boolean = empty
        override fun insertSnapshot(records: List<String>) { insertedCount = records.size }
    }

    private class FakeRemote(private val recordCount: Int) : BootstrapRemote {
        override fun fetchSnapshot(): List<String> = (1..recordCount).map { "record-$it" }
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "*SyncQueueRepositoryTest" --tests "*BootstrapCloudPullUseCaseTest" 2>&1 | Select-Object -Last 10`
Expected: FAIL — unresolved references.

- [ ] **Step 3: Write minimal implementation**

Create `app/src/main/java/com/cigshop/accounting/core/sync/SyncQueueRepository.kt`:

```kotlin
package com.cigshop.accounting.core.sync

data class SyncEntry(
    val entityType: String,
    val entityId: String,
    val operation: String
)

interface SyncQueue {
    fun enqueue(entityType: String, entityId: String, operation: String)
    fun pending(): List<SyncEntry>
    fun remove(entityId: String)
}

class InMemorySyncQueue : SyncQueue {
    private val entries = mutableListOf<SyncEntry>()

    override fun enqueue(entityType: String, entityId: String, operation: String) {
        entries += SyncEntry(entityType, entityId, operation)
    }

    override fun pending(): List<SyncEntry> = entries.toList()

    override fun remove(entityId: String) {
        entries.removeAll { it.entityId == entityId }
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/core/sync/BootstrapCloudPullUseCase.kt`:

```kotlin
package com.cigshop.accounting.core.sync

interface BootstrapLocal {
    fun isEmpty(): Boolean
    fun insertSnapshot(records: List<String>)
}

interface BootstrapRemote {
    fun fetchSnapshot(): List<String>
}

class BootstrapCloudPullUseCase(
    private val local: BootstrapLocal,
    private val remote: BootstrapRemote
) {
    fun execute() {
        if (local.isEmpty()) {
            local.insertSnapshot(remote.fetchSnapshot())
        }
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/core/sync/SyncWorker.kt`:

```kotlin
package com.cigshop.accounting.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Phase 1: Push local pending writes to cloud
        // Phase 2: Pull cloud deltas since last checkpoint
        // Phase 3: Resolve conflicts
        // Phase 4: Mark synced and update checkpoint
        return Result.success()
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "*SyncQueueRepositoryTest" --tests "*BootstrapCloudPullUseCaseTest" 2>&1 | Select-Object -Last 10`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/core/sync app/src/test/java/com/cigshop/accounting/sync
git commit -m "feat: add sync queue, cloud bootstrap pull, and sync worker skeleton"
```

---

### Task 9: Navigation + Screen Scaffolds

**Files:**
- Create: `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`
- Create: `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`
- Create: `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`
- Create: `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`
- Create: `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`
- Create: `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`
- Create: `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/cigshop/accounting/MainActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`

- [ ] **Step 1: Create Screen sealed class**

Create `app/src/main/java/com/cigshop/accounting/ui/navigation/Screen.kt`:

```kotlin
package com.cigshop.accounting.ui.navigation

sealed class Screen(val route: String, val label: String) {
    data object Dashboard : Screen("dashboard", "لوحة التحكم")
    data object Inventory : Screen("inventory", "المخزون")
    data object Transactions : Screen("transactions", "المعاملات")
    data object Expenses : Screen("expenses", "المصروفات")
    data object Settings : Screen("settings", "الإعدادات")
}
```

- [ ] **Step 2: Create placeholder screens**

Create `app/src/main/java/com/cigshop/accounting/feature/dashboard/DashboardScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.i18n.MoneyFormatter
import java.math.BigDecimal

@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "لوحة التحكم",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "مبيعات اليوم: ${MoneyFormatter.format(BigDecimal.ZERO)}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/feature/inventory/InventoryScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.inventory

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun InventoryScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "المخزون",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/feature/transactions/TransactionsScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun TransactionsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "المعاملات",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/feature/expenses/ExpensesScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.expenses

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ExpensesScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "المصروفات",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
```

Create `app/src/main/java/com/cigshop/accounting/feature/settings/SettingsScreen.kt`:

```kotlin
package com.cigshop.accounting.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "الإعدادات",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
```

- [ ] **Step 3: Create AppNavigation composable**

Create `app/src/main/java/com/cigshop/accounting/ui/navigation/AppNavigation.kt`:

```kotlin
package com.cigshop.accounting.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cigshop.accounting.feature.dashboard.DashboardScreen
import com.cigshop.accounting.feature.expenses.ExpensesScreen
import com.cigshop.accounting.feature.inventory.InventoryScreen
import com.cigshop.accounting.feature.settings.SettingsScreen
import com.cigshop.accounting.feature.transactions.TransactionsScreen

private val bottomNavScreens = listOf(
    Screen.Dashboard,
    Screen.Transactions,
    Screen.Inventory,
    Screen.Expenses,
    Screen.Settings,
)

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination

                bottomNavScreens.forEach { screen ->
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        label = {
                            Text(
                                text = screen.label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        icon = {},
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Dashboard.route) { DashboardScreen() }
            composable(Screen.Inventory.route) { InventoryScreen() }
            composable(Screen.Transactions.route) { TransactionsScreen() }
            composable(Screen.Expenses.route) { ExpensesScreen() }
            composable(Screen.Settings.route) { SettingsScreen() }
        }
    }
}
```

- [ ] **Step 4: Update MainActivity with navigation**

Replace the entire `app/src/main/java/com/cigshop/accounting/MainActivity.kt` with:

```kotlin
package com.cigshop.accounting

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.ui.navigation.AppNavigation
import com.cigshop.accounting.ui.theme.AppTheme
import com.cigshop.accounting.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val userPreferencesRepository = remember {
                UserPreferencesRepository(applicationContext)
            }
            val themeMode by userPreferencesRepository.themeMode.collectAsState(
                initial = ThemeMode.SYSTEM
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme(themeMode = themeMode) {
                    AppNavigation()
                }
            }
        }
    }
}
```

- [ ] **Step 5: Update AndroidManifest.xml**

Replace `app/src/main/AndroidManifest.xml` with:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />

    <application
        android:label="CIGShop Accounting"
        android:supportsRtl="true"
        android:theme="@style/Theme.AppCompat.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 6: Run build to verify**

Run: `.\gradlew.bat assembleDebug 2>&1 | Select-Object -Last 10`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/cigshop/accounting/ui/navigation app/src/main/java/com/cigshop/accounting/feature app/src/main/java/com/cigshop/accounting/MainActivity.kt app/src/main/AndroidManifest.xml
git commit -m "feat: add navigation with dashboard, inventory, transactions, expenses, and settings screens"
```

---

### Task 10: Full Verification

- [ ] **Step 1: Run all unit tests**

Run: `.\gradlew.bat testDebugUnitTest 2>&1 | Select-Object -Last 15`
Expected: All tests PASS, `BUILD SUCCESSFUL`.

- [ ] **Step 2: Run full debug build**

Run: `.\gradlew.bat assembleDebug 2>&1 | Select-Object -Last 10`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Verify test count**

Run: `.\gradlew.bat testDebugUnitTest 2>&1 | Select-String -Pattern "tests"`
Expected: 25+ tests passing (BuildDefaultsTest, ThemeModeTest, ColorTokensTest, MoneyFormatterTest, DomainEnumsTest, PaymentCalculatorTest, ExpenseCategorySeederTest, PermissionPolicyTest, OverdueAlertServiceTest, EntityConstructionTest, ConvertersTest, SyncQueueRepositoryTest, BootstrapCloudPullUseCaseTest).

- [ ] **Step 4: Tag milestone commit**

```bash
git tag p0-phase2-complete
git log --oneline -10
```

---

## Spec Coverage Checklist

| Spec Requirement | Task |
|---|---|
| Arabic RTL | Prerequisite (done) + Task 9 (all screens RTL) |
| Light/Dark mode | Prerequisite (done) + Task 2 (Navy-Orange colors) |
| Shekel ₪ + ILS | Prerequisite (done) + Task 3 (MoneyFormatter) |
| Product quantity modes (piece/gram) | Task 4 (QuantityMode enum) + Task 6 (ProductEntity) |
| Sale/Purchase types | Task 4 (TransactionType enum) + Task 6 (TransactionEntity) |
| Full/Partial/Credit payment | Task 4 (PaymentCalculator) |
| Expense categories (electricity, salaries, transport, other) | Task 5 (ExpenseCategorySeeder) |
| Role permissions (Super Admin, Admin, Accountant) | Task 5 (PermissionPolicy) |
| Overdue alerts with escalation | Task 5 (OverdueAlertService) |
| All 14 domain entities | Task 6 (Room entities) |
| Local-first Room DB | Task 7 (AppDatabase + DAOs) |
| Sync queue + cloud bootstrap | Task 8 |
| Dashboard with Arabic labels | Task 9 (DashboardScreen) |
| Navigation between modules | Task 9 (AppNavigation) |

## Placeholder Scan

No unresolved placeholders. SyncWorker.doWork() contains phase comments describing the sync stages — these are architectural notes for when cloud API integration is implemented (out of scope for P0 Phase 2).

## Type Consistency Check

- `Role`: SUPER_ADMIN, ADMIN, ACCOUNTANT — consistent across Enums.kt, PermissionPolicy, UserEntity
- `PaymentMode`: FULL, PARTIAL, CREDIT — consistent across Enums.kt, PaymentCalculator, TransactionEntity, ExpenseEntity
- `QuantityMode`: PIECE, GRAM — consistent across Enums.kt, ProductEntity, TransactionLineEntity
- `BigDecimal`: used for all monetary values — PaymentResult, MoneyFormatter, all financial entities
- `Long`: used for all timestamps (epoch millis) — all entities with date fields
- `String`: used for entity IDs — all entities use String PrimaryKey
- Currency: "ILS" hardcoded consistently across MoneyFormatter, TransactionEntity, ExpenseEntity defaults
