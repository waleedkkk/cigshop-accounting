package com.cigshop.accounting.core.db

import com.cigshop.accounting.core.data.AuditEntry
import com.cigshop.accounting.core.data.CheckItem
import com.cigshop.accounting.core.data.DeliveryItem
import com.cigshop.accounting.core.data.DeliveryLineItem
import com.cigshop.accounting.core.data.ExpItem
import com.cigshop.accounting.core.data.Party
import com.cigshop.accounting.core.data.PartyKind
import com.cigshop.accounting.core.data.PaymentRecord
import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.StockAdjustmentItem
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.TxLineItem
import com.cigshop.accounting.core.data.TxPaymentEntry
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializer
import com.google.gson.reflect.TypeToken
import java.math.BigDecimal

object EntityMappers {
    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(BigDecimal::class.java, JsonSerializer<BigDecimal> { src, _, _ ->
            JsonPrimitive(src?.toPlainString() ?: "0")
        })
        .registerTypeAdapter(BigDecimal::class.java, JsonDeserializer { json, _, _ ->
            try {
                BigDecimal(json.asString)
            } catch (_: Exception) {
                try { BigDecimal(json.asDouble) } catch (_: Exception) { BigDecimal.ZERO }
            }
        })
        .create()

    private fun String.toBigDecimalSafe(): BigDecimal =
        try { BigDecimal(this) } catch (_: Exception) { BigDecimal.ZERO }

    private inline fun <reified T> fromJsonOrDefault(json: String, default: T): T =
        try {
            if (json.isBlank()) default
            else gson.fromJson<T>(json, object : TypeToken<T>() {}.type) ?: default
        } catch (_: Exception) {
            default
        }

    // ── Transactions ──
    fun TxItem.toEntity(): TransactionEntity = TransactionEntity(
        id = id,
        date = date,
        party = party,
        type = type,
        subtotal = subtotal.toPlainString(),
        discount = discount.toPlainString(),
        tax = tax.toPlainString(),
        total = total.toPlainString(),
        paid = paid.toPlainString(),
        due = due.toPlainString(),
        status = status,
        statusLabel = statusLabel,
        lineItemsJson = gson.toJson(safeLineItems),
        paymentMethod = safePaymentMethod,
        dueDate = safeDueDate,
        paymentHistoryJson = gson.toJson(safePaymentHistory),
        updatedAt = updatedAt,
        discountType = discountType,
        discountValue = discountValue.toPlainString(),
        taxPercent = taxPercent.toPlainString(),
        deletedAt = deletedAt,
        createdByUid = safeCreatedByUid,
        createdByName = safeCreatedByName,
        shiftId = shiftId,
        currencyCode = safeCurrencyCode,
        exchangeRate = safeExchangeRate.toPlainString(),
        originalTotal = originalTotal?.toPlainString()
    )

    fun TransactionEntity.toDomain(): TxItem = TxItem(
        id = id,
        date = date,
        party = party,
        type = type,
        subtotal = subtotal.toBigDecimalSafe(),
        discount = discount.toBigDecimalSafe(),
        tax = tax.toBigDecimalSafe(),
        total = total.toBigDecimalSafe(),
        paid = paid.toBigDecimalSafe(),
        due = due.toBigDecimalSafe(),
        status = status,
        statusLabel = statusLabel,
        lineItems = fromJsonOrDefault<List<TxLineItem>>(lineItemsJson, emptyList()),
        paymentMethod = paymentMethod,
        dueDate = dueDate,
        paymentHistory = fromJsonOrDefault<List<TxPaymentEntry>>(paymentHistoryJson, emptyList()),
        updatedAt = updatedAt,
        discountType = discountType,
        discountValue = discountValue.toBigDecimalSafe(),
        taxPercent = taxPercent.toBigDecimalSafe(),
        deletedAt = deletedAt,
        createdByUid = createdByUid,
        createdByName = createdByName,
        shiftId = shiftId,
        currencyCode = currencyCode,
        exchangeRate = exchangeRate.toBigDecimalSafe().let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
        originalTotal = originalTotal?.toBigDecimalSafe()
    )

    // ── Expenses ──
    fun ExpItem.toEntity(): ExpenseEntity = ExpenseEntity(
        id = id,
        date = date,
        category = category,
        notes = notes,
        amount = amount.toPlainString(),
        paid = paid.toPlainString(),
        due = due.toPlainString(),
        status = status,
        statusLabel = statusLabel,
        dueDate = safeDueDate,
        paymentMethod = safePaymentMethod,
        isRecurring = isRecurring,
        recurringFrequency = safeRecurringFrequency,
        lastGenerated = safeLastGenerated,
        isVariableAmount = isVariableAmount,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        createdByUid = safeCreatedByUid,
        createdByName = safeCreatedByName,
        shiftId = shiftId,
        currencyCode = safeCurrencyCode,
        exchangeRate = safeExchangeRate.toPlainString(),
        originalAmount = originalAmount?.toPlainString()
    )

