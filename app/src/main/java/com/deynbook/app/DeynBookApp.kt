package com.deynbook.app

import android.app.Application
import androidx.room.Room
import com.deynbook.app.data.DeynDatabase
import com.deynbook.app.data.LedgerRepository

/** Created once when the app starts. It owns the single database and repository. */
class DeynBookApp : Application() {

    private val database by lazy {
        Room.databaseBuilder(this, DeynDatabase::class.java, "deynbook.db")
            .addMigrations(DeynDatabase.MIGRATION_1_2)
            .build()
    }

    val ledgerRepository by lazy {
        LedgerRepository(database.customerDao(), database.entryDao())
    }
}
