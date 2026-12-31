package com.cigshop.accounting.printing

import com.cigshop.accounting.core.printing.EscPosEncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EscPosEncoderTest {

    @Test
    fun `control commands match ESC POS specification`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x40), EscPosEncoder.initPrinter())
        assertArrayEquals(byteArrayOf(0x1B, 0x64, 4), EscPosEncoder.feedLines(4))
        assertArrayEquals(byteArrayOf(0x1D, 0x56, 0x42, 0x00), EscPosEncoder.partialCut())
    }

    @Test
    fun `encodeRasterBitmap computes ceiling widthBytes and packs dark pixels MSB first`() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        // Width 10 -> 2 bytes per row, height 1
        val pixels = intArrayOf(black, white, white, white, white, white, white, black, black, white)
        val encoded = EscPosEncoder.encodeRasterBitmap(pixels, width = 10, height = 1, sliceHeight = 256)

        // Header: GS v 0 m xL xH yL yH = 8 bytes + 2 data bytes
        assertEquals(10, encoded.size)
        assertEquals(0x1D, encoded[0].toInt() and 0xFF)
        assertEquals(0x76, encoded[1].toInt() and 0xFF)
        assertEquals(0x30, encoded[2].toInt() and 0xFF)
        assertEquals(0x00, encoded[3].toInt() and 0xFF)
        assertEquals(2, encoded[4].toInt() and 0xFF)
        assertEquals(0, encoded[5].toInt() and 0xFF)
        assertEquals(1, encoded[6].toInt() and 0xFF)
        assertEquals(0, encoded[7].toInt() and 0xFF)
        // Byte 0: bits 7 and 0 set -> 0b10000001 = 0x81
        assertEquals(0x81, encoded[8].toInt() and 0xFF)
        // Byte 1: bit 7 set -> 0b10000000 = 0x80
        assertEquals(0x80, encoded[9].toInt() and 0xFF)
    }

    @Test
    fun `encodeRasterBitmap slices tall images into multiple GS v 0 bands`() {
        val pixels = IntArray(8 * 5) { 0xFF000000.toInt() }
        val encoded = EscPosEncoder.encodeRasterBitmap(pixels, width = 8, height = 5, sliceHeight = 2)
        // 3 bands: (8+2) + (8+2) + (8+1) = 29 bytes
        assertEquals(29, encoded.size)
        assertEquals(2, encoded[6].toInt() and 0xFF)
        assertEquals(2, encoded[16].toInt() and 0xFF)
        assertEquals(1, encoded[26].toInt() and 0xFF)
    }

    @Test
    fun `buildReceiptJob appends init, raster, feed, and optional cut`() {
        val pixels = IntArray(8) { 0xFFFFFFFF.toInt() }
        val withCut = EscPosEncoder.buildReceiptJob(pixels, width = 8, height = 1, cutPaper = true)
        val withoutCut = EscPosEncoder.buildReceiptJob(pixels, width = 8, height = 1, cutPaper = false)

        assertTrue(withCut.size == withoutCut.size + 4)
        assertEquals(0x1B, withCut[0].toInt() and 0xFF)
        assertEquals(0x40, withCut[1].toInt() and 0xFF)
        assertEquals(0x1D, withCut[withCut.size - 4].toInt() and 0xFF)
        assertEquals(0x56, withCut[withCut.size - 3].toInt() and 0xFF)
    }
}
