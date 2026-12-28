package com.deynbook.app.domain

/** The wording of a receipt, handed in from string resources so this stays translatable. */
data class ReceiptLabels(
    val sale: String,
    val debt: String,
    val payment: String,
    val owes: String,
    val inCredit: String,
    val settled: String,
    val voided: String,
)

/** Builds the plain text a shopkeeper can send to a customer. */
object Receipt {

    fun text(
        shopName: String,
        customerName: String,
        entries: List<LedgerEntry>,
        labels: ReceiptLabels,
        formatDate: (Long) -> String,
        maxLines: Int = 10,
    ): String {
        val recent = entries
            .sortedWith(
                compareByDescending<LedgerEntry> { it.createdAt }.thenByDescending { it.id },
            )
            .take(maxLines)

        val body = recent.map { entry ->
            val kind = when (entry.type) {
                EntryType.SALE -> labels.sale
                EntryType.DEBT -> labels.debt
                EntryType.PAYMENT -> labels.payment
            }
            val signed = Money.formatSigned(
                when (entry.type) {
                    EntryType.PAYMENT -> -entry.amountCents
                    else -> entry.amountCents
                },
            )
            val line = formatDate(entry.createdAt) + "  " + kind + "  " + signed
            if (entry.isVoided) line + "  (" + labels.voided + ")" else line
        }

        val balance = Ledger.balanceCents(entries)
        val standing = when {
            balance > 0 -> labels.owes + " " + Money.format(balance)
            balance < 0 -> labels.inCredit + " " + Money.format(-balance)
            else -> labels.settled
        }

        return (listOf(shopName, customerName, "") + body + listOf("", standing))
            .joinToString("\n")
    }
}