    fun ExpenseEntity.toDomain(): ExpItem = ExpItem(
        id = id,
        date = date,
        category = category,
        notes = notes,
        amount = amount.toBigDecimalSafe(),
        paid = paid.toBigDecimalSafe(),
        due = due.toBigDecimalSafe(),
        status = status,
        statusLabel = statusLabel,
        dueDate = dueDate,
        paymentMethod = paymentMethod,
        isRecurring = isRecurring,
        recurringFrequency = recurringFrequency,
        lastGenerated = lastGenerated,
        isVariableAmount = isVariableAmount,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        createdByUid = createdByUid,
        createdByName = createdByName,
        shiftId = shiftId,
        currencyCode = currencyCode,
        exchangeRate = exchangeRate.toBigDecimalSafe().let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
        originalAmount = originalAmount?.toBigDecimalSafe()
    )

    // ── Products ──
    fun ProductItem.toEntity(): ProductEntity = ProductEntity(
        id = id,
        name = name,
        sku = sku,
        mode = mode,
        stock = stock,
        stockUnit = stockUnit,
        price = price.toPlainString(),
        priceUnit = priceUnit,
        isLow = isLow,
        costPrice = safeCostPrice.toPlainString(),
        category = safeCategory,
        updatedAt = updatedAt,
        offerEnabled = offerEnabled,
        offerBuyQty = offerBuyQty,
        offerGetQty = offerGetQty,
        imagePath = imagePath,
        imageUrl = imageUrl,
        extraBarcodesJson = gson.toJson(extraBarcodes),
        deletedAt = deletedAt,
        packUnitName = safePackUnitName,
        packSize = safePackSize,
        packPrice = safePackPrice.toPlainString(),
        packBarcode = safePackBarcode
    )

    fun ProductEntity.toDomain(): ProductItem = ProductItem(
        id = id,
        name = name,
        sku = sku,
        mode = mode,
        stock = stock,
        stockUnit = stockUnit,
        price = price.toBigDecimalSafe(),
        priceUnit = priceUnit,
        isLow = isLow,
        costPrice = costPrice.toBigDecimalSafe(),
        category = category,
        updatedAt = updatedAt,
        offerEnabled = offerEnabled,
        offerBuyQty = offerBuyQty,
        offerGetQty = offerGetQty,
        imagePath = imagePath,
        imageUrl = imageUrl,
        extraBarcodes = fromJsonOrDefault<List<String>>(extraBarcodesJson, emptyList()),
        deletedAt = deletedAt,
        packUnitName = packUnitName,
        packSize = if (packSize > 0) packSize else 1,
        packPrice = packPrice.toBigDecimalSafe(),
        packBarcode = packBarcode
    )

