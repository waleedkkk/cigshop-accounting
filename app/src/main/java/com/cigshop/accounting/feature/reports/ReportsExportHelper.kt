package com.cigshop.accounting.feature.reports

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object ReportsExportHelper {

    fun shareReportPdf(context: Context, dateLabel: String, snapshot: ReportsSnapshot, productCount: Int) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply { textSize = 20f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        val subtitlePaint = Paint().apply { textSize = 13f; textAlign = Paint.Align.CENTER; isAntiAlias = true; color = 0xFF666666.toInt() }
        val headerPaint = Paint().apply { textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val bodyPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val bodyLeftPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true }
        val linePaint = Paint().apply { strokeWidth = 1f; color = 0xFFCCCCCC.toInt() }
        val greenPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFF2E7D32.toInt() }
        val redPaint = Paint().apply { textSize = 12f; textAlign = Paint.Align.LEFT; isAntiAlias = true; color = 0xFFC62828.toInt() }

        var y = margin + 30f
        val rightX = pageWidth - margin
        val leftX = margin

        fun drawRow(label: String, value: String, lPaint: Paint = bodyPaint, vPaint: Paint = bodyLeftPaint) {
            canvas.drawText(label, rightX, y, lPaint)
            canvas.drawText(value, leftX, y, vPaint)
            y += 18f
        }
        fun drawLine() { canvas.drawLine(leftX, y, rightX, y, linePaint); y += 12f }

        canvas.drawText(SettingsStore.shopName, pageWidth / 2f, y, titlePaint); y += 22f
        canvas.drawText("تقرير مالي — $dateLabel", pageWidth / 2f, y, subtitlePaint); y += 20f
        drawLine()

        canvas.drawText("تقرير الأرباح", rightX, y, headerPaint); y += 20f
        drawRow("إجمالي المبيعات", MoneyFormatter.format(snapshot.totalSales))
        drawRow("إجمالي المشتريات", MoneyFormatter.format(snapshot.totalPurchases))
        drawRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(snapshot.cogs)}", bodyPaint, redPaint)
        drawRow("الربح الإجمالي", MoneyFormatter.format(snapshot.grossProfit), bodyPaint, if (snapshot.grossProfit >= BigDecimal.ZERO) greenPaint else redPaint)
        drawRow("إجمالي المصروفات", MoneyFormatter.format(snapshot.totalExpenses))
        drawRow("صافي الربح", MoneyFormatter.format(snapshot.netProfit), headerPaint, if (snapshot.netProfit >= BigDecimal.ZERO) greenPaint else redPaint)
        drawLine()

        canvas.drawText("مؤشرات الأداء", rightX, y, headerPaint); y += 20f
        drawRow("نسبة التحصيل", "${snapshot.collectionRate}%")
        drawRow("هامش الربح", "${snapshot.profitMargin}%")
        drawLine()

        canvas.drawText("الذمم المالية", rightX, y, headerPaint); y += 20f
        drawRow("المحصّل من المبيعات", MoneyFormatter.format(snapshot.totalSalesPaid), bodyPaint, greenPaint)
        drawRow("ديون الزبائن", MoneyFormatter.format(snapshot.totalSalesDue), bodyPaint, if (snapshot.totalSalesDue > BigDecimal.ZERO) redPaint else bodyLeftPaint)
        drawRow("المدفوع للموردين", MoneyFormatter.format(snapshot.totalPurchasesPaid))
        drawRow("مستحقات الموردين", MoneyFormatter.format(snapshot.totalPurchasesDue), bodyPaint, if (snapshot.totalPurchasesDue > BigDecimal.ZERO) redPaint else bodyLeftPaint)
        drawRow("المصروفات المدفوعة", MoneyFormatter.format(snapshot.paidExpenses))
        drawRow("المصروفات المستحقة", MoneyFormatter.format(snapshot.unpaidExpenses), bodyPaint, if (snapshot.unpaidExpenses > BigDecimal.ZERO) redPaint else bodyLeftPaint)
        drawLine()

        if (snapshot.expensesByCategory.isNotEmpty()) {
            canvas.drawText("المصروفات حسب الفئة", rightX, y, headerPaint); y += 20f
            snapshot.expensesByCategory.take(8).forEach { (cat, total) -> drawRow(cat, MoneyFormatter.format(total)) }
            drawLine()
        }

        if (snapshot.salesByParty.isNotEmpty()) {
            canvas.drawText("أعلى العملاء مبيعات", rightX, y, headerPaint); y += 20f
            snapshot.salesByParty.take(5).forEach { (party, total) -> drawRow(party, MoneyFormatter.format(total)) }
            drawLine()
        }

        if (snapshot.purchasesByParty.isNotEmpty()) {
            canvas.drawText("أعلى الموردين مشتريات", rightX, y, headerPaint); y += 20f
            snapshot.purchasesByParty.take(5).forEach { (party, total) -> drawRow(party, MoneyFormatter.format(total)) }
            drawLine()
        }

        canvas.drawText("ملخص المخزون", rightX, y, headerPaint); y += 20f
        drawRow("عدد المنتجات", "$productCount")
        drawRow("قيمة المخزون (بيع)", MoneyFormatter.format(snapshot.totalInventoryRetail))
        drawRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(snapshot.totalInventoryValue))
        drawRow("الربح المتوقع", MoneyFormatter.format(snapshot.totalInventoryRetail - snapshot.totalInventoryValue), bodyPaint, greenPaint)
        drawRow("منخفضة المخزون", "${snapshot.lowStockCount}")
        drawRow("نفدت", "${snapshot.outOfStockCount}")

        document.finishPage(page)

        val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        val filename = "تقرير_مالي_${sdf.format(Date())}.pdf"
        val file = File(context.cacheDir, filename)
        file.outputStream().use { document.writeTo(it) }
        document.close()

        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "تقرير مالي — ${SettingsStore.shopName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة التقرير"))
    }

    fun shareReportExcel(context: Context, dateLabel: String, snapshot: ReportsSnapshot, productCount: Int) {
        try {
            val workbook = XSSFWorkbook()
            val sheet = workbook.createSheet("التقرير المالي")
            sheet.isRightToLeft = true
            var rowIdx = 0

            fun addRow(label: String, value: String) {
                val row = sheet.createRow(rowIdx++)
                row.createCell(0).setCellValue(label)
                row.createCell(1).setCellValue(value)
            }

            addRow("التقرير المالي — ${SettingsStore.shopName}", dateLabel)
            rowIdx++
            addRow("إجمالي المبيعات", MoneyFormatter.format(snapshot.totalSales))
            addRow("إجمالي المشتريات", MoneyFormatter.format(snapshot.totalPurchases))
            addRow("تكلفة البضاعة المباعة", "- ${MoneyFormatter.format(snapshot.cogs)}")
            addRow("إجمالي الربح", MoneyFormatter.format(snapshot.grossProfit))
            addRow("إجمالي المصروفات", MoneyFormatter.format(snapshot.totalExpenses))
            addRow("صافي الربح", MoneyFormatter.format(snapshot.netProfit))
            rowIdx++
            addRow("مبيعات محصّلة", MoneyFormatter.format(snapshot.totalSalesPaid))
            addRow("مبيعات آجلة", MoneyFormatter.format(snapshot.totalSalesDue))
            addRow("مشتريات مدفوعة", MoneyFormatter.format(snapshot.totalPurchasesPaid))
            addRow("مشتريات مستحقة", MoneyFormatter.format(snapshot.totalPurchasesDue))
            addRow("مصروفات مدفوعة", MoneyFormatter.format(snapshot.paidExpenses))
            addRow("مصروفات مستحقة", MoneyFormatter.format(snapshot.unpaidExpenses))
            rowIdx++
            addRow("نسبة التحصيل", "${snapshot.collectionRate.toPlainString()}%")
            addRow("هامش الربح", "${snapshot.profitMargin.toPlainString()}%")
            rowIdx++
            addRow("قيمة المخزون (تكلفة)", MoneyFormatter.format(snapshot.totalInventoryValue))
            addRow("قيمة المخزون (بيع)", MoneyFormatter.format(snapshot.totalInventoryRetail))
            addRow("منتجات منخفضة المخزون", snapshot.lowStockCount.toString())
            addRow("منتجات نفدت", snapshot.outOfStockCount.toString())
            addRow("إجمالي المنتجات", productCount.toString())

            if (snapshot.expensesByCategory.isNotEmpty()) {
                rowIdx++
                addRow("المصروفات حسب الفئة", "")
                snapshot.expensesByCategory.forEach { (cat, amt) -> addRow(cat, MoneyFormatter.format(amt)) }
            }

            if (snapshot.salesByParty.isNotEmpty()) {
                rowIdx++
                addRow("المبيعات حسب العميل", "")
                snapshot.salesByParty.take(10).forEach { (name, amt) -> addRow(name, MoneyFormatter.format(amt)) }
            }

            if (snapshot.purchasesByParty.isNotEmpty()) {
                rowIdx++
                addRow("المشتريات حسب المورد", "")
                snapshot.purchasesByParty.take(10).forEach { (name, amt) -> addRow(name, MoneyFormatter.format(amt)) }
            }

            sheet.setColumnWidth(0, 8000)
            sheet.setColumnWidth(1, 5000)

            val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
            val filename = "تقرير_مالي_${sdf.format(Date())}.xlsx"
            val file = File(context.cacheDir, filename)
            file.outputStream().use { workbook.write(it) }
            workbook.close()

            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "تقرير مالي — ${SettingsStore.shopName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة التقرير"))
        } catch (e: Exception) {
            android.util.Log.e("ReportsExportHelper", "Excel export failed: ${e.message}", e)
        }
    }
}
