package com.deynbook.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Customer::class, Entry::class], version = 1, exportSchema = false)
abstract class DeynDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
}
