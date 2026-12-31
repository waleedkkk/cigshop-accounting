package com.cigshop.accounting.core.printing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.ContextCompat
import com.cigshop.accounting.core.data.ShiftItem
import com.cigshop.accounting.core.data.ShiftSummary
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.feature.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID

data class PairedPrinter(val name: String, val mac: String)

object ThermalPrinterManager {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun paperWidthPx(widthMm: Int = SettingsStore.printerPaperWidthMm): Int =
        if (widthMm >= 80) EscPosEncoder.PAPER_WIDTH_80MM_PX else EscPosEncoder.PAPER_WIDTH_58MM_PX

    fun hasBluetoothPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): List<PairedPrinter> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val adapter = getAdapter(context) ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return try {
            adapter.bondedDevices.orEmpty()
                .map { PairedPrinter(name = it.name ?: it.address, mac = it.address) }
                .sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printBitmap(context: Context, mac: String, bitmap: Bitmap): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (mac.isBlank()) {
                return@withContext Result.failure(IllegalStateException("لم يتم اختيار طابعة بلوتوث بعد"))
            }
            if (!hasBluetoothPermission(context)) {
                return@withContext Result.failure(IllegalStateException("يرجى منح إذن البلوتوث للطباعة"))
            }
            val adapter = getAdapter(context)
                ?: return@withContext Result.failure(IllegalStateException("الجهاز لا يدعم البلوتوث"))
            if (!adapter.isEnabled) {
                return@withContext Result.failure(IllegalStateException("يرجى تفعيل البلوتوث أولاً"))
            }

            var socket: android.bluetooth.BluetoothSocket? = null
            try {
                val device = adapter.getRemoteDevice(mac)
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                try { adapter.cancelDiscovery() } catch (_: SecurityException) {}
                socket.connect()

                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val jobBytes = EscPosEncoder.buildReceiptJob(pixels, w, h, cutPaper = true)

                val out = socket.outputStream
                val chunkSize = 1024
                var offset = 0
                while (offset < jobBytes.size) {
                    val len = minOf(chunkSize, jobBytes.size - offset)
                    out.write(jobBytes, offset, len)
                    offset += len
                    delay(15L)
                }
                out.flush()
                delay(180L)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(IllegalStateException("فشل الاتصال بالطابعة: ${e.localizedMessage ?: "تأكد من تشغيل الطابعة"}"))
            } finally {
                try { socket?.close() } catch (_: Exception) {}
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

    suspend fun printInvoice(context: Context, tx: TxItem): Result<Unit> {
        val bitmap = ReceiptBitmapRenderer.renderInvoiceBitmap(tx, paperWidthPx())
        return printBitmap(context, SettingsStore.printerMac, bitmap)
    }

    suspend fun printShiftZReport(context: Context, shift: ShiftItem, summary: ShiftSummary?): Result<Unit> {
        val bitmap = ReceiptBitmapRenderer.renderShiftZReportBitmap(shift, summary, paperWidthPx())
        return printBitmap(context, SettingsStore.printerMac, bitmap)
    }

    suspend fun printTestReceipt(context: Context): Result<Unit> {
        val bitmap = ReceiptBitmapRenderer.renderTestReceiptBitmap(paperWidthPx())
        return printBitmap(context, SettingsStore.printerMac, bitmap)
    }
}
