package com.deynbook.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.LedgerEntry

/**
 * One line in the book: a cash sale, a debt or a payment.
 *
 * The phone creates the id (a UUID). If the same entry is sent to the server twice,
 * the server can see that it already has that id and will not save it again.
 */
@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = Customer::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT, // a customer with history cannot be deleted
        ),
    ],
    indices = [Index("customerId")],
)
data class Entry(
    @PrimaryKey val id: String,
    val customerId: String?, // null for a cash sale
    val type: EntryType,
    val amountCents: Long,
    val note: String,
    val createdAt: Long,
    /** When a debt is expected back. Only a debt carries one. */
    val dueAt: Long? = null,
    /** When the line was cancelled. A voided line stays visible but counts for nothing. */
    val voidedAt: Long? = null,
    val synced: Boolean = false,
) {
    /** The same line as the money rules see it, with no Room types attached. */
    fun toLedgerEntry() = LedgerEntry(id, type, amountCents, createdAt, dueAt, voidedAt)
}
