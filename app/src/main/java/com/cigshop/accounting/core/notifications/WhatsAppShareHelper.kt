package com.cigshop.accounting.core.notifications

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.cigshop.accounting.core.data.CheckItem
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.data.UnitConversionHelper
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.core.printing.EscPosEncoder
import com.cigshop.accounting.core.printing.ReceiptBitmapRenderer
import com.cigshop.accounting.feature.settings.SettingsStore
import java.io.File
import java.math.BigDecimal

object WhatsAppShareHelper {

    private fun installedWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                return pkg
            } catch (_: Exception) {}
        }
        return null
    }

    private fun normalizePhone(phone: String): String {
        var clean = phone.replace("[\\s\\-()]+".toRegex(), "")
        if (clean.startsWith("+")) {
            clean = clean.removePrefix("+")
        } else if (clean.startsWith("00")) {
            clean = clean.removePrefix("00")
        } else if (clean.startsWith("0")) {
            val code = SettingsStore.countryCode.ifBlank { "972" }
            clean = code + clean.removePrefix("0")
        }
        return clean
    }

    fun shareReceiptImageToWhatsApp(
        context: Context,
        bitmap: Bitmap,
        filename: String,
        caption: String = ""
    ) {
        try {
            val file = File(context.cacheDir, filename)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val waPkg = installedWhatsAppPackage(context)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPkg != null) setPackage(waPkg)
            }
            if (waPkg != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة"))
            }
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر فتح واتساب للمشاركة", Toast.LENGTH_SHORT).show()
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun shareInvoiceImage(context: Context, tx: TxItem) {
        val bitmap = ReceiptBitmapRenderer.renderInvoiceBitmap(tx, EscPosEncoder.PAPER_WIDTH_80MM_PX)
        val caption = "فاتورة #${SettingsStore.invoicePrefix}${tx.id} — ${SettingsStore.shopName} — ${MoneyFormatter.format(tx.total)}"
        shareReceiptImageToWhatsApp(context, bitmap, "invoice_${tx.id}.png", caption)
    }

    fun shareInvoiceToCustomerWhatsApp(context: Context, tx: TxItem, partyPhone: String) {
        if (partyPhone.isBlank()) {
            shareInvoiceImage(context, tx)
            return
        }
        val msg = buildString {
            appendLine("مرحباً ${tx.party}،")
            appendLine("تفاصيل فاتورة #${SettingsStore.invoicePrefix}${tx.id} من ${SettingsStore.shopName}")
            appendLine("التاريخ: ${tx.date}")
            tx.safeLineItems.forEach { li ->
                val prod = InventoryStore.products.find { it.id == li.productId }
                val qty = UnitConversionHelper.formatLineItemQty(li, prod)
                appendLine("• ${li.productName} × $qty = ${MoneyFormatter.format(li.lineTotal)}")
            }
            appendLine("الإجمالي: ${MoneyFormatter.formatWithOriginal(tx.total, tx.safeCurrencyCode, tx.originalTotal)}")
            appendLine("المدفوع: ${MoneyFormatter.format(tx.paid)}")
            if (tx.due > BigDecimal.ZERO) appendLine("المتبقي: ${MoneyFormatter.format(tx.due)}")
            appendLine("شكراً لتعاملكم معنا 🙏")
        }
        val cleanPhone = normalizePhone(partyPhone)
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(msg)}")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            Toast.makeText(context, "واتساب غير مثبت على الجهاز", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareCheckReminderWhatsApp(context: Context, check: CheckItem, phone: String) {
        if (phone.isBlank()) {
            Toast.makeText(context, "لا يوجد رقم هاتف مسجل لهذا الطرف", Toast.LENGTH_SHORT).show()
            return
        }
        val amountText = MoneyFormatter.formatWithOriginal(check.amount, check.safeCurrencyCode, check.originalAmount)
        val checkLabel = if (check.checkNumber.isNotBlank()) "رقم ${check.checkNumber}" else ""
        val bankLabel = if (check.bankName.isNotBlank()) " (${check.bankName})" else ""
        val msg = if (check.isBounced) {
            "مرحباً ${check.partyName}،\nنود إبلاغكم بأن الشيك $checkLabel$bankLabel بقيمة $amountText والمستحق بتاريخ ${check.dueDate} قد عاد (راجع).\nيرجى التواصل معنا لتسوية المبلغ.\n${SettingsStore.shopName}"
        } else {
            "مرحباً ${check.partyName}،\nتذكير ودي باستحقاق الشيك $checkLabel$bankLabel بقيمة $amountText بتاريخ ${check.dueDate}.\nشكراً لتعاملكم مع ${SettingsStore.shopName} 🙏"
        }
        val cleanPhone = normalizePhone(phone)
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(msg)}")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            Toast.makeText(context, "واتساب غير مثبت على الجهاز", Toast.LENGTH_SHORT).show()
        }
    }
}
