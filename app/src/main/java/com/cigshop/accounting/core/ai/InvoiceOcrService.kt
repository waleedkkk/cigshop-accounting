package com.cigshop.accounting.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object InvoiceOcrService {

    private fun downscale(bitmap: Bitmap, maxDim: Int = 1280): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(bitmap, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val scaled = downscale(bitmap)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    suspend fun scanBitmap(bitmap: Bitmap): Result<ParsedSupplierInvoice> = withContext(Dispatchers.IO) {
        try {
            val base64 = bitmapToBase64Jpeg(bitmap)
            val payload = JsonObject().apply {
                addProperty("image_base64", base64)
                addProperty("mime_type", "image/jpeg")
            }.toString()
            val res = SupabaseClient.invokeEdgeFunction("scan-supplier-invoice", payload, useAuthToken = true)
                ?: return@withContext Result.failure(IllegalStateException("تعذر الاتصال بالخادم — تأكد من الاتصال بالإنترنت"))
            val (code, body) = res
            val parsed = InvoiceOcrParser.parseResponseJson(body)
            if (code !in 200..299 && parsed.isSuccess) {
                Result.failure(IllegalStateException("فشل مسح الفاتورة ($code)"))
            } else {
                parsed
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("خطأ أثناء تجهيز الصورة: ${e.localizedMessage ?: "حاول مجدداً"}"))
        }
    }

    suspend fun scanUri(context: Context, uri: Uri): Result<ParsedSupplierInvoice> = withContext(Dispatchers.IO) {
        try {
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext Result.failure(IllegalStateException("تعذر فتح صورة الفاتورة"))
            try {
                scanBitmap(bmp)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر قراءة الصورة: ${e.localizedMessage ?: "حاول مجدداً"}"))
        }
    }
}
