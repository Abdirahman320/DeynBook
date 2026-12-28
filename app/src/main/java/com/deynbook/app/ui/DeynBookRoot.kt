package com.deynbook.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.deynbook.app.R
import com.deynbook.app.ui.customers.CustomersScreen
import com.deynbook.app.ui.home.HomeScreen
import com.deynbook.app.ui.ledger.CustomerLedgerScreen
import com.deynbook.app.ui.reports.ReportsScreen

enum class Tab(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    CUSTOMERS(R.string.tab_customers, R.drawable.ic_customers),
    REPORTS(R.string.tab_reports, R.drawable.ic_reports),
}

/**
 * The whole app is three tabs and one detail screen, so the state of the navigation
 * is two saved values rather than a navigation graph and another dependency.
 */
@Composable
fun DeynBookRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var openCustomerId by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = openCustomerId != null) { openCustomerId = null }

    val customerId = openCustomerId
    if (customerId != null) {
        CustomerLedgerScreen(customerId = customerId, onBack = { openCustomerId = null })
        return
    }

    val bottomBar: @Composable () -> Unit = {
        NavigationBar {
            Tab.entries.forEach { entry ->
                NavigationBarItem(
                    selected = entry == tab,
                    onClick = { tab = entry },
                    icon = {
                        Icon(painter = painterResource(entry.icon), contentDescription = null)
                    },
                    label = { Text(stringResource(entry.label)) },
                )
            }
        }
    }

    when (tab) {
        Tab.HOME -> HomeScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
        Tab.CUSTOMERS -> CustomersScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
        Tab.REPORTS -> ReportsScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
    }
}
