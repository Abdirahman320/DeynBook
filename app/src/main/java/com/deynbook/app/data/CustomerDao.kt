package com.deynbook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {

    @Insert
    suspend fun insert(customer: Customer)

    /**
     * The balance is worked out from the entries (debts minus payments) and never stored,
     * so it always agrees with the history.
     *
     * It returns a Flow: Room runs the query again when either table changes.
     */
    @Query(
        """
        SELECT c.id, c.name, c.phone,
               COALESCE(SUM(CASE e.type
                   WHEN 'DEBT' THEN e.amountCents
                   WHEN 'PAYMENT' THEN -e.amountCents
                   ELSE 0 END), 0) AS balanceCents
        FROM customers c
        LEFT JOIN entries e ON e.customerId = c.id
        WHERE instr(lower(c.name), lower(:search)) > 0 OR instr(c.phone, :search) > 0
        GROUP BY c.id
        ORDER BY c.name COLLATE NOCASE
        """
    )
    fun observeWithBalance(search: String): Flow<List<CustomerWithBalance>>
}
