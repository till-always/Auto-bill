package com.autoledger.app

import com.autoledger.app.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `fmt`() {
        assertEquals("1,234.56", Money.fmt(123456))
        assertEquals("0.00", Money.fmt(0))
        assertEquals("-9.90", Money.fmt(-990))
        assertEquals("123.05", Money.fmt(12305))
    }

    @Test
    fun `yuan and signed`() {
        assertEquals("¥12.00", Money.yuan(1200))
        assertEquals("+12.00", Money.signed(1200))
        assertEquals("-12.00", Money.signed(-1200))
    }

    @Test
    fun `parse`() {
        assertEquals(2500L, Money.parseToCents("25"))
        assertEquals(2550L, Money.parseToCents("25.5"))
        assertEquals(2555L, Money.parseToCents("25.55"))
        assertEquals(123456L, Money.parseToCents("1,234.56"))
        assertEquals(1L, Money.parseToCents("0.01"))
        assertNull(Money.parseToCents(""))
        assertNull(Money.parseToCents("abc"))
        assertNull(Money.parseToCents("1.2.3"))
        assertNull(Money.parseToCents("-5"))
    }
}
