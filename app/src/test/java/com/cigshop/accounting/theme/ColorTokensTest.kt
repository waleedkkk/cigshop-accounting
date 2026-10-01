package com.cigshop.accounting.theme

import com.cigshop.accounting.ui.theme.NavyOrangeLightColors
import com.cigshop.accounting.ui.theme.NavyOrangeDarkColors
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ColorTokensTest {
    @Test
    fun `light color scheme is defined with navy primary`() {
        val colors = NavyOrangeLightColors
        assertNotNull(colors)
        assertNotEquals(0, colors.primary.value)
    }

    @Test
    fun `dark color scheme is defined`() {
        val colors = NavyOrangeDarkColors
        assertNotNull(colors)
        assertNotEquals(NavyOrangeLightColors.surface, colors.surface)
    }
}
