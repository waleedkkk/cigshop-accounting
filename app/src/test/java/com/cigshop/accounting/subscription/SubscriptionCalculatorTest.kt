package com.cigshop.accounting.subscription

import com.cigshop.accounting.core.subscription.SubscriptionCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class SubscriptionCalculatorTest {

    private val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val nowMillis = sdf.parse("2026-12-31")!!.time

    @Test
    fun `parseEndDateMillis and daysRemaining support both ISO and dd MM yyyy formats`() {
        assertEquals(14L, SubscriptionCalculator.daysRemaining("2027-01-14", nowMillis))
        assertEquals(14L, SubscriptionCalculator.daysRemaining("14/01/2027", nowMillis))
        assertEquals(0L, SubscriptionCalculator.daysRemaining("2026-12-31", nowMillis))
        assertEquals(-5L, SubscriptionCalculator.daysRemaining("26/12/2026", nowMillis))
        assertNull(SubscriptionCalculator.daysRemaining("", nowMillis))
        assertNull(SubscriptionCalculator.daysRemaining("invalid", nowMillis))
    }

    @Test
    fun `effectivePlan handles trial, active paid, expired, cancelled, and lifetime plans`() {
        assertEquals("pro", SubscriptionCalculator.effectivePlan("pro", "active", "2027-01-14", nowMillis))
        assertEquals("business", SubscriptionCalculator.effectivePlan("business", "active", "", nowMillis))
        assertEquals("free", SubscriptionCalculator.effectivePlan("pro", "active", "2026-12-30", nowMillis))
        assertEquals("free", SubscriptionCalculator.effectivePlan("pro", "active", "30/12/2026", nowMillis))
        assertEquals("free", SubscriptionCalculator.effectivePlan("pro", "cancelled", "2027-05-01", nowMillis))
        assertEquals("free", SubscriptionCalculator.effectivePlan("free", "active", "", nowMillis))
    }

    @Test
    fun `isTrial detects trial payment method on non-free plans only`() {
        assertTrue(SubscriptionCalculator.isTrial("pro", "trial"))
        assertTrue(SubscriptionCalculator.isTrial("business", "TRIAL"))
        assertFalse(SubscriptionCalculator.isTrial("free", "trial"))
        assertFalse(SubscriptionCalculator.isTrial("pro", "promo_code"))
    }

    @Test
    fun `dynamic limit enforcement handles finite caps and unlimited -1`() {
        assertTrue(SubscriptionCalculator.isWithinLimit(49, 50))
        assertFalse(SubscriptionCalculator.isWithinLimit(50, 50))
        assertTrue(SubscriptionCalculator.isWithinLimit(10_000, -1))

        assertEquals(50, SubscriptionCalculator.limitFor("free", 50, 500, -1))
        assertEquals(500, SubscriptionCalculator.limitFor("pro", 50, 500, -1))
        assertEquals(-1, SubscriptionCalculator.limitFor("business", 50, 500, -1))
    }
}
