package com.deynbook.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One row in the "customers" table. */
@Entity(tableName = "customers")
data class Customer(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val createdAt: Long,
    /** The point at which new debt raises a warning. Zero means no limit. */
    val creditLimitCents: Long = 0,
)
