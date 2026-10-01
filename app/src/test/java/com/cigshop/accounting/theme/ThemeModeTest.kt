package com.cigshop.accounting.theme

import com.cigshop.accounting.ui.theme.ThemeMode
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class ThemeModeTest {
    @Test
    fun `theme mode exposes supported values in stable order`() {
        assertArrayEquals(
            arrayOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
            ThemeMode.entries.toTypedArray()
        )
    }
}
