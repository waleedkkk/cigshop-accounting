package com.cigshop.accounting.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cigshop.accounting.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(
    private val context: Context
) {
    // ── Theme ──
    val themeMode: Flow<ThemeMode> =
        context.dataStore.data.map { preferences ->
            preferences[THEME_MODE_KEY]
                ?.let(::themeModeFromValue)
                ?: ThemeMode.SYSTEM
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE_KEY] = themeMode.name }
    }

    // ── PIN ──
    val pin: Flow<String> = context.dataStore.data.map { it[PIN_KEY] ?: "" }

    suspend fun setPin(pin: String) {
        context.dataStore.edit { it[PIN_KEY] = pin }
    }

    // ── Remember Me ──
    val rememberedPhone: Flow<String> = context.dataStore.data.map { it[REMEMBERED_PHONE_KEY] ?: "" }

    suspend fun setRememberedPhone(phone: String) {
        context.dataStore.edit { it[REMEMBERED_PHONE_KEY] = phone }
    }

    suspend fun clearRememberedPhone() {
        context.dataStore.edit { it.remove(REMEMBERED_PHONE_KEY) }
    }

    val rememberedPassword: Flow<String> = context.dataStore.data.map { it[REMEMBERED_PASSWORD_KEY] ?: "" }

    suspend fun setRememberedPassword(password: String) {
        context.dataStore.edit { it[REMEMBERED_PASSWORD_KEY] = password }
    }

    suspend fun clearRememberedPassword() {
        context.dataStore.edit { it.remove(REMEMBERED_PASSWORD_KEY) }
    }

    // ── Tax ──
    val taxEnabled: Flow<Boolean> = context.dataStore.data.map { it[TAX_ENABLED_KEY] ?: false }

    suspend fun setTaxEnabled(enabled: Boolean) {
        context.dataStore.edit { it[TAX_ENABLED_KEY] = enabled }
    }

    val defaultTaxRate: Flow<String> = context.dataStore.data.map { it[DEFAULT_TAX_RATE_KEY] ?: "" }

    suspend fun setDefaultTaxRate(rate: String) {
        context.dataStore.edit { it[DEFAULT_TAX_RATE_KEY] = rate }
    }

    // ── Shop Info ──
    val shopName: Flow<String> = context.dataStore.data.map { it[SHOP_NAME_KEY] ?: "متجري" }

    suspend fun setShopName(name: String) {
        context.dataStore.edit { it[SHOP_NAME_KEY] = name }
    }

    val businessAddress: Flow<String> = context.dataStore.data.map { it[BUSINESS_ADDRESS_KEY] ?: "" }

    suspend fun setBusinessAddress(address: String) {
        context.dataStore.edit { it[BUSINESS_ADDRESS_KEY] = address }
    }

    val vatNumber: Flow<String> = context.dataStore.data.map { it[VAT_NUMBER_KEY] ?: "" }

    suspend fun setVatNumber(vat: String) {
        context.dataStore.edit { it[VAT_NUMBER_KEY] = vat }
    }

    // ── Currency & Format ──
    val currency: Flow<String> = context.dataStore.data.map { it[CURRENCY_KEY] ?: "₪ شيكل إسرائيلي (ILS)" }

    suspend fun setCurrency(currency: String) {
        context.dataStore.edit { it[CURRENCY_KEY] = currency }
    }

    val numberFormat: Flow<String> = context.dataStore.data.map { it[NUMBER_FORMAT_KEY] ?: "1,234.50" }

    suspend fun setNumberFormat(format: String) {
        context.dataStore.edit { it[NUMBER_FORMAT_KEY] = format }
    }

    // ── Notifications ──
    val overdueAlerts: Flow<Boolean> = context.dataStore.data.map { it[OVERDUE_ALERTS_KEY] ?: true }

    suspend fun setOverdueAlerts(enabled: Boolean) {
        context.dataStore.edit { it[OVERDUE_ALERTS_KEY] = enabled }
    }

    val lowStockAlerts: Flow<Boolean> = context.dataStore.data.map { it[LOW_STOCK_ALERTS_KEY] ?: true }

    suspend fun setLowStockAlerts(enabled: Boolean) {
        context.dataStore.edit { it[LOW_STOCK_ALERTS_KEY] = enabled }
    }

    val dailySummary: Flow<Boolean> = context.dataStore.data.map { it[DAILY_SUMMARY_KEY] ?: false }

    suspend fun setDailySummary(enabled: Boolean) {
        context.dataStore.edit { it[DAILY_SUMMARY_KEY] = enabled }
    }

    // ── Debt Reminder Days ──
    val debtReminderDays: Flow<Int> = context.dataStore.data.map { it[DEBT_REMINDER_DAYS_KEY] ?: 7 }

    suspend fun setDebtReminderDays(days: Int) {
        context.dataStore.edit { it[DEBT_REMINDER_DAYS_KEY] = days }
    }

    // ── Reminder Methods ──
    val whatsappReminder: Flow<Boolean> = context.dataStore.data.map { it[WHATSAPP_REMINDER_KEY] ?: true }

    suspend fun setWhatsappReminder(enabled: Boolean) {
        context.dataStore.edit { it[WHATSAPP_REMINDER_KEY] = enabled }
    }

    val smsReminder: Flow<Boolean> = context.dataStore.data.map { it[SMS_REMINDER_KEY] ?: false }

    suspend fun setSmsReminder(enabled: Boolean) {
        context.dataStore.edit { it[SMS_REMINDER_KEY] = enabled }
    }

    suspend fun setSmsSendMode(mode: String) {
        context.dataStore.edit { it[SMS_SEND_MODE_KEY] = mode }
    }

    // ── Color Scheme ──
    suspend fun setColorScheme(scheme: String) {
        context.dataStore.edit { it[COLOR_SCHEME_KEY] = scheme }
    }

    // ── FAB Customization ──
    val fabEnabled: Flow<Boolean> = context.dataStore.data.map { it[FAB_ENABLED_KEY] ?: true }

    suspend fun setFabEnabled(enabled: Boolean) {
        context.dataStore.edit { it[FAB_ENABLED_KEY] = enabled }
    }

    val fabActions: Flow<String> = context.dataStore.data.map { it[FAB_ACTIONS_KEY] ?: "sale,purchase,expense,reports" }

    suspend fun setFabActions(actions: String) {
        context.dataStore.edit { it[FAB_ACTIONS_KEY] = actions }
    }

    // ── Show Product Images ──
    suspend fun setShowProductImages(show: Boolean) {
        context.dataStore.edit { it[SHOW_PRODUCT_IMAGES_KEY] = show }
    }

    // ── Auto Lookup Barcode ──
    suspend fun setAutoLookupBarcode(enabled: Boolean) {
        context.dataStore.edit { it[AUTO_LOOKUP_BARCODE_KEY] = enabled }
    }

    // ── Ignore Duplicate Barcode ──
    suspend fun setIgnoreDuplicateBarcode(enabled: Boolean) {
        context.dataStore.edit { it[IGNORE_DUPLICATE_BARCODE_KEY] = enabled }
    }

    // ── Camera Auto Focus ──
    suspend fun setCameraAutoFocus(enabled: Boolean) {
        context.dataStore.edit { it[CAMERA_AUTO_FOCUS_KEY] = enabled }
    }

    suspend fun setOutOfStockAlerts(enabled: Boolean) {
        context.dataStore.edit { it[OUT_OF_STOCK_ALERTS_KEY] = enabled }
    }

    suspend fun setRequireOpenShift(enabled: Boolean) {
        context.dataStore.edit { it[REQUIRE_OPEN_SHIFT_KEY] = enabled }
    }

    suspend fun setPrinterMac(mac: String) {
        context.dataStore.edit { it[PRINTER_MAC_KEY] = mac }
    }

    suspend fun setPrinterName(name: String) {
        context.dataStore.edit { it[PRINTER_NAME_KEY] = name }
    }

    suspend fun setPrinterPaperWidthMm(widthMm: Int) {
        context.dataStore.edit { it[PRINTER_PAPER_WIDTH_KEY] = if (widthMm >= 80) 80 else 58 }
    }

    suspend fun setAutoPrintReceipt(enabled: Boolean) {
        context.dataStore.edit { it[AUTO_PRINT_RECEIPT_KEY] = enabled }
    }

    suspend fun setExchangeRatesJson(json: String) {
        context.dataStore.edit { it[EXCHANGE_RATES_KEY] = json }
    }

    // ── Low Stock Threshold ──
    val lowStockThreshold: Flow<Int> = context.dataStore.data.map { it[LOW_STOCK_THRESHOLD_KEY] ?: 10 }

    suspend fun setLowStockThreshold(threshold: Int) {
        context.dataStore.edit { it[LOW_STOCK_THRESHOLD_KEY] = threshold }
    }

    // ── Shop Phone ──
    val shopPhone: Flow<String> = context.dataStore.data.map { it[SHOP_PHONE_KEY] ?: "" }

    suspend fun setShopPhone(phone: String) {
        context.dataStore.edit { it[SHOP_PHONE_KEY] = phone }
    }

    // ── Country Code ──
    val countryCode: Flow<String> = context.dataStore.data.map { it[COUNTRY_CODE_KEY] ?: "972" }

    suspend fun setCountryCode(code: String) {
        context.dataStore.edit { it[COUNTRY_CODE_KEY] = code }
    }

    // ── Payment Terms ──
    val defaultPaymentDays: Flow<Int> = context.dataStore.data.map { it[DEFAULT_PAYMENT_DAYS_KEY] ?: 0 }

    suspend fun setDefaultPaymentDays(days: Int) {
        context.dataStore.edit { it[DEFAULT_PAYMENT_DAYS_KEY] = days }
    }

    // ── Invoice Prefix ──
    val invoicePrefix: Flow<String> = context.dataStore.data.map { it[INVOICE_PREFIX_KEY] ?: "" }

    suspend fun setInvoicePrefix(prefix: String) {
        context.dataStore.edit { it[INVOICE_PREFIX_KEY] = prefix }
    }

    // ── PIN Lock ──
    val pinEnabled: Flow<Boolean> = context.dataStore.data.map { it[PIN_ENABLED_KEY] ?: false }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PIN_ENABLED_KEY] = enabled }
    }

    // ── Biometric Lock ──
    val biometricEnabled: Flow<Boolean> = context.dataStore.data.map { it[BIOMETRIC_ENABLED_KEY] ?: false }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[BIOMETRIC_ENABLED_KEY] = enabled }
    }

    // ── Auto-Lock Timeout (minutes) ──
    val autoLockMinutes: Flow<Int> = context.dataStore.data.map { it[AUTO_LOCK_MINUTES_KEY] ?: 0 }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.dataStore.edit { it[AUTO_LOCK_MINUTES_KEY] = minutes }
    }

    // ── Auto-Sync Interval (minutes, 0=manual only) ──
    val autoSyncMinutes: Flow<Int> = context.dataStore.data.map { it[AUTO_SYNC_MINUTES_KEY] ?: 5 }

    suspend fun setAutoSyncMinutes(minutes: Int) {
        context.dataStore.edit { it[AUTO_SYNC_MINUTES_KEY] = minutes }
    }

    // ── Last Online Verification (epoch ms) ──
    val lastVerifiedAt: Flow<Long> = context.dataStore.data.map { it[LAST_VERIFIED_AT_KEY] ?: 0L }

    suspend fun setLastVerifiedAt(time: Long) {
        context.dataStore.edit { it[LAST_VERIFIED_AT_KEY] = time }
    }

    suspend fun getLastVerifiedAt(): Long =
        context.dataStore.data.first()[LAST_VERIFIED_AT_KEY] ?: 0L

    suspend fun getLastNotifId(): Long =
        context.dataStore.data.first()[LAST_NOTIF_ID_KEY] ?: 0L

    suspend fun setLastNotifId(id: Long) {
        context.dataStore.edit { it[LAST_NOTIF_ID_KEY] = id }
    }

    suspend fun getLastSupportMsgId(): String =
        context.dataStore.data.first()[LAST_SUPPORT_MSG_ID_KEY] ?: ""

    suspend fun setLastSupportMsgId(id: String) {
        context.dataStore.edit { it[LAST_SUPPORT_MSG_ID_KEY] = id }
    }

    /** Load all settings at once (blocking, for app startup) */
    suspend fun loadAll(): SettingsSnapshot {
        val prefs = context.dataStore.data.first()
        return SettingsSnapshot(
            shopName = prefs[SHOP_NAME_KEY] ?: "متجري",
            currency = prefs[CURRENCY_KEY] ?: "₪ شيكل إسرائيلي (ILS)",
            numberFormat = prefs[NUMBER_FORMAT_KEY] ?: "1,234.50",
            overdueAlerts = prefs[OVERDUE_ALERTS_KEY] ?: true,
            lowStockAlerts = prefs[LOW_STOCK_ALERTS_KEY] ?: true,
            dailySummary = prefs[DAILY_SUMMARY_KEY] ?: false,
            debtReminderDays = prefs[DEBT_REMINDER_DAYS_KEY] ?: 7,
            whatsappReminder = prefs[WHATSAPP_REMINDER_KEY] ?: true,
            smsReminder = prefs[SMS_REMINDER_KEY] ?: false,
            smsSendMode = prefs[SMS_SEND_MODE_KEY] ?: "direct",
            taxEnabled = prefs[TAX_ENABLED_KEY] ?: false,
            defaultTaxRate = prefs[DEFAULT_TAX_RATE_KEY] ?: "",
            lowStockThreshold = prefs[LOW_STOCK_THRESHOLD_KEY] ?: 10,
            businessAddress = prefs[BUSINESS_ADDRESS_KEY] ?: "",
            vatNumber = prefs[VAT_NUMBER_KEY] ?: "",
            themeMode = prefs[THEME_MODE_KEY]?.let(::themeModeFromValue) ?: ThemeMode.SYSTEM,
            shopPhone = prefs[SHOP_PHONE_KEY] ?: "",
            defaultPaymentDays = prefs[DEFAULT_PAYMENT_DAYS_KEY] ?: 0,
            invoicePrefix = prefs[INVOICE_PREFIX_KEY] ?: "",
            pinEnabled = prefs[PIN_ENABLED_KEY] ?: false,
            biometricEnabled = prefs[BIOMETRIC_ENABLED_KEY] ?: false,
            autoLockMinutes = prefs[AUTO_LOCK_MINUTES_KEY] ?: 0,
            autoSyncMinutes = prefs[AUTO_SYNC_MINUTES_KEY] ?: 5,
            countryCode = prefs[COUNTRY_CODE_KEY] ?: "972",
            colorScheme = prefs[COLOR_SCHEME_KEY] ?: "NAVY_ORANGE",
            fabEnabled = prefs[FAB_ENABLED_KEY] ?: true,
            fabActions = prefs[FAB_ACTIONS_KEY] ?: "sale,purchase,expense,reports",
            showProductImages = prefs[SHOW_PRODUCT_IMAGES_KEY] ?: false,
            autoLookupBarcode = prefs[AUTO_LOOKUP_BARCODE_KEY] ?: false,
            ignoreDuplicateBarcode = prefs[IGNORE_DUPLICATE_BARCODE_KEY] ?: true,
            cameraAutoFocus = prefs[CAMERA_AUTO_FOCUS_KEY] ?: true,
            outOfStockAlerts = prefs[OUT_OF_STOCK_ALERTS_KEY] ?: true,
            requireOpenShift = prefs[REQUIRE_OPEN_SHIFT_KEY] ?: false,
            printerMac = prefs[PRINTER_MAC_KEY] ?: "",
            printerName = prefs[PRINTER_NAME_KEY] ?: "",
            printerPaperWidthMm = prefs[PRINTER_PAPER_WIDTH_KEY] ?: 58,
            autoPrintReceipt = prefs[AUTO_PRINT_RECEIPT_KEY] ?: false,
            exchangeRatesJson = prefs[EXCHANGE_RATES_KEY] ?: ""
        )
    }

    private fun themeModeFromValue(value: String): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == value } ?: ThemeMode.SYSTEM

    private companion object {
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val PIN_KEY = stringPreferencesKey("user_pin")
        val REMEMBERED_PHONE_KEY = stringPreferencesKey("remembered_phone")
        val REMEMBERED_PASSWORD_KEY = stringPreferencesKey("remembered_password")
        val TAX_ENABLED_KEY = booleanPreferencesKey("tax_enabled")
        val DEFAULT_TAX_RATE_KEY = stringPreferencesKey("default_tax_rate")
        val SHOP_NAME_KEY = stringPreferencesKey("shop_name")
        val BUSINESS_ADDRESS_KEY = stringPreferencesKey("business_address")
        val VAT_NUMBER_KEY = stringPreferencesKey("vat_number")
        val CURRENCY_KEY = stringPreferencesKey("currency")
        val NUMBER_FORMAT_KEY = stringPreferencesKey("number_format")
        val OVERDUE_ALERTS_KEY = booleanPreferencesKey("overdue_alerts")
        val LOW_STOCK_ALERTS_KEY = booleanPreferencesKey("low_stock_alerts")
        val DAILY_SUMMARY_KEY = booleanPreferencesKey("daily_summary")
        val DEBT_REMINDER_DAYS_KEY = intPreferencesKey("debt_reminder_days")
        val WHATSAPP_REMINDER_KEY = booleanPreferencesKey("whatsapp_reminder")
        val SMS_REMINDER_KEY = booleanPreferencesKey("sms_reminder")
        val SMS_SEND_MODE_KEY = stringPreferencesKey("sms_send_mode")
        val LOW_STOCK_THRESHOLD_KEY = intPreferencesKey("low_stock_threshold")
        val SHOP_PHONE_KEY = stringPreferencesKey("shop_phone")
        val DEFAULT_PAYMENT_DAYS_KEY = intPreferencesKey("default_payment_days")
        val INVOICE_PREFIX_KEY = stringPreferencesKey("invoice_prefix")
        val PIN_ENABLED_KEY = booleanPreferencesKey("pin_enabled")
        val BIOMETRIC_ENABLED_KEY = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_MINUTES_KEY = intPreferencesKey("auto_lock_minutes")
        val AUTO_SYNC_MINUTES_KEY = intPreferencesKey("auto_sync_minutes")
        val COUNTRY_CODE_KEY = stringPreferencesKey("country_code")
        val COLOR_SCHEME_KEY = stringPreferencesKey("color_scheme")
        val FAB_ENABLED_KEY = booleanPreferencesKey("fab_enabled")
        val FAB_ACTIONS_KEY = stringPreferencesKey("fab_actions")
        val LAST_VERIFIED_AT_KEY = longPreferencesKey("last_verified_at")
        val LAST_NOTIF_ID_KEY = longPreferencesKey("last_admin_notif_id")
        val SHOW_PRODUCT_IMAGES_KEY = booleanPreferencesKey("show_product_images")
        val AUTO_LOOKUP_BARCODE_KEY = booleanPreferencesKey("auto_lookup_barcode")
        val IGNORE_DUPLICATE_BARCODE_KEY = booleanPreferencesKey("ignore_duplicate_barcode")
        val CAMERA_AUTO_FOCUS_KEY = booleanPreferencesKey("camera_auto_focus")
        val LAST_SUPPORT_MSG_ID_KEY = stringPreferencesKey("last_support_msg_id")
        val OUT_OF_STOCK_ALERTS_KEY = booleanPreferencesKey("out_of_stock_alerts")
        val REQUIRE_OPEN_SHIFT_KEY = booleanPreferencesKey("require_open_shift")
        val PRINTER_MAC_KEY = stringPreferencesKey("printer_mac")
        val PRINTER_NAME_KEY = stringPreferencesKey("printer_name")
        val PRINTER_PAPER_WIDTH_KEY = intPreferencesKey("printer_paper_width_mm")
        val AUTO_PRINT_RECEIPT_KEY = booleanPreferencesKey("auto_print_receipt")
        val EXCHANGE_RATES_KEY = stringPreferencesKey("exchange_rates_json")
    }
}

