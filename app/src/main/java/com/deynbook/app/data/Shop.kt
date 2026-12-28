package com.deynbook.app.data

/** Where the whole book stands. */
data class ShopSummary(
    val owedCents: Long,
    val owedCount: Int,
    val creditCents: Long,
    val creditCount: Int,
    val overdueCents: Long,
    val overdueCount: Int,
)

object Shop {

    fun summarise(standings: List<CustomerStanding>): ShopSummary {
        val owing = standings.filter { it.balanceCents > 0 }
        val inCredit = standings.filter { it.balanceCents < 0 }
        val overdue = standings.filter { it.overdueCents > 0 }
        return ShopSummary(
            owedCents = owing.sumOf { it.balanceCents },
            owedCount = owing.size,
            creditCents = inCredit.sumOf { -it.balanceCents },
            creditCount = inCredit.size,
            overdueCents = overdue.sumOf { it.overdueCents },
            overdueCount = overdue.size,
        )
    }
}
