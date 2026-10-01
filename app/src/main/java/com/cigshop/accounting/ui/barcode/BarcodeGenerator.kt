package com.cigshop.accounting.ui.barcode

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter

object BarcodeGenerator {
    fun generate(content: String, width: Int = 300, height: Int = 150): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val matrix = MultiFormatWriter().encode(content, BarcodeFormat.CODE_128, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            android.util.Log.e("BarcodeGen", "Failed to generate barcode for: $content", e)
            null
        }
    }

    fun generateQR(content: String, width: Int = 300, height: Int = 300): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val writer = QRCodeWriter()
            val matrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            android.util.Log.e("BarcodeGen", "Failed to generate QR code for: $content", e)
            null
        }
    }
}

@Composable
fun BarcodeImage(sku: String, modifier: Modifier = Modifier) {
    if (sku.isBlank()) return
    val bitmap = remember(sku) { BarcodeGenerator.generate(sku) }
    if (bitmap != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "باركود $sku",
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
            Text(sku, style = MaterialTheme.typography.labelSmall)
        }
    }
}
