package com.cigshop.accounting.core.sync

import com.cigshop.accounting.core.auth.AuthSessionManager
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.data.*
import com.google.gson.FieldNamingPolicy
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fire-and-forget sync service.
 * All sync is best-effort — local JSON store is the source of truth.
 * Failures are tracked in [syncFailureCount] for UI display.
 */
object SupabaseSyncService {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** Observable count of recent sync failures (reset on successful full sync). */
    var syncFailureCount = androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** Last sync error message for UI display. */
    var lastSyncError = androidx.compose.runtime.mutableStateOf("")
        private set

    private fun recordFailure(operation: String, id: String) {
        android.util.Log.e("SyncService", "$operation FAILED for id=$id")
        syncFailureCount.intValue++
        lastSyncError.value = "$operation($id): ${SupabaseClient.lastError}"
    }

    /** Reset failure counter (call after successful full sync). */
    fun resetFailureCount() { syncFailureCount.intValue = 0; lastSyncError.value = "" }

    private fun JsonObject.addOwnerUid(ownerUid: String = AuthSessionManager.tenantUid) {
        if (ownerUid.isNotBlank()) addProperty("owner_uid", ownerUid)
    }

    private fun storageImagePath(productId: String): String {
        val uid = AuthSessionManager.tenantUid
        return if (uid.isNotBlank()) "$uid/$productId.jpg" else "$productId.jpg"
    }

    // Gson configured for snake_case ↔ camelCase mapping (Supabase uses snake_case)
    private val snakeGson: Gson = GsonBuilder()
        .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .registerTypeAdapter(java.math.BigDecimal::class.java, com.google.gson.JsonSerializer<java.math.BigDecimal> { src, _, _ ->
            com.google.gson.JsonPrimitive(src?.toPlainString() ?: "0")
        })
        .registerTypeAdapter(java.math.BigDecimal::class.java, com.google.gson.JsonDeserializer { json, _, _ ->
            try {
                java.math.BigDecimal(json.asString)
            } catch (_: Exception) {
                try { java.math.BigDecimal(json.asDouble) } catch (_: Exception) { java.math.BigDecimal.ZERO }
            }
        })
        .create()

    // ── JSON builders (safe, no injection) ────────────────────────

