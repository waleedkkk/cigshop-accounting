package com.cigshop.accounting.core.sync

import com.cigshop.accounting.core.auth.AuthSessionManager
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.data.*
import com.cigshop.accounting.core.db.LocalDatabaseManager
import com.google.gson.FieldNamingPolicy
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.math.BigDecimal

/**
 * Sync service backed by Room outbox, batch upserts, soft-delete tombstones, and delta pulls.
 */
object SupabaseSyncService {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    var syncFailureCount = androidx.compose.runtime.mutableIntStateOf(0)
        private set

    var lastSyncError = androidx.compose.runtime.mutableStateOf("")
        private set

    private fun recordFailure(operation: String, id: String) {
        android.util.Log.e("SyncService", "$operation FAILED for id=$id")
        syncFailureCount.intValue++
        lastSyncError.value = "$operation($id): ${SupabaseClient.lastError}"
    }

    fun resetFailureCount() { syncFailureCount.intValue = 0; lastSyncError.value = "" }

    private fun JsonObject.addOwnerUid(ownerUid: String = AuthSessionManager.tenantUid) {
        if (ownerUid.isNotBlank()) addProperty("owner_uid", ownerUid)
    }

    private fun JsonObject.addDeletedAt(deletedAt: Long?) {
        if (deletedAt != null) addProperty("deleted_at", deletedAt) else add("deleted_at", JsonNull.INSTANCE)
    }

    private fun storageImagePath(productId: String): String {
        val uid = AuthSessionManager.tenantUid
        return if (uid.isNotBlank()) "$uid/$productId.jpg" else "$productId.jpg"
    }

    private val snakeGson: Gson = GsonBuilder()
        .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .registerTypeAdapter(BigDecimal::class.java, com.google.gson.JsonSerializer<BigDecimal> { src, _, _ ->
            com.google.gson.JsonPrimitive(src?.toPlainString() ?: "0")
        })
        .registerTypeAdapter(BigDecimal::class.java, com.google.gson.JsonDeserializer { json, _, _ ->
            try {
                BigDecimal(json.asString)
            } catch (_: Exception) {
                try { BigDecimal(json.asDouble) } catch (_: Exception) { BigDecimal.ZERO }
            }
        })
        .create()

