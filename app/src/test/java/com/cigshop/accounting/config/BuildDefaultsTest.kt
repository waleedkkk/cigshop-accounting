package com.cigshop.accounting.config

import com.cigshop.accounting.BuildConfig
import com.cigshop.accounting.core.config.AppDefaults
import org.junit.Assert.assertEquals
import org.junit.Test

class BuildDefaultsTest {
    @Test
    fun `app defaults use Arabic RTL and ILS`() {
        assertEquals("ar", BuildConfig.DEFAULT_LANGUAGE)
        assertEquals("RTL", BuildConfig.DEFAULT_LAYOUT_DIRECTION)
        assertEquals("ILS", BuildConfig.DEFAULT_CURRENCY_CODE)
        assertEquals("₪", BuildConfig.DEFAULT_CURRENCY_SYMBOL)

        assertEquals(BuildConfig.DEFAULT_LANGUAGE, AppDefaults.DEFAULT_LANGUAGE)
        assertEquals(BuildConfig.DEFAULT_LAYOUT_DIRECTION, AppDefaults.DEFAULT_LAYOUT_DIRECTION)
        assertEquals(BuildConfig.DEFAULT_CURRENCY_CODE, AppDefaults.DEFAULT_CURRENCY_CODE)
        assertEquals(BuildConfig.DEFAULT_CURRENCY_SYMBOL, AppDefaults.DEFAULT_CURRENCY_SYMBOL)
    }
}
