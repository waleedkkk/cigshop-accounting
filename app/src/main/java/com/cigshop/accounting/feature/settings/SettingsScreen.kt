package com.cigshop.accounting.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.persistence.BackupManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.CloudSyncManager
import com.cigshop.accounting.core.sync.SupabaseClient
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.ui.theme.ThemeMode
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.cigshop.accounting.core.security.PermissionPolicy
import com.cigshop.accounting.core.subscription.SubscriptionManager

/** Shared settings store so other screens can read user preferences */
object SettingsStore {
    var userName by mutableStateOf("مدير المحل")
    var shopName by mutableStateOf("متجري")
    var role by mutableStateOf("سوبر أدمن")
    var theme by mutableStateOf("نظام التشغيل") // نظام التشغيل | فاتح | غامق
    var currency by mutableStateOf("₪ شيكل إسرائيلي (ILS)")
    var numberFormat by mutableStateOf("1,234.50")
    var overdueAlerts by mutableStateOf(true)
    var lowStockAlerts by mutableStateOf(true)
    var dailySummary by mutableStateOf(false)
    var whatsappReminder by mutableStateOf(true)
    var smsReminder by mutableStateOf(false)
    var smsSendMode by mutableStateOf("direct") // "direct" = from app, "intent" = open SMS app
    var debtReminderDays by mutableStateOf(7) // عدد الأيام قبل موعد السداد للتنبيه
    var colorScheme by mutableStateOf("NAVY_ORANGE") // AppColorScheme enum name
    var lastSyncTime by mutableStateOf("")
    var syncStatus by mutableStateOf("✓ متصل")
    var taxEnabled by mutableStateOf(false)
    var defaultTaxRate by mutableStateOf("")
    var lowStockThreshold by mutableStateOf(10)
    var businessAddress by mutableStateOf("")
    var vatNumber by mutableStateOf("")
    var shopPhone by mutableStateOf("")
    var countryCode by mutableStateOf("972")
    var defaultPaymentDays by mutableStateOf(0)
    var invoicePrefix by mutableStateOf("")
    var pinEnabled by mutableStateOf(false)
    var biometricEnabled by mutableStateOf(false)
    var autoLockMinutes by mutableStateOf(0)
    var autoSyncMinutes by mutableStateOf(5)
    var customExpenseCategories by mutableStateOf(listOf<String>())
    var customProductCategories by mutableStateOf(listOf<String>())
    var customPaymentMethods by mutableStateOf(listOf<String>())
    var customProductUnits by mutableStateOf(listOf<String>())
    var fabEnabled by mutableStateOf(true)
    var fabActions by mutableStateOf("sale,purchase,expense")
    var permissionOverrides by mutableStateOf(mapOf<String, Map<String, Boolean>>())
    var showProductImages by mutableStateOf(false)   // OFF by default
    var autoLookupBarcode by mutableStateOf(false)   // OFF by default
    var ignoreDuplicateBarcode by mutableStateOf(true)  // ON by default
    var cameraAutoFocus by mutableStateOf(true)         // ON by default
    var outOfStockAlerts by mutableStateOf(true)

    private val defaultProductUnits= listOf("قطعة", "جرام", "كيلو", "لتر", "علبة", "كرتون")
    val productUnits: List<String> get() = customProductUnits.ifEmpty { defaultProductUnits }

    /** Reset all settings to defaults on logout */
    fun resetOnLogout() {
        userName = "مدير المحل"
        shopName = "متجري"
        role = "سوبر أدمن"
        theme = "نظام التشغيل"
        currency = "₪ شيكل إسرائيلي (ILS)"
        numberFormat = "1,234.50"
        overdueAlerts = true
        lowStockAlerts = true
        dailySummary = false
        whatsappReminder = true
        smsReminder = false
        smsSendMode = "direct"
        colorScheme = "NAVY_ORANGE"
        lastSyncTime = ""
        syncStatus = "✓ متصل"
        taxEnabled = false
        defaultTaxRate = ""
        lowStockThreshold = 10
        businessAddress = ""
        vatNumber = ""
        shopPhone = ""
        countryCode = "972"
        defaultPaymentDays = 0
        invoicePrefix = ""
        pinEnabled = false
        biometricEnabled = false
        autoLockMinutes = 0
        autoSyncMinutes = 5
        customExpenseCategories = listOf()
        customProductCategories = listOf()
        customPaymentMethods = listOf()
        customProductUnits = listOf()
        fabEnabled = true
        fabActions = "sale,purchase,expense"
        permissionOverrides = mapOf()
        showProductImages = false
        autoLookupBarcode = false
        ignoreDuplicateBarcode = true
        cameraAutoFocus = true
        outOfStockAlerts = true
    }

    /** Build a map of all syncable settings */
    fun toSyncMap(): Map<String, Any> = mapOf(
        "shopName" to shopName,
        "currency" to currency,
        "numberFormat" to numberFormat,
        "overdueAlerts" to overdueAlerts,
        "lowStockAlerts" to lowStockAlerts,
        "dailySummary" to dailySummary,
        "whatsappReminder" to whatsappReminder,
        "smsReminder" to smsReminder,
        "smsSendMode" to smsSendMode,
        "taxEnabled" to taxEnabled,
        "defaultTaxRate" to defaultTaxRate,
        "lowStockThreshold" to lowStockThreshold,
        "businessAddress" to businessAddress,
        "vatNumber" to vatNumber,
        "shopPhone" to shopPhone,
        "countryCode" to countryCode,
        "defaultPaymentDays" to defaultPaymentDays,
        "invoicePrefix" to invoicePrefix,
        "pinEnabled" to pinEnabled,
        "biometricEnabled" to biometricEnabled,
        "autoLockMinutes" to autoLockMinutes,
        "autoSyncMinutes" to autoSyncMinutes,
        "customExpenseCategories" to customExpenseCategories,
        "customProductCategories" to customProductCategories,
        "customPaymentMethods" to customPaymentMethods,
        "customProductUnits" to customProductUnits,
        "colorScheme" to colorScheme,
        "theme" to theme,
        "fabEnabled" to fabEnabled,
        "fabActions" to fabActions,
        "permissionOverrides" to permissionOverrides,
        "debtReminderDays" to debtReminderDays,
        "showProductImages" to showProductImages,
        "autoLookupBarcode" to autoLookupBarcode,
        "ignoreDuplicateBarcode" to ignoreDuplicateBarcode,
        "cameraAutoFocus" to cameraAutoFocus,
        "outOfStockAlerts" to outOfStockAlerts
    )

    /** Apply settings from a synced map */
    @Suppress("UNCHECKED_CAST")
    fun loadFromSyncMap(map: Map<String, Any>) {
        (map["shopName"] as? String)?.let { shopName = it }
        (map["currency"] as? String)?.let { currency = it }
        (map["numberFormat"] as? String)?.let { numberFormat = it }
        (map["overdueAlerts"] as? Boolean)?.let { overdueAlerts = it }
        (map["lowStockAlerts"] as? Boolean)?.let { lowStockAlerts = it }
        (map["dailySummary"] as? Boolean)?.let { dailySummary = it }
        (map["whatsappReminder"] as? Boolean)?.let { whatsappReminder = it }
        (map["smsReminder"] as? Boolean)?.let { smsReminder = it }
        (map["smsSendMode"] as? String)?.let { smsSendMode = it }
        (map["taxEnabled"] as? Boolean)?.let { taxEnabled = it }
        (map["defaultTaxRate"] as? String)?.let { defaultTaxRate = it }
        (map["lowStockThreshold"] as? Number)?.let { lowStockThreshold = it.toInt() }
        (map["businessAddress"] as? String)?.let { businessAddress = it }
        (map["vatNumber"] as? String)?.let { vatNumber = it }
        (map["shopPhone"] as? String)?.let { shopPhone = it }
        (map["countryCode"] as? String)?.let { countryCode = it }
        (map["defaultPaymentDays"] as? Number)?.let { defaultPaymentDays = it.toInt() }
        (map["invoicePrefix"] as? String)?.let { invoicePrefix = it }
        (map["pinEnabled"] as? Boolean)?.let { pinEnabled = it }
        (map["biometricEnabled"] as? Boolean)?.let { biometricEnabled = it }
        (map["autoLockMinutes"] as? Number)?.let { autoLockMinutes = it.toInt() }
        (map["autoSyncMinutes"] as? Number)?.let { autoSyncMinutes = it.toInt() }
        (map["customExpenseCategories"] as? List<String>)?.let {
            customExpenseCategories = it
            com.cigshop.accounting.core.persistence.StorePersistence.save("custom_expense_categories", it)
        }
        (map["customProductCategories"] as? List<String>)?.let {
            customProductCategories = it
            com.cigshop.accounting.core.persistence.StorePersistence.save("custom_product_categories", it)
        }
        (map["customPaymentMethods"] as? List<String>)?.let {
            customPaymentMethods = it
            com.cigshop.accounting.core.persistence.StorePersistence.save("custom_payment_methods", it)
        }
        (map["customProductUnits"] as? List<String>)?.let {
            customProductUnits = it
            com.cigshop.accounting.core.persistence.StorePersistence.save("custom_product_units", it)
        }
        (map["colorScheme"] as? String)?.let { colorScheme = it }
        (map["theme"] as? String)?.let { theme = it }
        (map["debtReminderDays"] as? Number)?.let { debtReminderDays = it.toInt() }
        (map["fabEnabled"] as? Boolean)?.let { fabEnabled = it }
        (map["fabActions"] as? String)?.let { fabActions = it }
        @Suppress("UNCHECKED_CAST")
        (map["permissionOverrides"] as? Map<String, Map<String, Boolean>>)?.let {
            permissionOverrides = it
            savePermissionOverrides()
        }
        (map["showProductImages"] as? Boolean)?.let { showProductImages = it }
        (map["autoLookupBarcode"] as? Boolean)?.let { autoLookupBarcode = it }
        (map["ignoreDuplicateBarcode"] as? Boolean)?.let { ignoreDuplicateBarcode = it }
        (map["cameraAutoFocus"] as? Boolean)?.let { cameraAutoFocus = it }
        (map["outOfStockAlerts"] as? Boolean)?.let { outOfStockAlerts = it }
    }

