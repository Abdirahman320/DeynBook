package com.deynbook.app.domain

/**
 * Money is kept as whole cents in a Long, never as a Double.
 * With Double, 0.1 + 0.2 is 0.30000000000000004, which is not acceptable in a debt book.
 */
object Money {

    // Up to 9 digits, then an optional dot with 1 or 2 decimals.
    private val AMOUNT = Regex("""\d{1,9}(\.\d{1,2})?""")

    /** Turns "12.5" into 1250. Returns null when the text is not a valid amount above zero. */
    fun parseToCents(text: String): Long? {
        val clean = text.trim()
        if (!AMOUNT.matches(clean)) return null

        val whole = clean.substringBefore('.').toLong()
        val decimals = clean.substringAfter('.', "").padEnd(2, '0').toLong()
        val cents = whole * 100 + decimals
        return cents.takeIf { it > 0 }
    }

    /** The plain digits for a text field: 125050 becomes "1250.50", which parses back. */
    fun toInputText(cents: Long): String {
        val positive = kotlin.math.abs(cents)
        return (positive / 100).toString() + "." + (positive % 100).toString().padStart(2, '0')
    }

    /** Like [format], but a positive amount keeps a plus sign: 4000 becomes "+$40.00". */
    fun formatSigned(cents: Long): String =
        if (cents > 0) "+" + format(cents) else format(cents)

    /** Turns 125050 into "$1,250.50". */
    fun format(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val positive = kotlin.math.abs(cents)
        val whole = (positive / 100).toString()
            .reversed().chunked(3).joinToString(",").reversed()
        val decimals = (positive % 100).toString().padStart(2, '0')
        return "$sign$$whole.$decimals"
    }
}
