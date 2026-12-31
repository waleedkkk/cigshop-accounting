package com.cigshop.accounting.core.printing

import java.io.ByteArrayOutputStream

/**
 * Pure JVM ESC/POS raster encoder supporting 58mm (384px) and 80mm (576px) thermal printers.
 * Uses GS v 0 band slicing to prevent buffer overflows on low-memory portable printers.
 */
object EscPosEncoder {
    const val PAPER_WIDTH_58MM_PX = 384
    const val PAPER_WIDTH_80MM_PX = 576
    const val ESC = 0x1B
    const val GS = 0x1D

    fun initPrinter(): ByteArray = byteArrayOf(ESC.toByte(), 0x40)

    fun feedLines(lines: Int = 4): ByteArray =
        byteArrayOf(ESC.toByte(), 0x64, lines.coerceIn(0, 255).toByte())

    fun partialCut(): ByteArray =
        byteArrayOf(GS.toByte(), 0x56, 0x42, 0x00)

    /**
     * Converts ARGB [pixels] into one or more GS v 0 (normal density) raster slices.
     */
    fun encodeRasterBitmap(
        pixels: IntArray,
        width: Int,
        height: Int,
        lumaThreshold: Int = 160,
        sliceHeight: Int = 256
    ): ByteArray {
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive" }
        require(pixels.size >= width * height) { "Pixel array smaller than width * height" }
        val safeSlice = sliceHeight.coerceAtLeast(1)
        val widthBytes = (width + 7) / 8
        val out = ByteArrayOutputStream()

        var yStart = 0
        while (yStart < height) {
            val bandHeight = minOf(safeSlice, height - yStart)
            // GS v 0 m xL xH yL yH
            out.write(GS)
            out.write(0x76)
            out.write(0x30)
            out.write(0x00)
            out.write(widthBytes and 0xFF)
            out.write((widthBytes shr 8) and 0xFF)
            out.write(bandHeight and 0xFF)
            out.write((bandHeight shr 8) and 0xFF)

            for (y in yStart until yStart + bandHeight) {
                val rowOffset = y * width
                for (bx in 0 until widthBytes) {
                    var packed = 0
                    for (bit in 0 until 8) {
                        val x = bx * 8 + bit
                        if (x < width) {
                            val argb = pixels[rowOffset + x]
                            val a = (argb ushr 24) and 0xFF
                            val r = (argb ushr 16) and 0xFF
                            val g = (argb ushr 8) and 0xFF
                            val b = argb and 0xFF
                            val luma = (299 * r + 587 * g + 114 * b) / 1000
                            if (a > 128 && luma < lumaThreshold) {
                                packed = packed or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(packed)
                }
            }
            yStart += bandHeight
        }
        return out.toByteArray()
    }

    fun buildReceiptJob(
        pixels: IntArray,
        width: Int,
        height: Int,
        cutPaper: Boolean = true
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(initPrinter())
        out.write(encodeRasterBitmap(pixels, width, height))
        out.write(feedLines(4))
        if (cutPaper) out.write(partialCut())
        return out.toByteArray()
    }
}