    /** Push current settings to cloud */
    fun syncToCloud() {
        val op = com.cigshop.accounting.core.auth.CurrentUser.ownerPhone
        com.cigshop.accounting.core.sync.SupabaseSyncService.pushSettings(toSyncMap(), op)
    }

    fun savePermissionOverrides() {
        com.cigshop.accounting.core.persistence.StorePersistence.save("permission_overrides", permissionOverrides)
    }

    fun loadPermissionOverrides() {
        val saved = com.cigshop.accounting.core.persistence.StorePersistence.load<Map<String, Map<String, Boolean>>>("permission_overrides")
        if (saved != null) permissionOverrides = saved
    }

    /** Load all persisted settings into this store */
    fun loadFrom(snapshot: com.cigshop.accounting.core.preferences.SettingsSnapshot) {
        shopName = snapshot.shopName
        currency = snapshot.currency
        numberFormat = snapshot.numberFormat
        overdueAlerts = snapshot.overdueAlerts
        lowStockAlerts = snapshot.lowStockAlerts
        dailySummary = snapshot.dailySummary
        whatsappReminder = snapshot.whatsappReminder
        smsReminder = snapshot.smsReminder
        smsSendMode = snapshot.smsSendMode
        taxEnabled = snapshot.taxEnabled
        defaultTaxRate = snapshot.defaultTaxRate
        lowStockThreshold = snapshot.lowStockThreshold
        businessAddress = snapshot.businessAddress
        vatNumber = snapshot.vatNumber
        shopPhone = snapshot.shopPhone
        countryCode = snapshot.countryCode
        defaultPaymentDays = snapshot.defaultPaymentDays
        invoicePrefix = snapshot.invoicePrefix
        pinEnabled = snapshot.pinEnabled
        biometricEnabled = snapshot.biometricEnabled
        autoLockMinutes = snapshot.autoLockMinutes
        autoSyncMinutes = snapshot.autoSyncMinutes
        theme = when (snapshot.themeMode) {
            com.cigshop.accounting.ui.theme.ThemeMode.LIGHT -> "فاتح"
            com.cigshop.accounting.ui.theme.ThemeMode.DARK -> "غامق"
            else -> "نظام التشغيل"
        }
        colorScheme = snapshot.colorScheme
        fabEnabled = snapshot.fabEnabled
        fabActions = snapshot.fabActions
        showProductImages = snapshot.showProductImages
        autoLookupBarcode = snapshot.autoLookupBarcode
        ignoreDuplicateBarcode = snapshot.ignoreDuplicateBarcode
        cameraAutoFocus = snapshot.cameraAutoFocus
        outOfStockAlerts = snapshot.outOfStockAlerts
    }
}

