package com.cigshop.accounting.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.preferences.SettingsSnapshot
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.ui.theme.ThemeMode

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
    var requireOpenShift by mutableStateOf(false)        // OFF (optional) by default
    var printerMac by mutableStateOf("")
    var printerName by mutableStateOf("")
    var printerPaperWidthMm by mutableStateOf(58)
    var autoPrintReceipt by mutableStateOf(false)
    var exchangeRatesJson by mutableStateOf("")

    fun exchangeRatesMap(): Map<String, java.math.BigDecimal> =
        com.cigshop.accounting.core.i18n.CurrencyConverter.parseRatesJson(exchangeRatesJson)

    fun setExchangeRate(code: String, rate: java.math.BigDecimal) {
        val current = exchangeRatesMap().toMutableMap()
        if (rate > java.math.BigDecimal.ZERO) {
            current[code] = rate
            exchangeRatesJson = com.cigshop.accounting.core.i18n.CurrencyConverter.toRatesJson(current)
        }
    }

    private val defaultProductUnits = listOf("قطعة", "جرام", "كيلو", "لتر", "علبة", "كرتون")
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
        requireOpenShift = false
        printerMac = ""
        printerName = ""
        printerPaperWidthMm = 58
        autoPrintReceipt = false
        exchangeRatesJson = ""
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
        "outOfStockAlerts" to outOfStockAlerts,
        "requireOpenShift" to requireOpenShift,
        "printerPaperWidthMm" to printerPaperWidthMm,
        "exchangeRatesJson" to exchangeRatesJson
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
            StorePersistence.save("custom_expense_categories", it)
        }
        (map["customProductCategories"] as? List<String>)?.let {
            customProductCategories = it
            StorePersistence.save("custom_product_categories", it)
        }
        (map["customPaymentMethods"] as? List<String>)?.let {
            customPaymentMethods = it
            StorePersistence.save("custom_payment_methods", it)
        }
        (map["customProductUnits"] as? List<String>)?.let {
            customProductUnits = it
            StorePersistence.save("custom_product_units", it)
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
        (map["requireOpenShift"] as? Boolean)?.let { requireOpenShift = it }
        (map["printerPaperWidthMm"] as? Number)?.let { printerPaperWidthMm = if (it.toInt() >= 80) 80 else 58 }
        (map["exchangeRatesJson"] as? String)?.let { exchangeRatesJson = it }
    }

    /** Push current settings to cloud */
    fun syncToCloud() {
        val op = CurrentUser.ownerPhone
        SupabaseSyncService.pushSettings(toSyncMap(), op)
    }

    fun savePermissionOverrides() {
        StorePersistence.save("permission_overrides", permissionOverrides)
    }

    fun loadPermissionOverrides() {
        val saved = StorePersistence.load<Map<String, Map<String, Boolean>>>("permission_overrides")
        if (saved != null) permissionOverrides = saved
    }

    /** Load all persisted settings into this store */
    fun loadFrom(snapshot: SettingsSnapshot) {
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
            ThemeMode.LIGHT -> "فاتح"
            ThemeMode.DARK -> "غامق"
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
        requireOpenShift = snapshot.requireOpenShift
        printerMac = snapshot.printerMac
        printerName = snapshot.printerName
        printerPaperWidthMm = snapshot.printerPaperWidthMm
        autoPrintReceipt = snapshot.autoPrintReceipt
        exchangeRatesJson = snapshot.exchangeRatesJson
    }
}