data class SettingsSnapshot(
    val shopName: String,
    val currency: String,
    val numberFormat: String,
    val overdueAlerts: Boolean,
    val lowStockAlerts: Boolean,
    val dailySummary: Boolean,
    val debtReminderDays: Int,
    val whatsappReminder: Boolean,
    val smsReminder: Boolean,
    val smsSendMode: String,
    val taxEnabled: Boolean,
    val defaultTaxRate: String,
    val lowStockThreshold: Int,
    val businessAddress: String,
    val vatNumber: String,
    val themeMode: ThemeMode,
    val shopPhone: String,
    val defaultPaymentDays: Int,
    val invoicePrefix: String,
    val pinEnabled: Boolean,
    val biometricEnabled: Boolean,
    val autoLockMinutes: Int,
    val autoSyncMinutes: Int,
    val countryCode: String,
    val colorScheme: String,
    val fabEnabled: Boolean,
    val fabActions: String,
    val showProductImages: Boolean = false,
    val autoLookupBarcode: Boolean = false,
    val ignoreDuplicateBarcode: Boolean = true,
    val cameraAutoFocus: Boolean = true,
    val outOfStockAlerts: Boolean = true,
    val requireOpenShift: Boolean = false,
    val printerMac: String = "",
    val printerName: String = "",
    val printerPaperWidthMm: Int = 58,
    val autoPrintReceipt: Boolean = false,
    val exchangeRatesJson: String = ""
)
