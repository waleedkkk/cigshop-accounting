package com.cigshop.accounting.ui.navigation

sealed class Screen(val route: String, val label: String) {
    data object Dashboard : Screen("dashboard", "لوحة التحكم")
    data object Inventory : Screen("inventory", "المخزون")
    data object Transactions : Screen("transactions", "المعاملات")
    data object Expenses : Screen("expenses", "المصروفات")
    data object Parties : Screen("parties", "العملاء")
    data object Settings : Screen("settings", "الإعدادات")
    data object PartyStatement : Screen("party_statement", "كشف حساب")
    data object Search : Screen("search", "بحث")
    data object Reports : Screen("reports", "التقارير")
    data object Invoice : Screen("invoice", "فاتورة")
    data object Login : Screen("login", "تسجيل الدخول")
    data object Deliveries : Screen("deliveries", "التوصيلات")
    data object DeliveryForm : Screen("delivery_form", "نموذج التوصيل")
    data object Support : Screen("support", "الدعم الفني")
    data object AuditLog : Screen("audit_log", "سجل النشاطات")
    data object QuickPos : Screen("quick_pos", "البيع السريع")
    data object Shifts : Screen("shifts", "الورديات")
    data object Checks : Screen("checks", "الشيكات")
    data object Stocktake : Screen("stocktake", "الجرد والتوالف")
    data object SmartAnalytics : Screen("smart_analytics", "التحليلات الذكية")
    data object InvoiceScanner : Screen("invoice_scanner", "مسح فاتورة مورد")
}

fun transactionsRoute(autoOpen: Boolean = false, type: String = "", productId: String = "") =
    if (autoOpen) "transactions?autoOpen=true&type=$type&productId=$productId" else "transactions"

fun expensesRoute(autoOpen: Boolean = false) =
    if (autoOpen) "expenses?autoOpen=true" else "expenses"

fun partyStatementRoute(partyName: String) =
    "party_statement?name=$partyName"

fun invoiceRoute(txId: String) = "invoice?txId=$txId"

fun deliveryFormRoute(deliveryId: String? = null) =
    if (deliveryId != null) "delivery_form?deliveryId=$deliveryId" else "delivery_form"
