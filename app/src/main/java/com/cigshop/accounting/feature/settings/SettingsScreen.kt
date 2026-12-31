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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.cigshop.accounting.core.auth.AuthSessionManager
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
                AppearanceSection(
                    prefsRepo = prefsRepo,
                    snackbarHostState = snackbarHostState,
                    scope = scope,
                    onThemeChange = onThemeChange,
                    onColorSchemeChange = onColorSchemeChange
                )
            }

            // ── FAB Customization ──
            if (!FeatureFlagManager.isHidden("fab_actions")) {
            item {
                FabCustomizationSection(
                    prefsRepo = prefsRepo,
                    snackbarHostState = snackbarHostState,
                    scope = scope
                )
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
                CloudSyncSection(
                    context = context,
                    scope = scope,
                    isSyncing = isSyncing,
                    syncMessage = syncMessage,
                    onIsSyncingChange = { isSyncing = it },
                    onSyncMessageChange = { syncMessage = it },
                    onOpenAutoSyncDialog = { showAutoSyncDialog = true }
                )
            }
            } // end canChangeSettings

            // ── Data (Super Admin + Manager) ──
            if (CurrentUser.canEditData) {
            item {
                DataBackupSection(
                    context = context,
                    snackbarHostState = snackbarHostState,
                    scope = scope,
                    onRestoreBackup = { restoreLauncher.launch(arrayOf("application/json")) },
                    onShowClearDataDialog = { showClearDataDialog = true },
                    onShowAuditLogDialog = { showAuditLogDialog = true }
                )
            }
            } // end canEditData

            // ── User Management (admin only) ──
            if (CurrentUser.canManageUsers && !FeatureFlagManager.isHidden("multi_user")) {
                item {
                    UserManagementSection(
                        onAddUserClick = { showAddUserDialog = true },
                        onEditUser = { userToEdit = it },
                        onDeleteUser = { userToDelete = it; showDeleteUserDialog = true },
                        onSubscriptionLimit = { subscriptionLimitMessage = it }
                    )
                }
            }

            // ── Role Permissions (admin + manager) ──
            if (CurrentUser.canManageUsers) {
                item {
                    PermissionsSection()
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
            onConfirm = { newName ->
                val trimmedName = newName.trim()
                val u = CurrentUser.user
                showEditNameDialog = false
                if (u != null) {
                    if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                AuthSessionManager.updateStaffBlocking(u.id, trimmedName, u.phone, u.password, u.role)
                            }
                            if (res.ok) {
                                val updated = UserAccountStore.updateLocalOnly(res.user ?: u.copy(name = trimmedName))
                                CurrentUser.user = updated
                                snackbarHostState.showSnackbar("تم تحديث الاسم")
                            } else {
                                snackbarHostState.showSnackbar(res.errorMessage.ifBlank { "فشل تحديث الاسم" })
                            }
                        }
                    } else {
                        UserAccountStore.update(u.id, trimmedName, u.phone, u.password, u.role)
                        CurrentUser.user = UserAccountStore.users.firstOrNull { acc -> acc.id == u.id } ?: u.copy(name = trimmedName)
                    }
                } else {
                    SettingsStore.userName = trimmedName
                }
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
                } else if (oldPwd.isBlank()) {
                    changePasswordError = "أدخل كلمة المرور الحالية"
                } else if (newPwd.length < 6) {
                    changePasswordError = "كلمة المرور الجديدة يجب أن تكون 6 أحرف على الأقل"
                } else if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AuthSessionManager.changeOwnPasswordBlocking(oldPwd, newPwd)
                        }
                        if (!res.ok) {
                            changePasswordError = res.errorMessage.ifBlank { "فشل تغيير كلمة المرور" }
                        } else {
                            val updated = UserAccountStore.updateLocalOnly(
                                res.user ?: u.copy(password = UserAccountStore.hashPassword(newPwd))
                            )
                            CurrentUser.user = updated
                            val savedPhone = prefsRepo.rememberedPhone.first()
                            if (savedPhone.isNotBlank()) {
                                prefsRepo.setRememberedPassword(newPwd)
                            }
                            showChangePasswordDialog = false
                            changePasswordError = ""
                            snackbarHostState.showSnackbar("تم تغيير كلمة المرور بنجاح")
                        }
                    }
                } else if (UserAccountStore.findByCredentials(u.phone, oldPwd) == null) {
                    changePasswordError = "كلمة المرور الحالية غير صحيحة"
                } else {
                    UserAccountStore.update(u.id, u.name, u.phone, newPwd, u.role)
                    CurrentUser.user = UserAccountStore.users.firstOrNull { acc -> acc.id == u.id }
                        ?: u.copy(password = UserAccountStore.hashPassword(newPwd))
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
                showAddUserDialog = false
                if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AuthSessionManager.addStaffBlocking(
                                UserAccountStore.nextLocalId(),
                                name,
                                phone,
                                password,
                                role
                            )
                        }
                        if (res.ok && res.user != null) {
                            UserAccountStore.addLocalOnly(res.user)
                            AuditLogStore.log("إضافة", "مستخدم", "$name ($role)")
                            snackbarHostState.showSnackbar("تم إضافة الموظف بنجاح")
                        } else {
                            snackbarHostState.showSnackbar(res.errorMessage.ifBlank { "فشل إضافة الموظف" })
                        }
                    }
                } else {
                    UserAccountStore.add(name, phone, password, role)
                    AuditLogStore.log("إضافة", "مستخدم", "$name ($role)")
                }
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
            onConfirm = {
                val targetUser = user
                showDeleteUserDialog = false
                userToDelete = null
                if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AuthSessionManager.deleteStaffBlocking(targetUser.id)
                        }
                        if (res.ok) {
                            UserAccountStore.removeLocalOnly(targetUser.id)
                            AuditLogStore.log("حذف", "مستخدم", targetUser.name)
                            snackbarHostState.showSnackbar("تم حذف المستخدم")
                        } else {
                            snackbarHostState.showSnackbar(res.errorMessage.ifBlank { "فشل حذف المستخدم" })
                        }
                    }
                } else {
                    UserAccountStore.remove(targetUser.id)
                    AuditLogStore.log("حذف", "مستخدم", targetUser.name)
                }
            }
        )
    }

    userToEdit?.let { editUser ->
        EditUserDialog(
            user = editUser,
            onDismiss = { userToEdit = null },
            onSave = { name, phone, password, role ->
                val targetUser = editUser
                userToEdit = null
                if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AuthSessionManager.updateStaffBlocking(targetUser.id, name, phone, password, role)
                        }
                        if (res.ok) {
                            UserAccountStore.updateLocalOnly(res.user ?: targetUser.copy(name = name, phone = phone, role = role))
                            AuditLogStore.log("تعديل", "مستخدم", "$name ($role)")
                            snackbarHostState.showSnackbar("تم تحديث بيانات الموظف")
                        } else {
                            snackbarHostState.showSnackbar(res.errorMessage.ifBlank { "فشل تعديل المستخدم" })
                        }
                    }
                } else {
                    UserAccountStore.update(targetUser.id, name, phone, password, role)
                    AuditLogStore.log("تعديل", "مستخدم", "$name ($role)")
                }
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

