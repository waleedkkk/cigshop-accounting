package com.cigshop.accounting.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.auth.AuthSessionManager
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.PaymentStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.i18n.CurrencyConverter
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.persistence.BackupManager
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.sync.SupabaseClient
import com.cigshop.accounting.core.sync.SupabaseSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal

@Composable
internal fun SettingsDialogsHost(
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    prefsRepo: UserPreferencesRepository,
    onLogout: () -> Unit,
    showEditNameDialog: Boolean,
    onDismissEditName: () -> Unit,
    showChangePasswordDialog: Boolean,
    changePasswordError: String,
    onChangePasswordError: (String) -> Unit,
    onDismissChangePassword: () -> Unit,
    showEditShopDialog: Boolean,
    onDismissEditShop: () -> Unit,
    showEditRoleDialog: Boolean,
    onDismissEditRole: () -> Unit,
    showCurrencyDialog: Boolean,
    onDismissCurrency: () -> Unit,
    showNumberFormatDialog: Boolean,
    onDismissNumberFormat: () -> Unit,
    showLogoutDialog: Boolean,
    onDismissLogout: () -> Unit,
    showClearDataDialog: Boolean,
    onDismissClearData: () -> Unit,
    showExportDialog: Boolean,
    onDismissExport: () -> Unit,
    subscriptionLimitMessage: String?,
    onDismissSubscriptionLimit: () -> Unit,
    showAddUserDialog: Boolean,
    onDismissAddUser: () -> Unit,
    showDeleteUserDialog: Boolean,
    userToDelete: UserAccount?,
    onDismissDeleteUser: () -> Unit,
    userToEdit: UserAccount?,
    onDismissEditUser: () -> Unit,
    showDefaultTaxRateDialog: Boolean,
    onDismissDefaultTaxRate: () -> Unit,
    showLowStockThresholdDialog: Boolean,
    onDismissLowStockThreshold: () -> Unit,
    showBusinessAddressDialog: Boolean,
    onDismissBusinessAddress: () -> Unit,
    showVatNumberDialog: Boolean,
    onDismissVatNumber: () -> Unit,
    showShopPhoneDialog: Boolean,
    onDismissShopPhone: () -> Unit,
    showCountryCodeDialog: Boolean,
    onDismissCountryCode: () -> Unit,
    showPaymentTermsDialog: Boolean,
    onDismissPaymentTerms: () -> Unit,
    showInvoicePrefixDialog: Boolean,
    onDismissInvoicePrefix: () -> Unit,
    showPinSetupDialog: Boolean,
    onDismissPinSetup: () -> Unit,
    showAutoLockDialog: Boolean,
    onDismissAutoLock: () -> Unit,
    showAutoSyncDialog: Boolean,
    onDismissAutoSync: () -> Unit,
    showCustomExpCategoriesDialog: Boolean,
    onDismissCustomExpCategories: () -> Unit,
    showCustomProdCategoriesDialog: Boolean,
    onDismissCustomProdCategories: () -> Unit,
    showCustomPaymentMethodsDialog: Boolean,
    onDismissCustomPaymentMethods: () -> Unit,
    showCustomUnitsDialog: Boolean,
    onDismissCustomUnits: () -> Unit,
    showAuditLogDialog: Boolean,
    onDismissAuditLog: () -> Unit,
    showBarcodeExportDialog: Boolean,
    onDismissBarcodeExport: () -> Unit,
    showExchangeRatesDialog: Boolean,
    onDismissExchangeRates: () -> Unit
) {
    if (showEditNameDialog) {
        TextEditDialog(
            title = "تعديل الاسم",
            currentValue = CurrentUser.user?.name ?: SettingsStore.userName,
            onDismiss = onDismissEditName,
            onConfirm = { newName ->
                val trimmedName = newName.trim()
                val u = CurrentUser.user
                onDismissEditName()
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
            onDismiss = onDismissChangePassword,
            onConfirm = { oldPwd, newPwd ->
                val u = CurrentUser.user
                if (u == null) {
                    onChangePasswordError("لا يوجد مستخدم مسجّل دخوله")
                } else if (oldPwd.isBlank()) {
                    onChangePasswordError("أدخل كلمة المرور الحالية")
                } else if (newPwd.length < 6) {
                    onChangePasswordError("كلمة المرور الجديدة يجب أن تكون 6 أحرف على الأقل")
                } else if (SupabaseClient.isConfigured() && AuthSessionManager.isLoggedIn) {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AuthSessionManager.changeOwnPasswordBlocking(oldPwd, newPwd)
                        }
                        if (!res.ok) {
                            onChangePasswordError(res.errorMessage.ifBlank { "فشل تغيير كلمة المرور" })
                        } else {
                            val updated = UserAccountStore.updateLocalOnly(
                                res.user ?: u.copy(password = UserAccountStore.hashPassword(newPwd))
                            )
                            CurrentUser.user = updated
                            val savedPhone = prefsRepo.rememberedPhone.first()
                            if (savedPhone.isNotBlank()) {
                                prefsRepo.setRememberedPassword(newPwd)
                            }
                            onDismissChangePassword()
                            snackbarHostState.showSnackbar("تم تغيير كلمة المرور بنجاح")
                        }
                    }
                } else if (UserAccountStore.findByCredentials(u.phone, oldPwd) == null) {
                    onChangePasswordError("كلمة المرور الحالية غير صحيحة")
                } else {
                    UserAccountStore.update(u.id, u.name, u.phone, newPwd, u.role)
                    CurrentUser.user = UserAccountStore.users.firstOrNull { acc -> acc.id == u.id }
                        ?: u.copy(password = UserAccountStore.hashPassword(newPwd))
                    scope.launch {
                        val savedPhone = prefsRepo.rememberedPhone.first()
                        if (savedPhone.isNotBlank()) {
                            prefsRepo.setRememberedPassword(newPwd)
                        }
                    }
                    onDismissChangePassword()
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
            onDismiss = onDismissEditShop,
            onConfirm = {
                SettingsStore.shopName = it
                onDismissEditShop()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setShopName(it) }
            }
        )
    }

    if (showEditRoleDialog) {
        SingleChoiceDialog(
            title = "تغيير الصلاحية",
            options = listOf("سوبر أدمن", "مدير", "محاسب", "بائع", "مشاهد"),
            selected = CurrentUser.role,
            onDismiss = onDismissEditRole,
            onConfirm = {
                val u = CurrentUser.user
                if (u != null) UserAccountStore.update(u.id, u.name, u.phone, u.password, it)
                else SettingsStore.role = it
                onDismissEditRole()
            }
        )
    }

    if (showCurrencyDialog) {
        SingleChoiceDialog(
            title = "اختيار العملة",
            options = listOf("₪ شيكل إسرائيلي (ILS)", "$ دولار أمريكي (USD)", "€ يورو (EUR)", "د.أ دينار أردني (JOD)"),
            selected = SettingsStore.currency,
            onDismiss = onDismissCurrency,
            onConfirm = {
                SettingsStore.currency = it
                onDismissCurrency()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setCurrency(it) }
            }
        )
    }

    if (showNumberFormatDialog) {
        SingleChoiceDialog(
            title = "تنسيق الأرقام",
            options = listOf("1,234.50", "1.234,50", "1 234.50"),
            selected = SettingsStore.numberFormat,
            onDismiss = onDismissNumberFormat,
            onConfirm = {
                SettingsStore.numberFormat = it
                onDismissNumberFormat()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setNumberFormat(it) }
            }
        )
    }

    if (showLogoutDialog) {
        ConfirmDialog(
            title = "تسجيل الخروج",
            message = "هل أنت متأكد من تسجيل الخروج؟\nسيتم حفظ بياناتك المحلية.",
            confirmText = "خروج",
            isDestructive = true,
            onDismiss = onDismissLogout,
            onConfirm = {
                onDismissLogout()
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
            onDismiss = onDismissClearData,
            onConfirm = {
                onDismissClearData()
                BackupManager.clearAllDataExceptUsers()
                SupabaseSyncService.wipeAllDataExceptUsers()
                scope.launch {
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
            onDismiss = onDismissExport,
            onConfirm = {
                onDismissExport()
                scope.launch { snackbarHostState.showSnackbar("تم تصدير البيانات بنجاح") }
            }
        )
    }

    subscriptionLimitMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = onDismissSubscriptionLimit,
            title = { Text("حد الباقة المجانية") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = onDismissSubscriptionLimit) { Text("حسناً") }
            }
        )
    }

    if (showAddUserDialog) {
        AddUserDialog(
            onDismiss = onDismissAddUser,
            onConfirm = { name, phone, password, role ->
                onDismissAddUser()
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

    if (showDeleteUserDialog && userToDelete != null) {
        ConfirmDialog(
            title = "حذف المستخدم",
            message = "هل تريد حذف حساب \"${userToDelete.name}\"؟",
            confirmText = "حذف",
            isDestructive = true,
            onDismiss = onDismissDeleteUser,
            onConfirm = {
                val targetUser = userToDelete
                onDismissDeleteUser()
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
            onDismiss = onDismissEditUser,
            onSave = { name, phone, password, role ->
                val targetUser = editUser
                onDismissEditUser()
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
            onDismiss = onDismissDefaultTaxRate,
            onConfirm = {
                SettingsStore.defaultTaxRate = it
                onDismissDefaultTaxRate()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setDefaultTaxRate(it) }
            }
        )
    }

    if (showLowStockThresholdDialog) {
        TextEditDialog(
            title = "حد التنبيه للمخزون المنخفض",
            currentValue = SettingsStore.lowStockThreshold.toString(),
            onDismiss = onDismissLowStockThreshold,
            onConfirm = {
                val value = it.toIntOrNull() ?: 10
                SettingsStore.lowStockThreshold = value
                onDismissLowStockThreshold()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setLowStockThreshold(value) }
            }
        )
    }

    if (showBusinessAddressDialog) {
        TextEditDialog(
            title = "عنوان المحل",
            currentValue = SettingsStore.businessAddress,
            onDismiss = onDismissBusinessAddress,
            onConfirm = {
                SettingsStore.businessAddress = it
                onDismissBusinessAddress()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setBusinessAddress(it) }
            }
        )
    }

    if (showVatNumberDialog) {
        TextEditDialog(
            title = "الرقم الضريبي",
            currentValue = SettingsStore.vatNumber,
            onDismiss = onDismissVatNumber,
            onConfirm = {
                SettingsStore.vatNumber = it
                onDismissVatNumber()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setVatNumber(it) }
            }
        )
    }

    if (showShopPhoneDialog) {
        TextEditDialog(
            title = "رقم هاتف المحل",
            currentValue = SettingsStore.shopPhone,
            onDismiss = onDismissShopPhone,
            onConfirm = {
                SettingsStore.shopPhone = it
                onDismissShopPhone()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setShopPhone(it) }
            }
        )
    }

    if (showCountryCodeDialog) {
        TextEditDialog(
            title = "رمز الدولة (بدون +)",
            currentValue = SettingsStore.countryCode,
            onDismiss = onDismissCountryCode,
            onConfirm = {
                val code = it.replace("+", "").trim()
                SettingsStore.countryCode = code
                onDismissCountryCode()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setCountryCode(code) }
            }
        )
    }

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
            onDismiss = onDismissPaymentTerms,
            onConfirm = {
                val days = when (it) {
                    "7 أيام" -> 7
                    "15 يوم" -> 15
                    "30 يوم" -> 30
                    "60 يوم" -> 60
                    else -> 0
                }
                SettingsStore.defaultPaymentDays = days
                onDismissPaymentTerms()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setDefaultPaymentDays(days) }
            }
        )
    }

    if (showInvoicePrefixDialog) {
        TextEditDialog(
            title = "بادئة رقم الفاتورة (مثال: INV-)",
            currentValue = SettingsStore.invoicePrefix,
            onDismiss = onDismissInvoicePrefix,
            onConfirm = {
                SettingsStore.invoicePrefix = it
                onDismissInvoicePrefix()
                SettingsStore.syncToCloud()
                scope.launch { prefsRepo.setInvoicePrefix(it) }
            }
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = onDismissPinSetup,
            onConfirm = { pin ->
                SettingsStore.pinEnabled = true
                onDismissPinSetup()
                scope.launch {
                    prefsRepo.setPin(pin)
                    prefsRepo.setPinEnabled(true)
                    snackbarHostState.showSnackbar("تم تعيين رمز PIN بنجاح")
                }
            }
        )
    }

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
            onDismiss = onDismissAutoLock,
            onConfirm = {
                val mins = when (it) {
                    "1 دقيقة" -> 1
                    "5 دقائق" -> 5
                    "15 دقيقة" -> 15
                    "30 دقيقة" -> 30
                    else -> 0
                }
                SettingsStore.autoLockMinutes = mins
                onDismissAutoLock()
                scope.launch { prefsRepo.setAutoLockMinutes(mins) }
            }
        )
    }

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
            onDismiss = onDismissAutoSync,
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
                onDismissAutoSync()
                scope.launch { prefsRepo.setAutoSyncMinutes(mins) }
            }
        )
    }

    if (showCustomExpCategoriesDialog) {
        ListEditDialog(
            title = "تصنيفات المصروفات",
            items = SettingsStore.customExpenseCategories.ifEmpty { listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى") },
            onDismiss = onDismissCustomExpCategories,
            onConfirm = { newList ->
                val oldList = SettingsStore.customExpenseCategories.ifEmpty { listOf("كهرباء", "رواتب", "نقل", "إيجار", "صيانة", "أخرى") }
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) ExpenseStore.renameCategoryInExpenses(oldList[i], newList[i])
                }
                SettingsStore.customExpenseCategories = newList
                onDismissCustomExpCategories()
                StorePersistence.save("custom_expense_categories", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ تصنيفات المصروفات") }
            }
        )
    }

    if (showCustomProdCategoriesDialog) {
        ListEditDialog(
            title = "تصنيفات المنتجات",
            items = SettingsStore.customProductCategories,
            onDismiss = onDismissCustomProdCategories,
            onConfirm = { newList ->
                val oldList = SettingsStore.customProductCategories
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) InventoryStore.renameCategoryInProducts(oldList[i], newList[i])
                }
                SettingsStore.customProductCategories = newList
                onDismissCustomProdCategories()
                StorePersistence.save("custom_product_categories", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ تصنيفات المنتجات") }
            }
        )
    }

    if (showCustomPaymentMethodsDialog) {
        ListEditDialog(
            title = "طرق الدفع",
            items = SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") },
            onDismiss = onDismissCustomPaymentMethods,
            onConfirm = { newList ->
                val oldList = SettingsStore.customPaymentMethods.ifEmpty { listOf("نقدي", "تحويل", "شيك") }
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) {
                        TransactionStore.renamePaymentMethodInTransactions(oldList[i], newList[i])
                        ExpenseStore.renamePaymentMethodInExpenses(oldList[i], newList[i])
                        PaymentStore.renameMethodInPayments(oldList[i], newList[i])
                    }
                }
                SettingsStore.customPaymentMethods = newList
                onDismissCustomPaymentMethods()
                StorePersistence.save("custom_payment_methods", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ طرق الدفع") }
            }
        )
    }

    if (showCustomUnitsDialog) {
        ListEditDialog(
            title = "وحدات القياس",
            items = SettingsStore.customProductUnits.ifEmpty { listOf("قطعة", "جرام", "كيلو", "لتر", "متر", "علبة", "كرتون") },
            onDismiss = onDismissCustomUnits,
            onConfirm = { newList ->
                val oldList = SettingsStore.customProductUnits.ifEmpty { listOf("قطعة", "جرام", "كيلو", "لتر", "متر", "علبة", "كرتون") }
                val minSize = minOf(oldList.size, newList.size)
                for (i in 0 until minSize) {
                    if (oldList[i] != newList[i]) InventoryStore.renameUnitInProducts(oldList[i], newList[i])
                }
                SettingsStore.customProductUnits = newList
                onDismissCustomUnits()
                StorePersistence.save("custom_product_units", newList)
                SettingsStore.syncToCloud()
                scope.launch { snackbarHostState.showSnackbar("تم حفظ وحدات القياس") }
            }
        )
    }

    if (showAuditLogDialog) {
        AuditLogDialog(onDismiss = onDismissAuditLog)
    }

    if (showBarcodeExportDialog) {
        BarcodeExportDialog(
            onDismiss = onDismissBarcodeExport,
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

    if (showExchangeRatesDialog) {
        ExchangeRatesDialog(
            prefsRepo = prefsRepo,
            scope = scope,
            snackbarHostState = snackbarHostState,
            onDismiss = onDismissExchangeRates
        )
    }
}

@Composable
private fun ExchangeRatesDialog(
    prefsRepo: UserPreferencesRepository,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit
) {
    val baseCurrency = MoneyFormatter.currencyCode
    val targetCurrencies = remember(baseCurrency) {
        CurrencyConverter.supportedCurrencies.filter { it.code != baseCurrency }
    }
    val initialRates = remember(baseCurrency) { SettingsStore.exchangeRatesMap() }
    val inputs = remember(baseCurrency) {
        mutableStateMapOf<String, String>().apply {
            targetCurrencies.forEach { info ->
                val current = CurrencyConverter.rateToBase(info.code, baseCurrency, initialRates)
                put(info.code, current.stripTrailingZeros().toPlainString())
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("أسعار الصرف مقابل ${CurrencyConverter.symbolFor(baseCurrency)} ($baseCurrency)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "أدخل قيمة وحدة واحدة من كل عملة بعملة المتجر الأساسية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                targetCurrencies.forEach { info ->
                    val raw = inputs[info.code].orEmpty()
                    val parsed = (try { BigDecimal(raw) } catch (_: Exception) { BigDecimal.ZERO })
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = raw,
                            onValueChange = { inputs[info.code] = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("1 ${info.nameAr} (${info.code}) = ? ${CurrencyConverter.symbolFor(baseCurrency)}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (parsed > BigDecimal.ZERO) {
                            val sample = CurrencyConverter.toBase(BigDecimal("100"), parsed)
                            Text(
                                "معاينة: 100 ${info.code} = ${MoneyFormatter.format(sample)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    targetCurrencies.forEach { info ->
                        val parsed = try { BigDecimal(inputs[info.code].orEmpty()) } catch (_: Exception) { BigDecimal.ZERO }
                        if (parsed > BigDecimal.ZERO) {
                            SettingsStore.setExchangeRate(info.code, parsed)
                        }
                    }
                    val json = SettingsStore.exchangeRatesJson
                    onDismiss()
                    scope.launch {
                        prefsRepo.setExchangeRatesJson(json)
                        SettingsStore.syncToCloud()
                        snackbarHostState.showSnackbar("✅ تم حفظ أسعار الصرف")
                    }
                }
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
