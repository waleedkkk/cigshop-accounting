package com.cigshop.accounting.data

import com.cigshop.accounting.core.data.ProductItem
import com.cigshop.accounting.core.data.UnitConversionHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class UnitConversionHelperTest {

    private fun sampleProduct(
        mode: String = "علبة",
        price: BigDecimal = BigDecimal("20.00"),
        costPrice: BigDecimal = BigDecimal("15.00"),
        packUnitName: String = "كروز",
        packSize: Int = 10,
        packPrice: BigDecimal? = BigDecimal("190.00"),
        offerEnabled: Boolean = false,
        offerBuyQty: Int = 0,
        offerGetQty: Int = 0
    ) = ProductItem(
        id = "p1",
        name = "مارلبورو",
        sku = "111",
        mode = mode,
        stock = 47,
        stockUnit = mode,
        price = price,
        priceUnit = "/$mode",
        isLow = false,
        costPrice = costPrice,
        offerEnabled = offerEnabled,
        offerBuyQty = offerBuyQty,
        offerGetQty = offerGetQty,
        packUnitName = packUnitName,
        packSize = packSize,
        packPrice = packPrice
    )

    @Test
    fun `formatStockWithBulk formats mixed, exact bulk, remainder, zero, and kilo`() {
        assertEquals("4 كروز و 7 علبة", UnitConversionHelper.formatStockWithBulk(47, "علبة", "كروز", 10))
        assertEquals("4 كروز", UnitConversionHelper.formatStockWithBulk(40, "علبة", "كروز", 10))
        assertEquals("7 علبة", UnitConversionHelper.formatStockWithBulk(7, "علبة", "كروز", 10))
        assertEquals("0 علبة", UnitConversionHelper.formatStockWithBulk(0, "علبة", "كروز", 10))
        assertEquals("2.5 كيلو", UnitConversionHelper.formatStockWithBulk(2500, "كيلو", "", 1))
        assertEquals("3 كيلو", UnitConversionHelper.formatStockWithBulk(3000, "كيلو", "", 1))
    }

    @Test
    fun `effectivePackPrice prefers explicit pack price and falls back to multiplied unit price`() {
        assertEquals(0, BigDecimal("190.00").compareTo(
            UnitConversionHelper.effectivePackPrice(BigDecimal("20.00"), 10, BigDecimal("190.00"))
        ))
        assertEquals(0, BigDecimal("200.00").compareTo(
            UnitConversionHelper.effectivePackPrice(BigDecimal("20.00"), 10, BigDecimal.ZERO)
        ))
        assertEquals(0, BigDecimal("200.00").compareTo(
            UnitConversionHelper.effectivePackPrice(BigDecimal("20.00"), 10, null)
        ))
    }

    @Test
    fun `buildLineItem handles bulk sale without BOGO and sets conversion metadata`() {
        val product = sampleProduct(offerEnabled = true, offerBuyQty = 1, offerGetQty = 1)
        val li = UnitConversionHelper.buildLineItem(
            product = product,
            enteredQty = 2,
            useBulkUnit = true,
            isSale = true
        )
        assertEquals(20, li.quantity)
        assertEquals(2, li.soldQty)
        assertEquals("كروز", li.soldUnit)
        assertEquals(10, li.unitMultiplier)
        assertEquals(0, BigDecimal("190.00").compareTo(li.unitPrice))
        assertEquals(0, BigDecimal("380.00").compareTo(li.lineTotal))
        assertEquals(0, li.freeQty)
        assertEquals(0, BigDecimal.ZERO.compareTo(li.offerSaving))
        assertEquals(0, BigDecimal("15.00").compareTo(li.costAtSale))
        assertEquals("2 كروز (20 علبة)", UnitConversionHelper.formatLineItemQty(li, product))
    }

    @Test
    fun `buildLineItem handles bulk purchase and purchaseBaseCostPerUnit`() {
        val product = sampleProduct(costPrice = BigDecimal("15.00"))
        val defaultLi = UnitConversionHelper.buildLineItem(
            product = product,
            enteredQty = 2,
            useBulkUnit = true,
            isSale = false
        )
        assertEquals(0, BigDecimal("150.00").compareTo(defaultLi.unitPrice))
        assertEquals(0, BigDecimal("300.00").compareTo(defaultLi.lineTotal))

        val customLi = UnitConversionHelper.buildLineItem(
            product = product,
            enteredQty = 3,
            useBulkUnit = true,
            isSale = false,
            customUnitPrice = BigDecimal("145.00")
        )
        assertEquals(30, customLi.quantity)
        assertEquals(0, BigDecimal("435.00").compareTo(customLi.lineTotal))
        assertEquals(0, BigDecimal("14.50").compareTo(UnitConversionHelper.purchaseBaseCostPerUnit(customLi)))
    }

    @Test
    fun `buildLineItem keeps BOGO on base sale and computes kilo base price`() {
        val offerProduct = sampleProduct(offerEnabled = true, offerBuyQty = 2, offerGetQty = 1)
        val baseLi = UnitConversionHelper.buildLineItem(
            product = offerProduct,
            enteredQty = 3,
            useBulkUnit = false,
            isSale = true
        )
        assertEquals(3, baseLi.quantity)
        assertEquals(3, baseLi.soldQty)
        assertEquals("", baseLi.soldUnit)
        assertEquals(1, baseLi.unitMultiplier)
        assertEquals(1, baseLi.freeQty)
        assertEquals(0, BigDecimal("20.00").compareTo(baseLi.offerSaving))
        assertEquals(0, BigDecimal("40.00").compareTo(baseLi.lineTotal))
        assertEquals("3", UnitConversionHelper.formatLineItemQty(baseLi, offerProduct))

        val kiloProduct = sampleProduct(mode = "كيلو", price = BigDecimal("100.00"), packUnitName = "", packSize = 1)
        val kiloLi = UnitConversionHelper.buildLineItem(
            product = kiloProduct,
            enteredQty = 500,
            useBulkUnit = false,
            isSale = true
        )
        assertEquals(0, BigDecimal("50.00").compareTo(kiloLi.lineTotal))
        assertEquals("0.5 كيلو", UnitConversionHelper.formatLineItemQty(kiloLi, kiloProduct))
    }

    @Test
    fun `supabaseLineItemId preserves legacy base id and avoids bulk collision`() {
        val product = sampleProduct()
        val baseLi = UnitConversionHelper.buildLineItem(product, enteredQty = 2, useBulkUnit = false, isSale = true)
        val bulkLi = UnitConversionHelper.buildLineItem(product, enteredQty = 1, useBulkUnit = true, isSale = true)
        assertEquals("tx1_p1", UnitConversionHelper.supabaseLineItemId("tx1", baseLi))
        assertEquals("tx1_p1_u10", UnitConversionHelper.supabaseLineItemId("tx1", bulkLi))
    }
}
