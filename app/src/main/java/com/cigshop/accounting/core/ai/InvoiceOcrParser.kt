package com.cigshop.accounting.core.ai

import com.google.gson.JsonParser
import java.math.BigDecimal

data class ParsedInvoiceItem(
    val name: String,
    val quantity: Int,
    val unitPrice: BigDecimal,
    val lineTotal: BigDecimal,
    val barcode: String = ""
)

data class ParsedSupplierInvoice(
    val supplierName: String = "",
    val invoiceNumber: String = "",
    val invoiceDate: String = "",
    val currencyCode: String = "",
    val totalAmount: BigDecimal = BigDecimal.ZERO,
    val items: List<ParsedInvoiceItem> = emptyList()
)

/**
 * Pure JVM parser for structured JSON responses returned by the scan-supplier-invoice Edge Function.
 */
object InvoiceOcrParser {

    private fun readBigDecimal(obj: com.google.gson.JsonObject, key: String): BigDecimal {
        val el = obj.get(key) ?: return BigDecimal.ZERO
        if (el.isJsonNull) return BigDecimal.ZERO
        return try {
            val s = el.asString.trim().replace(",", "")
            if (s.isBlank()) BigDecimal.ZERO else BigDecimal(s).coerceAtLeast(BigDecimal.ZERO)
        } catch (_: Exception) {
            BigDecimal.ZERO
        }
    }

    private fun readString(obj: com.google.gson.JsonObject, key: String): String {
        val el = obj.get(key) ?: return ""
        if (el.isJsonNull) return ""
        return try { el.asString.trim() } catch (_: Exception) { "" }
    }

    fun parseResponseJson(responseBody: String): Result<ParsedSupplierInvoice> {
        return try {
            val root = JsonParser.parseString(responseBody).asJsonObject
            val err = root.get("error")?.takeIf { !it.isJsonNull }?.asString
            if (!err.isNullOrBlank()) {
                return Result.failure(IllegalStateException(err))
            }
            val invoiceObj = root.getAsJsonObject("invoice") ?: root
            val itemsArr = invoiceObj.getAsJsonArray("items")
            val items = mutableListOf<ParsedInvoiceItem>()
            if (itemsArr != null) {
                for (el in itemsArr) {
                    if (!el.isJsonObject) continue
                    val o = el.asJsonObject
                    val name = readString(o, "name")
                    if (name.isBlank()) continue
                    val qty = readBigDecimal(o, "quantity").toInt().coerceAtLeast(1)
                    val unitPrice = readBigDecimal(o, "unit_price")
                    val rawTotal = readBigDecimal(o, "line_total")
                    val lineTotal = if (rawTotal > BigDecimal.ZERO) rawTotal else unitPrice.multiply(BigDecimal(qty))
                    items.add(
                        ParsedInvoiceItem(
                            name = name,
                            quantity = qty,
                            unitPrice = unitPrice,
                            lineTotal = lineTotal,
                            barcode = readString(o, "barcode")
                        )
                    )
                }
            }
            val rawTotal = readBigDecimal(invoiceObj, "total_amount")
            val computedTotal = items.fold(BigDecimal.ZERO) { acc, i -> acc + i.lineTotal }
            Result.success(
                ParsedSupplierInvoice(
                    supplierName = readString(invoiceObj, "supplier_name"),
                    invoiceNumber = readString(invoiceObj, "invoice_number"),
                    invoiceDate = readString(invoiceObj, "invoice_date"),
                    currencyCode = readString(invoiceObj, "currency_code").uppercase(),
                    totalAmount = if (rawTotal > BigDecimal.ZERO) rawTotal else computedTotal,
                    items = items
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر قراءة بيانات الفاتورة: ${e.message ?: "خطأ غير معروف"}"))
        }
    }
}
