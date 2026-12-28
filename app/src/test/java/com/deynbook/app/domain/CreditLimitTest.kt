package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditLimitTest {

    @Test
    fun `a limit of zero means there is no limit`() {
        assertFalse(
            CreditLimit.wouldExceed(balanceCents = 900_000, newDebtCents = 900_000, limitCents = 0),
        )
        assertNull(CreditLimit.remainingCents(balanceCents = 900_000, limitCents = 0))
    }

    @Test
    fun `new debt up to the limit is allowed`() {
        assertFalse(
            CreditLimit.wouldExceed(balanceCents = 4_000, newDebtCents = 1_000, limitCents = 5_000),
        )
    }

    @Test
    fun `new debt past the limit is flagged`() {
        assertTrue(
            CreditLimit.wouldExceed(balanceCents = 4_000, newDebtCents = 1_001, limitCents = 5_000),
        )
    }

    @Test
    fun `credit on the account widens the room left`() {
        assertEquals(6_000L, CreditLimit.remainingCents(balanceCents = -1_000, limitCents = 5_000))
    }

    @Test
    fun `nothing is left once the limit is reached`() {
        assertEquals(0L, CreditLimit.remainingCents(balanceCents = 7_000, limitCents = 5_000))
    }
}
