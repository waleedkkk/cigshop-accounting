package com.cigshop.accounting.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.ShiftSummary
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.UnitConversionHelper
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders high-contrast black-on-white RTL Arabic receipts as Bitmaps using StaticLayout
 * so Arabic shaping and wrapping work reliably on 58mm (384px) and 80mm (576px) thermal printers.
 */
object ReceiptBitmapRenderer {
    private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)

    private sealed class Block {
        data class Centered(val text: String, val size: Float, val bold: Boolean = false) : Block()
        data class Row(val label: String, val value: String, val size: Float, val bold: Boolean = false) : Block()
        data class Divider(val dashed: Boolean = true) : Block()
        data class Spacer(val height: Int) : Block()
    }

    private fun renderBlocks(blocks: List<Block>, widthPx: Int): Bitmap {
        val padding = 14
        val contentWidth = (widthPx - padding * 2).coerceAtLeast(100)
        val isWide = widthPx >= 500
        val lineGap = if (isWide) 6f else 4f

        fun textPaint(size: Float, bold: Boolean, align: Paint.Align = Paint.Align.LEFT): TextPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size
                isFakeBoldText = bold
                textAlign = align
            }

        fun layoutFor(text: String, paint: TextPaint, width: Int, align: Layout.Alignment): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(40))
                .setAlignment(align)
                .setIncludePad(false)
                .setLineSpacing(2f, 1f)
                .build()

        // Measure pass
        var totalHeight = padding
        val prepared = blocks.map { block ->
            when (block) {
                is Block.Centered -> {
                    val l = layoutFor(block.text, textPaint(block.size, block.bold), contentWidth, Layout.Alignment.ALIGN_CENTER)
                    val y = totalHeight
                    totalHeight += l.height + lineGap.toInt()
                    Triple(block, y, l to null)
                }
                is Block.Row -> {
                    val valueWidth = (contentWidth * 0.40f).toInt().coerceAtLeast(80)
                    val labelWidth = (contentWidth - valueWidth - 8).coerceAtLeast(80)
                    val labelLayout = layoutFor(block.label, textPaint(block.size, block.bold), labelWidth, Layout.Alignment.ALIGN_OPPOSITE)
                    val valueLayout = layoutFor(block.value, textPaint(block.size, block.bold), valueWidth, Layout.Alignment.ALIGN_NORMAL)
                    val h = maxOf(labelLayout.height, valueLayout.height)
                    val y = totalHeight
                    totalHeight += h + lineGap.toInt()
                    Triple(block, y, labelLayout to valueLayout)
                }
                is Block.Divider -> {
                    val y = totalHeight + 6
                    totalHeight += 14
                    Triple(block, y, null to null)
                }
                is Block.Spacer -> {
                    val y = totalHeight
                    totalHeight += block.height
                    Triple(block, y, null to null)
                }
            }
        }
        totalHeight += padding + 10

        val bitmap = Bitmap.createBitmap(widthPx, totalHeight.coerceAtLeast(80), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val linePaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        for ((block, y, layouts) in prepared) {
            when (block) {
                is Block.Centered -> {
                    val layout = layouts.first ?: continue
                    canvas.save()
                    canvas.translate(padding.toFloat(), y.toFloat())
                    layout.draw(canvas)
                    canvas.restore()
                }
                is Block.Row -> {
                    val labelLayout = layouts.first ?: continue
                    val valueLayout = layouts.second ?: continue
                    val valueWidth = (contentWidth * 0.40f).toInt().coerceAtLeast(80)
                    val labelWidth = (contentWidth - valueWidth - 8).coerceAtLeast(80)
                    // RTL layout: label on right, value on left
                    canvas.save()
                    canvas.translate((padding + contentWidth - labelWidth).toFloat(), y.toFloat())
                    labelLayout.draw(canvas)
                    canvas.restore()

                    canvas.save()
                    canvas.translate(padding.toFloat(), y.toFloat())
                    valueLayout.draw(canvas)
                    canvas.restore()
                }
                is Block.Divider -> {
                    if (block.dashed) {
                        val dash = 8f
                        var x = padding.toFloat()
                        val end = (widthPx - padding).toFloat()
                        while (x < end) {
                            canvas.drawLine(x, y.toFloat(), minOf(x + dash, end), y.toFloat(), linePaint)
                            x += dash * 1.7f
                        }
                    } else {
                        canvas.drawLine(padding.toFloat(), y.toFloat(), (widthPx - padding).toFloat(), y.toFloat(), linePaint)
                    }
                }
                is Block.Spacer -> Unit
            }
        }
        return bitmap
    }

    fun renderInvoiceBitmap(tx: TxItem, widthPx: Int = EscPosEncoder.PAPER_WIDTH_58MM_PX): Bitmap {
        val isWide = widthPx >= 500
        val titleSize = if (isWide) 32f else 26f
        val bodySize = if (isWide) 24f else 19f
        val smallSize = if (isWide) 20f else 16f

        val blocks = buildList {
            add(Block.Centered(SettingsStore.shopName, titleSize, bold = true))
            if (SettingsStore.businessAddress.isNotBlank()) add(Block.Centered(SettingsStore.businessAddress, smallSize))
            if (SettingsStore.shopPhone.isNotBlank()) add(Block.Centered("هاتف: ${SettingsStore.shopPhone}", smallSize))
            if (SettingsStore.vatNumber.isNotBlank()) add(Block.Centered("الرقم الضريبي: ${SettingsStore.vatNumber}", smallSize))
            add(Block.Divider(dashed = false))
            add(Block.Row("رقم الفاتورة", "${SettingsStore.invoicePrefix}${tx.id}", bodySize, bold = true))
            add(Block.Row("التاريخ", tx.date, bodySize))
            add(Block.Row("النوع", tx.type, bodySize))
            add(Block.Row(if (tx.type == "بيع") "الزبون" else "المورد", tx.party, bodySize))
            if (tx.safeCreatedByName.isNotBlank()) add(Block.Row("الموظف", tx.safeCreatedByName, smallSize))
            if (tx.safePaymentMethod.isNotBlank()) add(Block.Row("الدفع", tx.safePaymentMethod, smallSize))
            add(Block.Divider(dashed = true))
            if (tx.safeLineItems.isNotEmpty()) {
                tx.safeLineItems.forEach { li ->
                    val prod = InventoryStore.products.find { it.id == li.productId }
                    val qtyDisp = UnitConversionHelper.formatLineItemQty(li, prod)
                    add(Block.Row("${li.productName} × $qtyDisp", MoneyFormatter.format(li.lineTotal), bodySize))
                    if (li.freeQty > 0) {
                        add(Block.Centered("هدية: ${li.freeQty} مجاناً", smallSize))
                    }
                }
                add(Block.Divider(dashed = true))
            }
            if (tx.discount > BigDecimal.ZERO) {
                add(Block.Row("قبل الخصم", MoneyFormatter.format(tx.subtotal), smallSize))
                add(Block.Row("الخصم", "- ${MoneyFormatter.format(tx.discount)}", smallSize))
            }
            if (tx.tax > BigDecimal.ZERO) {
                add(Block.Row("الضريبة", "+ ${MoneyFormatter.format(tx.tax)}", smallSize))
            }
            add(Block.Row("الإجمالي", MoneyFormatter.format(tx.total), titleSize - 4f, bold = true))
            if (tx.isForeignCurrency) {
                add(Block.Row(
                    "بالعملة الأصلية",
                    MoneyFormatter.formatInCurrency(tx.originalTotal ?: BigDecimal.ZERO, tx.safeCurrencyCode),
                    smallSize
                ))
            }
            add(Block.Row("المدفوع", MoneyFormatter.format(tx.paid), bodySize))
            if (tx.due > BigDecimal.ZERO) {
                add(Block.Row("المتبقي", MoneyFormatter.format(tx.due), bodySize, bold = true))
            }
            add(Block.Divider(dashed = false))
            add(Block.Centered(tx.statusLabel, bodySize, bold = true))
            add(Block.Spacer(8))
            add(Block.Centered("شكراً لتعاملكم معنا", smallSize))
        }
        return renderBlocks(blocks, widthPx)
    }

    fun renderShiftZReportBitmap(
        shift: ShiftItem,
        summary: ShiftSummary?,
        widthPx: Int = EscPosEncoder.PAPER_WIDTH_58MM_PX
    ): Bitmap {
        val isWide = widthPx >= 500
        val titleSize = if (isWide) 30f else 24f
        val bodySize = if (isWide) 23f else 18f
        val smallSize = if (isWide) 19f else 15f

        val opened = if (shift.openedAt > 0L) dateTimeFmt.format(Date(shift.openedAt)) else "—"
        val closed = if (shift.isOpen) "مفتوحة الآن" else if ((shift.closedAt ?: 0L) > 0L) dateTimeFmt.format(Date(shift.closedAt!!)) else "—"
        val totalSales = summary?.totalSales ?: shift.totalSales
        val cashSales = summary?.cashSales ?: shift.cashSales
        val nonCashSales = summary?.nonCashSales ?: shift.nonCashSales
        val creditSales = summary?.creditSales ?: shift.creditSales
        val collections = summary?.let { it.cashCollections + it.nonCashCollections } ?: shift.totalCollections
        val returns = summary?.totalReturns ?: shift.totalReturns
        val expenses = summary?.totalExpenses ?: shift.totalExpenses
        val expected = summary?.expectedCash ?: shift.expectedCash
        val txCount = summary?.txCount ?: shift.txCount

        val blocks = buildList {
            add(Block.Centered("تقرير إقفال الوردية", titleSize, bold = true))
            add(Block.Centered(SettingsStore.shopName, bodySize))
            add(Block.Divider(dashed = false))
            add(Block.Row("الكاشير", shift.cashierName.ifBlank { "—" }, bodySize))
            add(Block.Row("الفتح", opened, smallSize))
            add(Block.Row("الإغلاق", closed, smallSize))
            add(Block.Row("عدد المعاملات", "$txCount", bodySize))
            add(Block.Divider(dashed = true))
            add(Block.Row("الرصيد الافتتاحي", MoneyFormatter.format(shift.openingCash), bodySize))
            add(Block.Row("إجمالي المبيعات", MoneyFormatter.format(totalSales), bodySize, bold = true))
            add(Block.Row("مبيعات نقدية", MoneyFormatter.format(cashSales), smallSize))
            add(Block.Row("تحويل / شيك", MoneyFormatter.format(nonCashSales), smallSize))
            add(Block.Row("مبيعات آجلة", MoneyFormatter.format(creditSales), smallSize))
            add(Block.Row("التحصيلات", MoneyFormatter.format(collections), smallSize))
            add(Block.Row("المرتجعات", MoneyFormatter.format(returns), smallSize))
            add(Block.Row("المصروفات", MoneyFormatter.format(expenses), smallSize))
            add(Block.Divider(dashed = true))
            add(Block.Row("النقد المتوقع", MoneyFormatter.format(expected), bodySize, bold = true))
            shift.closingCash?.let { add(Block.Row("النقد المعدود", MoneyFormatter.format(it), bodySize, bold = true)) }
            shift.cashDifference?.let { diff ->
                val label = when {
                    diff.compareTo(BigDecimal.ZERO) > 0 -> "فائض"
                    diff.compareTo(BigDecimal.ZERO) < 0 -> "عجز"
                    else -> "مطابق"
                }
                add(Block.Row("الفرق ($label)", MoneyFormatter.format(diff), bodySize, bold = true))
            }
            if (shift.notes.isNotBlank()) {
                add(Block.Divider(dashed = true))
                add(Block.Centered(shift.notes, smallSize))
            }
            add(Block.Divider(dashed = false))
            add(Block.Centered("Z-Report", smallSize))
        }
        return renderBlocks(blocks, widthPx)
    }

    fun renderTestReceiptBitmap(widthPx: Int = EscPosEncoder.PAPER_WIDTH_58MM_PX): Bitmap {
        val blocks = listOf(
            Block.Centered(SettingsStore.shopName, if (widthPx >= 500) 32f else 26f, bold = true),
            Block.Divider(dashed = false),
            Block.Centered("اختبار الطابعة الحرارية ✓", 24f, bold = true),
            Block.Centered("عرض الورق: ${if (widthPx >= 500) "80mm" else "58mm"}", 20f),
            Block.Centered("التاريخ: ${dateTimeFmt.format(Date())}", 18f),
            Block.Divider(dashed = true),
            Block.Centered("اللغة العربية تعمل بشكل صحيح", 20f),
            Block.Spacer(10)
        )
        return renderBlocks(blocks, widthPx)
    }
}
