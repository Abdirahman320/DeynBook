package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryInputTest {

    private val now = 1_000_000L

    @Test
    fun `a good debt is accepted`() {
        assertNull(EntryInput.validate(EntryType.DEBT, "12.50", "Rice", now + 1, now))
    }

    @Test
    fun `an amount is required and must be above zero`() {
        listOf("", "   ", "0", "abc", "-5", "1.234").forEach { text ->
            assertEquals(
                "Should reject '" + text + "'",
                EntryInputError.AMOUNT_INVALID,
                EntryInput.validate(EntryType.PAYMENT, text, "", null, now),
            )
        }
    }

    @Test
    fun `a note is optional but cannot run on`() {
        assertNull(EntryInput.validate(EntryType.SALE, "5", "", null, now))
        assertNull(EntryInput.validate(EntryType.SALE, "5", "x".repeat(80), null, now))
        assertEquals(
            EntryInputError.NOTE_TOO_LONG,
            EntryInput.validate(EntryType.SALE, "5", "x".repeat(81), null, now),
        )
    }

    @Test
    fun `only a debt can have a due date`() {
        assertEquals(
            EntryInputError.DUE_DATE_NOT_ALLOWED,
            EntryInput.validate(EntryType.PAYMENT, "5", "", now + 1, now),
        )
        assertEquals(
            EntryInputError.DUE_DATE_NOT_ALLOWED,
            EntryInput.validate(EntryType.SALE, "5", "", now + 1, now),
        )
    }

    @Test
    fun `a due date cannot already have passed`() {
        assertEquals(
            EntryInputError.DUE_DATE_IN_PAST,
            EntryInput.validate(EntryType.DEBT, "5", "", now - 1, now),
        )
    }

    @Test
    fun `a debt without a due date is fine`() {
        assertNull(EntryInput.validate(EntryType.DEBT, "5", "", null, now))
    }
}
