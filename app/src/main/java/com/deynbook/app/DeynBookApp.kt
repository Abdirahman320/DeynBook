package com.deynbook.app

import android.app.Application
import androidx.room.Room
import com.deynbook.app.data.CustomerRepository
import com.deynbook.app.data.DeynDatabase

/** Created once when the app starts. It owns the single database and repository. */
class DeynBookApp : Application() {

    private val database by lazy {
        Room.databaseBuilder(this, DeynDatabase::class.java, "deynbook.db").build()
    }

    val customerRepository by lazy { CustomerRepository(database.customerDao()) }
}
