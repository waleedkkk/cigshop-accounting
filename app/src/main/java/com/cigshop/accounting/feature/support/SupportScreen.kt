package com.cigshop.accounting.feature.support

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

private data class SupportMessage(
    val id: String,
    val ticketId: String,
    val sender: String,
    val body: String,
    val createdAt: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("عام") }
    var messageInput by remember { mutableStateOf("") }
    var ticketId by remember { mutableStateOf<String?>(null) }
    var ticketStatus by remember { mutableStateOf("مفتوح") }
    var messages by remember { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val gson = remember { Gson() }

    var closedTickets by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }

    // جلب تذكرة المستخدم المفتوحة عند فتح الشاشة
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val phone = CurrentUser.ownerPhone
            if (phone.isNotBlank()) {
                val rows = SupabaseClient.fetchRows(
                    "support_tickets",
                    mapOf("user_phone" to phone)
                )
                if (!rows.isNullOrBlank()) {
                    val list: List<Map<String, Any>>? = gson.fromJson(
                        rows, object : TypeToken<List<Map<String, Any>>>() {}.type
                    )
                    val sorted = list?.sortedByDescending { it["created_at"]?.toString() ?: "" } ?: emptyList()
                    sorted.firstOrNull { (it["status"] as? String ?: "مفتوح") != "مغلق" }
                        ?.let { ticket ->
                            ticketId = ticket["id"]?.toString()?.replace(".0", "")
                            ticketStatus = ticket["status"] as? String ?: "مفتوح"
                    }
                    closedTickets = sorted.filter { (it["status"] as? String) == "مغلق" }
                }
            }
        }
        ticketId?.let { id ->
            val msgs = fetchMessages(id, gson)
            messages = msgs
        }
        loading = false
    }

    // تحديث الرسائل تلقائياً كل 15 ثانية
    LaunchedEffect(ticketId) {
        while (ticketId != null) {
            kotlinx.coroutines.delay(15_000)
            ticketId?.let { id ->
                val msgs = fetchMessages(id, gson)
                if (msgs != messages) messages = msgs
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الدعم الفني") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (ticketId == null) {
                // ─── نموذج إنشاء تذكرة جديدة + التذاكر المغلقة ───
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                Text(
                    "💬 إنشاء تذكرة دعم جديدة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("الموضوع") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("عام", "فني", "مالي").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    label = { Text("اكتب رسالتك") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    maxLines = 5
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (subject.isBlank() || messageInput.isBlank()) {
                            error = "يرجى تعبئة الموضوع والرسالة"
                            return@Button
                        }
                        scope.launch {
                            loading = true
                            error = null
                            withContext(Dispatchers.IO) {
                                val phone = CurrentUser.ownerPhone
                                val name = CurrentUser.user?.name ?: ""
                                val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+00:00", Locale.US)
                                sdf.timeZone = TimeZone.getTimeZone("UTC")
                                val now = sdf.format(Date())
                                val deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                                val osVersion = "Android ${android.os.Build.VERSION.RELEASE}"
                                val appVersion = try {
                                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
                                } catch (_: Exception) { "1.0.0" }
                                val plan = SubscriptionManager.current.plan
                                val tenantUid = com.cigshop.accounting.core.auth.AuthSessionManager.tenantUid
                                val ticketJson = com.google.gson.JsonObject().apply {
                                    addProperty("user_phone", phone)
                                    addProperty("user_name", name)
                                    addProperty("subject", subject)
                                    addProperty("category", category)
                                    addProperty("status", "مفتوح")
                                    addProperty("device_model", deviceModel)
                                    addProperty("os_version", osVersion)
                                    addProperty("app_version", appVersion)
                                    addProperty("subscription_plan", plan)
                                    if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                                    addProperty("created_at", now)
                                    addProperty("updated_at", now)
                                }.toString()
                                val responseJson = SupabaseClient.insertRowReturning("support_tickets", ticketJson)
                                if (responseJson != null) {
                                    // Parse returned ticket to get server-generated ID
                                    val arr = com.google.gson.JsonParser.parseString(responseJson).asJsonArray
                                    val createdTicket = arr[0].asJsonObject
                                    val newTicketId = createdTicket.get("id").asString
                                    // Insert first message
                                    val msgJson = com.google.gson.JsonObject().apply {
                                        addProperty("ticket_id", newTicketId)
                                        addProperty("sender", "user")
                                        addProperty("body", messageInput)
                                        if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                                        addProperty("created_at", now)
                                    }.toString()
                                    SupabaseClient.insertRow("support_messages", msgJson)
                                    ticketId = newTicketId
                                    ticketStatus = "مفتوح"
                                    messages = listOf(SupportMessage("0", newTicketId, "user", messageInput, now))
                                    messageInput = ""
                                } else {
                                    error = "فشل إرسال التذكرة، تحقق من الاتصال"
                                }
                            }
                            loading = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                ) {
                    Text("إرسال التذكرة ✉️")
                }

                // ─── التذاكر المغلقة ───
                if (closedTickets.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        "📋 التذاكر السابقة (${closedTickets.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    closedTickets.forEach { ticket ->
                        val tid = ticket["id"]?.toString()?.replace(".0", "") ?: ""
                        val subj = ticket["subject"] as? String ?: ""
                        val cat = ticket["category"] as? String ?: ""
                        val createdAt = ticket["created_at"] as? String ?: ""
                        Card(
                            onClick = {
                                ticketId = tid
                                ticketStatus = "مغلق"
                                scope.launch {
                                    messages = fetchMessages(tid, gson)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(subj, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Text(
                                        "${if (cat.isNotBlank()) "$cat · " else ""}${formatMessageTime(createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("🔒 مغلقة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                }
            } else {
                // ─── عرض المحادثة ───
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "المحادثة",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ticketStatus == "مغلق") "🔒 مغلقة" else "🟢 مفتوحة",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ticketStatus == "مغلق") MaterialTheme.colorScheme.error else Color(0xFF43A047)
                        )
                        if (ticketStatus != "مغلق") {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+00:00", Locale.US)
                                            sdf.timeZone = TimeZone.getTimeZone("UTC")
                                            val now = sdf.format(Date())
                                            val tenantUid = com.cigshop.accounting.core.auth.AuthSessionManager.tenantUid
                                            val ticketPatch = com.google.gson.JsonObject().apply {
                                                ticketId?.toLongOrNull()?.let { addProperty("id", it) } ?: addProperty("id", ticketId)
                                                addProperty("user_phone", CurrentUser.ownerPhone)
                                                if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                                                addProperty("status", "مغلق")
                                                addProperty("updated_at", now)
                                            }.toString()
                                            SupabaseClient.upsertRow("support_tickets", ticketPatch)
                                        }
                                        ticketStatus = "مغلق"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("إغلاق التذكرة", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (messages.isEmpty()) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text("لا توجد رسائل بعد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages) { msg ->
                            val isUser = msg.sender == "user"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Card(
                                    shape = RoundedCornerShape(
                                        topStart = 12.dp, topEnd = 12.dp,
                                        bottomStart = if (isUser) 12.dp else 2.dp,
                                        bottomEnd = if (isUser) 2.dp else 12.dp
                                    ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isUser) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth(0.8f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            if (isUser) "أنت" else "👨‍💼 الدعم",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isUser) Color.White.copy(alpha = 0.7f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            msg.body,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            formatMessageTime(msg.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isUser) Color.White.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // حقل إرسال رسالة جديدة
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        placeholder = { Text("اكتب ردك...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = ticketStatus != "مغلق"
                    )
                    FilledIconButton(
                        onClick = {
                            if (messageInput.isNotBlank()) {
                                val input = messageInput
                                messageInput = ""
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+00:00", Locale.US)
                                        sdf.timeZone = TimeZone.getTimeZone("UTC")
                                        val now = sdf.format(Date())
                                        val tenantUid = com.cigshop.accounting.core.auth.AuthSessionManager.tenantUid
                                        val msgJson = com.google.gson.JsonObject().apply {
                                            addProperty("ticket_id", ticketId)
                                            addProperty("sender", "user")
                                            addProperty("body", input)
                                            if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                                            addProperty("created_at", now)
                                        }.toString()
                                        if (SupabaseClient.insertRow("support_messages", msgJson)) {
                                            val newMsg = SupportMessage("0", ticketId!!, "user", input, now)
                                            messages = messages + newMsg
                                            val ticketPatch = com.google.gson.JsonObject().apply {
                                                ticketId?.toLongOrNull()?.let { addProperty("id", it) } ?: addProperty("id", ticketId)
                                                addProperty("user_phone", CurrentUser.ownerPhone)
                                                if (tenantUid.isNotBlank()) addProperty("owner_uid", tenantUid)
                                                addProperty("updated_at", now)
                                            }.toString()
                                            SupabaseClient.upsertRow("support_tickets", ticketPatch)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = ticketStatus != "مغلق" && messageInput.isNotBlank(),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, "إرسال")
                    }
                }
            }
        }
    }
}

private suspend fun fetchMessages(ticketId: String, gson: Gson): List<SupportMessage> =
    withContext(Dispatchers.IO) {
        val rows = SupabaseClient.fetchRows(
            "support_messages",
            mapOf("ticket_id" to ticketId)
        )
        if (rows.isNullOrBlank()) return@withContext emptyList()
        val list: List<Map<String, Any>>? = gson.fromJson(
            rows, object : TypeToken<List<Map<String, Any>>>() {}.type
        )
        list?.map { m ->
            SupportMessage(
                id = m["id"]?.toString()?.replace(".0", "") ?: "",
                ticketId = m["ticket_id"]?.toString()?.replace(".0", "") ?: "",
                sender = m["sender"] as? String ?: "user",
                body = m["body"] as? String ?: "",
                createdAt = m["created_at"] as? String ?: ""
            )
        }?.sortedBy { parseIsoDate(it.createdAt)?.time ?: 0L } ?: emptyList()
    }

private fun parseIsoDate(iso: String): Date? {
    val formats = arrayOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSS",
        "yyyy-MM-dd'T'HH:mm:ss"
    )
    for (fmt in formats) {
        try {
            return SimpleDateFormat(fmt, Locale.US).parse(iso)
        } catch (_: Exception) { }
    }
    return null
}

private fun formatMessageTime(isoTime: String): String {
    return try {
        val date = parseIsoDate(isoTime) ?: return isoTime
        val formatter = SimpleDateFormat("hh:mm a · yyyy/MM/dd", Locale("ar"))
        formatter.format(date)
    } catch (_: Exception) {
        isoTime
    }
}