@Composable
private fun CircularUsageIndicator(
    used: Int,
    total: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    val safeUsed = used.coerceAtLeast(0)
    val safeTotal = total.coerceAtLeast(1)
    val fraction = (safeUsed.toFloat() / safeTotal).coerceIn(0f, 1f)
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
                drawArc(
                    color      = Color(0xFFE0E0E0),
                    startAngle = 0f, sweepAngle = 360f,
                    useCenter  = false,
                    style      = Stroke(strokePx, cap = StrokeCap.Round),
                    topLeft    = topLeft, size = arcSize
                )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onThemeChange: (String) -> Unit = {},
    onColorSchemeChange: (String) -> Unit = {},
    onLogout: () -> Unit = {},
    onNavigate: (String) -> Unit = {}
){
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefsRepo = remember { UserPreferencesRepository(context.applicationContext) }
    val taxEnabledState by prefsRepo.taxEnabled.collectAsState(initial = SettingsStore.taxEnabled)

    // Promo code state
    var promoCodeInput by remember { mutableStateOf("") }
    var promoResult by remember { mutableStateOf<com.cigshop.accounting.core.subscription.PromoCodeResult?>(null) }
    var promoLoading by remember { mutableStateOf(false) }

    // Keep SettingsStore in sync with persisted value so other screens can read it
    LaunchedEffect(taxEnabledState) { SettingsStore.taxEnabled = taxEnabledState }

    LaunchedEffect(Unit) {
        val snapshot = prefsRepo.loadAll()
        SettingsStore.loadFrom(snapshot)
        // Refresh subscription from cloud each time settings screen opens
        val phone = CurrentUser.ownerPhone
        if (phone.isNotBlank()) {
            com.cigshop.accounting.core.subscription.SubscriptionManager.fetchFromCloud(phone)
        }
    }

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

    // Dialog states
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showEditShopDialog by remember { mutableStateOf(false) }
    var showEditRoleDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var changePasswordError by remember { mutableStateOf("") }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showNumberFormatDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var showDeleteUserDialog by remember { mutableStateOf(false) }
    var userToDelete by remember { mutableStateOf<UserAccount?>(null) }
    var userToEdit by remember { mutableStateOf<UserAccount?>(null) }
    var subscriptionLimitMessage by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf("") }
    var showDefaultTaxRateDialog by remember { mutableStateOf(false) }
    var showLowStockThresholdDialog by remember { mutableStateOf(false) }
    var showBusinessAddressDialog by remember { mutableStateOf(false) }
    var showVatNumberDialog by remember { mutableStateOf(false) }
    var showShopPhoneDialog by remember { mutableStateOf(false) }
    var showCountryCodeDialog by remember { mutableStateOf(false) }
    var showPaymentTermsDialog by remember { mutableStateOf(false) }
    var showInvoicePrefixDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showAutoLockDialog by remember { mutableStateOf(false) }
    var showAutoSyncDialog by remember { mutableStateOf(false) }
    var showCustomExpCategoriesDialog by remember { mutableStateOf(false) }
    var showCustomProdCategoriesDialog by remember { mutableStateOf(false) }
    var showCustomPaymentMethodsDialog by remember { mutableStateOf(false) }
    var showCustomUnitsDialog by remember { mutableStateOf(false) }
    var showBarcodeExportDialog by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { scaffoldPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "الإعدادات",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start
                )
            }

            // ── Account (all users) ──
            item {
                SettingsSection(title = "الحساب والملف الشخصي", icon = "👤", iconColors = Pair(Color(0xFFFF9800), Color(0xFFF57C00)), description = "الاسم، الدور، كلمة المرور", settingsCount = 3, initiallyExpanded = true) {
                    EditableRow(label = "الاسم", value = CurrentUser.user?.name ?: SettingsStore.userName) { showEditNameDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    // Role: editable for admin, read-only for others
                    if (CurrentUser.canManageUsers) {
                        ReadOnlyRow(label = "الصلاحية", value = CurrentUser.role)
                    } else {
                        ReadOnlyRow(label = "الصلاحية", value = CurrentUser.role)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    // Phone: read-only display
                    ReadOnlyRow(label = "رقم الهاتف", value = CurrentUser.user?.phone ?: "")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "كلمة المرور", value = "••••••") { showChangePasswordDialog = true }
                }
            }

            // ── Subscription Plan ──
            item {
                SettingsSection(
                    title = "الاشتراك",
                    icon = "💳",
                    iconColors = Pair(Color(0xFFFFB74D), Color(0xFFF57C00)),
                    description = "باقتك الحالية والاستخدام",
                    settingsCount = 1
                ) {
                    val sub = SubscriptionManager.current

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            SubscriptionManager.planLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = when (sub.plan) {
                                "pro"      -> Color(0xFF1976D2)
                                "business" -> Color(0xFF7B1FA2)
                                else       -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            SubscriptionManager.statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (sub.endDate.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "ينتهي: ${sub.endDate}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (sub.plan != "free") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "مدى الحياة ♾️",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF43A047)
                        )
                    }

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

                        // ── Plan comparison ──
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
                                    buildString {
                                        append(if (SubscriptionManager.proMaxProducts == -1) "منتجات غير محدودة" else "${SubscriptionManager.proMaxProducts} منتج")
                                        append(" · ")
                                        append(if (SubscriptionManager.proMaxTx == -1) "معاملات غير محدودة" else "${SubscriptionManager.proMaxTx} معاملة/شهر")
                                        append(" · مزامنة سحابية · ")
                                        append(if (SubscriptionManager.proMaxUsers == -1) "مستخدمون غير محدودون" else "${SubscriptionManager.proMaxUsers} مستخدمين")
                                    },
                                    style     = MaterialTheme.typography.bodySmall,
                                    color     = Color.White.copy(alpha = 0.9f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Free vs Business summary
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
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
                                    Text(
                                        "🆓 مجاني",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        buildString {
                                            append(if (SubscriptionManager.effectiveMaxProducts == -1) "منتجات غير محدودة" else "${SubscriptionManager.effectiveMaxProducts} منتج")
                                            append(" · ")
                                            append(if (SubscriptionManager.effectiveMaxTx == -1) "معاملات غير محدودة" else "${SubscriptionManager.effectiveMaxTx} معاملة/شهر")
                                            append("\n")
                                            append(if (SubscriptionManager.effectiveMaxUsers == -1) "مستخدمون غير محدودون" else "${SubscriptionManager.effectiveMaxUsers} مستخدم")
                                            append(" · بدون مزامنة")
                                        },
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
                                        buildString {
                                            append(if (SubscriptionManager.bizMaxProducts == -1) "منتجات غير محدودة" else "${SubscriptionManager.bizMaxProducts} منتج")
                                            append("\n")
                                            append(if (SubscriptionManager.bizMaxUsers == -1) "مستخدمون غير محدودون" else "${SubscriptionManager.bizMaxUsers} مستخدم")
                                            if (SubscriptionManager.bizMaxTx == -1) append(" · معاملات غير محدودة")
                                        },
                                        style    = MaterialTheme.typography.bodySmall,
                                        color    = Color(0xFF4A148C).copy(alpha = 0.8f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        // ── Upgrade buttons ──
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
                                            try {
                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$adminPhone"))
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                android.widget.Toast.makeText(context, "تعذر فتح التطبيق", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("📞 تواصل")
                                    }
                                }
                                if (adminWhatsApp.isNotBlank()) {
                                    Button(
                                        onClick  = {
                                            try {
                                                val number = adminWhatsApp.replace(Regex("[^0-9+]"), "")
                                                val msg    = Uri.encode("مرحباً، أريد الترقية من الخطة المجانية")
                                                val uri    = Uri.parse("https://wa.me/$number?text=$msg")
                                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                android.widget.Toast.makeText(context, "تعذر فتح واتساب", android.widget.Toast.LENGTH_SHORT).show()
                                            }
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
                            Text(
                                "⬆️ للترقية تواصل مع المسؤول برقم هاتفك",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE65100)
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    // حقل كود الخصم — يظهر فقط على الخطة المجانية للترقية
                    if (sub.plan == "free") {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Spacer(Modifier.height(10.dp))
                    Text("🎟️ كود الخصم", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = promoCodeInput,
                            onValueChange = { promoCodeInput = it.uppercase(); promoResult = null },
                            placeholder = { Text("أدخل الكود") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                if (promoCodeInput.isNotBlank()) {
                                    promoLoading = true
                                    scope.launch {
                                        promoResult = SubscriptionManager.validatePromoCode(promoCodeInput, sub.plan)
                                        promoLoading = false
                                    }
                                }
                            },
                            enabled = !promoLoading && promoCodeInput.isNotBlank()
                        ) {
                            if (promoLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            else Text("تحقق")
                        }
                    }
                    promoResult?.let { result ->
                        Spacer(Modifier.height(4.dp))
                        if (result.valid) {
                            Text(
                                "✅ كود صالح — خصم ${result.discountPercent}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF2E7D32)
                            )
                        } else {
                            Text(
                                "❌ ${result.errorMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    } // end if free
                }
            }

            // ── Business Info (super admin only) ──
            if (CurrentUser.isSuperAdmin) {
                item {
                    SettingsSection(title = "معلومات المحل", icon = "🏪", iconColors = Pair(Color(0xFF42A5F5), Color(0xFF1565C0)), description = "الاسم، العنوان، الضريبة", settingsCount = 5) {
                        EditableRow(label = "اسم المحل", value = SettingsStore.shopName) { showEditShopDialog = true }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        EditableRow(label = "عنوان المحل", value = SettingsStore.businessAddress.ifEmpty { "غير محدد" }) { showBusinessAddressDialog = true }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        EditableRow(label = "الرقم الضريبي", value = SettingsStore.vatNumber.ifEmpty { "غير محدد" }) { showVatNumberDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "رقم هاتف المحل", value = SettingsStore.shopPhone.ifEmpty { "غير محدد" }) { showShopPhoneDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "رمز الدولة", value = "+${SettingsStore.countryCode}") { showCountryCodeDialog = true }
                    }
                }
            }

            // ── Products & Inventory Management (Admin + Manager only) ──
            if (CurrentUser.canEditData) {
            item {
                SettingsSection(title = "إدارة المنتجات والمخزون", icon = "📊", iconColors = Pair(Color(0xFFFF9800), Color(0xFFF57C00)), description = "تصنيفات، مخزون، أدوات", settingsCount = 4) {
                    EditableRow(label = "حد التنبيه للمخزون المنخفض", value = "${SettingsStore.lowStockThreshold} وحدة") { showLowStockThresholdDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "وحدات القياس", value = SettingsStore.productUnits.joinToString("، ")) { showCustomUnitsDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "تصنيفات المنتجات", value = if (SettingsStore.customProductCategories.isEmpty()) "بدون تصنيفات" else "${SettingsStore.customProductCategories.size} تصنيف") { showCustomProdCategoriesDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "تصنيفات المصروفات", value = if (SettingsStore.customExpenseCategories.isEmpty()) "افتراضي (6 تصنيفات)" else "${SettingsStore.customExpenseCategories.size} تصنيف") { showCustomExpCategoriesDialog = true }
                }
            }
            }

            // ── Barcode Scanner ──
            item {
                SettingsSection(title = "ماسح الباركود", icon = "📷", iconColors = Pair(Color(0xFF00897B), Color(0xFF00695C)), description = "إعدادات المسح والكاميرا", settingsCount = 4) {
                    NotificationRow(
                        label = "🔍 بحث تلقائي عن المنتج بالباركود",
                        checked = SettingsStore.autoLookupBarcode,
                        onCheckedChange = {
                            SettingsStore.autoLookupBarcode = it
                            scope.launch {
                                prefsRepo.setAutoLookupBarcode(it)
                                SettingsStore.syncToCloud()
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل البحث التلقائي" else "تم إيقاف البحث التلقائي")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    NotificationRow(
                        label = "🚫 تجاهل الباركود المكرر",
                        checked = SettingsStore.ignoreDuplicateBarcode,
                        onCheckedChange = {
                            SettingsStore.ignoreDuplicateBarcode = it
                            scope.launch {
                                prefsRepo.setIgnoreDuplicateBarcode(it)
                                SettingsStore.syncToCloud()
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل تجاهل المكرر" else "تم إيقاف تجاهل المكرر")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    NotificationRow(
                        label = "🔎 التركيز التلقائي للكاميرا",
                        checked = SettingsStore.cameraAutoFocus,
                        onCheckedChange = {
                            SettingsStore.cameraAutoFocus = it
                            scope.launch {
                                prefsRepo.setCameraAutoFocus(it)
                                SettingsStore.syncToCloud()
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل التركيز التلقائي" else "تم إيقاف التركيز التلقائي")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    if (FeatureFlagManager.isEnabled("barcode_generator")) {
                        Button(
                            onClick = { showBarcodeExportDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Text("📊 توليد ملصقات باركود")
                        }
                    } else if (!FeatureFlagManager.isHidden("barcode_generator")) {
                        Text("🔒 مولّد الباركود غير متاح في خطتك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // ── Theme ──
            item {
                SettingsSection(title = "المظهر والألوان", icon = "🎨", iconColors = Pair(Color(0xFFAB47BC), Color(0xFF7B1FA2)), description = "السمة، نظام الألوان", settingsCount = 2) {
                    if (FeatureFlagManager.isEnabled("themes")) {
                        Text(
                            "وضع المظهر:",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("نظام التشغيل", "فاتح", "غامق").forEach { theme ->
                                FilterChip(
                                    selected = SettingsStore.theme == theme,
                                    onClick = {
                                        SettingsStore.theme = theme
                                        onThemeChange(theme)
                                        scope.launch {
                                            prefsRepo.setThemeMode(when (theme) {
                                                "فاتح" -> ThemeMode.LIGHT
                                                "غامق" -> ThemeMode.DARK
                                                else -> ThemeMode.SYSTEM
                                            })
                                            snackbarHostState.showSnackbar("تم تغيير المظهر إلى: $theme")
                                        }
                                    },
                                    label = { Text(theme) },
                                    leadingIcon = if (SettingsStore.theme == theme) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("الألوان:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                        Spacer(modifier = Modifier.height(8.dp))
                        val colorSchemes = com.cigshop.accounting.ui.theme.AppColorScheme.entries
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                colorSchemes.take(2).forEach { scheme ->
                                    FilterChip(
                                        selected = SettingsStore.colorScheme == scheme.name,
                                        onClick = {
                                            SettingsStore.colorScheme = scheme.name
                                            onColorSchemeChange(scheme.name)
                                            scope.launch {
                                                prefsRepo.setColorScheme(scheme.name)
                                                snackbarHostState.showSnackbar("تم تغيير الألوان: ${scheme.label}")
                                            }
                                        },
                                        label = { Text(scheme.label, style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = if (SettingsStore.colorScheme == scheme.name) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                colorSchemes.drop(2).forEach { scheme ->
                                    FilterChip(
                                        selected = SettingsStore.colorScheme == scheme.name,
                                        onClick = {
                                            SettingsStore.colorScheme = scheme.name
                                            onColorSchemeChange(scheme.name)
                                            scope.launch {
                                                prefsRepo.setColorScheme(scheme.name)
                                                snackbarHostState.showSnackbar("تم تغيير الألوان: ${scheme.label}")
                                            }
                                        },
                                        label = { Text(scheme.label, style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = if (SettingsStore.colorScheme == scheme.name) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    } else if (!FeatureFlagManager.isHidden("themes")) {
                        Text("🔒 هذه الميزة غير متاحة في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }

            // ── FAB Customization ──
            if (!FeatureFlagManager.isHidden("fab_actions")) {
            item {
                SettingsSection(title = "الزر العائم", icon = "⚡", iconColors = Pair(Color(0xFFFFA726), Color(0xFFE65100)), description = "الإجراءات السريعة", settingsCount = 7) {
                    if (FeatureFlagManager.isEnabled("fab_actions")) {
                    NotificationRow(
                        label = "تفعيل الزر العائم",
                        checked = SettingsStore.fabEnabled,
                        onCheckedChange = {
                            SettingsStore.fabEnabled = it
                            scope.launch {
                                prefsRepo.setFabEnabled(it)
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل الزر العائم" else "تم إيقاف الزر العائم")
                            }
                        }
                    )
                    if (SettingsStore.fabEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        Text(
                            "اختر الإجراءات السريعة:",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val allActions = listOf(
                            "sale" to "💵 بيع سريع",
                            "purchase" to "📦 شراء سريع",
                            "expense" to "🧾 مصروف سريع",
                            "product" to "📦 إضافة منتج",
                            "party" to "👤 إضافة زبون/مورد",
                            "delivery" to "🚚 توصيلة جديدة"
                        )
                        val enabledSet = SettingsStore.fabActions.split(",").filter { it.isNotBlank() }.toMutableSet()

                        allActions.forEach { (id, label) ->
                            NotificationRow(
                                label = label,
                                checked = id in enabledSet,
                                onCheckedChange = { checked ->
                                    if (checked) enabledSet.add(id) else enabledSet.remove(id)
                                    val newActions = enabledSet.joinToString(",")
                                    SettingsStore.fabActions = newActions
                                    scope.launch {
                                        prefsRepo.setFabActions(newActions)
                                    }
                                }
                            )
                        }
                    }
                    } else {
                        Text("🔒 الأزرار السريعة غير متاحة في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            } // end fab_actions flag

            // ── Security ──
            item {
                val biometricManager = BiometricManager.from(context)
                val canUseBiometric = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

                SettingsSection(title = "الأمان", icon = "🔒", iconColors = Pair(Color(0xFFEF5350), Color(0xFFC62828)), description = "PIN، بصمة، قفل تلقائي", settingsCount = 3) {
                    if (FeatureFlagManager.isEnabled("pin_lock")) {
                        NotificationRow(
                            label = "قفل التطبيق بـ PIN",
                            checked = SettingsStore.pinEnabled,
                            onCheckedChange = {
                                if (it) {
                                    showPinSetupDialog = true
                                } else {
                                    SettingsStore.pinEnabled = false
                                    scope.launch {
                                        prefsRepo.setPinEnabled(false)
                                        prefsRepo.setPin("")
                                        snackbarHostState.showSnackbar("تم إلغاء قفل PIN")
                                    }
                                }
                            }
                        )
                    } else if (!FeatureFlagManager.isHidden("pin_lock")) {
                        Text("🔒 قفل PIN غير متاح في خطتك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (canUseBiometric) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        if (FeatureFlagManager.isEnabled("biometric_lock")) {
                            NotificationRow(
                                label = "الدخول بالبصمة",
                                checked = SettingsStore.biometricEnabled,
                                onCheckedChange = {
                                    if (it) {
                                        SettingsStore.biometricEnabled = true
                                        scope.launch {
                                            prefsRepo.setBiometricEnabled(true)
                                            snackbarHostState.showSnackbar("تم تفعيل الدخول بالبصمة")
                                        }
                                    } else {
                                        SettingsStore.biometricEnabled = false
                                        scope.launch {
                                            prefsRepo.setBiometricEnabled(false)
                                            snackbarHostState.showSnackbar("تم إلغاء الدخول بالبصمة")
                                        }
                                    }
                                }
                            )
                        } else if (!FeatureFlagManager.isHidden("biometric_lock")) {
                            Text("🔒 البصمة غير متاحة في خطتك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (SettingsStore.pinEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        EditableRow(label = "مهلة القفل التلقائي", value = if (SettingsStore.autoLockMinutes == 0) "معطل" else "${SettingsStore.autoLockMinutes} دقيقة") { showAutoLockDialog = true }
                    }
                }
            }

            // ── Language & Format (Admin + Manager only) ──
            if (CurrentUser.canEditData) {
            item {
                SettingsSection(title = "اللغة والتنسيق", icon = "🌐", iconColors = Pair(Color(0xFF26A69A), Color(0xFF00695C)), description = "العملة، صيغة الأرقام", settingsCount = 3) {
                    SettingsRow(label = "اللغة", value = "العربية ✓")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "العملة", value = SettingsStore.currency) { showCurrencyDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "تنسيق الأرقام", value = SettingsStore.numberFormat) { showNumberFormatDialog = true }
                }
            }

            // ── Notifications (Admin + Manager only) ──
            if (!FeatureFlagManager.isHidden("notifications")) {
            item {
                SettingsSection(title = "الإشعارات", icon = "🔔", iconColors = Pair(Color(0xFFFFD54F), Color(0xFFF9A825)), description = "التنبيهات، الرسائل", settingsCount = 7) {
                    if (FeatureFlagManager.isEnabled("notifications")) {
                    NotificationRow(
                        label = "تنبيهات الديون المتأخرة",
                        checked = SettingsStore.overdueAlerts,
                        onCheckedChange = {
                            SettingsStore.overdueAlerts = it
                            scope.launch {
                                prefsRepo.setOverdueAlerts(it)
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل تنبيهات الديون" else "تم إيقاف تنبيهات الديون")
                            }
                        }
                    )
                    if (SettingsStore.overdueAlerts) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("التنبيه قبل الاستحقاق بـ:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                            listOf(1, 3, 7).forEach { days ->
                                FilterChip(
                                    selected = SettingsStore.debtReminderDays == days,
                                    onClick = {
                                        SettingsStore.debtReminderDays = days
                                        scope.launch { prefsRepo.setDebtReminderDays(days); SettingsStore.syncToCloud() }
                                    },
                                    label = { Text(if (days == 1) "يوم" else "$days أيام", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.height(32.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    NotificationRow(
                        label = "تنبيهات المخزون المنخفض",
                        checked = SettingsStore.lowStockAlerts,
                        onCheckedChange = {
                            SettingsStore.lowStockAlerts = it
                            scope.launch {
                                prefsRepo.setLowStockAlerts(it)
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل تنبيهات المخزون" else "تم إيقاف تنبيهات المخزون")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    NotificationRow(
                        label = "تنبيه نفاد المخزون",
                        checked = SettingsStore.outOfStockAlerts,
                        onCheckedChange = {
                            SettingsStore.outOfStockAlerts = it
                            scope.launch {
                                prefsRepo.setOutOfStockAlerts(it)
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل تنبيه نفاد المخزون" else "تم إيقاف تنبيه نفاد المخزون")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    NotificationRow(
                        label = "ملخص يومي",
                        checked = SettingsStore.dailySummary,
                        onCheckedChange = {
                            SettingsStore.dailySummary = it
                            scope.launch {
                                prefsRepo.setDailySummary(it)
                                snackbarHostState.showSnackbar(if (it) "تم تفعيل الملخص اليومي" else "تم إيقاف الملخص اليومي")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    if (!FeatureFlagManager.isHidden("whatsapp_reminders")) {
                        if (FeatureFlagManager.isEnabled("whatsapp_reminders")) {
                            NotificationRow(
                                label = "تذكير واتساب بالديون",
                                checked = SettingsStore.whatsappReminder,
                                onCheckedChange = {
                                    SettingsStore.whatsappReminder = it
                                    scope.launch {
                                        prefsRepo.setWhatsappReminder(it)
                                        snackbarHostState.showSnackbar(if (it) "تم تفعيل تذكير واتساب" else "تم إيقاف تذكير واتساب")
                                    }
                                }
                            )
                        } else {
                            Text("🔒 تذكيرات واتساب غير متاحة في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (!FeatureFlagManager.isHidden("sms_reminders")) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        if (FeatureFlagManager.isEnabled("sms_reminders")) {
                            NotificationRow(
                                label = "تذكير SMS بالديون",
                                checked = SettingsStore.smsReminder,
                                onCheckedChange = {
                                    SettingsStore.smsReminder = it
                                    scope.launch {
                                        prefsRepo.setSmsReminder(it)
                                        snackbarHostState.showSnackbar(if (it) "تم تفعيل تذكير SMS" else "تم إيقاف تذكير SMS")
                                    }
                                }
                            )
                            if (SettingsStore.smsReminder) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("طريقة الإرسال:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    FilterChip(
                                        selected = SettingsStore.smsSendMode == "direct",
                                        onClick = {
                                            SettingsStore.smsSendMode = "direct"
                                            scope.launch { prefsRepo.setSmsSendMode("direct") }
                                        },
                                        label = { Text("إرسال مباشر", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    FilterChip(
                                        selected = SettingsStore.smsSendMode == "intent",
                                        onClick = {
                                            SettingsStore.smsSendMode = "intent"
                                            scope.launch { prefsRepo.setSmsSendMode("intent") }
                                        },
                                        label = { Text("تطبيق الرسائل", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        } else {
                            Text("🔒 رسائل SMS غير متاحة في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    } else {
                        Text("🔒 الإشعارات غير متاحة في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            } // end notifications flag

            // ── Tax Toggle (Admin + Manager only) ──
            item {
                SettingsSection(title = "المعاملات", icon = "💳", iconColors = Pair(Color(0xFF66BB6A), Color(0xFF2E7D32)), description = "الضريبة، الفاتورة، الدفع", settingsCount = 5) {
                    if (FeatureFlagManager.isEnabled("tax_system")) {
                        NotificationRow(
                            label = "تفعيل حقل الضريبة في المعاملات",
                            checked = taxEnabledState,
                            onCheckedChange = {
                                scope.launch {
                                    prefsRepo.setTaxEnabled(it)
                                    snackbarHostState.showSnackbar(if (it) "تم تفعيل حقل الضريبة" else "تم إيقاف حقل الضريبة")
                                }
                            }
                        )
                        if (taxEnabledState) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            EditableRow(label = "نسبة الضريبة الافتراضية", value = if (SettingsStore.defaultTaxRate.isEmpty()) "غير محدد" else "${SettingsStore.defaultTaxRate}%") { showDefaultTaxRateDialog = true }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    } else if (!FeatureFlagManager.isHidden("tax_system")) {
                        Text("🔒 نظام الضرائب غير متاح في خطتك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "بادئة رقم الفاتورة", value = SettingsStore.invoicePrefix.ifEmpty { "بدون بادئة" }) { showInvoicePrefixDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "مهلة السداد الافتراضية", value = if (SettingsStore.defaultPaymentDays == 0) "فوري" else "${SettingsStore.defaultPaymentDays} يوم") { showPaymentTermsDialog = true }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EditableRow(label = "طرق الدفع", value = if (SettingsStore.customPaymentMethods.isEmpty()) "نقدي، تحويل، شيك" else SettingsStore.customPaymentMethods.joinToString("، ")) { showCustomPaymentMethodsDialog = true }
                }
            }
            } // end canEditData (Language, Notifications, Transactions)

            // ── Cloud Sync (Super Admin only, paid plans) ──
            if (CurrentUser.canChangeSettings && !SubscriptionManager.isFree) {
            item {
                SettingsSection(title = "المزامنة السحابية", icon = "☁️", iconColors = Pair(Color(0xFF64B5F6), Color(0xFF1976D2)), description = "رفع واستعادة البيانات، المزامنة التلقائية", settingsCount = 2) {
                    if (FeatureFlagManager.isEnabled("cloud_sync")) {
                        Text(
                            if (syncMessage.isNotEmpty()) syncMessage else "آخر مزامنة: ${SettingsStore.lastSyncTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (syncMessage.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (!isSyncing) {
                                        isSyncing = true
                                        syncMessage = "جاري الرفع..."
                                        scope.launch {
                                            com.cigshop.accounting.core.sync.SupabaseSyncService.resetFailureCount()
                                            val ok = CloudSyncManager.push(context)
                                            val failures = com.cigshop.accounting.core.sync.SupabaseSyncService.syncFailureCount.intValue
                                            if (ok && failures == 0) {
                                                SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                                syncMessage = "✓ تم الرفع بنجاح"
                                            } else if (ok) {
                                                SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                                syncMessage = "⚠ تم الرفع مع $failures خطأ"
                                            } else {
                                                syncMessage = "✗ فشل الرفع — تحقق من الاتصال"
                                            }
                                            isSyncing = false
                                            delay(3000)
                                            syncMessage = ""
                                        }
                                    }
                                },
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            ) { Text("رفع ☁️", style = MaterialTheme.typography.labelMedium) }

                            OutlinedButton(
                                onClick = {
                                    if (!isSyncing) {
                                        isSyncing = true
                                        syncMessage = "جاري الاستعادة..."
                                        scope.launch {
                                            val ok = CloudSyncManager.pull(context)
                                            if (ok) {
                                                SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                                syncMessage = "✓ تم الاستعادة بنجاح"
                                            } else {
                                                syncMessage = "✗ فشل الجلب — لا يوجد نسخة سحابية أو لا اتصال"
                                            }
                                            isSyncing = false
                                            delay(3000)
                                            syncMessage = ""
                                        }
                                    }
                                },
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("استعادة ⬇️", style = MaterialTheme.typography.labelMedium) }
                        }
                        if (isSyncing) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        // Show sync errors for debugging
                        val failCount = com.cigshop.accounting.core.sync.SupabaseSyncService.syncFailureCount.intValue
                        val lastErr = com.cigshop.accounting.core.sync.SupabaseSyncService.lastSyncError.value
                        if (failCount > 0 || lastErr.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "⚠ أخطاء مزامنة: $failCount" + if (lastErr.isNotBlank()) "\n$lastErr" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                                maxLines = 4
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        EditableRow(label = "فترة المزامنة التلقائية", value = when (SettingsStore.autoSyncMinutes) {
                            0 -> "يدوي فقط"
                            5 -> "كل 5 دقائق"
                            15 -> "كل 15 دقيقة"
                            30 -> "كل 30 دقيقة"
                            60 -> "كل ساعة"
                            else -> "كل ${SettingsStore.autoSyncMinutes} دقيقة"
                        }) { showAutoSyncDialog = true }
                    } else if (!FeatureFlagManager.isHidden("cloud_sync")) {
                        Text("🔒 المزامنة السحابية غير متاحة في خطتك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Supabase migration guidance
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("💡 تحسين المزامنة", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.height(4.dp))
                            Text("لدعم الباركودات المتعددة، أضف هذا العمود في Supabase SQL Editor:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.height(4.dp))
                            SelectionContainer {
                                Text(
                                    "ALTER TABLE products ADD COLUMN IF NOT EXISTS extra_barcodes TEXT DEFAULT '';",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }
            } // end canChangeSettings

            // ── Data (Super Admin + Manager) ──
            if (CurrentUser.canEditData) {
            item {
                SettingsSection(title = "البيانات", icon = "💾", iconColors = Pair(Color(0xFFE57373), Color(0xFFD32F2F)), description = "التصدير، النسخ الاحتياطي", settingsCount = 4) {
                    if (!FeatureFlagManager.isHidden("data_export")) {
                        if (FeatureFlagManager.isEnabled("data_export")) {
                            OutlinedButton(
                                onClick = { BackupManager.shareBackup(context) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("تصدير البيانات")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("🔒 تصدير البيانات (غير متاح)") }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (!FeatureFlagManager.isHidden("data_backup")) {
                        if (FeatureFlagManager.isEnabled("data_backup")) {
                            OutlinedButton(
                                onClick = { restoreLauncher.launch(arrayOf("application/json")) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("استعادة نسخة احتياطية") }
                        } else {
                            OutlinedButton(
                                onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("🔒 استعادة نسخة احتياطية (غير متاح)") }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showClearDataDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("مسح جميع البيانات")
                    }
                    if (!FeatureFlagManager.isHidden("audit_log")) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (FeatureFlagManager.isEnabled("audit_log")) {
                            OutlinedButton(
                                onClick = { showAuditLogDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("سجل النشاطات") }
                        } else {
                            OutlinedButton(
                                onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("🔒 سجل النشاطات (غير متاح)") }
                        }
                    }
                }
            }
            } // end canEditData

            // ── User Management (admin only) ──
            if (CurrentUser.canManageUsers && !FeatureFlagManager.isHidden("multi_user")) {
                item {
                    SettingsSection(title = "إدارة المستخدمين", icon = "👥", iconColors = Pair(Color(0xFF5C6BC0), Color(0xFF283593)), description = "إضافة وتعديل المستخدمين", settingsCount = UserAccountStore.users.size) {
                        if (FeatureFlagManager.isEnabled("multi_user")) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                if (!SubscriptionManager.canAddUser()) {
                                    subscriptionLimitMessage = "⚠️ الباقة المجانية تسمح بمستخدم واحد فقط. تواصل مع المسؤول للترقية."
                                } else {
                                    showAddUserDialog = true
                                }
                            }) { Text("+ إضافة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary) }
                        }
                        Spacer(Modifier.height(8.dp))
                        UserAccountStore.users.forEach { user ->
                            // Manager can't see/edit super admin users (unless it's themselves)
                            val isSuperAdminUser = user.role == "سوبر أدمن"
                            if (isSuperAdminUser && !CurrentUser.isSuperAdmin && user.id != CurrentUser.user?.id) return@forEach
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), textAlign = TextAlign.Start)
                                    Text(user.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
                                }
                                if (user.id != CurrentUser.user?.id && !(isSuperAdminUser && !CurrentUser.isSuperAdmin)) {
                                    IconButton(onClick = { userToEdit = user }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { userToDelete = user; showDeleteUserDialog = true }, modifier = Modifier.size(32.dp)) {
                                        Text("✕", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                                    }
                                }
                            }
                            if (user != UserAccountStore.users.last()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        } else {
                            Text("🔒 تعدد المستخدمين غير متاح في خطتك الحالية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // ── Role Permissions (admin + manager) ──
            if (CurrentUser.canManageUsers) {
                item {
                    SettingsSection(title = "صلاحيات الأدوار", icon = "🔐", iconColors = Pair(Color(0xFFFF8F00), Color(0xFFE65100)), description = "تعديل صلاحيات المدير والبائع", settingsCount = PermissionPolicy.allPermissions.size) {
                        val roles = listOf("مدير", "محاسب", "بائع")
                        var selectedRole by remember { mutableStateOf("مدير") }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            roles.forEach { r ->
                                FilterChip(selected = selectedRole == r, onClick = { selectedRole = r },
                                    label = { Text(r, fontSize = 12.sp) })
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                val current = SettingsStore.permissionOverrides.toMutableMap()
                                current.remove(selectedRole)
                                SettingsStore.permissionOverrides = current
                                SettingsStore.savePermissionOverrides()
                                SettingsStore.syncToCloud()
                            }) {
                                Text("↺ افتراضي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        Spacer(Modifier.height(4.dp))

                        val roleEnum = com.cigshop.accounting.core.model.Role.fromString(selectedRole)
                        val overrides = SettingsStore.permissionOverrides[selectedRole] ?: emptyMap()

                        PermissionPolicy.allPermissions.forEach { (key, label) ->
                            val isEnabled = overrides[key] ?: PermissionPolicy.defaultFor(roleEnum, key)
                            val isOverridden = overrides.containsKey(key)
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    if (isOverridden) {
                                        Text("معدّل", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                                Switch(checked = isEnabled, onCheckedChange = { enabled ->
                                    val current = SettingsStore.permissionOverrides.toMutableMap()
                                    val rolePerms = (current[selectedRole] ?: emptyMap()).toMutableMap()
                                    rolePerms[key] = enabled
                                    current[selectedRole] = rolePerms
                                    SettingsStore.permissionOverrides = current
                                    SettingsStore.savePermissionOverrides()
                                    SettingsStore.syncToCloud()
                                })
                            }
                        }
                    }
                }
            }
            item {
                SettingsSection(title = "الدعم الفني", icon = "🎧", iconColors = Pair(Color(0xFF81D4FA), Color(0xFF0288D1)), description = "تذاكر الدعم والمساعدة", settingsCount = 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigate("support") }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("فتح الدعم الفني", style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                SettingsSection(title = "حول التطبيق", icon = "ℹ️", iconColors = Pair(Color(0xFF90A4AE), Color(0xFF546E7A)), description = "الإصدار، المطور", settingsCount = 3) {
                    SettingsRow(label = "الإصدار", value = "1.0.0")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsRow(label = "البناء", value = "P0 Phase 2")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsRow(label = "المطور", value = "Waleed Abu Aita")
                }
            }

            // ── Logout ──
            item {
                Button(
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("تسجيل الخروج", style = MaterialTheme.typography.labelLarge) }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    // ── Dialogs ──

    if (showEditNameDialog) {
        TextEditDialog(
            title = "تعديل الاسم",
            currentValue = CurrentUser.user?.name ?: SettingsStore.userName,
            onDismiss = { showEditNameDialog = false },
            onConfirm = {
                val u = CurrentUser.user
                if (u != null) UserAccountStore.update(u.id, it, u.phone, u.password, u.role)
                else SettingsStore.userName = it
                showEditNameDialog = false
            }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { showChangePasswordDialog = false; changePasswordError = "" },
            onConfirm = { oldPwd, newPwd ->
                val u = CurrentUser.user
                if (u == null) {
                    changePasswordError = "لا يوجد مستخدم مسجّل دخوله"
                } else if (UserAccountStore.findByCredentials(u.phone, oldPwd) == null) {
                    changePasswordError = "كلمة المرور الحالية غير صحيحة"
                } else if (newPwd.length < 6) {
                    changePasswordError = "كلمة المرور الجديدة يجب أن تكون 6 أحرف على الأقل"
                } else {
                    UserAccountStore.update(u.id, u.name, u.phone, newPwd, u.role)
                    // Update remembered password if "remember me" is active
                    scope.launch {
                        val savedPhone = prefsRepo.rememberedPhone.first()
                        if (savedPhone.isNotBlank()) {
                            prefsRepo.setRememberedPassword(newPwd)
                        }
                    }
                    showChangePasswordDialog = false
                    changePasswordError = ""
                    scope.launch { snackbarHostState.showSnackbar("تم تغيير كلمة المرور بنجاح") }
                }
            },
            errorMessage = changePasswordError
        )
    }

    if (showEditShopDialog) {
        TextEditDialog(
            title = "تعديل اسم المحل",
            currentValue = SettingsStore.shopName,
            onDismiss = { showEditShopDialog = false },
            onConfirm = { SettingsStore.shopName = it; showEditShopDialog = false; scope.launch { prefsRepo.setShopName(it) } }
        )
    }

    if (showEditRoleDialog) {
        SingleChoiceDialog(
            title = "تغيير الصلاحية",
            options = listOf("سوبر أدمن", "مدير", "محاسب", "بائع", "مشاهد"),
            selected = CurrentUser.role,
            onDismiss = { showEditRoleDialog = false },
            onConfirm = {
                val u = CurrentUser.user
                if (u != null) UserAccountStore.update(u.id, u.name, u.phone, u.password, it)
                else SettingsStore.role = it
                showEditRoleDialog = false
            }
        )
    }

    if (showCurrencyDialog) {
        SingleChoiceDialog(
            title = "اختيار العملة",
            options = listOf("₪ شيكل إسرائيلي (ILS)", "$ دولار أمريكي (USD)", "€ يورو (EUR)", "د.أ دينار أردني (JOD)"),
            selected = SettingsStore.currency,
            onDismiss = { showCurrencyDialog = false },
            onConfirm = { SettingsStore.currency = it; showCurrencyDialog = false; scope.launch { prefsRepo.setCurrency(it) } }
        )
    }

    if (showNumberFormatDialog) {
        SingleChoiceDialog(
            title = "تنسيق الأرقام",
            options = listOf("1,234.50", "1.234,50", "1 234.50"),
            selected = SettingsStore.numberFormat,
            onDismiss = { showNumberFormatDialog = false },
            onConfirm = { SettingsStore.numberFormat = it; showNumberFormatDialog = false; scope.launch { prefsRepo.setNumberFormat(it) } }
        )
    }

    if (showLogoutDialog) {
        ConfirmDialog(
            title = "تسجيل الخروج",
            message = "هل أنت متأكد من تسجيل الخروج؟\nسيتم حفظ بياناتك المحلية.",
            confirmText = "خروج",
            isDestructive = true,
            onDismiss = { showLogoutDialog = false },
            onConfirm = {
                showLogoutDialog = false
                onLogout()
            }
        )
    }

    if (showClearDataDialog) {
        ConfirmDialog(
            title = "مسح جميع البيانات",
            message = "⚠️ تحذير: سيتم حذف جميع البيانات (محلياً وسحابياً) ما عدا حسابات المستخدمين.\nلا يمكن التراجع عن هذا الإجراء.\n\nهل تريد المتابعة؟",
            confirmText = "مسح الكل",
            isDestructive = true,
            onDismiss = { showClearDataDialog = false },
            onConfirm = {
                showClearDataDialog = false
                BackupManager.clearAllDataExceptUsers()
                scope.launch {
                    // Also wipe cloud backup
                    SupabaseClient.deleteRow("app_sync", "cigshop_backup")
                    snackbarHostState.showSnackbar("تم مسح جميع البيانات (محلياً وسحابياً)")
                }
            }
        )
    }

    if (showExportDialog) {
        ConfirmDialog(
            title = "تصدير البيانات",
            message = "سيتم تصدير جميع البيانات (المعاملات، المخزون، العملاء، المصروفات) كملف CSV.\n\nهل تريد المتابعة؟",
            confirmText = "تصدير",
            isDestructive = false,
            onDismiss = { showExportDialog = false },
            onConfirm = {
                showExportDialog = false
                scope.launch { snackbarHostState.showSnackbar("تم تصدير البيانات بنجاح") }
            }
        )
    }

    // Subscription limit alert
    subscriptionLimitMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { subscriptionLimitMessage = null },
            title = { Text("حد الباقة المجانية") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { subscriptionLimitMessage = null }) { Text("حسناً") }
            }
        )
    }

    if (showAddUserDialog) {
        AddUserDialog(
            onDismiss = { showAddUserDialog = false },
            onConfirm = { name, phone, password, role ->
                UserAccountStore.add(name, phone, password, role)
                AuditLogStore.log("إضافة", "مستخدم", "$name ($role)")
                showAddUserDialog = false
            }
        )
    }

    val user = userToDelete
    if (showDeleteUserDialog && user != null) {
        ConfirmDialog(
            title = "حذف المستخدم",
            message = "هل تريد حذف حساب \"${user.name}\"؟",
            confirmText = "حذف",
            isDestructive = true,
            onDismiss = { showDeleteUserDialog = false; userToDelete = null },
            onConfirm = { UserAccountStore.remove(user.id); AuditLogStore.log("حذف", "مستخدم", user.name); showDeleteUserDialog = false; userToDelete = null }
        )
    }

    userToEdit?.let { editUser ->
        EditUserDialog(
            user = editUser,
            onDismiss = { userToEdit = null },
            onSave = { name, phone, password, role ->
                UserAccountStore.update(editUser.id, name, phone, password, role)
                AuditLogStore.log("تعديل", "مستخدم", "$name ($role)")
                userToEdit = null
            }
        )
    }

    if (showDefaultTaxRateDialog) {
        TextEditDialog(
            title = "نسبة الضريبة الافتراضية %",
            currentValue = SettingsStore.defaultTaxRate,
            onDismiss = { showDefaultTaxRateDialog = false },
            onConfirm = {
                SettingsStore.defaultTaxRate = it
                showDefaultTaxRateDialog = false
                scope.launch { prefsRepo.setDefaultTaxRate(it) }
            }
        )
    }

    if (showLowStockThresholdDialog) {
        TextEditDialog(
            title = "حد التنبيه للمخزون المنخفض",
            currentValue = SettingsStore.lowStockThreshold.toString(),
            onDismiss = { showLowStockThresholdDialog = false },
            onConfirm = {
                val value = it.toIntOrNull() ?: 10
                SettingsStore.lowStockThreshold = value
                showLowStockThresholdDialog = false
                scope.launch { prefsRepo.setLowStockThreshold(value) }
            }
        )
    }

    if (showBusinessAddressDialog) {
        TextEditDialog(
            title = "عنوان المحل",
            currentValue = SettingsStore.businessAddress,
            onDismiss = { showBusinessAddressDialog = false },
            onConfirm = {
                SettingsStore.businessAddress = it
                showBusinessAddressDialog = false
                scope.launch { prefsRepo.setBusinessAddress(it) }
            }
        )
    }

    if (showVatNumberDialog) {
        TextEditDialog(
            title = "الرقم الضريبي",
            currentValue = SettingsStore.vatNumber,
            onDismiss = { showVatNumberDialog = false },
            onConfirm = {
                SettingsStore.vatNumber = it
                showVatNumberDialog = false
                scope.launch { prefsRepo.setVatNumber(it) }
            }
        )
    }

    // ── Shop Phone Dialog ──
    if (showShopPhoneDialog) {
        TextEditDialog(
            title = "رقم هاتف المحل",
            currentValue = SettingsStore.shopPhone,
            onDismiss = { showShopPhoneDialog = false },
            onConfirm = {
                SettingsStore.shopPhone = it
                showShopPhoneDialog = false
                scope.launch { prefsRepo.setShopPhone(it) }
            }
        )
    }

    // ── Country Code Dialog ──
    if (showCountryCodeDialog) {
        TextEditDialog(
            title = "رمز الدولة (بدون +)",
            currentValue = SettingsStore.countryCode,
            onDismiss = { showCountryCodeDialog = false },
            onConfirm = {
                val code = it.replace("+", "").trim()
                SettingsStore.countryCode = code
                showCountryCodeDialog = false
                scope.launch { prefsRepo.setCountryCode(code) }
            }
        )
    }

    // ── Payment Terms Dialog ──
    if (showPaymentTermsDialog) {
        SingleChoiceDialog(
            title = "مهلة السداد الافتراضية",
            options = listOf("فوري", "7 أيام", "15 يوم", "30 يوم", "60 يوم"),
            selected = when (SettingsStore.defaultPaymentDays) {
                7 -> "7 أيام"
                15 -> "15 يوم"
                30 -> "30 يوم"
                60 -> "60 يوم"
                else -> "فوري"
            },
            onDismiss = { showPaymentTermsDialog = false },
            onConfirm = {
                val days = when (it) {
                    "7 أيام" -> 7
                    "15 يوم" -> 15
                    "30 يوم" -> 30
                    "60 يوم" -> 60
                    else -> 0
                }
                SettingsStore.defaultPaymentDays = days
                showPaymentTermsDialog = false
                scope.launch { prefsRepo.setDefaultPaymentDays(days) }
            }
        )
    }

    // ── Invoice Prefix Dialog ──
    if (showInvoicePrefixDialog) {
        TextEditDialog(
            title = "بادئة رقم الفاتورة (مثال: INV-)",
            currentValue = SettingsStore.invoicePrefix,
            onDismiss = { showInvoicePrefixDialog = false },
            onConfirm = {
                SettingsStore.invoicePrefix = it
                showInvoicePrefixDialog = false
                scope.launch { prefsRepo.setInvoicePrefix(it) }
            }
        )
    }

    // ── PIN Setup Dialog ──
    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = { showPinSetupDialog = false },
            onConfirm = { pin ->
                SettingsStore.pinEnabled = true
                showPinSetupDialog = false
                scope.launch {
                    prefsRepo.setPin(pin)
                    prefsRepo.setPinEnabled(true)
                    snackbarHostState.showSnackbar("تم تعيين رمز PIN بنجاح")
                }
            }
        )
    }

    // ── Auto-Lock Dialog ──
    if (showAutoLockDialog) {
        SingleChoiceDialog(
            title = "مهلة القفل التلقائي",
            options = listOf("معطل", "1 دقيقة", "5 دقائق", "15 دقيقة", "30 دقيقة"),
            selected = when (SettingsStore.autoLockMinutes) {
                1 -> "1 دقيقة"
                5 -> "5 دقائق"
                15 -> "15 دقيقة"
                30 -> "30 دقيقة"
                else -> "معطل"
            },
            onDismiss = { showAutoLockDialog = false },
            onConfirm = {
                val mins = when (it) {
                    "1 دقيقة" -> 1
                    "5 دقائق" -> 5
                    "15 دقيقة" -> 15
                    "30 دقيقة" -> 30
                    else -> 0
                }
                SettingsStore.autoLockMinutes = mins
                showAutoLockDialog = false
                scope.launch { prefsRepo.setAutoLockMinutes(mins) }
            }
        )
    }

    // ── Auto-Sync Dialog ──
    if (showAutoSyncDialog) {
        SingleChoiceDialog(
            title = "فترة المزامنة التلقائية",
            options = listOf("يدوي فقط", "كل 5 دقائق", "كل 15 دقيقة", "كل 30 دقيقة", "كل ساعة"),
            selected = when (SettingsStore.autoSyncMinutes) {
                0 -> "يدوي فقط"
                5 -> "كل 5 دقائق"
                15 -> "كل 15 دقيقة"
                30 -> "كل 30 دقيقة"
                60 -> "كل ساعة"
                else -> "كل 5 دقائق"
            },
            onDismiss = { showAutoSyncDialog = false },
            onConfirm = {
                val mins = when (it) {
                    "يدوي فقط" -> 0
                    "كل 5 دقائق" -> 5
                    "كل 15 دقيقة" -> 15
                    "كل 30 دقيقة" -> 30
                    "كل ساعة" -> 60
                    else -> 5
                }
                SettingsStore.autoSyncMinutes = mins
                showAutoSyncDialog = false
                scope.launch { prefsRepo.setAutoSyncMinutes(mins) }
            }
        )
    }

    // ── Custom Expense Categories Dialog ──
    if (showCustomExpCategoriesDialog) {
        ListEditDialog(
            title = "تصنيفات المصروفات",
            items = SettingsStore.customExpenseCategories.ifEmpty { listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى") },
            onDismiss = { showCustomExpCategoriesDialog = false },
            onConfirm = { newList ->
                val oldList = SettingsStore.customExpenseCategories.ifEmpty { listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى") }
                // Cascade renamed categories to existing expenses
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) ExpenseStore.renameCategoryInExpenses(oldList[i], newList[i])
                }
                SettingsStore.customExpenseCategories = newList
                showCustomExpCategoriesDialog = false
                StorePersistence.save("custom_expense_categories", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ تصنيفات المصروفات") }
            }
        )
    }

    // ── Custom Product Categories Dialog ──
    if (showCustomProdCategoriesDialog) {
        ListEditDialog(
            title = "تصنيفات المنتجات",
            items = SettingsStore.customProductCategories,
            onDismiss = { showCustomProdCategoriesDialog = false },
            onConfirm = { newList ->
                val oldList = SettingsStore.customProductCategories
                // Cascade renamed categories to existing products
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) InventoryStore.renameCategoryInProducts(oldList[i], newList[i])
                }
                SettingsStore.customProductCategories = newList
                showCustomProdCategoriesDialog = false
                StorePersistence.save("custom_product_categories", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ تصنيفات المنتجات") }
            }
        )
    }

    // ── Custom Payment Methods Dialog ──
    if (showCustomPaymentMethodsDialog) {
        ListEditDialog(
            title = "طرق الدفع",
            items = SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") },
            onDismiss = { showCustomPaymentMethodsDialog = false },
            onConfirm = { newList ->
                val oldList = SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") }
                // Cascade renamed payment methods to existing records
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) {
                        TransactionStore.renamePaymentMethodInTransactions(oldList[i], newList[i])
                        ExpenseStore.renamePaymentMethodInExpenses(oldList[i], newList[i])
                        PaymentStore.renameMethodInPayments(oldList[i], newList[i])
                    }
                }
                SettingsStore.customPaymentMethods = newList
                showCustomPaymentMethodsDialog = false
                StorePersistence.save("custom_payment_methods", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ طرق الدفع") }
            }
        )
    }

    // ── Custom Product Units Dialog ──
    if (showCustomUnitsDialog) {
        ListEditDialog(
            title = "وحدات القياس",
            items = SettingsStore.customProductUnits.ifEmpty { listOf("قطعة", "جرام", "كيلو", "لتر", "متر", "علبة", "كرتون") },
            onDismiss = { showCustomUnitsDialog = false },
            onConfirm = { newList ->
                val oldList = SettingsStore.customProductUnits.ifEmpty { listOf("قطعة", "جرام", "كيلو", "لتر", "متر", "علبة", "كرتون") }
                // Cascade renamed units to existing products
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) InventoryStore.renameUnitInProducts(oldList[i], newList[i])
                }
                SettingsStore.customProductUnits = newList
                showCustomUnitsDialog = false
                StorePersistence.save("custom_product_units", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ وحدات القياس") }
            }
        )
    }

    // ── Audit Log Dialog ──
    if (showAuditLogDialog) {
        AuditLogDialog(onDismiss = { showAuditLogDialog = false })
    }

    // ── Barcode Export Dialog ──
    if (showBarcodeExportDialog) {
        BarcodeExportDialog(
            onDismiss = { showBarcodeExportDialog = false },
            onSuccess = { fileName ->
                scope.launch {
                    snackbarHostState.showSnackbar("✅ تم حفظ: $fileName في مجلد التنزيلات")
                }
            },
            onError = { error ->
                scope.launch {
                    snackbarHostState.showSnackbar("❌ خطأ: $error")
                }
            }
        )
    }
}

// ── Reusable Components ──

@Composable
private fun SettingsSection(
    title: String,
    icon: String = "",
    iconColors: Pair<Color, Color> = Pair(Color(0xFFFF9800), Color(0xFFF57C00)),
    description: String = "",
    settingsCount: Int = 0,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header - always visible, clickable to toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Icon with gradient background
                if (icon.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(iconColors.first, iconColors.second))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(icon, fontSize = 18.sp)
                    }
                }

                // Title + description
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start
                    )
                    if (description.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Start
                            )
                            if (settingsCount > 0) {
                                // settings count intentionally hidden
                            }
                        }
                    }
                }

                // Expand/collapse arrow
                Text(
                    if (expanded) "▲" else "▼",
                    fontSize = 12.sp,
                    color = if (expanded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant
                )
            }

            // Expandable content
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EditableRow(label: String, value: String, onEdit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                Icons.Default.Edit,
                contentDescription = "تعديل",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NotificationRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.secondary)
        )
    }
}

@Composable
private fun TextEditDialog(title: String, currentValue: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(currentValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Start)
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun SingleChoiceDialog(title: String, options: List<String>, selected: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var current by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { current = option }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (current == option) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        } else {
                            Spacer(modifier = Modifier.size(20.dp))
                        }
                        Text(
                            option,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (current == option) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (current == option) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }) { Text("اختيار") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    isDestructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = { Text(message, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmText,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (oldPassword: String, newPassword: String) -> Unit,
    errorMessage: String
) {
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تغيير كلمة المرور", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = oldPwd,
                    onValueChange = { oldPwd = it },
                    label = { Text("كلمة المرور الحالية") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Start)
                )
                OutlinedTextField(
                    value = newPwd,
                    onValueChange = { newPwd = it },
                    label = { Text("كلمة المرور الجديدة") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Start)
                )
                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it },
                    label = { Text("تأكيد كلمة المرور الجديدة") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Start)
                )
                val displayError = localError.ifEmpty { errorMessage }
                if (displayError.isNotEmpty()) {
                    Text(displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newPwd != confirmPwd) {
                    localError = "كلمة المرور الجديدة غير متطابقة"
                } else {
                    localError = ""
                    onConfirm(oldPwd, newPwd)
                }
            }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun AddUserDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, password: String, role: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("بائع") }
    var error by remember { mutableStateOf("") }
    val roles = if (CurrentUser.isSuperAdmin) listOf("مدير", "محاسب", "بائع", "مشاهد") else listOf("محاسب", "بائع", "مشاهد")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مستخدم", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = "" }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } }, label = { Text("رقم الهاتف") }, placeholder = { Text("0590000000") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                OutlinedTextField(value = password, onValueChange = { password = it; error = "" }, label = { Text("كلمة المرور") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text("الصلاحية:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                roles.forEach { r ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { role = r }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = role == r, onClick = { role = r })
                        Spacer(Modifier.width(8.dp))
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "أدخل الاسم"
                    phone.isBlank() -> error = "أدخل رقم الهاتف"
                    phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                    UserAccountStore.phoneExists(phone.trim()) -> error = "رقم الهاتف مستخدم مسبقاً"
                    password.length < 6 -> error = "كلمة المرور 6 أحرف على الأقل"
                    else -> onConfirm(name.trim(), phone.trim(), password, role)
                }
            }) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun EditUserDialog(
    user: UserAccount,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, password: String, role: String) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var password by remember { mutableStateOf(user.password) }
    var role by remember { mutableStateOf(user.role) }
    var error by remember { mutableStateOf("") }
    val roles = if (CurrentUser.isSuperAdmin) listOf("مدير", "محاسب", "بائع", "مشاهد") else listOf("محاسب", "بائع", "مشاهد")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المستخدم", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = "" }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } }, label = { Text("رقم الهاتف") }, placeholder = { Text("0590000000") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                OutlinedTextField(value = password, onValueChange = { password = it; error = "" }, label = { Text("كلمة المرور") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text("الصلاحية:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                roles.forEach { r ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { role = r }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = role == r, onClick = { role = r })
                        Spacer(Modifier.width(8.dp))
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "أدخل الاسم"
                    phone.isBlank() -> error = "أدخل رقم الهاتف"
                    phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                    phone.trim() != user.phone && UserAccountStore.phoneExists(phone.trim()) -> error = "رقم الهاتف مستخدم مسبقاً"
                    password.length < 6 -> error = "كلمة المرور 6 أحرف على الأقل"
                    else -> onSave(name.trim(), phone.trim(), password, role)
                }
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعيين رمز PIN", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("أدخل رمز PIN مكون من 4 أرقام", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                OutlinedTextField(
                    value = pin, onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { pin = it; error = "" } },
                    label = { Text("رمز PIN") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = confirmPin, onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { confirmPin = it; error = "" } },
                    label = { Text("تأكيد رمز PIN") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                )
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    pin.length != 4 -> error = "يجب أن يكون 4 أرقام"
                    pin != confirmPin -> error = "الرمزان غير متطابقين"
                    else -> onConfirm(pin)
                }
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun ListEditDialog(
    title: String,
    items: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val editableItems = remember { mutableStateListOf<String>().also { it.addAll(items) } }
    var newItem by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                editableItems.forEachIndexed { index, item ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = { editableItems.removeAt(index) }, modifier = Modifier.size(28.dp)) {
                            Text("✕", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                        }
                        Text(item, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    }
                }
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (newItem.isNotBlank()) { editableItems.add(newItem.trim()); newItem = "" }
                    }) { Text("+ إضافة") }
                    Spacer(Modifier.weight(1f))
                    OutlinedTextField(
                        value = newItem, onValueChange = { newItem = it },
                        modifier = Modifier.weight(2f), singleLine = true,
                        placeholder = { Text("اسم جديد") },
                        textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(editableItems.toList()) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AuditLogDialog(onDismiss: () -> Unit) {
    val entries = com.cigshop.accounting.core.data.AuditLogStore.recentEntries(50)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سجل النشاطات", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            if (entries.isEmpty()) {
                Text("لا توجد نشاطات مسجلة", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(entries.size) { index ->
                        val entry = entries[index]
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(entry.timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.userName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium))
                            }
                            Text("${entry.action}: ${entry.target}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                            if (entry.details.isNotEmpty()) {
                                Text(entry.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                            }
                            HorizontalDivider(modifier = Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
