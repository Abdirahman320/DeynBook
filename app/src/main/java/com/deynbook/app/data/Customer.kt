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
)

/** Not a table: this is the result of the query in [CustomerDao]. */
data class CustomerWithBalance(
    val id: String,
    val name: String,
    val phone: String,
    val balanceCents: Long,
)