    // ── JSON builders ─────────────────────────────────────────────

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
        obj.addDeletedAt(tx.deletedAt)
        obj.addProperty("discount_type", tx.discountType)
        obj.addProperty("discount_value", tx.discountValue.toPlainString())
        if (includeTaxPercent) obj.addProperty("tax_percent", tx.taxPercent.toPlainString())
        obj.addProperty("currency_code", tx.safeCurrencyCode)
        obj.addProperty("exchange_rate", tx.safeExchangeRate.toPlainString())
        if (tx.originalTotal != null) obj.addProperty("original_total", tx.originalTotal.toPlainString()) else obj.add("original_total", JsonNull.INSTANCE)
        obj.addProperty("created_by_uid", tx.safeCreatedByUid)
        obj.addProperty("created_by_name", tx.safeCreatedByName)
        if (!tx.shiftId.isNullOrBlank()) obj.addProperty("shift_id", tx.shiftId) else obj.add("shift_id", JsonNull.INSTANCE)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun lineItemToJson(
        txId: String,
        li: TxLineItem,
        updatedAt: Long,
        ownerPhone: String,
        deletedAt: Long? = null
    ): String {
        val obj = JsonObject()
        obj.addProperty("id", UnitConversionHelper.supabaseLineItemId(txId, li))
        obj.addProperty("tx_id", txId)
        obj.addProperty("product_id", li.productId)
        obj.addProperty("product_name", li.productName)
        obj.addProperty("quantity", li.quantity)
        obj.addProperty("unit_price", li.unitPrice.toPlainString())
        obj.addProperty("line_total", li.lineTotal.toPlainString())
        obj.addProperty("free_qty", li.freeQty)
        obj.addProperty("offer_saving", li.offerSaving.toPlainString())
        obj.addProperty("cost_at_sale", li.safeCostAtSale.toPlainString())
        obj.addProperty("sold_unit", li.safeSoldUnit)
        obj.addProperty("sold_qty", li.soldQty)
        obj.addProperty("unit_multiplier", li.safeUnitMultiplier)
        obj.addProperty("updated_at", updatedAt)
        obj.addDeletedAt(deletedAt)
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
        obj.addProperty("currency_code", exp.safeCurrencyCode)
        obj.addProperty("exchange_rate", exp.safeExchangeRate.toPlainString())
        if (exp.originalAmount != null) obj.addProperty("original_amount", exp.originalAmount.toPlainString()) else obj.add("original_amount", JsonNull.INSTANCE)
        obj.addProperty("created_by_uid", exp.safeCreatedByUid)
        obj.addProperty("created_by_name", exp.safeCreatedByName)
        if (!exp.shiftId.isNullOrBlank()) obj.addProperty("shift_id", exp.shiftId) else obj.add("shift_id", JsonNull.INSTANCE)
        obj.addProperty("updated_at", exp.updatedAt)
        obj.addDeletedAt(exp.deletedAt)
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
        obj.addDeletedAt(p.deletedAt)
        obj.addProperty("offer_enabled", p.offerEnabled)
        obj.addProperty("offer_buy_qty", p.offerBuyQty)
        obj.addProperty("offer_get_qty", p.offerGetQty)
        obj.addProperty("image_url", p.imageUrl)
        obj.addProperty("pack_unit_name", p.safePackUnitName)
        obj.addProperty("pack_size", p.safePackSize)
        obj.addProperty("pack_price", p.safePackPrice.toPlainString())
        obj.addProperty("pack_barcode", p.safePackBarcode)
        if (includeExtraBarcodes) {
            obj.addProperty("extra_barcodes", Gson().toJson(p.extraBarcodes))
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
        obj.addDeletedAt(party.deletedAt)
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
        if (pay.txId != null) obj.addProperty("tx_id", pay.txId) else obj.add("tx_id", JsonNull.INSTANCE)
        obj.addProperty("currency_code", pay.safeCurrencyCode)
        obj.addProperty("exchange_rate", pay.safeExchangeRate.toPlainString())
        if (pay.originalAmount != null) obj.addProperty("original_amount", pay.originalAmount.toPlainString()) else obj.add("original_amount", JsonNull.INSTANCE)
        obj.addProperty("created_by_uid", pay.safeCreatedByUid)
        obj.addProperty("created_by_name", pay.safeCreatedByName)
        if (!pay.shiftId.isNullOrBlank()) obj.addProperty("shift_id", pay.shiftId) else obj.add("shift_id", JsonNull.INSTANCE)
        obj.addProperty("updated_at", pay.updatedAt)
        obj.addDeletedAt(pay.deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun checkToJson(c: CheckItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", c.id)
        obj.addProperty("direction", c.direction)
        obj.addProperty("check_number", c.checkNumber)
        obj.addProperty("bank_name", c.bankName)
        obj.addProperty("party_name", c.partyName)
        obj.addProperty("amount", c.amount.toPlainString())
        obj.addProperty("currency_code", c.safeCurrencyCode)
        obj.addProperty("exchange_rate", c.safeExchangeRate.toPlainString())
        if (c.originalAmount != null) obj.addProperty("original_amount", c.originalAmount.toPlainString()) else obj.add("original_amount", JsonNull.INSTANCE)
        obj.addProperty("issue_date", c.issueDate)
        obj.addProperty("due_date", c.dueDate)
        obj.addProperty("status", c.status)
        if (!c.txId.isNullOrBlank()) obj.addProperty("tx_id", c.txId) else obj.add("tx_id", JsonNull.INSTANCE)
        if (!c.paymentId.isNullOrBlank()) obj.addProperty("payment_id", c.paymentId) else obj.add("payment_id", JsonNull.INSTANCE)
        obj.addProperty("notes", c.notes)
        obj.addProperty("created_by_uid", c.safeCreatedByUid)
        obj.addProperty("created_by_name", c.safeCreatedByName)
        if (!c.shiftId.isNullOrBlank()) obj.addProperty("shift_id", c.shiftId) else obj.add("shift_id", JsonNull.INSTANCE)
        obj.addProperty("updated_at", c.updatedAt)
        obj.addDeletedAt(c.deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun stockAdjustmentToJson(a: StockAdjustmentItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", a.id)
        obj.addProperty("date", a.date)
        obj.addProperty("product_id", a.productId)
        obj.addProperty("product_name", a.productName)
        obj.addProperty("reason", a.reason)
        obj.addProperty("quantity_delta", a.quantityDelta)
        obj.addProperty("unit_cost", a.safeUnitCost.toPlainString())
        obj.addProperty("total_loss_value", a.safeTotalLossValue.toPlainString())
        obj.addProperty("notes", a.notes)
        obj.addProperty("created_by_uid", a.safeCreatedByUid)
        obj.addProperty("created_by_name", a.safeCreatedByName)
        if (!a.shiftId.isNullOrBlank()) obj.addProperty("shift_id", a.shiftId) else obj.add("shift_id", JsonNull.INSTANCE)
        obj.addProperty("updated_at", a.updatedAt)
        obj.addDeletedAt(a.deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun shiftToJson(s: ShiftItem, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", s.id)
        obj.addProperty("cashier_uid", s.cashierUid)
        obj.addProperty("cashier_name", s.cashierName)
        obj.addProperty("opened_at", s.openedAt)
        if (s.closedAt != null) obj.addProperty("closed_at", s.closedAt) else obj.add("closed_at", JsonNull.INSTANCE)
        obj.addProperty("opening_cash", s.openingCash.toPlainString())
        obj.addProperty("expected_cash", s.expectedCash.toPlainString())
        if (s.closingCash != null) obj.addProperty("closing_cash", s.closingCash.toPlainString()) else obj.add("closing_cash", JsonNull.INSTANCE)
        if (s.cashDifference != null) obj.addProperty("cash_difference", s.cashDifference.toPlainString()) else obj.add("cash_difference", JsonNull.INSTANCE)
        obj.addProperty("total_sales", s.totalSales.toPlainString())
        obj.addProperty("cash_sales", s.cashSales.toPlainString())
        obj.addProperty("non_cash_sales", s.nonCashSales.toPlainString())
        obj.addProperty("credit_sales", s.creditSales.toPlainString())
        obj.addProperty("total_returns", s.totalReturns.toPlainString())
        obj.addProperty("total_expenses", s.totalExpenses.toPlainString())
        obj.addProperty("total_collections", s.totalCollections.toPlainString())
        obj.addProperty("tx_count", s.txCount)
        obj.addProperty("status", s.status)
        obj.addProperty("notes", s.notes)
        obj.addProperty("updated_at", s.updatedAt)
        obj.addDeletedAt(s.deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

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
        if (d.transactionId != null) obj.addProperty("transaction_id", d.transactionId) else obj.add("transaction_id", JsonNull.INSTANCE)
        obj.addProperty("updated_at", d.updatedAt)
        obj.addDeletedAt(d.deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun deliveryLineItemToJson(
        deliveryId: String,
        li: DeliveryLineItem,
        updatedAt: Long,
        ownerPhone: String,
        deletedAt: Long? = null
    ): String {
        val obj = JsonObject()
        obj.addProperty("id", li.id)
        obj.addProperty("delivery_id", deliveryId)
        obj.addProperty("product_id", li.productId)
        obj.addProperty("product_name", li.productName)
        obj.addProperty("quantity", li.quantity)
        obj.addProperty("unit", li.unit)
        obj.addProperty("updated_at", updatedAt)
        obj.addDeletedAt(deletedAt)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun auditToJson(entry: AuditEntry, ownerPhone: String): String {
        val obj = JsonObject()
        obj.addProperty("id", entry.id)
        obj.addProperty("timestamp", entry.timestamp)
        obj.addProperty("user_name", entry.userName)
        obj.addProperty("user_role", entry.userRole)
        obj.addProperty("action", entry.action)
        obj.addProperty("target", entry.target)
        obj.addProperty("details", entry.details)
        obj.addProperty("updated_at", entry.updatedAt)
        obj.addDeletedAt(entry.deletedAt)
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

    private fun tombstonePatchJson(id: String, ownerPhone: String, deletedAt: Long): String {
        val obj = JsonObject()
        obj.addProperty("id", id)
        obj.addProperty("owner_phone", ownerPhone)
        obj.addProperty("updated_at", deletedAt)
        obj.addProperty("deleted_at", deletedAt)
        obj.addOwnerUid()
        return obj.toString()
    }

    private fun upsertBatch(table: String, jsonItems: List<String>, chunkSize: Int = DeltaMergeHelper.DEFAULT_BATCH_SIZE): Boolean {
        if (jsonItems.isEmpty()) return true
        val chunks = DeltaMergeHelper.buildBatchJsonArrays(jsonItems, chunkSize)
        var allOk = true
        for (chunkJson in chunks) {
            if (!SupabaseClient.upsertRowsBatch(table, chunkJson)) {
                allOk = false
                android.util.Log.e("SyncService", "upsertBatch($table) failed: ${SupabaseClient.lastError}")
            }
        }
        return allOk
    }

    // ── Transactions ──────────────────────────────────────────────
    fun upsertTransaction(tx: TxItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        var ok = SupabaseClient.upsertRow("transactions", txToJson(tx, op))
        if (!ok && SupabaseClient.lastError.contains("tax_percent")) {
            ok = SupabaseClient.upsertRow("transactions", txToJson(tx, op, includeTaxPercent = false))
        }
        if (!ok) {
            recordFailure("upsertTransaction", tx.id)
            return@launch
        }
        val liItems = tx.safeLineItems.map { li -> lineItemToJson(tx.id, li, tx.updatedAt, op, tx.deletedAt) }
        val liOk = upsertBatch("transaction_line_items", liItems)
        if (liOk) {
            LocalDatabaseManager.markSynced(TransactionStore.TABLE_NAME, tx.id, tx.updatedAt)
        } else {
            recordFailure("upsertLineItems", tx.id)
        }
    }

    fun deleteTransaction(
        id: String,
        deletedAt: Long = System.currentTimeMillis(),
        lineItems: List<TxLineItem> = emptyList()
    ) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("transactions", tombstonePatchJson(id, op, deletedAt))
        val liPatches = lineItems.map { li -> tombstonePatchJson(UnitConversionHelper.supabaseLineItemId(id, li), op, deletedAt) }
        if (liPatches.isNotEmpty()) upsertBatch("transaction_line_items", liPatches)
        if (ok) LocalDatabaseManager.markSynced(TransactionStore.TABLE_NAME, id, deletedAt)
    }

    // ── Expenses ──────────────────────────────────────────────────
    fun upsertExpense(exp: ExpItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("expenses", expenseToJson(exp, op))
        if (ok) LocalDatabaseManager.markSynced(ExpenseStore.TABLE_NAME, exp.id, exp.updatedAt)
        else recordFailure("upsertExpense", exp.id)
    }

    fun deleteExpense(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("expenses", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(ExpenseStore.TABLE_NAME, id, deletedAt)
    }

    // ── Deliveries ─────────────────────────────────────────────────
    fun upsertDelivery(d: DeliveryItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("deliveries", deliveryToJson(d, op))
        if (!ok) {
            recordFailure("upsertDelivery", d.id)
            return@launch
        }
        val liItems = d.safeItems.map { li -> deliveryLineItemToJson(d.id, li, d.updatedAt, op, d.deletedAt) }
        val liOk = upsertBatch("delivery_line_items", liItems)
        if (liOk) {
            LocalDatabaseManager.markSynced(DeliveryStore.TABLE_NAME, d.id, d.updatedAt)
        } else {
            recordFailure("upsertDeliveryLineItems", d.id)
        }
    }

    fun deleteDelivery(
        id: String,
        deletedAt: Long = System.currentTimeMillis(),
        items: List<DeliveryLineItem> = emptyList()
    ) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("deliveries", tombstonePatchJson(id, op, deletedAt))
        val liPatches = items.map { li -> tombstonePatchJson(li.id, op, deletedAt) }
        if (liPatches.isNotEmpty()) upsertBatch("delivery_line_items", liPatches)
        if (ok) LocalDatabaseManager.markSynced(DeliveryStore.TABLE_NAME, id, deletedAt)
    }

    // ── Products ──────────────────────────────────────────────────
    fun upsertProduct(p: ProductItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        var ok = SupabaseClient.upsertRow("products", productToJson(p, op))
        if (!ok && SupabaseClient.lastError.contains("extra_barcodes")) {
            ok = SupabaseClient.upsertRow("products", productToJson(p, op, includeExtraBarcodes = false))
        }
        if (!ok) {
            recordFailure("upsertProduct", p.id)
            return@launch
        }
        LocalDatabaseManager.markSynced(InventoryStore.TABLE_NAME, p.id, p.updatedAt)

        if (!p.imagePath.isNullOrBlank() && p.deletedAt == null) {
            val url = uploadProductImage(p.id, p.imagePath)
            if (url != null && url != p.imageUrl) {
                val patch = JsonObject()
                patch.addProperty("id", p.id)
                patch.addProperty("image_url", url)
                patch.addProperty("owner_phone", op)
                patch.addProperty("updated_at", p.updatedAt)
                patch.addOwnerUid()
                SupabaseClient.upsertRow("products", patch.toString())
            }
        } else if (!p.imageUrl.isNullOrBlank() && p.deletedAt == null) {
            try { SupabaseClient.deleteFile("product-images", storageImagePath(p.id)) } catch (_: Exception) {}
            val patch = JsonObject()
            patch.addProperty("id", p.id)
            patch.addProperty("image_url", "")
            patch.addProperty("owner_phone", op)
            patch.addProperty("updated_at", p.updatedAt)
            patch.addOwnerUid()
            SupabaseClient.upsertRow("products", patch.toString())
        }
    }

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

    fun deleteProduct(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        try { SupabaseClient.deleteFile("product-images", storageImagePath(id)) } catch (_: Exception) {}
        val ok = SupabaseClient.upsertRow("products", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(InventoryStore.TABLE_NAME, id, deletedAt)
    }

    // ── Batch push helpers ────────────────────────────────────────
    suspend fun pushAllProducts(products: List<ProductItem>, ownerPhone: String): Boolean {
        if (products.isEmpty()) return true
        val jsonList = products.map { productToJson(it, ownerPhone) }
        var ok = upsertBatch("products", jsonList)
        if (!ok && SupabaseClient.lastError.contains("extra_barcodes")) {
            ok = upsertBatch("products", products.map { productToJson(it, ownerPhone, includeExtraBarcodes = false) })
        }
        // Best-effort image uploads for active products with local paths
        for (p in products) {
            if (p.deletedAt == null && !p.imagePath.isNullOrBlank() && p.imageUrl.isBlank()) {
                val url = uploadProductImage(p.id, p.imagePath)
                if (url != null) {
                    val patch = JsonObject()
                    patch.addProperty("id", p.id)
                    patch.addProperty("image_url", url)
                    patch.addProperty("owner_phone", ownerPhone)
                    patch.addProperty("updated_at", p.updatedAt)
                    patch.addOwnerUid()
                    SupabaseClient.upsertRow("products", patch.toString())
                }
            }
        }
        return ok
    }

    suspend fun pushAllTransactions(transactions: List<TxItem>, ownerPhone: String): Boolean {
        if (transactions.isEmpty()) return true
        var ok = upsertBatch("transactions", transactions.map { txToJson(it, ownerPhone) })
        if (!ok && SupabaseClient.lastError.contains("tax_percent")) {
            ok = upsertBatch("transactions", transactions.map { txToJson(it, ownerPhone, includeTaxPercent = false) })
        }
        val liJsons = transactions.flatMap { tx ->
            tx.safeLineItems.map { li -> lineItemToJson(tx.id, li, tx.updatedAt, ownerPhone, tx.deletedAt) }
        }
        val liOk = upsertBatch("transaction_line_items", liJsons)
        return ok && liOk
    }

    suspend fun pushAllExpenses(expenses: List<ExpItem>, ownerPhone: String): Boolean =
        upsertBatch("expenses", expenses.map { expenseToJson(it, ownerPhone) })

    suspend fun pushAllParties(parties: List<Party>, ownerPhone: String): Boolean =
        upsertBatch("parties", parties.map { partyToJson(it, ownerPhone) })

    suspend fun pushAllPayments(payments: List<PaymentRecord>, ownerPhone: String): Boolean =
        upsertBatch("payments", payments.map { paymentToJson(it, ownerPhone) })

    suspend fun pushAllDeliveries(deliveries: List<DeliveryItem>, ownerPhone: String): Boolean {
        if (deliveries.isEmpty()) return true
        val ok = upsertBatch("deliveries", deliveries.map { deliveryToJson(it, ownerPhone) })
        val liJsons = deliveries.flatMap { d ->
            d.safeItems.map { li -> deliveryLineItemToJson(d.id, li, d.updatedAt, ownerPhone, d.deletedAt) }
        }
        val liOk = upsertBatch("delivery_line_items", liJsons)
        return ok && liOk
    }

    suspend fun pushAllAuditEntries(entries: List<AuditEntry>, ownerPhone: String): Boolean =
        upsertBatch("audit_log", entries.map { auditToJson(it, ownerPhone) })

    suspend fun pushAllShifts(shifts: List<ShiftItem>, ownerPhone: String): Boolean =
        upsertBatch("shifts", shifts.map { shiftToJson(it, ownerPhone) })

    suspend fun pushAllChecks(checks: List<CheckItem>, ownerPhone: String): Boolean =
        upsertBatch("checks", checks.map { checkToJson(it, ownerPhone) })

    suspend fun pushAllStockAdjustments(adjustments: List<StockAdjustmentItem>, ownerPhone: String): Boolean =
        upsertBatch("stock_adjustments", adjustments.map { stockAdjustmentToJson(it, ownerPhone) })

    suspend fun pushAllUsers(users: List<UserAccount>, ownerPhone: String): Boolean =
        upsertBatch("users", users.map { userToJson(it) })

    // ── Checks ────────────────────────────────────────────────────
    fun upsertCheck(item: CheckItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("checks", checkToJson(item, op))
        if (ok) LocalDatabaseManager.markSynced(CheckStore.TABLE_NAME, item.id, item.updatedAt)
        else recordFailure("upsertCheck", item.id)
    }

    fun deleteCheck(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("checks", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(CheckStore.TABLE_NAME, id, deletedAt)
    }

    // ── Stock Adjustments ─────────────────────────────────────────
    fun upsertStockAdjustment(item: StockAdjustmentItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("stock_adjustments", stockAdjustmentToJson(item, op))
        if (ok) LocalDatabaseManager.markSynced(StockAdjustmentStore.TABLE_NAME, item.id, item.updatedAt)
        else recordFailure("upsertStockAdjustment", item.id)
    }

    fun deleteStockAdjustment(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("stock_adjustments", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(StockAdjustmentStore.TABLE_NAME, id, deletedAt)
    }

    // ── Shifts ────────────────────────────────────────────────────
    fun upsertShift(shift: ShiftItem) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("shifts", shiftToJson(shift, op))
        if (ok) LocalDatabaseManager.markSynced(ShiftStore.TABLE_NAME, shift.id, shift.updatedAt)
        else recordFailure("upsertShift", shift.id)
    }

    fun deleteShift(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("shifts", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(ShiftStore.TABLE_NAME, id, deletedAt)
    }

    // ── Parties ───────────────────────────────────────────────────
    fun upsertParty(party: Party) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("parties", partyToJson(party, op))
        if (ok) LocalDatabaseManager.markSynced(PartyStore.TABLE_NAME, party.id, party.updatedAt)
        else recordFailure("upsertParty", party.id)
    }

    fun deleteParty(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("parties", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(PartyStore.TABLE_NAME, id, deletedAt)
    }

    // ── Payments ──────────────────────────────────────────────────
    fun upsertPayment(pay: PaymentRecord) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("payments", paymentToJson(pay, op))
        if (ok) LocalDatabaseManager.markSynced(PaymentStore.TABLE_NAME, pay.id, pay.updatedAt)
        else recordFailure("upsertPayment", pay.id)
    }

    fun deletePayment(id: String, deletedAt: Long = System.currentTimeMillis()) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("payments", tombstonePatchJson(id, op, deletedAt))
        if (ok) LocalDatabaseManager.markSynced(PaymentStore.TABLE_NAME, id, deletedAt)
    }

    // ── Audit Log ────────────────────────────────────────────────
    fun upsertAuditEntry(entry: AuditEntry) = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        val ok = SupabaseClient.upsertRow("audit_log", auditToJson(entry, op))
        if (ok) LocalDatabaseManager.markSynced(AuditLogStore.TABLE_NAME, entry.id, entry.updatedAt)
    }

    // ── Settings Sync (public.shop_settings) ──────────────────────
    fun pushSettings(settings: Map<String, Any>, ownerPhone: String = "") = scope.launch {
        pushSettingsBlocking(settings, ownerPhone)
    }

    fun pushSettingsBlocking(settings: Map<String, Any>, ownerPhone: String = ""): Boolean {
        val uid = AuthSessionManager.tenantUid
        if (uid.isBlank() || !SupabaseClient.isConfigured()) return false
        val obj = JsonObject()
        obj.addProperty("owner_uid", uid)
        obj.addProperty("owner_phone", ownerPhone.ifBlank { CurrentUser.ownerPhone })
        obj.add("data", snakeGson.toJsonTree(settings))
        obj.addProperty("updated_at", System.currentTimeMillis())
        return SupabaseClient.upsertRow("shop_settings", obj.toString())
    }

    fun fetchSettings(ownerPhone: String = ""): Map<String, Any>? {
        if (!SupabaseClient.isConfigured()) return null
        return try {
            val json = SupabaseClient.fetchRows("shop_settings") ?: return null
            if (json.isEmpty()) return null
            val arr = JsonParser.parseString(json).asJsonArray
            if (arr.size() == 0) return null
            val dataEl = arr[0].asJsonObject.get("data")
            if (dataEl == null || dataEl.isJsonNull) return null
            val type = object : TypeToken<Map<String, Any>>() {}.type
            snakeGson.fromJson<Map<String, Any>>(dataEl.toString(), type)
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchSettings failed: ${e.message}")
            null
        }
    }

    // ── Users ─────────────────────────────────────────────────────
    fun upsertUserDirect(user: UserAccount) = scope.launch {
        val ok = SupabaseClient.upsertRow("users", userToJson(user))
        if (!ok) SupabaseClient.upsertRow("users", userToJsonMinimal(user))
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

    fun wipeAllDataExceptUsers() = scope.launch {
        val op = CurrentUser.ownerPhone
        if (op.isBlank()) return@launch
        listOf("transactions", "transaction_line_items", "expenses", "checks", "stock_adjustments", "shifts", "products", "parties", "payments", "deliveries", "delivery_line_items", "audit_log").forEach {
            SupabaseClient.deleteAll(it, op)
        }
    }

    fun fetchAllUsersBlocking(ownerPhone: String = ""): List<UserAccount>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRows("users", filter) ?: return null
            if (json.isEmpty()) return emptyList()
            val type = object : TypeToken<List<UserAccount>>() {}.type
            snakeGson.fromJson<List<UserAccount>>(json, type) ?: emptyList()
        } catch (_: Exception) { null }
    }

    fun fetchUserByPhoneBlocking(phone: String): UserAccount? {
        return try {
            val json = SupabaseClient.fetchRows("users", mapOf("phone" to phone)) ?: return null
            if (json.isEmpty()) return null
            val type = object : TypeToken<List<UserAccount>>() {}.type
            val list: List<UserAccount> = snakeGson.fromJson(json, type) ?: emptyList()
            list.firstOrNull()
        } catch (_: Exception) { null }
    }

    // ── Fetch (delta pull from individual tables) ─────────────────
    private fun safeBD(value: Any?): BigDecimal {
        if (value == null) return BigDecimal.ZERO
        return try { BigDecimal(value.toString()) } catch (_: Exception) { BigDecimal.ZERO }
    }

    fun fetchAllAuditEntries(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<AuditEntry>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("audit_log", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
                try {
                    AuditEntry(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        timestamp = raw["timestamp"]?.toString() ?: "",
                        userName = raw["user_name"]?.toString() ?: "",
                        userRole = raw["user_role"]?.toString() ?: "",
                        action = raw["action"]?.toString() ?: "",
                        target = raw["target"]?.toString() ?: "",
                        details = raw["details"]?.toString() ?: "",
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllAuditEntries FAILED", e)
            null
        }
    }

    fun fetchAllDeliveries(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<DeliveryItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("deliveries", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            val liJson = SupabaseClient.fetchRows("delivery_line_items", filter)
            val allLineItems: List<Map<String, Any?>> = if (!liJson.isNullOrEmpty()) {
                snakeGson.fromJson(liJson, object : TypeToken<List<Map<String, Any?>>>() {}.type) ?: emptyList()
            } else emptyList()
            val lineItemsByDelivery = allLineItems
                .filter { it["deleted_at"] == null }
                .groupBy { it["delivery_id"]?.toString() ?: "" }

            rawList.mapNotNull { raw ->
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
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllDeliveries FAILED", e)
            null
        }
    }

    fun fetchAllTransactions(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<TxItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("transactions", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()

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
                        taxPercent = safeBD(raw["tax_percent"]),
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong(),
                        createdByUid = raw["created_by_uid"]?.toString() ?: "",
                        createdByName = raw["created_by_name"]?.toString() ?: "",
                        shiftId = raw["shift_id"]?.toString()?.takeIf { it.isNotBlank() },
                        currencyCode = raw["currency_code"]?.toString() ?: "",
                        exchangeRate = safeBD(raw["exchange_rate"]).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
                        originalTotal = raw["original_total"]?.let { safeBD(it) }
                    )
                } catch (_: Exception) { null }
            }

            if (txList.isEmpty()) return emptyList()
            val liJson = SupabaseClient.fetchRows("transaction_line_items", filter)
            if (!liJson.isNullOrEmpty()) {
                val rawLiList: List<Map<String, Any?>> = snakeGson.fromJson(
                    liJson, object : TypeToken<List<Map<String, Any?>>>() {}.type
                ) ?: emptyList()
                val lineItemsByTx = mutableMapOf<String, MutableList<TxLineItem>>()
                for (raw in rawLiList) {
                    if (raw["deleted_at"] != null) continue
                    val txId = raw["tx_id"]?.toString() ?: continue
                    val li = TxLineItem(
                        productId = raw["product_id"]?.toString() ?: "",
                        productName = raw["product_name"]?.toString() ?: "",
                        quantity = (raw["quantity"] as? Number)?.toInt() ?: 0,
                        unitPrice = safeBD(raw["unit_price"]),
                        lineTotal = safeBD(raw["line_total"]),
                        freeQty = (raw["free_qty"] as? Number)?.toInt() ?: 0,
                        offerSaving = safeBD(raw["offer_saving"]),
                        costAtSale = safeBD(raw["cost_at_sale"]),
                        soldUnit = raw["sold_unit"]?.toString() ?: "",
                        soldQty = (raw["sold_qty"] as? Number)?.toInt() ?: 0,
                        unitMultiplier = ((raw["unit_multiplier"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
                    )
                    lineItemsByTx.getOrPut(txId) { mutableListOf() }.add(li)
                }
                txList.map { tx ->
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

    fun fetchAllExpenses(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<ExpItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("expenses", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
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
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong(),
                        createdByUid = raw["created_by_uid"]?.toString() ?: "",
                        createdByName = raw["created_by_name"]?.toString() ?: "",
                        shiftId = raw["shift_id"]?.toString()?.takeIf { it.isNotBlank() },
                        currencyCode = raw["currency_code"]?.toString() ?: "",
                        exchangeRate = safeBD(raw["exchange_rate"]).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
                        originalAmount = raw["original_amount"]?.let { safeBD(it) }
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllExpenses FAILED", e)
            null
        }
    }

    fun fetchAllProducts(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<ProductItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("products", filter, sinceUpdatedAt) ?: return null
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
                            Gson().fromJson(
                                raw["extra_barcodes"]?.toString() ?: "[]",
                                object : TypeToken<List<String>>() {}.type
                            )
                        } catch (_: Exception) { emptyList() },
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong(),
                        packUnitName = raw["pack_unit_name"]?.toString() ?: "",
                        packSize = ((raw["pack_size"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                        packPrice = safeBD(raw["pack_price"]),
                        packBarcode = raw["pack_barcode"]?.toString() ?: ""
                    )
                } catch (_: Exception) { null }
            }
        } catch (_: Exception) { null }
    }

    fun fetchAllParties(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<Party>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("parties", filter, sinceUpdatedAt) ?: return null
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
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllParties FAILED", e)
            null
        }
    }

    fun fetchAllPayments(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<PaymentRecord>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("payments", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
                try {
                    PaymentRecord(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        partyName = raw["party_name"]?.toString() ?: "",
                        amount = safeBD(raw["amount"]),
                        method = raw["method"]?.toString() ?: "",
                        notes = raw["notes"]?.toString() ?: "",
                        txId = raw["tx_id"]?.toString(),
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong(),
                        createdByUid = raw["created_by_uid"]?.toString() ?: "",
                        createdByName = raw["created_by_name"]?.toString() ?: "",
                        shiftId = raw["shift_id"]?.toString()?.takeIf { it.isNotBlank() },
                        currencyCode = raw["currency_code"]?.toString() ?: "",
                        exchangeRate = safeBD(raw["exchange_rate"]).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
                        originalAmount = raw["original_amount"]?.let { safeBD(it) }
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllPayments FAILED", e)
            null
        }
    }

    fun fetchAllChecks(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<CheckItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("checks", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
                try {
                    CheckItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        direction = raw["direction"]?.toString() ?: "INCOMING",
                        checkNumber = raw["check_number"]?.toString() ?: "",
                        bankName = raw["bank_name"]?.toString() ?: "",
                        partyName = raw["party_name"]?.toString() ?: "",
                        amount = safeBD(raw["amount"]),
                        currencyCode = raw["currency_code"]?.toString() ?: "",
                        exchangeRate = safeBD(raw["exchange_rate"]).let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
                        originalAmount = raw["original_amount"]?.let { safeBD(it) },
                        issueDate = raw["issue_date"]?.toString() ?: "",
                        dueDate = raw["due_date"]?.toString() ?: "",
                        status = raw["status"]?.toString() ?: "PENDING",
                        txId = raw["tx_id"]?.toString()?.takeIf { it.isNotBlank() },
                        paymentId = raw["payment_id"]?.toString()?.takeIf { it.isNotBlank() },
                        notes = raw["notes"]?.toString() ?: "",
                        createdByUid = raw["created_by_uid"]?.toString() ?: "",
                        createdByName = raw["created_by_name"]?.toString() ?: "",
                        shiftId = raw["shift_id"]?.toString()?.takeIf { it.isNotBlank() },
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllChecks FAILED", e)
            null
        }
    }

    fun fetchAllStockAdjustments(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<StockAdjustmentItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("stock_adjustments", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
                try {
                    StockAdjustmentItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        date = raw["date"]?.toString() ?: "",
                        productId = raw["product_id"]?.toString() ?: "",
                        productName = raw["product_name"]?.toString() ?: "",
                        reason = raw["reason"]?.toString() ?: "جرد",
                        quantityDelta = (raw["quantity_delta"] as? Number)?.toInt() ?: 0,
                        unitCost = safeBD(raw["unit_cost"]),
                        totalLossValue = safeBD(raw["total_loss_value"]),
                        notes = raw["notes"]?.toString() ?: "",
                        createdByUid = raw["created_by_uid"]?.toString() ?: "",
                        createdByName = raw["created_by_name"]?.toString() ?: "",
                        shiftId = raw["shift_id"]?.toString()?.takeIf { it.isNotBlank() },
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllStockAdjustments FAILED", e)
            null
        }
    }

    fun fetchAllShifts(ownerPhone: String = "", sinceUpdatedAt: Long = 0L): List<ShiftItem>? {
        val filter = if (ownerPhone.isNotBlank()) mapOf("owner_phone" to ownerPhone) else null
        return try {
            val json = SupabaseClient.fetchRowsSince("shifts", filter, sinceUpdatedAt) ?: return null
            if (json.isEmpty()) return emptyList()
            val rawList: List<Map<String, Any?>> = snakeGson.fromJson(
                json, object : TypeToken<List<Map<String, Any?>>>() {}.type
            ) ?: emptyList()
            rawList.mapNotNull { raw ->
                try {
                    ShiftItem(
                        id = raw["id"]?.toString() ?: return@mapNotNull null,
                        cashierUid = raw["cashier_uid"]?.toString() ?: "",
                        cashierName = raw["cashier_name"]?.toString() ?: "",
                        openedAt = (raw["opened_at"] as? Number)?.toLong() ?: 0L,
                        closedAt = (raw["closed_at"] as? Number)?.toLong(),
                        openingCash = safeBD(raw["opening_cash"]),
                        expectedCash = safeBD(raw["expected_cash"]),
                        closingCash = raw["closing_cash"]?.let { safeBD(it) },
                        cashDifference = raw["cash_difference"]?.let { safeBD(it) },
                        totalSales = safeBD(raw["total_sales"]),
                        cashSales = safeBD(raw["cash_sales"]),
                        nonCashSales = safeBD(raw["non_cash_sales"]),
                        creditSales = safeBD(raw["credit_sales"]),
                        totalReturns = safeBD(raw["total_returns"]),
                        totalExpenses = safeBD(raw["total_expenses"]),
                        totalCollections = safeBD(raw["total_collections"]),
                        txCount = (raw["tx_count"] as? Number)?.toInt() ?: 0,
                        status = raw["status"]?.toString() ?: "OPEN",
                        notes = raw["notes"]?.toString() ?: "",
                        updatedAt = (raw["updated_at"] as? Number)?.toLong() ?: 0L,
                        deletedAt = (raw["deleted_at"] as? Number)?.toLong()
                    )
                } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            android.util.Log.e("SyncService", "fetchAllShifts FAILED", e)
            null
        }
    }
}
