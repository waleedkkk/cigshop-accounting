package com.cigshop.accounting.feature.shifts

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.ShiftSummary
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import java.io.File
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object ShiftReportExporter {
    private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)

    fun formatDateTime(epochMs: Long?): String =
        if (epochMs == null || epochMs <= 0L) "—" else dateTimeFmt.format(Date(epochMs))

    fun shareText(context: Context, shift: ShiftItem, summary: ShiftSummary?) {
        val opened = formatDateTime(shift.openedAt)
        val closed = if (shift.isOpen) "مفتوحة الآن" else formatDateTime(shift.closedAt)
        val totalSales = summary?.totalSales ?: shift.totalSales
        val cashSales = summary?.cashSales ?: shift.cashSales
        val nonCashSales = summary?.nonCashSales ?: shift.nonCashSales
        val creditSales = summary?.creditSales ?: shift.creditSales
        val collections = summary?.let { it.cashCollections + it.nonCashCollections } ?: shift.totalCollections
        val returns = summary?.totalReturns ?: shift.totalReturns
        val expenses = summary?.totalExpenses ?: shift.totalExpenses
        val expected = summary?.expectedCash ?: shift.expectedCash
        val txCount = summary?.txCount ?: shift.txCount

        val text = buildString {
            appendLine("═══════════════════════")
            appendLine("   تقرير الوردية (Z-Report)")
            appendLine("   ${SettingsStore.shopName}")
            appendLine("═══════════════════════")
            appendLine("الكاشير: ${shift.cashierName.ifBlank { "—" }}")
            appendLine("فتح: $opened")
            appendLine("إغلاق: $closed")
            appendLine("عدد المعاملات: $txCount")
            appendLine("───────────────────────")
            appendLine("الرصيد الافتتاحي: ${MoneyFormatter.format(shift.openingCash)}")
            appendLine("إجمالي المبيعات: ${MoneyFormatter.format(totalSales)}")
            appendLine("  • نقدي: ${MoneyFormatter.format(cashSales)}")
            appendLine("  • تحويل/شيك: ${MoneyFormatter.format(nonCashSales)}")
            appendLine("  • آجل: ${MoneyFormatter.format(creditSales)}")
            appendLine("التحصيلات: ${MoneyFormatter.format(collections)}")
            appendLine("المرتجعات: ${MoneyFormatter.format(returns)}")
            appendLine("المصروفات: ${MoneyFormatter.format(expenses)}")
            appendLine("───────────────────────")
            appendLine("النقد المتوقع بالدرج: ${MoneyFormatter.format(expected)}")
            shift.closingCash?.let { closing ->
                appendLine("النقد المعدود فعلياً: ${MoneyFormatter.format(closing)}")
            }
            shift.cashDifference?.let { diff ->
                val label = when {
                    diff.compareTo(BigDecimal.ZERO) > 0 -> "فائض"
                    diff.compareTo(BigDecimal.ZERO) < 0 -> "عجز"
                    else -> "متطابق تماماً"
                }
                appendLine("الفرق ($label): ${MoneyFormatter.format(diff)}")
            }
            if (shift.notes.isNotBlank()) {
                appendLine("ملاحظات: ${shift.notes}")
            }
            appendLine("═══════════════════════")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, "تقرير وردية — ${SettingsStore.shopName}")
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة تقرير الوردية"))
    }

    fun sharePdf(context: Context, shift: ShiftItem, summary: ShiftSummary?) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            textSize = 20f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            textSize = 13f; textAlign = Paint.Align.RIGHT; isAntiAlias = true
        }
        val valuePaint = Paint().apply {
            textSize = 13f; textAlign = Paint.Align.LEFT; isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true
        }
        val boldValuePaint = Paint().apply {
            textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.LEFT; isAntiAlias = true
        }
        val linePaint = Paint().apply { strokeWidth = 1f; color = 0xFFCCCCCC.toInt() }

        var y = margin + 28f
        val rightX = pageWidth - margin
        val leftX = margin

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, rightX, y, if (bold) boldPaint else bodyPaint)
            canvas.drawText(value, leftX, y, if (bold) boldValuePaint else valuePaint)
            y += 24f
        }

        val totalSales = summary?.totalSales ?: shift.totalSales
        val cashSales = summary?.cashSales ?: shift.cashSales
        val nonCashSales = summary?.nonCashSales ?: shift.nonCashSales
        val creditSales = summary?.creditSales ?: shift.creditSales
        val collections = summary?.let { it.cashCollections + it.nonCashCollections } ?: shift.totalCollections
        val returns = summary?.totalReturns ?: shift.totalReturns
        val expenses = summary?.totalExpenses ?: shift.totalExpenses
        val expected = summary?.expectedCash ?: shift.expectedCash
        val txCount = summary?.txCount ?: shift.txCount

        canvas.drawText("تقرير إقفال الوردية (Z-Report)", pageWidth / 2f, y, titlePaint)
        y += 24f
        canvas.drawText(SettingsStore.shopName, pageWidth / 2f, y, Paint().apply {
            textSize = 13f; textAlign = Paint.Align.CENTER; isAntiAlias = true; color = 0xFF666666.toInt()
        })
        y += 16f
        canvas.drawLine(leftX, y, rightX, y, linePaint)
        y += 24f

        drawRow("الكاشير", shift.cashierName.ifBlank { "—" })
        drawRow("وقت الفتح", formatDateTime(shift.openedAt))
        drawRow("وقت الإغلاق", if (shift.isOpen) "مفتوحة الآن" else formatDateTime(shift.closedAt))
        drawRow("عدد المعاملات", "$txCount")
        y += 6f
        canvas.drawLine(leftX, y, rightX, y, linePaint)
        y += 24f

        drawRow("الرصيد الافتتاحي", MoneyFormatter.format(shift.openingCash))
        drawRow("إجمالي المبيعات", MoneyFormatter.format(totalSales), bold = true)
        drawRow("المبيعات النقدية", MoneyFormatter.format(cashSales))
        drawRow("تحويل / شيك", MoneyFormatter.format(nonCashSales))
        drawRow("مبيعات آجلة", MoneyFormatter.format(creditSales))
        drawRow("التحصيلات", MoneyFormatter.format(collections))
        drawRow("المرتجعات", MoneyFormatter.format(returns))
        drawRow("المصروفات", MoneyFormatter.format(expenses))
        y += 6f
        canvas.drawLine(leftX, y, rightX, y, linePaint)
        y += 24f

        drawRow("النقد المتوقع بالدرج", MoneyFormatter.format(expected), bold = true)
        shift.closingCash?.let { drawRow("النقد المعدود فعلياً", MoneyFormatter.format(it), bold = true) }
        shift.cashDifference?.let { diff ->
            val label = when {
                diff.compareTo(BigDecimal.ZERO) > 0 -> "فائض"
                diff.compareTo(BigDecimal.ZERO) < 0 -> "عجز"
                else -> "مطابق"
            }
            drawRow("الفرق ($label)", MoneyFormatter.format(diff), bold = true)
        }
        if (shift.notes.isNotBlank()) {
            y += 10f
            drawRow("ملاحظات", shift.notes)
        }

        doc.finishPage(page)
        val file = File(context.cacheDir, "ZReport_${shift.id}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()

        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "تقرير وردية — ${SettingsStore.shopName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة تقرير الوردية PDF"))
    }
}
