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
     * Searching is the only thing left in SQL. Balances are worked out in the domain,
     * so there is one answer to "what is owed" and not two.
     *
     * It returns a Flow: Room runs the query again when the table changes.
     */
    @Query(
        """
        SELECT * FROM customers
        WHERE instr(lower(name), lower(:search)) > 0 OR instr(phone, :search) > 0
        ORDER BY name COLLATE NOCASE
        """
    )
    fun observeMatching(search: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE id = :id")
    fun observeById(id: String): Flow<Customer?>

    @Query("UPDATE customers SET creditLimitCents = :limitCents WHERE id = :id")
    suspend fun setCreditLimit(id: String, limitCents: Long)
}
