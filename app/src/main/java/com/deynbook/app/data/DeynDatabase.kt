package com.deynbook.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Customer::class, Entry::class], version = 2, exportSchema = false)
abstract class DeynDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao

    abstract fun entryDao(): EntryDao

    companion object {
        /**
         * Adds due dates, voiding and credit limits. Written out by hand rather than
         * dropped and rebuilt: losing a shopkeeper's book is worse than any amount of
         * migration code.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN dueAt INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN voidedAt INTEGER")
                db.execSQL(
                    "ALTER TABLE customers ADD COLUMN creditLimitCents INTEGER NOT NULL DEFAULT 0",
                )
            }
        }
    }
}
