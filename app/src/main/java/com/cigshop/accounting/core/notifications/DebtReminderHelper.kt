package com.cigshop.accounting.core.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.feature.settings.SettingsStore
import java.math.BigDecimal

object DebtReminderHelper {

    /**
     * Build the reminder message text for a customer.
     */
    fun buildMessage(partyName: String, amount: BigDecimal, dueDate: String = ""): String {
        val shopName = SettingsStore.shopName
        val duePart = if (dueDate.isNotEmpty()) " بتاريخ $dueDate" else ""
        return "مرحباً $partyName،\nنود تذكيركم بمبلغ مستحق ${MoneyFormatter.format(amount)}$duePart.\nشكراً لتعاملكم مع $shopName 🙏"
    }

    /**
     * Open WhatsApp with pre-filled message to the customer's phone.
     * Phone must include country code (e.g., "972501234567").
     * If phone is empty or WhatsApp not installed, shows a toast.
     */
    /**
     * Normalize phone to international format for wa.me links.
     * Strips spaces/dashes, removes leading 0, prepends country code from settings.
     */
    private fun normalizePhone(phone: String): String {
        var clean = phone.replace("[\\s\\-()]+".toRegex(), "")
        // Already has + or country code — leave as is
        if (clean.startsWith("+")) {
            clean = clean.removePrefix("+")
        } else if (clean.startsWith("00")) {
            clean = clean.removePrefix("00")
        } else if (clean.startsWith("0")) {
            // Local number — prepend country code from settings (default 972)
            val code = SettingsStore.countryCode.ifBlank { "972" }
            clean = code + clean.removePrefix("0")
        }
        return clean
    }

    fun sendWhatsApp(context: Context, phone: String, partyName: String, amount: BigDecimal, dueDate: String = "") {
        if (phone.isBlank()) {
            Toast.makeText(context, "لا يوجد رقم هاتف مسجل لهذا الزبون", Toast.LENGTH_SHORT).show()
            return
        }
        val message = buildMessage(partyName, amount, dueDate)
        val cleanPhone = normalizePhone(phone)
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "واتساب غير مثبت على الجهاز", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Send SMS to the customer's phone.
     * Returns true if sent, false if permission missing or phone empty.
     */
    fun sendSms(context: Context, phone: String, partyName: String, amount: BigDecimal, dueDate: String = ""): Boolean {
        if (phone.isBlank()) {
            Toast.makeText(context, "لا يوجد رقم هاتف مسجل لهذا الزبون", Toast.LENGTH_SHORT).show()
            return false
        }
        val message = buildMessage(partyName, amount, dueDate)
        val cleanPhone = phone.replace("[\\s\\-()]".toRegex(), "")

        // Check send mode from settings
        if (SettingsStore.smsSendMode == "intent") {
            // Open default SMS app with pre-filled message
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:$cleanPhone")
                putExtra("sms_body", message)
            }
            return try {
                context.startActivity(intent)
                true
            } catch (e: Exception) {
                Toast.makeText(context, "فشل فتح تطبيق الرسائل: ${e.message}", Toast.LENGTH_SHORT).show()
                false
            }
        }

        // Direct send mode
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(context, "يرجى منح إذن إرسال SMS من الإعدادات", Toast.LENGTH_LONG).show()
            return false
        }
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(cleanPhone, null, parts, null, null)
            Toast.makeText(context, "تم إرسال SMS إلى $partyName", Toast.LENGTH_SHORT).show()
            true
        } catch (e: Exception) {
            Toast.makeText(context, "فشل إرسال SMS: ${e.message}", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
