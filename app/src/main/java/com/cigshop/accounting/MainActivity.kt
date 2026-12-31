package com.cigshop.accounting

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.auth.AuthStartState
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.notifications.NotificationHelper
import android.Manifest
import android.os.Build
import androidx.core.app.ActivityCompat
import com.cigshop.accounting.core.expenses.RecurringExpenseGenerator
import com.cigshop.accounting.ui.navigation.AppNavigation
import com.cigshop.accounting.core.crash.CrashHandler
import com.cigshop.accounting.ui.theme.AppTheme
import com.cigshop.accounting.ui.theme.ThemeMode
import com.cigshop.accounting.feature.settings.SettingsStore
import java.util.Locale
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val arabicLocale = Locale("ar")
        Locale.setDefault(arabicLocale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(arabicLocale)
        config.setLayoutDirection(arabicLocale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Persistence is already initialized in CigShopApp.onCreate()
        StorePersistence.clearDemoDataIfNeeded()
        TransactionStore.loadFromDisk()
        ExpenseStore.loadFromDisk()
        InventoryStore.loadFromDisk()
        PartyStore.loadFromDisk()
        PaymentStore.loadFromDisk()
        AuditLogStore.loadFromDisk()
        com.cigshop.accounting.core.data.DeliveryStore.loadFromDisk()
        com.cigshop.accounting.core.data.ShiftStore.loadFromDisk()
        com.cigshop.accounting.core.data.CheckStore.loadFromDisk()
        com.cigshop.accounting.core.data.StockAdjustmentStore.loadFromDisk()
        val startState = UserAccountStore.loadFromDisk() ?: AuthStartState.HAS_USERS

        // Load subscription cache
        com.cigshop.accounting.core.subscription.SubscriptionManager.loadFromCache()

        // Fetch dynamic plan limits from platform_settings when signed in
        lifecycleScope.launch {
            if (com.cigshop.accounting.core.auth.AuthSessionManager.currentSession != null) {
                com.cigshop.accounting.core.subscription.SubscriptionManager.fetchPlatformLimits()
                com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()
            }
        }

        run {

        // Setup notifications
        NotificationHelper.createChannel(this)
        val missingPermissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.SEND_SMS)
        }
        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missingPermissions.toTypedArray(), 1001)
        }
        com.cigshop.accounting.core.notifications.WorkScheduler.scheduleAll(this)
        // Register connectivity observer early so offline banner is accurate from startup
        com.cigshop.accounting.core.sync.ConnectivityObserver.register(this)

        // Generate any due recurring expenses on app startup
        val generatedCount = RecurringExpenseGenerator.generateDueExpenses()
        if (generatedCount > 0) {
            android.widget.Toast.makeText(
                this,
                "🔄 تم توليد $generatedCount مصروف متكرر تلقائياً",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }

        val prefsRepo = UserPreferencesRepository(applicationContext)
        // Load all settings asynchronously on IO dispatcher to keep startup snappy
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val snapshot = prefsRepo.loadAll()
            SettingsStore.loadFrom(snapshot)
        }

        // Load custom categories and payment methods
        val customExpCats = StorePersistence.load<List<String>>("custom_expense_categories")
        if (customExpCats != null) SettingsStore.customExpenseCategories = customExpCats
        val customProdCats = StorePersistence.load<List<String>>("custom_product_categories")
        if (customProdCats != null) SettingsStore.customProductCategories = customProdCats
        val customPayMethods = StorePersistence.load<List<String>>("custom_payment_methods")
        if (customPayMethods != null) SettingsStore.customPaymentMethods = customPayMethods
        val customProdUnits = StorePersistence.load<List<String>>("custom_product_units")
        if (customProdUnits != null) SettingsStore.customProductUnits = customProdUnits
        SettingsStore.loadPermissionOverrides()

        setContent {
            val userPreferencesRepository = remember {
                UserPreferencesRepository(applicationContext)
            }
            val themeMode by userPreferencesRepository.themeMode.collectAsState(
                initial = ThemeMode.SYSTEM
            )
            // Observe color scheme reactively from SettingsStore
            val currentColorScheme = com.cigshop.accounting.ui.theme.AppColorScheme.entries.firstOrNull {
                it.name == SettingsStore.colorScheme
            } ?: com.cigshop.accounting.ui.theme.AppColorScheme.NAVY_ORANGE

            // Crash report dialog
            var showCrashDialog by remember { mutableStateOf(CrashHandler.hasPendingCrash()) }
            var crashSending by remember { mutableStateOf(false) }
            var crashSent by remember { mutableStateOf(false) }

            if (showCrashDialog) {
                val crashReport = remember { CrashHandler.getPendingCrash() ?: "" }
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = {
                        CrashHandler.clearPendingCrash()
                        showCrashDialog = false
                    },
                    icon = { androidx.compose.material3.Text("⚠️", style = androidx.compose.material3.MaterialTheme.typography.headlineLarge) },
                    title = { androidx.compose.material3.Text("حدث خطأ غير متوقع", style = androidx.compose.material3.MaterialTheme.typography.titleMedium) },
                    text = {
                        androidx.compose.material3.Text(
                            if (crashSent) "✅ تم إرسال تقرير الخطأ بنجاح. شكراً لمساعدتك في تحسين التطبيق!"
                            else "تعرض التطبيق لعطل في الجلسة السابقة.\nهل تريد إرسال تقرير الخطأ للدعم الفني؟",
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        if (crashSent) {
                            androidx.compose.material3.TextButton(onClick = {
                                CrashHandler.clearPendingCrash()
                                showCrashDialog = false
                            }) {
                                androidx.compose.material3.Text("حسناً")
                            }
                        } else {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    crashSending = true
                                    CrashHandler.sendCrashReport(crashReport) { success ->
                                        crashSending = false
                                        if (success) {
                                            crashSent = true
                                        } else {
                                            CrashHandler.clearPendingCrash()
                                            showCrashDialog = false
                                        }
                                    }
                                },
                                enabled = !crashSending
                            ) {
                                androidx.compose.material3.Text(if (crashSending) "جاري الإرسال..." else "📤 إرسال التقرير")
                            }
                        }
                    },
                    dismissButton = {
                        if (!crashSent) {
                            androidx.compose.material3.TextButton(onClick = {
                                CrashHandler.clearPendingCrash()
                                showCrashDialog = false
                            }) {
                                androidx.compose.material3.Text("تجاهل")
                            }
                        }
                    }
                )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme(themeMode = themeMode, colorScheme = currentColorScheme) {
                    AppNavigation(
                        startState = startState,
                        onColorSchemeChange = { schemeName ->
                            SettingsStore.colorScheme = schemeName
                        }
                    )
                }
            }
        }
        }
    }
}
