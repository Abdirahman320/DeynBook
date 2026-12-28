package com.deynbook.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.deynbook.app.ui.customers.CustomersScreen
import com.deynbook.app.ui.theme.DeynBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // setContent replaces setContentView(R.layout...). There are no XML layouts in this app.
        setContent {
            DeynBookTheme {
                // The tabs and the customer ledger arrive with the navigation shell.
                CustomersScreen(bottomBar = {}, onOpenCustomer = {})
            }
        }
    }
}
