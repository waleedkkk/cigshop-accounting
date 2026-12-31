package com.cigshop.accounting.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.ExpenseStore
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.AlertSeverity
import com.cigshop.accounting.ui.charts.GroupedBarChart
import com.cigshop.accounting.ui.charts.HorizontalBarChart
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.navigation.transactionsRoute
import com.cigshop.accounting.ui.navigation.expensesRoute
import com.cigshop.accounting.ui.navigation.partyStatementRoute
import com.cigshop.accounting.ui.navigation.Screen
import androidx.compose.ui.platform.LocalContext
import com.cigshop.accounting.core.notifications.DebtReminderHelper
import com.cigshop.accounting.core.data.PartyStore
import com.cigshop.accounting.core.sync.SupabaseClient
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.ui.components.GradientHeader
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit = {}
) {
    val txSize = TransactionStore.transactions.size
    val expSize = ExpenseStore.expenses.size
    val invSize = InventoryStore.products.size

    var adminNotifications by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var showNotifDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefsRepo = remember { com.cigshop.accounting.core.preferences.UserPreferencesRepository(context) }
    val coroutineScope = rememberCoroutineScope()

    // حفظ آخر ID مقروء ومسح البادج
    fun markAllRead(notifs: List<Map<String, String>>) {
        val maxId = notifs.mapNotNull { it["id"]?.toLongOrNull() }.maxOrNull() ?: return
        coroutineScope.launch(Dispatchers.IO) { prefsRepo.setLastNotifId(maxId) }
        adminNotifications = emptyList()
    }

    LaunchedEffect(Unit) {
        val phone = CurrentUser.ownerPhone
        if (phone.isNotBlank()) {
            val result = withContext(Dispatchers.IO) {
                SupabaseClient.fetchNotificationsForPhone(phone)
            }
            if (result != null) {
                val lastSeenId = withContext(Dispatchers.IO) { prefsRepo.getLastNotifId() }
                val unread = result.filter { notif ->
                    val id = notif["id"]?.toLongOrNull() ?: 0L
                    id > lastSeenId
                }
                // فقط الإشعارات غير المقروءة تُعرض في الـ dialog
                adminNotifications = unread
                // عرض الإشعارات الجديدة في شريط الأندرويد
                if (unread.isNotEmpty()) {
                    unread.forEachIndexed { index, notif ->
                        com.cigshop.accounting.core.notifications.NotificationHelper.showNotification(
                            context = context,
                            id = 9000 + index,
                            title = notif["title"] ?: "إشعار من متجري",
                            body = notif["body"] ?: "",
                            pendingIntent = com.cigshop.accounting.core.notifications.NotificationHelper.launchAppIntent(context),
                            channelId = com.cigshop.accounting.core.notifications.NotificationHelper.ADMIN_CHANNEL_ID
                        )
                    }
                    val maxId = unread.mapNotNull { it["id"]?.toLongOrNull() }.maxOrNull() ?: lastSeenId
                    withContext(Dispatchers.IO) { prefsRepo.setLastNotifId(maxId) }
                }
            }
        }
    }

    val todaySales = remember(txSize) { TransactionStore.todaySales() }
    val todayCollections = remember(txSize) { TransactionStore.todayCollections() }
    val todayPurchasesPaid = remember(txSize) { TransactionStore.todayPurchasesPaid() }
    val todayExpenses = remember(expSize) { ExpenseStore.todayExpenses() }
    val netMovement = remember(todaySales, todayCollections, todayExpenses, todayPurchasesPaid) { todayCollections - todayExpenses - todayPurchasesPaid }
    val todayProfit = remember(txSize) { TransactionStore.todayProfit() }

    val customerDebt = remember(txSize) { TransactionStore.customerDebt() }
    val customerDebtCount = remember(txSize) { TransactionStore.customerDebtCount() }
    val supplierDebt = remember(txSize) { TransactionStore.supplierDebt() }
    val supplierDebtCount = remember(txSize) { TransactionStore.supplierDebtCount() }

    val overdueAlerts = remember(txSize) { TransactionStore.overdueAlerts() }
    val smartDebtAlerts = remember(txSize) { TransactionStore.smartDebtAlerts(com.cigshop.accounting.feature.settings.SettingsStore.debtReminderDays) }
    val smartExpenseAlerts = remember(expSize) { ExpenseStore.smartExpenseAlerts(com.cigshop.accounting.feature.settings.SettingsStore.debtReminderDays) }
    val lowStockProducts = remember(invSize) { InventoryStore.lowStockProducts() }
    val pendingExpenses = remember(expSize) { ExpenseStore.pendingExpenses() }
    val weeklyTotals = remember(txSize) { TransactionStore.dailyTotalsLastNDays(7) }
    val expenseBreakdown = remember(expSize) { ExpenseStore.categoryBreakdown() }

    val darkHeaderBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF1a1a2e), Color(0xFF16213e), Color(0xFF0f3460))
    )
    val heroStripBrush = Brush.horizontalGradient(
        listOf(Color(0xFFf8b500), Color(0xFFE65100))
    )
    val arabicDate = remember {
        val sdf = SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar"))
        val dateStr = sdf.format(Date())
        // Convert Arabic-Indic digits to Western digits
        dateStr.map { c ->
            when (c) {
                '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
                '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
                else -> c
            }
        }.joinToString("")
    }

    Column(modifier = modifier.fillMaxSize()) {

        // ── Notifications Dialog ──
        if (showNotifDialog) {
            AlertDialog(
                onDismissRequest = {
                    showNotifDialog = false
                    markAllRead(adminNotifications)
                },
                title = {
                    Text("📢 الإشعارات (${adminNotifications.size})", fontWeight = FontWeight.Bold)
                },
                text = {
                    if (adminNotifications.isEmpty()) {
                        Text("لا توجد إشعارات", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(adminNotifications, key = { it["id"] ?: it.hashCode().toString() }) { notif ->
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(notif["title"] ?: "", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Spacer(Modifier.height(4.dp))
                                            Text(notif["body"] ?: "", fontSize = 13.sp)
                                        }
                                        IconButton(
                                            onClick = {
                                                adminNotifications = adminNotifications.filter { it["id"] != notif["id"] }
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "حذف",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showNotifDialog = false
                        markAllRead(adminNotifications)
                    }) { Text("تم القراءة") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showNotifDialog = false
                        markAllRead(adminNotifications)
                    }) { Text("إغلاق") }
                }
            )
        }

        // ── Dark Header (not scrollable) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(darkHeaderBrush)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "لوحة التحكم",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = arabicDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }
                Box {
                    IconButton(onClick = { showNotifDialog = true }) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = "الإشعارات",
                            tint = if (adminNotifications.isNotEmpty()) Color(0xFFFFD700) else Color.White.copy(alpha = 0.4f)
                        )
                    }
                    if (adminNotifications.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                                .align(Alignment.TopEnd),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (adminNotifications.size > 9) "9+" else adminNotifications.size.toString(),
                                fontSize = 9.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                IconButton(onClick = { onNavigate(Screen.Search.route) }) {
                    Icon(Icons.Default.Search, contentDescription = "بحث", tint = Color.White.copy(alpha = 0.4f))
                }
                IconButton(onClick = { onNavigate(Screen.Settings.route) }) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "الإعدادات",
                        tint = Color.White.copy(alpha = 0.4f)
                    )
                }
            }
        }

        // ── Hero Strip (gold-orange gradient, not scrollable) ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroStripBrush)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // مبيعات
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedNumberText(
                    targetValue = todaySales,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "مبيعات",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
            if (CurrentUser.canViewExpenses) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(Color.White.copy(alpha = 0.3f))
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedNumberText(
                        targetValue = todayExpenses,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "مصروفات",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
            if (CurrentUser.canViewProfits) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(Color.White.copy(alpha = 0.3f))
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedNumberText(
                        targetValue = netMovement,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "صافي الحركة",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // ── Scrollable Content ──
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Trial / expiry status banner
            val subDaysLeft = com.cigshop.accounting.core.subscription.SubscriptionManager.daysRemaining
            val subIsTrial = com.cigshop.accounting.core.subscription.SubscriptionManager.isTrial
            val subPlan = com.cigshop.accounting.core.subscription.SubscriptionManager.current.plan
            val showSubBanner = subPlan != "free" && subDaysLeft != null && (subDaysLeft < 0L || (subIsTrial && subDaysLeft <= 5L) || subDaysLeft <= 3L)
            if (showSubBanner && subDaysLeft != null) {
                item {
                    val isExpired = subDaysLeft < 0L
                    val bannerColor = if (isExpired) Color(0xFFC62828) else Color(0xFFE65100)
                    val bannerText = when {
                        isExpired -> "⏰ انتهت باقتك (${subPlan.uppercase()}) — اضغط لتجديد أو تفعيل كود"
                        subDaysLeft == 0L -> "⚠️ تنتهي باقتك اليوم — اضغط للتجديد"
                        subIsTrial -> "🎁 متبقي $subDaysLeft يوم من التجربة الاحترافية — اضغط للترقية"
                        else -> "⚠️ متبقي $subDaysLeft يوم على انتهاء اشتراكك — اضغط للتجديد"
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigate(Screen.Settings.route) },
                        shape = RoundedCornerShape(12.dp),
                        color = bannerColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                bannerText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = bannerColor,
                                modifier = Modifier.weight(1f)
                            )
                            Text("إعدادات ←", style = MaterialTheme.typography.labelSmall, color = bannerColor)
                        }
                    }
                }
            }

            // Active Shift Status Banner
            item {
                val activeShift = com.cigshop.accounting.core.data.ShiftStore.currentOpenShift
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(Screen.Shifts.route) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (activeShift != null) Color(0xFF2E7D32).copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (activeShift != null) "🟢 وردية مفتوحة: ${activeShift.cashierName}"
                            else "⏱️ لا توجد وردية مفتوحة — اضغط لفتح وردية",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (activeShift != null) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("إدارة ←", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Gradient metric cards — 2×2 grid
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GradientMetricCard(
                        emoji = "📥",
                        label = "تحصيلات اليوم",
                        rawValue = todayCollections,
                        gradientColors = listOf(Color(0xFF1565C0), Color(0xFF1E88E5)),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(Screen.Reports.route) }
                    )
                    GradientMetricCard(
                        emoji = "📈",
                        label = "أرباح اليوم",
                        rawValue = todayProfit,
                        gradientColors = listOf(Color(0xFF2E7D32), Color(0xFF43A047)),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(Screen.Reports.route) }
                    )
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GradientMetricCard(
                        emoji = "👥",
                        label = "ديون الزبائن",
                        rawValue = customerDebt,
                        gradientColors = listOf(Color(0xFFE65100), Color(0xFFF57C00)),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(Screen.Reports.route) }
                    )
                    GradientMetricCard(
                        emoji = "🏭",
                        label = "مستحقات الموردين",
                        rawValue = supplierDebt,
                        gradientColors = listOf(Color(0xFF6A1B9A), Color(0xFF9C27B0)),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(Screen.Reports.route) }
                    )
                }
            }

            // Quick Actions Row 1: بيع سريع POS + بيع + شراء + مصروف
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (CurrentUser.canAddSale) {
                        Button(
                            onClick = { onNavigate(Screen.QuickPos.route) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                        ) { Text("⚡ بيع سريع", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        OutlinedButton(
                            onClick = { onNavigate(transactionsRoute(autoOpen = true, type = "بيع")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) { Text("💵 بيع", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                    if (CurrentUser.canAddPurchase) {
                        OutlinedButton(
                            onClick = { onNavigate(transactionsRoute(autoOpen = true, type = "شراء")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) { Text("📦 شراء", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                    if (CurrentUser.canEditData) {
                        OutlinedButton(
                            onClick = { onNavigate(expensesRoute(autoOpen = true)) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) { Text("🧾 مصروف", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                }
            }
            // Quick Actions Row 2: ورديات + تقارير + سجل + توصيلات
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Shifts.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("⏱️ ورديات", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Reports.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("📊 تقارير", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    OutlinedButton(
                        onClick = { onNavigate(Screen.AuditLog.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("📋 سجل", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Deliveries.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("🚚 توصيلات", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
            // Quick Actions Row 3: شيكات + جرد وتوالف
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Checks.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("🧾 شيكات مؤجلة", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    OutlinedButton(
                        onClick = { onNavigate(Screen.Stocktake.route) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text("📋 جرد وتوالف", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }

            // Dynamic Alerts — smart severity-based
            val checkAlerts = com.cigshop.accounting.core.data.CheckStore.dueAlerts(SettingsStore.debtReminderDays)
            val hasAlerts = checkAlerts.isNotEmpty() || smartDebtAlerts.isNotEmpty() || lowStockProducts.isNotEmpty() || smartExpenseAlerts.isNotEmpty()
            if (hasAlerts) {
                item { SectionHeader("🔔  تنبيهات عاجلة") }
                checkAlerts.take(3).forEach { alert ->
                    val chk = alert.check
                    val dirLabel = if (chk.isIncoming) "شيك وارد" else "شيك صادر"
                    item {
                        AlertCard(
                            "$dirLabel #${chk.checkNumber.ifBlank { "—" }} (${chk.partyName})",
                            "${alert.label} — ${MoneyFormatter.formatWithOriginal(chk.amount, chk.safeCurrencyCode, chk.originalAmount)}",
                            alert.severity
                        ) { onNavigate(Screen.Checks.route) }
                    }
                }
                smartDebtAlerts.take(5).forEach { alert ->
                    val severity = alert.severity
                    item {
                        AlertCard(alert.partyName, "${alert.label} — ${MoneyFormatter.format(alert.amount)}", severity) { onNavigate(partyStatementRoute(alert.partyName)) }
                    }
                    if ((SettingsStore.whatsappReminder || SettingsStore.smsReminder) && alert.daysUntilDue <= 0) {
                        item {
                            val context = LocalContext.current
                            val partyPhone = PartyStore.customers.find { it.name == alert.partyName }?.phone ?: ""
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (SettingsStore.whatsappReminder) {
                                    OutlinedButton(
                                        onClick = { DebtReminderHelper.sendWhatsApp(context, partyPhone, alert.partyName, alert.amount) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) { Text("تذكير واتساب", style = MaterialTheme.typography.labelSmall, color = Color(0xFF25D366)) }
                                }
                                if (SettingsStore.smsReminder) {
                                    OutlinedButton(
                                        onClick = { DebtReminderHelper.sendSms(context, partyPhone, alert.partyName, alert.amount) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) { Text("تذكير SMS", style = MaterialTheme.typography.labelSmall, color = Color(0xFF1976D2)) }
                                }
                            }
                        }
                    }
                }
                lowStockProducts.take(2).forEach { product ->
                    val stockMsg = if (product.stock <= 0) "المخزون انتهى" else "المخزون منخفض — ${product.stock} ${product.stockUnit} متبقي"
                    val severity = if (product.stock <= 0) AlertSeverity.HIGH else AlertSeverity.MEDIUM
                    item { AlertCard(product.name, stockMsg, severity) { onNavigate(Screen.Inventory.route) } }
                }
                smartExpenseAlerts.take(3).forEach { alert ->
                    val severity = when (alert.severity) {
                        "HIGH" -> AlertSeverity.HIGH
                        "MEDIUM" -> AlertSeverity.MEDIUM
                        else -> AlertSeverity.LOW
                    }
                    item { AlertCard(alert.category, "${alert.label} — ${alert.notes} ${MoneyFormatter.format(alert.amount)}", severity) { onNavigate(Screen.Expenses.route) } }
                }
            } else {
                item { SectionHeader("🔔  تنبيهات عاجلة") }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(14.dp)),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("✅", fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "لا توجد تنبيهات حالياً",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color(0xFF2E7D32)
                            )
                        }
                    }
                }
            }

            // Weekly Sales Chart
            item { SectionHeader("📈  مبيعات ومشتريات الأسبوع") }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(14.dp)),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        GroupedBarChart(
                            entries = weeklyTotals,
                            color1 = Color(0xFF2E7D32),
                            color2 = Color(0xFFC62828),
                            label1 = "مبيعات",
                            label2 = "مشتريات",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Expense Breakdown Chart
            if (expenseBreakdown.isNotEmpty() && CurrentUser.canViewExpenses) {
                item { SectionHeader("🧾  توزيع المصروفات (30 يوم)") }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(14.dp)),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            HorizontalBarChart(
                                entries = expenseBreakdown,
                                barColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun AnimatedMoneyText(
    targetValue: BigDecimal,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(targetValue) {
        animatable.snapTo(0f)
        animatable.animateTo(
            targetValue = targetValue.toFloat(),
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
        )
    }
    Text(
        text = MoneyFormatter.format(java.math.BigDecimal.valueOf(animatable.value.toDouble())),
        style = style,
        color = color,
        modifier = modifier
    )
}

@Composable
private fun AnimatedNumberText(
    targetValue: BigDecimal,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(targetValue) {
        animatable.snapTo(0f)
        animatable.animateTo(
            targetValue = targetValue.toFloat(),
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
        )
    }
    val formatted = MoneyFormatter.format(BigDecimal(animatable.value.toDouble().toBigDecimal().toPlainString()))
    Text(
        text = formatted,
        style = style,
        color = color,
        modifier = modifier
    )
}

@Composable
private fun GradientMetricCard(
    emoji: String,
    label: String,
    rawValue: BigDecimal,
    gradientColors: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val cardBrush = Brush.linearGradient(gradientColors)
    Box(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(cardBrush)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .align(Alignment.TopStart)
                .offset(x = (-8).dp, y = (-8).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.15f))
        )
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            AnimatedMoneyText(
                targetValue = rawValue,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                ),
                color = Color.White
            )
        }
    }
}

@Composable
private fun AlertCard(title: String, subtitle: String, severity: AlertSeverity, onClick: () -> Unit = {}) {
    val accentColor = when (severity) {
        AlertSeverity.HIGH -> Color(0xFFC62828)
        AlertSeverity.MEDIUM -> Color(0xFFE65100)
        AlertSeverity.LOW -> Color(0xFF1565C0)
    }
    val badgeText = when (severity) {
        AlertSeverity.HIGH -> "عاجل"
        AlertSeverity.MEDIUM -> "تنبيه"
        AlertSeverity.LOW -> "تذكير"
    }
    Card(
        modifier = Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Colored dot indicator
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            // Pulse animation for urgent badges
            val infiniteTransition = rememberInfiniteTransition(label = "alertPulse")
            val pulseScale by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = if (severity != AlertSeverity.LOW) 1.08f else 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseScale"
            )
            val pulseAlpha by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = if (severity == AlertSeverity.HIGH) 0.7f else 0.85f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseAlpha"
            )

            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                        alpha = pulseAlpha
                    }
                    .clip(RoundedCornerShape(50))
                    .background(accentColor)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.width(10.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            thickness = 1.dp
        )
    }
}
