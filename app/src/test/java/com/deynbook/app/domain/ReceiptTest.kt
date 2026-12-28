package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptTest {

    private val labels = ReceiptLabels(
        sale = "Sale",
        debt = "Debt",
        payment = "Payment",
        owes = "Owes",
        inCredit = "In credit",
        settled = "Settled",
        voided = "void",
    )

    private fun entry(type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        LedgerEntry("e" + at, type, cents, at, null, voidedAt)

    private fun receipt(entries: List<LedgerEntry>) = Receipt.text(
        shopName = "DeynBook",
        customerName = "Test Customer",
        entries = entries,
        labels = labels,
        formatDate = { "day " + it },
    )

    @Test
    fun `it names the shop and the customer`() {
        val lines = receipt(listOf(entry(EntryType.DEBT, 4_000, 1))).lines()
        assertEquals("DeynBook", lines[0])
        assertEquals("Test Customer", lines[1])
    }

    @Test
    fun `each line carries a date a kind and a signed amount`() {
        val text = receipt(listOf(entry(EntryType.DEBT, 4_000, 1)))
        assertTrue(text, text.contains("day 1  Debt  +$40.00"))
    }

    @Test
    fun `a payment reads as money coming in`() {
        val text = receipt(listOf(entry(EntryType.PAYMENT, 2_500, 1)))
        assertTrue(text, text.contains("day 1  Payment  -$25.00"))
    }

    @Test
    fun `newest lines come first`() {
        val text = receipt(
            listOf(entry(EntryType.DEBT, 1_000, 1), entry(EntryType.PAYMENT, 500, 2)),
        )
        assertTrue(text.indexOf("Payment") < text.indexOf("Debt"))
    }

    @Test
    fun `a voided line is shown as void and left out of the balance`() {
        val text = receipt(
            listOf(
                entry(EntryType.DEBT, 4_000, 1),
                entry(EntryType.DEBT, 9_900, 2, voidedAt = 3),
            ),
        )
        assertTrue(text, text.contains("(void)"))
        assertTrue(text, text.contains("Owes $40.00"))
        assertFalse(text, text.contains("Owes $139.00"))
    }

    @Test
    fun `the last line states where the account stands`() {
        assertTrue(receipt(listOf(entry(EntryType.DEBT, 4_000, 1))).endsWith("Owes $40.00"))
        assertTrue(
            receipt(listOf(entry(EntryType.PAYMENT, 4_000, 1))).endsWith("In credit $40.00"),
        )
        assertTrue(
            receipt(
                listOf(entry(EntryType.DEBT, 1_000, 1), entry(EntryType.PAYMENT, 1_000, 2)),
            ).endsWith("Settled"),
        )
    }

    @Test
    fun `a long history is cut to the most recent lines`() {
        val many = (1L..30L).map { entry(EntryType.DEBT, 100, it) }
        val text = Receipt.text(
            shopName = "DeynBook",
            customerName = "Test Customer",
            entries = many,
            labels = labels,
            formatDate = { "day " + it },
            maxLines = 3,
        )
        assertEquals(3, text.lines().count { it.contains("Debt") })
        assertTrue(text, text.contains("day 30"))
        assertFalse(text, text.contains("day 27"))
    }
}