    private fun txToJson(tx: TxItem, ownerPhone: String, includeTaxPercent: Boolean = true): String {
        val obj = JsonObject()
        obj.addProperty("id", tx.id)
        obj.addProperty("date", tx.date)
        obj.addProperty("party", tx.party)
        obj.addProperty("type", tx.type)
        obj.addProperty("subtotal", tx.subtotal.toPlainString())
        obj.addProperty("discount", tx.discount.toPlainString())
        obj.addProperty("tax", tx.tax.toPlainString())
        obj.addProperty("total", tx.total.toPlainString())
        obj.addProperty("paid", tx.paid.toPlainString())
        obj.addProperty("due", tx.due.toPlainString())
        obj.addProperty("status", tx.status)
        obj.addProperty("status_label", tx.statusLabel)
        obj.addProperty("payment_method", tx.safePaymentMethod)
        obj.addProperty("due_date", tx.safeDueDate)
        obj.add("payment_history", snakeGson.toJsonTree(tx.safePaymentHistory))
        obj.addProperty("updated_at", tx.updatedAt)
        obj.addProperty("discount_type", tx.discountType)
        obj.addProperty("discount_value", tx.discountValue.toPlainString())
        if (includeTaxPercent) obj.addProperty("tax_percent", tx.taxPercent.toPlainString())
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun lineItemToJson(txId: String, li: TxLineItem, updatedAt: Long, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", "${txId}_${li.productId}")
        obj.addProperty("tx_id", txId)
        obj.addProperty("product_id", li.productId)
        obj.addProperty("product_name", li.productName)
        obj.addProperty("quantity", li.quantity)
        obj.addProperty("unit_price", li.unitPrice.toPlainString())
        obj.addProperty("line_total", li.lineTotal.toPlainString())
        obj.addProperty("free_qty", li.freeQty)
        obj.addProperty("offer_saving", li.offerSaving.toPlainString())
        obj.addProperty("cost_at_sale", li.safeCostAtSale.toPlainString())
        obj.addProperty("updated_at", updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun expenseToJson(exp: ExpItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", exp.id)
        obj.addProperty("date", exp.date)
        obj.addProperty("category", exp.category)
        obj.addProperty("notes", exp.notes)
        obj.addProperty("amount", exp.amount.toPlainString())
        obj.addProperty("paid", exp.paid.toPlainString())
        obj.addProperty("due", exp.due.toPlainString())
        obj.addProperty("status", exp.status)
        obj.addProperty("status_label", exp.statusLabel)
        obj.addProperty("due_date", exp.safeDueDate)
        obj.addProperty("payment_method", exp.safePaymentMethod)
        obj.addProperty("is_recurring", exp.isRecurring)
        obj.addProperty("recurring_frequency", exp.safeRecurringFrequency)
        obj.addProperty("last_generated", exp.safeLastGenerated)
        obj.addProperty("is_variable_amount", exp.isVariableAmount)
        obj.addProperty("updated_at", exp.updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun productToJson(p: ProductItem, ownerPhone: String, includeExtraBarcodes: Boolean = true): String {
        val obj = JsonObject()
        obj.addProperty("id", p.id)
        obj.addProperty("name", p.name)
        obj.addProperty("sku", p.sku)
        obj.addProperty("mode", p.mode)
        obj.addProperty("stock", p.stock)
        obj.addProperty("stock_unit", p.stockUnit)
        obj.addProperty("price", p.price.toPlainString())
        obj.addProperty("price_unit", p.priceUnit)
        obj.addProperty("is_low", p.isLow)
        obj.addProperty("cost_price", p.safeCostPrice.toPlainString())
        obj.addProperty("category", p.safeCategory)
        obj.addProperty("updated_at", p.updatedAt)
        obj.addProperty("offer_enabled", p.offerEnabled)
        obj.addProperty("offer_buy_qty", p.offerBuyQty)
        obj.addProperty("offer_get_qty", p.offerGetQty)
        obj.addProperty("image_url", p.imageUrl)
        if (includeExtraBarcodes) {
            obj.addProperty("extra_barcodes", com.google.gson.Gson().toJson(p.extraBarcodes))
        }
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun partyToJson(party: Party, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", party.id)
        obj.addProperty("name", party.name)
        obj.addProperty("phone", party.phone)
        obj.addProperty("address", party.address)
        obj.addProperty("type", party.type.name)
        obj.addProperty("credit_limit", party.safeCreditLimit.toPlainString())
        obj.addProperty("updated_at", party.updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun paymentToJson(pay: PaymentRecord, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", pay.id)
        obj.addProperty("date", pay.date)
        obj.addProperty("party_name", pay.partyName)
        obj.addProperty("amount", pay.amount.toPlainString())
        obj.addProperty("method", pay.method)
        obj.addProperty("notes", pay.notes)
        if (pay.txId != null) obj.addProperty("tx_id", pay.txId) else obj.add("tx_id", com.google.gson.JsonNull.INSTANCE)
        obj.addProperty("updated_at", pay.updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun userToJson(user: UserAccount): String {
        val obj = JsonObject()
        obj.addProperty("id", user.id)
        obj.addProperty("name", user.name)
        obj.addProperty("phone", user.phone)
        obj.addProperty("password", user.password)
        obj.addProperty("role", user.role)
        obj.addProperty("owner_phone", user.ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun userToJsonMinimal(user: UserAccount): String {
        val obj = JsonObject()
        obj.addProperty("id", user.id)
        obj.addProperty("name", user.name)
        obj.addProperty("phone", user.phone)
        obj.addProperty("password", user.password)
        obj.addProperty("role", user.role)
        return obj.toString()
    }

    // ── Transactions ──────────────────────────────────────────────
    fun upsertTransaction(tx: TxItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        var ok = SupabaseClient.upsertRow("transactions", txToJson(tx, op))
        if (!ok && SupabaseClient.lastError.contains("tax_percent")) {
            ok = SupabaseClient.upsertRow("transactions", txToJson(tx, op, includeTaxPercent = false))
        }
        if (!ok) recordFailure("upsertTransaction", tx.id)
        tx.safeLineItems.forEach { li ->
            val liOk = SupabaseClient.upsertRow("transaction_line_items", lineItemToJson(tx.id, li, tx.updatedAt, op))
            if (!liOk) recordFailure("upsertLineItem", "${tx.id}_${li.productId}")
        }
    }

    fun deleteTransaction(id: String) = scope.launch {
        SupabaseClient.deleteByColumn("transaction_line_items", "tx_id", id)
        SupabaseClient.deleteRow("transactions", id)
    }

    // ── Expenses ──────────────────────────────────────────────────
    fun upsertExpense(exp: ExpItem) = scope.launch {
        val ok = SupabaseClient.upsertRow("expenses", expenseToJson(exp, CurrentUser.ownerPhone))
        if (!ok) recordFailure("upsertExpense", exp.id)
    }

    fun deleteExpense(id: String) = scope.launch { SupabaseClient.deleteRow("expenses", id) }

    // ── Deliveries ─────────────────────────────────────────────────
    private fun deliveryToJson(d: DeliveryItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", d.id)
        obj.addProperty("date", d.date)
        obj.addProperty("party_id", d.partyId)
        obj.addProperty("party_name", d.partyName)
        obj.addProperty("party_phone", d.partyPhone)
        obj.addProperty("address", d.address)
        obj.addProperty("driver_name", d.driverName)
        obj.addProperty("delivery_cost", d.deliveryCost.toPlainString())
        obj.addProperty("status", d.status)
        obj.addProperty("notes", d.notes)
        if (d.transactionId != null) obj.addProperty("transaction_id", d.transactionId) else obj.add("transaction_id", com.google.gson.JsonNull.INSTANCE)
        obj.addProperty("updated_at", d.updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun deliveryLineItemToJson(deliveryId: String, li: DeliveryLineItem, updatedAt: Long, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", li.id)
        obj.addProperty("delivery_id", deliveryId)
        obj.addProperty("product_id", li.productId)
        obj.addProperty("product_name", li.productName)
        obj.addProperty("quantity", li.quantity)
        obj.addProperty("unit", li.unit)
        obj.addProperty("updated_at", updatedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    fun upsertDelivery(d: DeliveryItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        val ok = SupabaseClient.upsertRow("deliveries", deliveryToJson(d, op))
        if (!ok) recordFailure("upsertDelivery", d.id)
        d.safeItems.forEach { li ->
            val liOk = SupabaseClient.upsertRow("delivery_line_items", deliveryLineItemToJson(d.id, li, d.updatedAt, op))
            if (!liOk) recordFailure("upsertDeliveryLineItem", "${d.id}_${li.productId}")
        }
    }

    fun deleteDelivery(id: String) = scope.launch {
        SupabaseClient.deleteByColumn("delivery_line_items", "delivery_id", id)
        SupabaseClient.deleteRow("deliveries", id)
    }

    /** Push all deliveries synchronously (call from a coroutine) */
    suspend fun pushAllDeliveries(deliveries: List<DeliveryItem>, ownerPhone: String) {
        for (d in deliveries) {
            try {
                SupabaseClient.upsertRow("deliveries", deliveryToJson(d, ownerPhone))
                d.safeItems.forEach { li ->
                    SupabaseClient.upsertRow("delivery_line_items", deliveryLineItemToJson(d.id, li, d.updatedAt, ownerPhone))
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllDeliveries exception for id=${d.id}", e)
            }
        }
    }

    fun fetchAllDeliveries(ownerPhone: String = ""): List<DeliveryItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("deliveries", filter)
            if (json == null) {
                android.util.Log.e("SyncService", "fetchAllDeliveries: fetchRows returned null")
                return null
            }
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            // Fetch line items
            val liJson = SupabaseClient.fetchRows("delivery_line_items", filter)
            val allLineItems: List<Map<String, Any?>> = if (liJson != null && liJson.isNotEmpty()) {
                snakeGson.fromJson(liJson, object : TypeToken<List<Map<String, Any?>>>() {}.type) ?: emptyList()
            } else emptyList()
            val lineItemsByDelivery = allLineItems.groupBy { it["delivery_id"]?.toString() ?: "" }

            val list = rawList.mapNotNull { raw ->
                try {
                    val id = raw["id"]?.toString() ?: return@mapNotNull null
                    val items = lineItemsByDelivery[id]?.mapNotNull { li ->
                        try {
                            DeliveryLineItem(
                                id = li["id"]?.toString() ?: return@mapNotNull null,
                                deliveryId = id,
                                productId = li["product_id"]?.toString() ?: "",
                                productName = li["product_name"]?.toString() ?: "",
                                quantity = (li["quantity"] as? Number)?.toInt() ?: 0,
                                unit = li["unit"]?.toString() ?: ""
                            )
                        } catch (_: Exception) { null }
                    } ?: emptyList()
                    DeliveryItem(
                        id = id,
                        date = raw["date"]?.toString() ?: "",
                        partyId = raw["party_id"]?.toString() ?: "",
                        partyName = raw["party_name"]?.toString() ?: "",
                        partyPhone = raw["party_phone"]?.toString() ?: "",
                        address = raw["address"]?.toString() ?: "",
                        driverName = raw["driver_name"]?.toString() ?: "",
                        deliveryCost = safeBD(raw["delivery_cost"]),
                        status = raw["status"]?.toString() ?: "معلق",
                        notes = raw["notes"]?.toString() ?: "",
                        transactionId = raw["transaction_id"]?.toString(),
                        items = items,
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllDeliveries: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
            android.util.Log.d("SyncService", "fetchAllDeliveries: parsed ${list.size} deliveries")
            list
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllDeliveries FAILED", e)
            null
        }
    }

    // ── Products ──────────────────────────────────────────────────
    fun upsertProduct(p: ProductItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        var ok = SupabaseClient.upsertRow("products", productToJson(p, op))
        if (!ok && SupabaseClient.lastError.contains("extra_barcodes")) {
            // Column doesn't exist yet — retry without it
            ok = SupabaseClient.upsertRow("products", productToJson(p, op, includeExtraBarcodes = false))
        }
        if (!ok) recordFailure("upsertProduct", p.id)
        else android.util.Log.d("SyncService", "upsertProduct OK for id=${p.id}, stock=${p.stock}")

        // Upload image to Storage if local path exists, or delete if removed
        if (!p.imagePath.isNullOrBlank()) {
            val url = uploadProductImage(p.id, p.imagePath)
            if (url != null && url != p.imageUrl) {
                val patch = com.google.gson.JsonObject()
                patch.addProperty("id", p.id)
                patch.addProperty("image_url", url)
                patch.addProperty("owner_phone", op)
                patch.addOwnerUid()
                SupabaseClient.upsertRow("products", patch.toString())
            }
        } else if (!p.imageUrl.isNullOrBlank()) {
            // Image deleted locally — remove from Storage
            try { SupabaseClient.deleteFile("product-images", storageImagePath(p.id)) } catch (_: Exception) {}
            val patch = com.google.gson.JsonObject()
            patch.addProperty("id", p.id)
            patch.addProperty("image_url", "")
            patch.addProperty("owner_phone", op)
            patch.addOwnerUid()
            SupabaseClient.upsertRow("products", patch.toString())
        }
    }

    /** Upload product image to Storage and return public URL */
    private suspend fun uploadProductImage(productId: String, localPath: String): String? {
        if (localPath.isBlank()) return null
        val file = java.io.File(localPath)
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            SupabaseClient.uploadFile("product-images", storageImagePath(productId), bytes)
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "uploadProductImage failed for $productId", e)
            null
        }
    }

    /** Push all products synchronously (call from a coroutine) */
    suspend fun pushAllProducts(products: List<ProductItem>, ownerPhone: String) {
        var skipExtraBarcodes = false
        for (p in products) {
            try {
                var ok = SupabaseClient.upsertRow("products", productToJson(p, ownerPhone, !skipExtraBarcodes))
                if (!ok && !skipExtraBarcodes && SupabaseClient.lastError.contains("extra_barcodes")) {
                    skipExtraBarcodes = true
                    ok = SupabaseClient.upsertRow("products", productToJson(p, ownerPhone, includeExtraBarcodes = false))
                }
                if (!ok) android.util.Log.e("SyncService", "pushAllProducts FAILED for id=${p.id}")

                // Upload image to Storage if local path exists
                if (!p.imagePath.isNullOrBlank()) {
                    val url = uploadProductImage(p.id, p.imagePath)
                    if (url != null && url != p.imageUrl) {
                        val patch = com.google.gson.JsonObject()
                        patch.addProperty("id", p.id)
                        patch.addProperty("image_url", url)
                        patch.addProperty("owner_phone", ownerPhone)
                        patch.addOwnerUid()
                        SupabaseClient.upsertRow("products", patch.toString())
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllProducts exception for id=${p.id}", e)
            }
        }
    }

    fun deleteProduct(id: String) = scope.launch { SupabaseClient.deleteRow("products", id) }

    /** Push all transactions synchronously (call from a coroutine) */
    suspend fun pushAllTransactions(transactions: List<TxItem>, ownerPhone: String) {
        var skipTaxPercent = false
        for (tx in transactions) {
            try {
                var ok = SupabaseClient.upsertRow("transactions", txToJson(tx, ownerPhone, !skipTaxPercent))
                if (!ok && !skipTaxPercent && SupabaseClient.lastError.contains("tax_percent")) {
                    skipTaxPercent = true
                    ok = SupabaseClient.upsertRow("transactions", txToJson(tx, ownerPhone, includeTaxPercent = false))
                }
                if (!ok) android.util.Log.e("SyncService", "pushAllTransactions FAILED for id=${tx.id}")
                tx.safeLineItems.forEach { li ->
                    SupabaseClient.upsertRow("transaction_line_items", lineItemToJson(tx.id, li, tx.updatedAt, ownerPhone))
                }
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllTransactions exception for id=${tx.id}", e)
            }
        }
    }

    /** Push all expenses synchronously (call from a coroutine) */
    suspend fun pushAllExpenses(expenses: List<ExpItem>, ownerPhone: String) {
        for (exp in expenses) {
            try {
                SupabaseClient.upsertRow("expenses", expenseToJson(exp, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllExpenses exception for id=${exp.id}", e)
            }
        }
    }

    /** Push all parties synchronously (call from a coroutine) */
    suspend fun pushAllParties(parties: List<Party>, ownerPhone: String) {
        for (party in parties) {
            try {
                SupabaseClient.upsertRow("parties", partyToJson(party, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllParties exception for id=${party.id}", e)
            }
        }
    }

    /** Push all payments synchronously (call from a coroutine) */
    suspend fun pushAllPayments(payments: List<PaymentRecord>, ownerPhone: String) {
        for (pay in payments) {
            try {
                SupabaseClient.upsertRow("payments", paymentToJson(pay, ownerPhone))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllPayments exception for id=${pay.id}", e)
            }
        }
    }

    /** Push all users synchronously (call from a coroutine) */
    suspend fun pushAllUsers(users: List<UserAccount>, ownerPhone: String) {
        for (user in users) {
            try {
                SupabaseClient.upsertRow("users", userToJson(user))
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllUsers exception for id=${user.id}", e)
            }
        }
    }

    // ── Parties ───────────────────────────────────────────────────
    fun upsertParty(party: Party) = scope.launch {
        val ok = SupabaseClient.upsertRow("parties", partyToJson(party, CurrentUser.ownerPhone))
        if (!ok) recordFailure("upsertParty", party.id)
    }

    fun deleteParty(id: String) = scope.launch { SupabaseClient.deleteRow("parties", id) }

    // ── Payments ──────────────────────────────────────────────────
    fun upsertPayment(pay: PaymentRecord) = scope.launch {
        val ok = SupabaseClient.upsertRow("payments", paymentToJson(pay, CurrentUser.ownerPhone))
        if (!ok) recordFailure("upsertPayment", pay.id)
    }

    fun deletePayment(id: String) = scope.launch { SupabaseClient.deleteRow("payments", id) }

    // ── Audit Log ────────────────────────────────────────────────
    fun upsertAuditEntry(entry: com.cigshop.accounting.core.data.AuditEntry) = scope.launch {
        val obj = JsonObject()
        obj.addProperty("id", entry.id)
        obj.addProperty("timestamp", entry.timestamp)
        obj.addProperty("user_name", entry.userName)
        obj.addProperty("user_role", entry.userRole)
        obj.addProperty("action", entry.action)
        obj.addProperty("target", entry.target)
        obj.addProperty("details", entry.details)
        obj.addProperty("updated_at", System.currentTimeMillis())
        obj.addProperty("owner_phone", CurrentUser.ownerPhone)
        obj.addOwnerUid()
        SupabaseClient.upsertRow("audit_log", obj.toString())
    }

    /** Push all audit entries synchronously */
    suspend fun pushAllAuditEntries(entries: List<com.cigshop.accounting.core.data.AuditEntry>, ownerPhone: String) {
        for (entry in entries) {
            try {
                val obj = JsonObject()
                obj.addProperty("id", entry.id)
                obj.addProperty("timestamp", entry.timestamp)
                obj.addProperty("user_name", entry.userName)
                obj.addProperty("user_role", entry.userRole)
                obj.addProperty("action", entry.action)
                obj.addProperty("target", entry.target)
                obj.addProperty("details", entry.details)
                obj.addProperty("updated_at", System.currentTimeMillis())
                obj.addProperty("owner_phone", ownerPhone)
                obj.addOwnerUid()
                SupabaseClient.upsertRow("audit_log", obj.toString())
            } catch (e: Exception) {
                android.util.Log.e("SyncService", "pushAllAuditEntries exception for id=${entry.id}", e)
            }
        }
    }

    fun fetchAllAuditEntries(ownerPhone: String = ""): List<com.cigshop.accounting.core.data.AuditEntry>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("audit_log", filter) ?: return null
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            rawList.mapNotNull { raw ->
                try {
                    com.cigshop.accounting.core.data.AuditEntry(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        timestamp = raw["timestamp"]?.toString() ?: "",
                        userName = raw["user_name"]?.toString() ?: "",
                        userRole = raw["user_role"]?.toString() ?: "",
                        action = raw["action"]?.toString() ?: "",
                        target = raw["target"]?.toString() ?: "",
                        details = raw["details"]?.toString() ?: ""
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllAuditEntries: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllAuditEntries FAILED", e)
            null
        }
    }

    // ── Settings Sync ─────────────────────────────────────────────
    fun pushSettings(settings: Map<String, Any>, ownerPhone: String = "") = scope.launch {
        val syncId = if (ownerPhone.isNotBlank()) "cigshop_settings_$ownerPhone" else "cigshop_settings"
        val json = snakeGson.toJson(settings)
        SupabaseClient.upsertSync(syncId, json)
    }

    fun fetchSettings(ownerPhone: String = ""): Map<String, Any>? {
        val syncId = if (ownerPhone.isNotBlank()) "cigshop_settings_$ownerPhone" else "cigshop_settings"
        return try {
            val json = SupabaseClient.fetchSync(syncId) ?: return null
            val type = object : TypeToken<Map<String, Any>>() {}.type
            snakeGson.fromJson<Map<String, Any>>(json, type)
        } catch (_: Exception) { null }
    }

    // ── Users ─────────────────────────────────────────────────────
    /** Push user to Supabase — bypasses permission check (used at registration). */
    fun upsertUserDirect(user: UserAccount) = scope.launch {
        // Try with owner_phone first; fall back to minimal if column doesn't exist yet
        val ok = SupabaseClient.upsertRow("users", userToJson(user))
        if (!ok) {
            android.util.Log.w("SyncService", "upsertUser: retrying without owner_phone")
            SupabaseClient.upsertRow("users", userToJsonMinimal(user))
        }
    }

    fun upsertUser(user: UserAccount) = scope.launch {
        if (!CurrentUser.canManageUsers) return@launch
        val ok = SupabaseClient.upsertRow("users", userToJson(user))
        if (!ok) SupabaseClient.upsertRow("users", userToJsonMinimal(user))
    }

    fun deleteUser(id: String) = scope.launch {
        if (!CurrentUser.canManageUsers) return@launch
        SupabaseClient.deleteRow("users", id)
    }

    /**
     * Wipe all non-user data from Supabase (call after clearing demo data locally).
     */
    fun wipeAllDataExceptUsers() = scope.launch {
        val op = CurrentUser.ownerPhone
        listOf("transactions", "transaction_line_items", "expenses", "products", "parties", "payments", "deliveries", "delivery_line_items", "audit_log").forEach {
            SupabaseClient.deleteAll(it, op)
        }
    }

    /**
     * Fetch all users from Supabase. Blocking call — must run on background thread.
     * Returns null on network error (no internet).
     * Returns empty list if Supabase is reachable but no users exist.
     * Returns list of users on success.
     */
    fun fetchAllUsersBlocking(ownerPhone: String = ""): List<UserAccount>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("users", filter) ?: return null
            if (json.isEmpty()) return emptyList()
            val type = object : TypeToken<List<UserAccount>>() {}.type
            snakeGson.fromJson<List<UserAccount>>(json, type) ?: emptyList()
        } catch (_: Exception) { null }
    }

    /** جلب مستخدم من Supabase بواسطة رقم الهاتف (للمستخدمين الفرعيين على جهاز جديد) */
    fun fetchUserByPhoneBlocking(phone: String): UserAccount? {
        return try {
            val json = SupabaseClient.fetchRows("users", mapOf("phone" to phone)) ?: return null
            if (json.isEmpty()) return null
            val type = object : TypeToken<List<UserAccount>>() {}.type
            val list: List<UserAccount> = snakeGson.fromJson(json, type) ?: emptyList()
            list.firstOrNull()
        } catch (_: Exception) { null }
    }

    // ── Fetch (pull from individual tables) ───────────────────────

    /** Safe BigDecimal parser — handles null, strings, numbers */
    private fun safeBD(value: Any?): java.math.BigDecimal {
        if (value == null) return java.math.BigDecimal.ZERO
        return try {
            java.math.BigDecimal(value.toString())
        } catch (_: Exception) {
            java.math.BigDecimal.ZERO
        }
    }

    fun fetchAllTransactions(ownerPhone: String = ""): List<TxItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("transactions", filter)
            if (json == null) {
                android.util.Log.e("SyncService", "fetchAllTransactions: fetchRows returned null (HTTP error or network)")
                return null
            }
            if (json.isEmpty()) {
                android.util.Log.w("SyncService", "fetchAllTransactions: table empty (check RLS policies)")
                return emptyList()
            }

            // Defensive Map-based parsing — resilient to type mismatches and missing fields
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            android.util.Log.d("SyncService", "fetchAllTransactions: ${rawList.size} raw rows")

            val txList = rawList.mapNotNull { raw ->
                try {
                    val paymentHistory: List<TxPaymentEntry> = try {
                        val phRaw = raw["payment_history"]
                        if (phRaw != null) {
                            val phJson = snakeGson.toJson(phRaw)
                            snakeGson.fromJson(phJson, object : TypeToken<List<TxPaymentEntry>>() {}.type) ?: emptyList()
                        } else emptyList()
                    } catch (_: Exception) { emptyList() }
                    TxItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        party = raw["party"]?.toString() ?: "",
                        type = raw["type"]?.toString() ?: "",
                        subtotal = safeBD(raw["subtotal"]),
                        discount = safeBD(raw["discount"]),
                        tax = safeBD(raw["tax"]),
                        total = safeBD(raw["total"]),
                        paid = safeBD(raw["paid"]),
                        due = safeBD(raw["due"]),
                        status = raw["status"]?.toString() ?: "FULL",
                        statusLabel = raw["status_label"]?.toString() ?: "مسدد",
                        paymentMethod = raw["payment_method"]?.toString() ?: "",
                        dueDate = raw["due_date"]?.toString() ?: "",
                        paymentHistory = paymentHistory,
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        discountType = raw["discount_type"]?.toString() ?: "",
                        discountValue = safeBD(raw["discount_value"]),
                        taxPercent = safeBD(raw["tax_percent"])
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllTransactions: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
            android.util.Log.d("SyncService", "fetchAllTransactions: ${txList.size} TxItems constructed")

            // Fetch line items and attach to transactions
            val liJson = SupabaseClient.fetchRows("transaction_line_items", filter)
            if (liJson != null && liJson.isNotEmpty()) {
                val rawLiList: List<Map<String, Any>> = snakeGson.fromJson(liJson, object : TypeToken<List<Map<String, Any>>>() {}.type) ?: emptyList()
                val lineItemsByTx = mutableMapOf<String, MutableList<TxLineItem>>()
                for (raw in rawLiList) {
                    val txId = raw["tx_id"]?.toString() ?: continue
                    val li = TxLineItem(
                        productId = raw["product_id"]?.toString() ?: "",
                        productName = raw["product_name"]?.toString() ?: "",
                        quantity = (raw["quantity"] as? Number)?.toInt() ?: 0,
                        unitPrice = safeBD(raw["unit_price"]),
                        lineTotal = safeBD(raw["line_total"]),
                        freeQty = (raw["free_qty"] as? Number)?.toInt() ?: 0,
                        offerSaving = safeBD(raw["offer_saving"]),
                        costAtSale = safeBD(raw["cost_at_sale"])
                    )
                    lineItemsByTx.getOrPut(txId) { mutableListOf() }.add(li)
                }
                return txList.map { tx ->
                    val items = lineItemsByTx[tx.id]
                    if (items != null) tx.copy(lineItems = items) else tx
                }
            } else {
                txList
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllTransactions FAILED", e)
            null
        }
    }

    fun fetchAllExpenses(ownerPhone: String = ""): List<ExpItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("expenses", filter)
            if (json == null) {
                android.util.Log.e("SyncService", "fetchAllExpenses: fetchRows returned null")
                return null
            }
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            val list = rawList.mapNotNull { raw ->
                try {
                    ExpItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        category = raw["category"]?.toString() ?: "",
                        notes = raw["notes"]?.toString() ?: "",
                        amount = safeBD(raw["amount"]),
                        paid = safeBD(raw["paid"]),
                        due = safeBD(raw["due"]),
                        status = raw["status"]?.toString() ?: "FULL",
                        statusLabel = raw["status_label"]?.toString() ?: "مسدد",
                        dueDate = raw["due_date"]?.toString(),
                        paymentMethod = raw["payment_method"]?.toString(),
                        isRecurring = raw["is_recurring"] as? Boolean ?: false,
                        recurringFrequency = raw["recurring_frequency"]?.toString(),
                        lastGenerated = raw["last_generated"]?.toString(),
                        isVariableAmount = raw["is_variable_amount"] as? Boolean ?: false,
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllExpenses: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
            android.util.Log.d("SyncService", "fetchAllExpenses: parsed ${list.size} expenses")
            list
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllExpenses FAILED", e)
            null
        }
    }

    fun fetchAllProducts(ownerPhone: String = ""): List<ProductItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("products", filter) ?: return null
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            rawList.mapNotNull { raw ->
                try {
                    ProductItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        name = raw["name"]?.toString() ?: "",
                        sku = raw["sku"]?.toString() ?: "",
                        mode = raw["mode"]?.toString() ?: "",
                        stock = (raw["stock"] as? Number)?.toInt() ?: 0,
                        stockUnit = raw["stock_unit"]?.toString() ?: "",
                        price = safeBD(raw["price"]),
                        priceUnit = raw["price_unit"]?.toString() ?: "",
                        isLow = raw["is_low"] as? Boolean ?: false,
                        costPrice = safeBD(raw["cost_price"]),
                        category = raw["category"]?.toString() ?: "",
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        offerEnabled = raw["offer_enabled"] as? Boolean ?: false,
                        offerBuyQty = (raw["offer_buy_qty"] as? Number)?.toInt() ?: 0,
                        offerGetQty = (raw["offer_get_qty"] as? Number)?.toInt() ?: 0,
                        imageUrl = raw["image_url"]?.toString() ?: "",
                        extraBarcodes = try {
                            com.google.gson.Gson().fromJson(
                                raw["extra_barcodes"]?.toString() ?: "[]",
                                object : com.google.gson.reflect.TypeToken<List<String>>() {}.type
                            )
                        } catch (_: Exception) { emptyList() }
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllProducts: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
        } catch (_: Exception) { null }
    }

    fun fetchAllParties(ownerPhone: String = ""): List<Party>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("parties", filter) ?: return null
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            rawList.mapNotNull { raw ->
                try {
                    val typeStr = raw["type"]?.toString() ?: "CUSTOMER"
                    val partyKind = try { PartyKind.valueOf(typeStr) } catch (_: Exception) { PartyKind.CUSTOMER }
                    Party(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        name = raw["name"]?.toString() ?: "",
                        phone = raw["phone"]?.toString() ?: "",
                        address = raw["address"]?.toString() ?: "",
                        type = partyKind,
                        creditLimit = safeBD(raw["credit_limit"]),
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllParties: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllParties FAILED", e)
            null
        }
    }

    fun fetchAllPayments(ownerPhone: String = ""): List<PaymentRecord>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("payments", filter)
            if (json == null) {
                android.util.Log.e("SyncService", "fetchAllPayments: fetchRows returned null")
                return null
            }
            if (json.isEmpty()) return emptyList()

            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

            val list = rawList.mapNotNull { raw ->
                try {
                    PaymentRecord(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        partyName = raw["party_name"]?.toString() ?: "",
                        amount = safeBD(raw["amount"]),
                        method = raw["method"]?.toString() ?: "",
                        notes = raw["notes"]?.toString() ?: "",
                        txId = raw["tx_id"]?.toString(),
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L
                    )
                } catch (e: Exception) {
                    android.util.Log.e("SyncService", "fetchAllPayments: skip bad row id=${raw["id"]}", e)
                    null
                }
            }
            android.util.Log.d("SyncService", "fetchAllPayments: parsed ${list.size} payments")
            list
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllPayments FAILED", e)
            null
        }
    }
}
