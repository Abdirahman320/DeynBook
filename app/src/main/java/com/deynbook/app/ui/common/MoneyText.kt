package com.deynbook.app.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.deynbook.app.domain.Money
import com.deynbook.app.ui.theme.LocalMoneyColors
import kotlin.math.abs

/**
 * An amount, always with tabular figures so digits line up down a column, which is the
 * whole reason a paper ledger is readable.
 *
 * A positive amount means the customer owes the shop.
 */
@Composable
fun MoneyText(
    cents: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    signed: Boolean = false,
    colourByDirection: Boolean = true,
) {
    val money = LocalMoneyColors.current
    Text(
        text = if (signed) Money.formatSigned(cents) else Money.format(abs(cents)),
        style = style.copy(fontFeatureSettings = "tnum"),
        color = when {
            !colourByDirection -> MaterialTheme.colorScheme.onSurface
            cents > 0 -> money.owed
            cents < 0 -> money.credit
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}
