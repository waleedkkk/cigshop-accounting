package com.cigshop.accounting.ui.barcode

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Environment
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.Cell
import com.itextpdf.layout.element.Image
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.element.Table
import com.itextpdf.layout.properties.HorizontalAlignment
import com.itextpdf.layout.properties.TextAlignment
import com.itextpdf.layout.properties.UnitValue
import com.itextpdf.layout.properties.VerticalAlignment
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BarcodeExportManager {
    /**
     * Generate a PDF with barcode labels in A4 grid layout (3 columns × 5 rows)
     * @param productName Product name to display on labels
     * @param barcodeSku SKU code to generate barcode from
     * @param quantity Number of labels to generate
     * @param context Android context for file access
     * @return File object pointing to the generated PDF in Downloads folder
     */
    fun generatePdfWithBarcodes(
        productName: String,
        barcodeSku: String,
        quantity: Int,
        context: Context
    ): File {
        // For CODE_128 barcodes, create a numeric SKU suitable for barcode encoding
        // If barcodeSku is ASCII-encodable, use it; otherwise generate from hash
        val numericSku = when {
            barcodeSku.isNotBlank() && barcodeSku.all { it.code in 32..126 } ->
                barcodeSku.take(20)
            else ->
                // Generate numeric SKU from product name hash (includes Arabic or special chars)
                Math.abs(productName.hashCode()).toString().take(12)
        }

        if (numericSku.isBlank()) {
            throw Exception("لا يمكن توليد باركود من اسم المنتج")
        }

        // Create Downloads directory - use public Downloads folder
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            .apply { mkdirs() }

        // Generate filename with timestamp
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "barcodes_${productName.take(10)}_$timestamp.pdf"
        val outputFile = File(downloadsDir, fileName)

        // Generate CODE_128 barcode bitmap ONCE
        val barcodeBitmap = BarcodeGenerator.generate(numericSku, 250, 120)
            ?: throw Exception("فشل توليد الباركود من: $numericSku")

        try {
            // Create PDF document
            val pdfWriter = PdfWriter(outputFile)
            val pdfDocument = PdfDocument(pdfWriter)
            val document = Document(pdfDocument)

            // A4 dimensions with margins
            document.setMargins(8f, 8f, 8f, 8f) // ~2.5mm margins

            val labelsPerPage = 50  // 5 columns × 10 rows
            var labelCount = 0

            while (labelCount < quantity) {
                // Create table for this page (5 columns)
                val table = Table(UnitValue.createPercentArray(floatArrayOf(1f, 1f, 1f, 1f, 1f)))
                table.setWidth(UnitValue.createPercentValue(100f))

                // Fill page with labels
                repeat(labelsPerPage) {
                    if (labelCount < quantity) {
                        table.addCell(createLabelCell(barcodeBitmap, productName, numericSku))
                        labelCount++
                    }
                }

                document.add(table)

                // Add page break if not last page
                if (labelCount < quantity) {
                    document.add(Paragraph().setMarginBottom(-10f))
                }
            }

            document.close()
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        }

        return outputFile
    }

    /**
     * Create a label cell with barcode, product name, and SKU
     */
    private fun createLabelCell(
        barcodeBitmap: Bitmap,
        productName: String,
        barcodeSku: String
    ): Cell {
        val cell = Cell()
            .setHeight(100f)  // نفس الحجم السابق
            .setVerticalAlignment(VerticalAlignment.TOP)
            .setHorizontalAlignment(HorizontalAlignment.CENTER)
            .setPadding(1f)
            .setBorder(null)

        try {
            // Add product name as high-quality image (نفس الحجم السابق)
            val productNameBitmap = textToBitmap(productName.take(20), 120, 18, 14f)
            val productBaos = ByteArrayOutputStream()
            productNameBitmap.compress(Bitmap.CompressFormat.PNG, 100, productBaos)
            val productImageData = ImageDataFactory.create(productBaos.toByteArray())
            val productImage = Image(productImageData)
                .setWidth(90f)
                .setHeight(14f)
                .setHorizontalAlignment(HorizontalAlignment.CENTER)
                .setMarginBottom(1f)
            cell.add(productImage)

            // Add barcode (نفس الحجم السابق)
            val resized = resizeBitmap(barcodeBitmap, 130, 50)
            val baos = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            val imageData = ImageDataFactory.create(baos.toByteArray())
            val pdfImage = Image(imageData)
                .setWidth(95f)
                .setHeight(38f)
                .setHorizontalAlignment(HorizontalAlignment.CENTER)
                .setMarginBottom(1f)
            cell.add(pdfImage)

            // Add SKU as high-quality image (نفس الحجم السابق)
            val skuBitmap = textToBitmap(barcodeSku, 120, 16, 12f)
            val skuBaos = ByteArrayOutputStream()
            skuBitmap.compress(Bitmap.CompressFormat.PNG, 100, skuBaos)
            val skuImageData = ImageDataFactory.create(skuBaos.toByteArray())
            val skuImage = Image(skuImageData)
                .setWidth(90f)
                .setHeight(12f)
                .setHorizontalAlignment(HorizontalAlignment.CENTER)
                .setMarginTop(0f)
                .setMarginBottom(0f)
            cell.add(skuImage)
        } catch (e: Exception) {
            // Fallback: just text
            cell.add(Paragraph(productName).setFontSize(6f))
            cell.add(Paragraph(barcodeSku).setFontSize(5f))
        }

        return cell
    }

    /**
     * Resize bitmap to target dimensions
     */
    private fun resizeBitmap(bitmap: Bitmap, width: Int, height: Int): Bitmap {
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    /**
     * Convert text to bitmap image (for Arabic text support in PDF)
     */
    private fun textToBitmap(text: String, width: Int, height: Int, fontSize: Float = 16f): Bitmap {
        val bitmap = Bitmap.createBitmap(width * 2, height * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paint = Paint().apply {
            color = Color.BLACK
            textSize = fontSize * 2
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }

        val yPos = ((height * 2) / 2 + (fontSize * 2) / 3).toInt()
        canvas.drawText(text, (width).toFloat(), yPos.toFloat(), paint)

        // Scale back down for PDF insertion (high quality downsampling)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}