    // ── Parties ──
    fun Party.toEntity(): PartyEntity = PartyEntity(
        id = id,
        name = name,
        phone = phone,
        address = address,
        type = type.name,
        creditLimit = safeCreditLimit.toPlainString(),
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun PartyEntity.toDomain(): Party = Party(
        id = id,
        name = name,
        phone = phone,
        address = address,
        type = try { PartyKind.valueOf(type) } catch (_: Exception) { PartyKind.CUSTOMER },
        creditLimit = creditLimit.toBigDecimalSafe(),
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    // ── Payments ──
    fun PaymentRecord.toEntity(): PaymentEntity = PaymentEntity(
        id = id,
        date = date,
        partyName = partyName,
        amount = amount.toPlainString(),
        method = method,
        notes = notes,
        txId = txId,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        createdByUid = safeCreatedByUid,
        createdByName = safeCreatedByName,
        shiftId = shiftId,
        currencyCode = safeCurrencyCode,
        exchangeRate = safeExchangeRate.toPlainString(),
        originalAmount = originalAmount?.toPlainString()
    )

    fun PaymentEntity.toDomain(): PaymentRecord = PaymentRecord(
        id = id,
        date = date,
        partyName = partyName,
        amount = amount.toBigDecimalSafe(),
        method = method,
        notes = notes,
        txId = txId,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        createdByUid = createdByUid,
        createdByName = createdByName,
        shiftId = shiftId,
        currencyCode = currencyCode,
        exchangeRate = exchangeRate.toBigDecimalSafe().let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
        originalAmount = originalAmount?.toBigDecimalSafe()
    )

    // ── Deliveries ──
    fun DeliveryItem.toEntity(): DeliveryEntity = DeliveryEntity(
        id = id,
        date = date,
        partyId = partyId,
        partyName = partyName,
        partyPhone = partyPhone,
        address = address,
        driverName = driverName,
        deliveryCost = deliveryCost.toPlainString(),
        status = status,
        notes = notes,
        transactionId = transactionId,
        itemsJson = gson.toJson(safeItems),
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun DeliveryEntity.toDomain(): DeliveryItem = DeliveryItem(
        id = id,
        date = date,
        partyId = partyId,
        partyName = partyName,
        partyPhone = partyPhone,
        address = address,
        driverName = driverName,
        deliveryCost = deliveryCost.toBigDecimalSafe(),
        status = status,
        notes = notes,
        transactionId = transactionId,
        items = fromJsonOrDefault<List<DeliveryLineItem>>(itemsJson, emptyList()),
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    // ── Audit Log ──
    fun AuditEntry.toEntity(): AuditEntryEntity = AuditEntryEntity(
        id = id,
        timestamp = timestamp,
        userName = userName,
        userRole = userRole,
        action = action,
        target = target,
        details = details,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun AuditEntryEntity.toDomain(): AuditEntry = AuditEntry(
        id = id,
        timestamp = timestamp,
        userName = userName,
        userRole = userRole,
        action = action,
        target = target,
        details = details,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    // ── Shifts ──
    fun ShiftItem.toEntity(): ShiftEntity = ShiftEntity(
        id = id,
        cashierUid = cashierUid,
        cashierName = cashierName,
        openedAt = openedAt,
        closedAt = closedAt,
        openingCash = openingCash.toPlainString(),
        expectedCash = expectedCash.toPlainString(),
        closingCash = closingCash?.toPlainString(),
        cashDifference = cashDifference?.toPlainString(),
        totalSales = totalSales.toPlainString(),
        cashSales = cashSales.toPlainString(),
        nonCashSales = nonCashSales.toPlainString(),
        creditSales = creditSales.toPlainString(),
        totalReturns = totalReturns.toPlainString(),
        totalExpenses = totalExpenses.toPlainString(),
        totalCollections = totalCollections.toPlainString(),
        txCount = txCount,
        status = status,
        notes = notes,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun ShiftEntity.toDomain(): ShiftItem = ShiftItem(
        id = id,
        cashierUid = cashierUid,
        cashierName = cashierName,
        openedAt = openedAt,
        closedAt = closedAt,
        openingCash = openingCash.toBigDecimalSafe(),
        expectedCash = expectedCash.toBigDecimalSafe(),
        closingCash = closingCash?.toBigDecimalSafe(),
        cashDifference = cashDifference?.toBigDecimalSafe(),
        totalSales = totalSales.toBigDecimalSafe(),
        cashSales = cashSales.toBigDecimalSafe(),
        nonCashSales = nonCashSales.toBigDecimalSafe(),
        creditSales = creditSales.toBigDecimalSafe(),
        totalReturns = totalReturns.toBigDecimalSafe(),
        totalExpenses = totalExpenses.toBigDecimalSafe(),
        totalCollections = totalCollections.toBigDecimalSafe(),
        txCount = txCount,
        status = status,
        notes = notes,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    // ── Checks ──
    fun CheckItem.toEntity(): CheckEntity = CheckEntity(
        id = id,
        direction = direction,
        checkNumber = checkNumber,
        bankName = bankName,
        partyName = partyName,
        amount = amount.toPlainString(),
        currencyCode = safeCurrencyCode,
        exchangeRate = safeExchangeRate.toPlainString(),
        originalAmount = originalAmount?.toPlainString(),
        issueDate = issueDate,
        dueDate = dueDate,
        status = status,
        txId = txId,
        paymentId = paymentId,
        notes = notes,
        createdByUid = safeCreatedByUid,
        createdByName = safeCreatedByName,
        shiftId = shiftId,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun CheckEntity.toDomain(): CheckItem = CheckItem(
        id = id,
        direction = direction,
        checkNumber = checkNumber,
        bankName = bankName,
        partyName = partyName,
        amount = amount.toBigDecimalSafe(),
        currencyCode = currencyCode,
        exchangeRate = exchangeRate.toBigDecimalSafe().let { if (it > BigDecimal.ZERO) it else BigDecimal.ONE },
        originalAmount = originalAmount?.toBigDecimalSafe(),
        issueDate = issueDate,
        dueDate = dueDate,
        status = status,
        txId = txId,
        paymentId = paymentId,
        notes = notes,
        createdByUid = createdByUid,
        createdByName = createdByName,
        shiftId = shiftId,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    // ── Stock Adjustments ──
    fun StockAdjustmentItem.toEntity(): StockAdjustmentEntity = StockAdjustmentEntity(
        id = id,
        date = date,
        productId = productId,
        productName = productName,
        reason = reason,
        quantityDelta = quantityDelta,
        unitCost = safeUnitCost.toPlainString(),
        totalLossValue = safeTotalLossValue.toPlainString(),
        notes = notes,
        createdByUid = safeCreatedByUid,
        createdByName = safeCreatedByName,
        shiftId = shiftId,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )

    fun StockAdjustmentEntity.toDomain(): StockAdjustmentItem = StockAdjustmentItem(
        id = id,
        date = date,
        productId = productId,
        productName = productName,
        reason = reason,
        quantityDelta = quantityDelta,
        unitCost = unitCost.toBigDecimalSafe(),
        totalLossValue = totalLossValue.toBigDecimalSafe(),
        notes = notes,
        createdByUid = createdByUid,
        createdByName = createdByName,
        shiftId = shiftId,
        updatedAt = updatedAt,
        deletedAt = deletedAt
    )
}
