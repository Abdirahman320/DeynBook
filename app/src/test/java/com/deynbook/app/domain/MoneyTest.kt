package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `reads whole and decimal amounts`() {
        assertEquals(1200L, Money.parseToCents("12"))
        assertEquals(1250L, Money.parseToCents("12.5"))
        assertEquals(1205L, Money.parseToCents(" 12.05 "))
        assertEquals(1L, Money.parseToCents("0.01"))
    }

    @Test
    fun `rejects amounts that are not valid`() {
        listOf("", "0", "0.00", "-5", "abc", "1.234", "1,000", "12.", ".5", "1234567890")
            .forEach { assertNull("Should reject '$it'", Money.parseToCents(it)) }
    }

    @Test
    fun `an amount can be put back into the form it came from`() {
        listOf(1L, 5L, 1_200L, 125_050L, 100_000_000L).forEach { cents ->
            assertEquals(cents, Money.parseToCents(Money.toInputText(cents)))
        }
        assertEquals("12.50", Money.toInputText(1_250))
        assertEquals("1250.50", Money.toInputText(125_050))
    }

    @Test
    fun `signed amounts always show their direction`() {
        assertEquals("+$40.00", Money.formatSigned(4_000))
        assertEquals("-$25.00", Money.formatSigned(-2_500))
        assertEquals("$0.00", Money.formatSigned(0))
        assertEquals("+$1,250.50", Money.formatSigned(125_050))
    }

    @Test
    fun `shows cents as dollars`() {
        assertEquals("$0.00", Money.format(0))
        assertEquals("$0.05", Money.format(5))
        assertEquals("$1,250.50", Money.format(125_050))
        assertEquals("$1,000,000.00", Money.format(100_000_000))
        assertEquals("-$12.50", Money.format(-1_250))
    }
}
