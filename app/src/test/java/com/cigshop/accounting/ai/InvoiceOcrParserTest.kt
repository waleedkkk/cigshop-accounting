package com.cigshop.accounting.ai

import com.cigshop.accounting.core.ai.InvoiceOcrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class InvoiceOcrParserTest {

    @Test
    fun `parseResponseJson extracts valid supplier invoice and computes missing line totals`() {
        val raw = """
            {
              "ok": true,
              "invoice": {
                "supplier_name": "شركة التبغ",
                "invoice_number": "INV-99",
                "invoice_date": "31/12/2026",
                "currency_code": "usd",
                "total_amount": 0,
                "items": [
                  { "name": "مارلبورو", "quantity": 10, "unit_price": 20.5, "line_total": 0, "barcode": "123456" },
                  { "name": "دافيدوف", "quantity": 5, "unit_price": 22, "line_total": 110, "barcode": "" }
                ]
              }
            }
        """.trimIndent()

        val res = InvoiceOcrParser.parseResponseJson(raw)
        assertTrue(res.isSuccess)
        val inv = res.getOrThrow()
        assertEquals("شركة التبغ", inv.supplierName)
        assertEquals("INV-99", inv.invoiceNumber)
        assertEquals("USD", inv.currencyCode)
        assertEquals(2, inv.items.size)
        assertEquals(0, BigDecimal("205.0").compareTo(inv.items[0].lineTotal))
        assertEquals(0, BigDecimal("315.0").compareTo(inv.totalAmount))
    }

    @Test
    fun `parseResponseJson returns failure on server error payload`() {
        val raw = """{"error":"مفتاح GEMINI_API_KEY غير مضاف","missing_secret":"GEMINI_API_KEY"}"""
        val res = InvoiceOcrParser.parseResponseJson(raw)
        assertTrue(res.isFailure)
        assertEquals("مفتاح GEMINI_API_KEY غير مضاف", res.exceptionOrNull()?.message)
    }
}
